package io.smallrye.simple_ir;

import java.lang.classfile.TypeKind;
import java.lang.constant.ClassDesc;
import java.lang.constant.MethodTypeDesc;
import java.lang.reflect.Modifier;
import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Collections;
import java.util.IdentityHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.function.Consumer;

import io.smallrye.common.constraint.Assert;
import io.smallrye.simple_ir.impl.Util;
import io.smallrye.simple_ir.node.BranchInstructionNode;
import io.smallrye.simple_ir.node.GotoInstructionNode;
import io.smallrye.simple_ir.node.InstructionNode;
import io.smallrye.simple_ir.node.LocalSlotNode;
import io.smallrye.simple_ir.node.Node;
import io.smallrye.simple_ir.node.ReturnInstructionNode;
import io.smallrye.simple_ir.node.StartNode;
import io.smallrye.simple_ir.node.SwitchCase;
import io.smallrye.simple_ir.node.SwitchInstructionNode;
import io.smallrye.simple_ir.node.ThrowInstructionNode;
import io.smallrye.simple_ir.type.JavaMethodType;
import io.smallrye.simple_ir.type.JavaType;
import io.smallrye.simple_ir.type.JavaTypes;

/// Represents a method body in Simple IR, coordinating basic blocks, local slots, and control-flow transformations.
///
/// {@code MethodBody} is mutable and is not thread-safe; callers must confine mutations or synchronize externally.
public final class MethodBody {
    private final JavaMethodType methodType;
    private final int accessFlags;
    private final StartNode startNode;
    private final LocalSlot thisSlot;
    private final List<LocalSlot> parameterSlots;
    private final Set<LocalSlot> localSlots = new LinkedHashSet<>();
    private final List<BlockRef> blocks = new ArrayList<>();
    private final Map<BlockRef, BasicBlock> blockMap = new IdentityHashMap<>();

    private long version = 0;
    private ControlFlowGraph cachedCfg;
    private long cachedCfgVersion = -1;
    private DominanceTree cachedDom;
    private long cachedDomVersion = -1;

    private MethodBody(final JavaMethodType methodType, final int accessFlags, final LocalSlot thisSlot,
            final List<LocalSlot> parameterSlots, final StartNode startNode) {
        this.methodType = Assert.checkNotNullParam("methodType", methodType);
        this.accessFlags = accessFlags;
        this.thisSlot = thisSlot;
        this.parameterSlots = List.copyOf(parameterSlots);
        this.startNode = Assert.checkNotNullParam("startNode", startNode);

        if (thisSlot != null) {
            localSlots.add(thisSlot);
        }
        localSlots.addAll(parameterSlots);
    }

    /// {@return the method descriptor}
    public MethodTypeDesc methodType() {
        return methodType.toMethodTypeDesc();
    }

    /// {@return the comprehensive generic method type}
    public JavaMethodType javaMethodType() {
        return methodType;
    }

    /// {@return the access flags of the method}
    public int accessFlags() {
        return accessFlags;
    }

    /// {@return {@code true} if this method is static, or {@code false} if it is an instance method}
    public boolean isStatic() {
        return Modifier.isStatic(accessFlags);
    }

    /// {@return the entry start node of this method}
    public StartNode startNode() {
        return startNode;
    }

    /// {@return the {@code this} local slot for instance methods, or {@code null} for static methods}
    public LocalSlot thisSlot() {
        return thisSlot;
    }

    /// {@return the local slot token for the given 0-based method formal parameter index}
    ///
    /// @param index the formal parameter index (must be within bounds)
    public LocalSlot parameterSlot(final int index) {
        return parameterSlots.get(index);
    }

    /// {@return the immutable list of formal parameter local slots}
    public List<LocalSlot> parameterSlots() {
        return parameterSlots;
    }

    /// {@return an unmodifiable view of the list of block references in this method body}
    public List<BlockRef> blocks() {
        return Collections.unmodifiableList(blocks);
    }

    /// {@return the current basic block associated with the given block reference, or {@code null} if not found}
    ///
    /// @param ref the block reference (must not be {@code null})
    public BasicBlock block(final BlockRef ref) {
        Assert.checkNotNullParam("ref", ref);
        return blockMap.get(ref);
    }

    /// {@return the current list of basic blocks in their scheduled layout order}
    public List<BasicBlock> basicBlocks() {
        final List<BasicBlock> list = new ArrayList<>(blocks.size());
        for (final BlockRef ref : blocks) {
            final BasicBlock b = blockMap.get(ref);
            if (b != null) {
                list.add(b);
            }
        }
        return Collections.unmodifiableList(list);
    }

    /// Creates and returns a new [BlockRef] strongly tied to this method body.
    ///
    /// @return the newly allocated block reference
    public BlockRef newBlockRef() {
        return new BlockRef(this);
    }

    /// {@return the unmodifiable set of all local slots declared in this method body}
    public Set<LocalSlot> localSlots() {
        return Collections.unmodifiableSet(localSlots);
    }

    /// Allocates a new dynamic local variable slot with a [JavaType].
    ///
    /// @param type the Java type of the variable (must not be {@code null})
    /// @param name an optional descriptive name (may be {@code null})
    /// @return the allocated dynamic local slot
    public DynamicLocalSlot allocateLocal(final JavaType type, final String name) {
        final DynamicLocalSlot slot = new DynamicLocalSlot(type, name);
        localSlots.add(slot);
        return slot;
    }

    /// Allocates an unnamed dynamic local variable slot with a [JavaType].
    ///
    /// @param type the Java type of the variable (must not be {@code null})
    /// @return the allocated dynamic local slot
    public DynamicLocalSlot allocateLocal(final JavaType type) {
        return allocateLocal(type, null);
    }

    /// Allocates a new dynamic local variable slot.
    ///
    /// @param typeKind the type kind of the variable (must not be {@code null})
    /// @param name an optional descriptive name (may be {@code null})
    /// @return the allocated dynamic local slot
    public DynamicLocalSlot allocateLocal(final TypeKind typeKind, final String name) {
        return allocateLocal(Util.defaultTypeFor(typeKind), name);
    }

    /// Allocates an unnamed dynamic local variable slot.
    ///
    /// @param typeKind the type kind of the variable (must not be {@code null})
    /// @return the allocated dynamic local slot
    public DynamicLocalSlot allocateLocal(final TypeKind typeKind) {
        return allocateLocal(typeKind, null);
    }

    /// Registers a pinned local slot into this method body.
    ///
    /// @param slot the pinned local slot (must not be {@code null})
    public void registerSlot(final LocalSlot slot) {
        localSlots.add(Assert.checkNotNullParam("slot", slot));
    }

    /// Creates and appends a new empty [BasicBlock] to this method body.
    ///
    /// @return the created basic block
    public BasicBlock createBlock() {
        final BlockRef ref = newBlockRef();
        final BasicBlock block = BasicBlock.builder(ref).build();
        addBlock(block);
        return block;
    }

    /// Creates and appends a new [BasicBlock] populated by the given initializer.
    ///
    /// @param initializer the consumer used to populate the block builder (must not be {@code null})
    /// @return the created basic block
    public BasicBlock createBlock(final Consumer<BasicBlock.Builder> initializer) {
        Assert.checkNotNullParam("initializer", initializer);
        final BlockRef ref = newBlockRef();
        final BasicBlock.Builder builder = BasicBlock.builder(ref);
        initializer.accept(builder);
        final BasicBlock block = builder.build();
        addBlock(block);
        return block;
    }

    /// Creates and appends a new [BasicBlock] with an explicit pre-allocated [BlockRef].
    ///
    /// @param ref the block reference (must belong to this method body)
    /// @param initializer the consumer used to populate the block builder (must not be {@code null})
    /// @return the created basic block
    public BasicBlock addBlockWithRef(final BlockRef ref, final Consumer<BasicBlock.Builder> initializer) {
        Assert.checkNotNullParam("ref", ref);
        Assert.checkNotNullParam("initializer", initializer);
        if (ref.body() != this) {
            throw new IllegalArgumentException("Block reference belongs to a different MethodBody");
        }
        final BasicBlock.Builder builder = BasicBlock.builder(ref);
        initializer.accept(builder);
        final BasicBlock block = builder.build();
        addBlock(block);
        return block;
    }

    /// Appends a basic block to this method body.
    ///
    /// @param block the basic block to add (must not be {@code null})
    public void addBlock(final BasicBlock block) {
        Assert.checkNotNullParam("block", block);
        if (block.ref().body() != this) {
            throw new IllegalArgumentException("Block reference belongs to a different MethodBody");
        }
        if (blockMap.containsKey(block.ref())) {
            throw new IllegalArgumentException("Block reference is already present in this MethodBody");
        }
        blocks.add(block.ref());
        blockMap.put(block.ref(), block);
        version++;
    }

    /// Inserts a new basic block immediately after an existing target block reference.
    ///
    /// @param target the existing block reference to insert after (must not be {@code null})
    /// @param newBlock the new block to insert (must not be {@code null})
    public void addBlockAfter(final BlockRef target, final BasicBlock newBlock) {
        Assert.checkNotNullParam("target", target);
        Assert.checkNotNullParam("newBlock", newBlock);
        if (newBlock.ref().body() != this) {
            throw new IllegalArgumentException("Block reference belongs to a different MethodBody");
        }
        if (blockMap.containsKey(newBlock.ref())) {
            throw new IllegalArgumentException("Block reference is already present in this MethodBody");
        }
        final int index = blocks.indexOf(target);
        if (index < 0) {
            throw new IllegalArgumentException("Target block not found in method body");
        }
        blocks.add(index + 1, newBlock.ref());
        blockMap.put(newBlock.ref(), newBlock);
        version++;
    }

    /// Inserts a new basic block immediately after an existing target block.
    ///
    /// @param target the existing block to insert after (must not be {@code null})
    /// @param newBlock the new block to insert (must not be {@code null})
    public void addBlockAfter(final BasicBlock target, final BasicBlock newBlock) {
        Assert.checkNotNullParam("target", target);
        addBlockAfter(target.ref(), newBlock);
    }

    /// Removes a basic block reference from this method body.
    ///
    /// @param ref the block reference to remove
    /// @return {@code true} if the block was removed, or {@code false} if not present
    public boolean removeBlock(final BlockRef ref) {
        final boolean removed = blocks.remove(ref);
        blockMap.remove(ref);
        if (removed) {
            version++;
        }
        return removed;
    }

    /// Removes a basic block from this method body.
    ///
    /// @param block the block to remove
    /// @return {@code true} if the block was removed, or {@code false} if not present
    public boolean removeBlock(final BasicBlock block) {
        return block != null && removeBlock(block.ref());
    }

    /// Replaces an existing basic block with a new basic block.
    ///
    /// @param oldBlock the existing block to replace (must not be {@code null})
    /// @param newBlock the new block (must not be {@code null})
    public void replaceBlock(final BasicBlock oldBlock, final BasicBlock newBlock) {
        Assert.checkNotNullParam("oldBlock", oldBlock);
        Assert.checkNotNullParam("newBlock", newBlock);
        if (oldBlock.ref() == newBlock.ref()) {
            blockMap.put(newBlock.ref(), newBlock);
        } else {
            final int index = blocks.indexOf(oldBlock.ref());
            if (index < 0) {
                throw new IllegalArgumentException("Old block not found in method body");
            }
            blocks.set(index, newBlock.ref());
            blockMap.remove(oldBlock.ref());
            blockMap.put(newBlock.ref(), newBlock);
        }
        version++;
    }

    /// Transforms an existing basic block using a builder consumer and replaces it in the method body.
    ///
    /// @param ref the block reference to transform (must not be {@code null})
    /// @param transformer the transformer consumer (must not be {@code null})
    public void transformBlock(final BlockRef ref, final Consumer<BasicBlock.Builder> transformer) {
        Assert.checkNotNullParam("ref", ref);
        Assert.checkNotNullParam("transformer", transformer);
        final BasicBlock existing = blockMap.get(ref);
        if (existing == null) {
            throw new IllegalArgumentException("Block reference not found in method body");
        }
        final BasicBlock.Builder builder = BasicBlock.from(existing);
        transformer.accept(builder);
        blockMap.put(ref, builder.build());
        version++;
    }

    /// Transforms an existing basic block using a builder consumer and replaces it in the method body.
    ///
    /// @param block the block to transform (must not be {@code null})
    /// @param transformer the transformer consumer (must not be {@code null})
    public void transformBlock(final BasicBlock block, final Consumer<BasicBlock.Builder> transformer) {
        Assert.checkNotNullParam("block", block);
        transformBlock(block.ref(), transformer);
    }

    /// Transforms all basic blocks in this method body.
    ///
    /// @param transformer the transformer consumer (must not be {@code null})
    public void transformBlocks(final Consumer<BasicBlock.Builder> transformer) {
        Assert.checkNotNullParam("transformer", transformer);
        for (final BlockRef ref : blocks) {
            final BasicBlock b = blockMap.get(ref);
            if (b != null) {
                final BasicBlock.Builder builder = BasicBlock.from(b);
                transformer.accept(builder);
                blockMap.put(ref, builder.build());
            }
        }
        version++;
    }

    /// Replaces all uses of {@code oldNode} with {@code newNode} across all blocks in this method body.
    ///
    /// @param oldNode the node to find and replace (must not be {@code null})
    /// @param newNode the replacement node (must not be {@code null})
    public void replaceAllUsesWith(final Node oldNode, final Node newNode) {
        Assert.checkNotNullParam("oldNode", oldNode);
        Assert.checkNotNullParam("newNode", newNode);
        if (oldNode == newNode) {
            return;
        }
        transformBlocks(builder -> builder.replaceInput(oldNode, newNode));
    }

    /// Removes all unreachable / dead basic blocks from this method body.
    ///
    /// Theory of operation: Computes graph reachability starting from the entry block (the first block
    /// in program order) and following all control-flow edges (jumps, branches, switches, fallthroughs)
    /// and exception handler targets. Any block not reached during the traversal is pruned from the
    /// method body.
    ///
    /// @return the number of unused basic blocks removed
    public int removeUnusedBlocks() {
        if (blocks.isEmpty()) {
            return 0;
        }

        final Set<BlockRef> reachable = Collections.newSetFromMap(new IdentityHashMap<>());
        final ArrayDeque<BlockRef> worklist = new ArrayDeque<>();

        final BlockRef entryRef = blocks.getFirst();
        reachable.add(entryRef);
        worklist.push(entryRef);

        while (!worklist.isEmpty()) {
            final BlockRef currentRef = worklist.pop();
            final BasicBlock currentBlock = blockMap.get(currentRef);
            if (currentBlock == null) {
                continue;
            }

            final int blockIndex = blocks.indexOf(currentRef);
            final InstructionNode term = currentBlock.terminator();

            switch (term) {
                case GotoInstructionNode g -> {
                    if (reachable.add(g.targetBlock())) {
                        worklist.push(g.targetBlock());
                    }
                }
                case BranchInstructionNode br -> {
                    if (reachable.add(br.targetBlock())) {
                        worklist.push(br.targetBlock());
                    }
                    if (br.elseBlock() != null) {
                        if (reachable.add(br.elseBlock())) {
                            worklist.push(br.elseBlock());
                        }
                    } else if (blockIndex >= 0 && blockIndex + 1 < blocks.size()) {
                        final BlockRef nextRef = blocks.get(blockIndex + 1);
                        if (reachable.add(nextRef)) {
                            worklist.push(nextRef);
                        }
                    }
                }
                case SwitchInstructionNode sw -> {
                    if (reachable.add(sw.defaultBlock())) {
                        worklist.push(sw.defaultBlock());
                    }
                    for (final SwitchCase sc : sw.cases()) {
                        if (reachable.add(sc.targetBlock())) {
                            worklist.push(sc.targetBlock());
                        }
                    }
                }
                case ReturnInstructionNode _,ThrowInstructionNode _ -> {
                    // No normal successors
                }
                case null, default -> {
                    // Fallthrough to sequential next block
                    if (blockIndex >= 0 && blockIndex + 1 < blocks.size()) {
                        final BlockRef nextRef = blocks.get(blockIndex + 1);
                        if (reachable.add(nextRef)) {
                            worklist.push(nextRef);
                        }
                    }
                }
            }

            // Exception handler successors
            for (final ExceptionHandlerEntry eh : currentBlock.exceptionHandlers()) {
                if (reachable.add(eh.handlerBlock())) {
                    worklist.push(eh.handlerBlock());
                }
            }
        }

        final List<BlockRef> unused = new ArrayList<>();
        for (final BlockRef ref : blocks) {
            if (!reachable.contains(ref)) {
                unused.add(ref);
            }
        }

        for (final BlockRef ref : unused) {
            blocks.remove(ref);
            blockMap.remove(ref);
        }

        if (!unused.isEmpty()) {
            version++;
        }

        return unused.size();
    }

    /// {@return the computed control-flow graph for this method body, using an up-to-date cache where possible}
    public ControlFlowGraph cfg() {
        if (cachedCfg == null || cachedCfgVersion != version) {
            cachedCfg = ControlFlowGraph.compute(this);
            cachedCfgVersion = version;
        }
        return cachedCfg;
    }

    /// {@return the computed dominance tree for this method body, using an up-to-date cache where possible}
    public DominanceTree dominance() {
        if (cachedDom == null || cachedDomVersion != version) {
            cachedDom = DominanceTree.compute(cfg());
            cachedDomVersion = version;
        }
        return cachedDom;
    }

    /// {@return the internal structural version counter for this method body}
    public long version() {
        return version;
    }

    /// Creates a new method body for the given method type, access flags, and declaring class.
    ///
    /// @param methodType the method type (must not be {@code null})
    /// @param accessFlags the method access flags
    /// @param declaringClass the declaring class descriptor (or {@code null} if static/unspecified)
    /// @return the newly created method body
    public static MethodBody create(final JavaMethodType methodType, final int accessFlags, final ClassDesc declaringClass) {
        Assert.checkNotNullParam("methodType", methodType);
        final boolean isStatic = Modifier.isStatic(accessFlags);
        final List<LocalSlotNode> formalNodes = new ArrayList<>();
        final List<LocalSlot> paramSlots = new ArrayList<>();

        int slotIndex = 0;
        final LocalSlot thisSlot;
        if (!isStatic) {
            final JavaType thisType = declaringClass != null ? JavaType.ofClass(declaringClass) : JavaTypes.JT_OBJECT;
            thisSlot = PinnedLocalSlot.pinned(slotIndex, thisType, "this");
            formalNodes.add(new LocalSlotNode(Location.NONE, thisSlot, thisType));
            slotIndex += 1;
        } else {
            thisSlot = null;
        }

        for (int i = 0; i < methodType.parameterCount(); i++) {
            final JavaType pType = methodType.parameterType(i);
            if (pType.isVoid() || pType.isTop() || pType.isNull()
                    || pType.isUninitialized() || pType.isUninitializedThis()) {
                throw new IllegalArgumentException("Invalid formal parameter type at index " + i + ": " + pType);
            }
            final LocalSlot pSlot = PinnedLocalSlot.pinned(slotIndex, pType, "arg" + i);
            paramSlots.add(pSlot);
            formalNodes.add(new LocalSlotNode(Location.NONE, pSlot, pType));
            slotIndex += pType.slotSize();
        }

        final StartNode startNode = new StartNode(Location.NONE, formalNodes);
        return new MethodBody(methodType, accessFlags, thisSlot, paramSlots, startNode);
    }

    /// Package-private factory allowing [SimpleIR#read] to supply pre-enriched {@code this} and formal parameter slots.
    static MethodBody create(final JavaMethodType methodType, final int accessFlags, final LocalSlot thisSlot,
            final List<LocalSlot> parameterSlots, final StartNode startNode) {
        return new MethodBody(methodType, accessFlags, thisSlot, parameterSlots, startNode);
    }

    /// Creates a new method body for the given method type and access flags.
    ///
    /// @param methodType the method type descriptor (must not be {@code null})
    /// @param accessFlags the method access flags
    /// @return the newly created method body
    public static MethodBody create(final MethodTypeDesc methodType, final int accessFlags) {
        Assert.checkNotNullParam("methodType", methodType);
        return create(JavaMethodType.of(methodType), accessFlags, null);
    }
}
