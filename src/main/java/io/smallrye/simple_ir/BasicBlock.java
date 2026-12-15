package io.smallrye.simple_ir;

import java.lang.classfile.Opcode;
import java.lang.classfile.attribute.StackMapFrameInfo.VerificationTypeInfo;
import java.lang.constant.ClassDesc;
import java.lang.constant.MethodTypeDesc;
import java.util.ArrayList;
import java.util.Collection;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.function.Consumer;

import io.smallrye.common.constraint.Assert;
import io.smallrye.simple_ir.node.BinaryOperatorInstructionNode;
import io.smallrye.simple_ir.node.BranchInstructionNode;
import io.smallrye.simple_ir.node.ConstantInstructionNode;
import io.smallrye.simple_ir.node.GotoInstructionNode;
import io.smallrye.simple_ir.node.IncrementInstructionNode;
import io.smallrye.simple_ir.node.InstructionNode;
import io.smallrye.simple_ir.node.InvokeInstructionNode;
import io.smallrye.simple_ir.node.LoadInstructionNode;
import io.smallrye.simple_ir.node.LocalSlotNode;
import io.smallrye.simple_ir.node.NewArrayInstructionNode;
import io.smallrye.simple_ir.node.NewObjectInstructionNode;
import io.smallrye.simple_ir.node.Node;
import io.smallrye.simple_ir.node.ReturnInstructionNode;
import io.smallrye.simple_ir.node.StackSlotNode;
import io.smallrye.simple_ir.node.StoreInstructionNode;
import io.smallrye.simple_ir.node.SwitchInstructionNode;
import io.smallrye.simple_ir.node.ThrowInstructionNode;
import io.smallrye.simple_ir.node.TypeCheckInstructionNode;
import io.smallrye.simple_ir.type.JavaType;

/// Represents an immutable basic block of instructions in the IR graph.
///
/// Built {@code BasicBlock} instances are immutable and thread-safe for concurrent reads, whereas
/// [BasicBlock.Builder] instances are mutable and are not thread-safe.
public final class BasicBlock {
    private final BlockRef ref;
    private final Set<LocalSlot> activeLocalSlots;
    private final Map<LocalSlot, LocalSlotNode> localSlots;
    private final Map<StackSlot, StackSlotNode> stackSlots;
    private final List<InstructionNode> instructions;
    private final List<ExceptionHandlerEntry> exceptionHandlers;

    private BasicBlock(final BlockRef ref, final Set<LocalSlot> activeLocalSlots,
            final Map<LocalSlot, LocalSlotNode> localSlots,
            final Map<StackSlot, StackSlotNode> stackSlots,
            final List<InstructionNode> instructions, final List<ExceptionHandlerEntry> exceptionHandlers) {
        this.ref = Assert.checkNotNullParam("ref", ref);
        this.activeLocalSlots = Set.copyOf(activeLocalSlots);
        this.localSlots = Map.copyOf(localSlots);
        this.stackSlots = Map.copyOf(stackSlots);
        this.instructions = List.copyOf(instructions);
        this.exceptionHandlers = List.copyOf(exceptionHandlers);
    }

    /// {@return the stable identity reference token for this basic block}
    public BlockRef ref() {
        return ref;
    }

    /// {@return the unmodifiable set of active local variable slots in this block}
    public Set<LocalSlot> activeLocalSlots() {
        return activeLocalSlots;
    }

    /// {@return the immutable map of local slot entries entering this block}
    public Map<LocalSlot, LocalSlotNode> localSlots() {
        return localSlots;
    }

    /// {@return the local slot node for the given slot token, or {@code null} if not registered}
    ///
    /// @param slot the local slot
    public LocalSlotNode localSlot(final LocalSlot slot) {
        return localSlots.get(slot);
    }

    /// {@return the immutable map of stack parameters entering this block}
    public Map<StackSlot, StackSlotNode> stackSlots() {
        return stackSlots;
    }

    /// {@return the stack slot node for the given stack slot token, or {@code null} if not registered}
    ///
    /// @param slot the stack slot
    public StackSlotNode stackSlot(final StackSlot slot) {
        return stackSlots.get(slot);
    }

    /// {@return the immutable list of instructions contained in this block}
    public List<InstructionNode> instructions() {
        return instructions;
    }

    /// {@return the terminating instruction of this block, or {@code null} if the block contains no instructions}
    public InstructionNode terminator() {
        return instructions.isEmpty() ? null : instructions.getLast();
    }

    /// {@return the immutable list of in-scope exception handler entries for this block}
    public List<ExceptionHandlerEntry> exceptionHandlers() {
        return exceptionHandlers;
    }

    /// Creates a new builder with the given stable block reference token.
    ///
    /// @param ref the block reference token (must not be {@code null})
    /// @return a new builder instance
    public static Builder builder(final BlockRef ref) {
        return new Builder(ref);
    }

    /// Creates a builder initialized with the contents of the given existing block.
    ///
    /// @param existing the block to copy from (must not be {@code null})
    /// @return a new builder pre-populated with the block's contents
    public static Builder from(final BasicBlock existing) {
        Assert.checkNotNullParam("existing", existing);
        final Builder b = new Builder(existing.ref());
        b.activeLocalSlots.addAll(existing.activeLocalSlots);
        b.localSlots.putAll(existing.localSlots);
        b.stackSlots.putAll(existing.stackSlots);
        b.instructions.addAll(existing.instructions);
        b.exceptionHandlers.addAll(existing.exceptionHandlers);
        return b;
    }

    /// {@return a new builder initialized with the contents of this block}
    public Builder copy() {
        return from(this);
    }

    /// Returns a new [BasicBlock] produced by applying the given mutation consumer to a copy of this block.
    ///
    /// @param transformer the block transformation consumer (must not be {@code null})
    /// @return the newly constructed transformed basic block
    public BasicBlock transform(final Consumer<Builder> transformer) {
        Assert.checkNotNullParam("transformer", transformer);
        final Builder b = copy();
        transformer.accept(b);
        return b.build();
    }

    /// A mutable builder used to construct [BasicBlock] instances.
    ///
    /// Fluent instruction helper methods (such as {@code iconst}, {@code load}, {@code iadd}, {@code store})
    /// append each created [InstructionNode] to the block's instruction list in evaluation order,
    /// preserving local read/write, side-effect, and exception ordering.
    ///
    /// {@code Builder} instances are not thread-safe.
    public static final class Builder {
        final BlockRef ref;
        final Set<LocalSlot> activeLocalSlots = new LinkedHashSet<>();
        final Map<LocalSlot, LocalSlotNode> localSlots = new LinkedHashMap<>();
        final Map<StackSlot, StackSlotNode> stackSlots = new LinkedHashMap<>();
        final List<InstructionNode> instructions = new ArrayList<>();
        final List<ExceptionHandlerEntry> exceptionHandlers = new ArrayList<>();

        Builder(final BlockRef ref) {
            this.ref = Assert.checkNotNullParam("ref", ref);
        }

        /// {@return the stable reference token of the block being built}
        public BlockRef ref() {
            return ref;
        }

        /// Declares a local slot as active/scoped within this block.
        ///
        /// @param slot the local slot (must not be {@code null})
        /// @return this builder
        public Builder declareLocal(final LocalSlot slot) {
            activeLocalSlots.add(Assert.checkNotNullParam("slot", slot));
            return this;
        }

        /// Sets the collection of active local slots for this block.
        ///
        /// @param slots the active slots (must not be {@code null})
        /// @return this builder
        public Builder activeLocalSlots(final Collection<? extends LocalSlot> slots) {
            Assert.checkNotNullParam("slots", slots);
            activeLocalSlots.clear();
            activeLocalSlots.addAll(slots);
            return this;
        }

        /// {@return the set of active local slots declared on this builder}
        public Set<LocalSlot> activeLocalSlots() {
            return Collections.unmodifiableSet(activeLocalSlots);
        }

        /// Registers a local slot entering this block with a [JavaType].
        ///
        /// @param slot the local slot token (must not be {@code null})
        /// @param type the Java type (must not be {@code null})
        /// @return this builder
        public Builder localSlot(final LocalSlot slot, final JavaType type) {
            Assert.checkNotNullParam("slot", slot);
            Assert.checkNotNullParam("type", type);
            localSlots.put(slot, new LocalSlotNode(Location.NONE, slot, type));
            activeLocalSlots.add(slot);
            return this;
        }

        /// Registers a local slot node entering this block.
        ///
        /// @param node the local slot node (must not be {@code null})
        /// @return this builder
        public Builder localSlot(final LocalSlotNode node) {
            Assert.checkNotNullParam("node", node);
            localSlots.put(node.slot(), node);
            activeLocalSlots.add(node.slot());
            return this;
        }

        /// Registers an incoming stack parameter entering this block with a [JavaType].
        ///
        /// @param slot the stack slot token (must not be {@code null})
        /// @param type the Java type (must not be {@code null})
        /// @return this builder
        public Builder stackSlot(final StackSlot slot, final JavaType type) {
            Assert.checkNotNullParam("slot", slot);
            Assert.checkNotNullParam("type", type);
            stackSlots.put(slot, new StackSlotNode(Location.NONE, slot, type));
            return this;
        }

        /// Registers an incoming stack parameter entering this block.
        ///
        /// @param slot the stack slot token (must not be {@code null})
        /// @param verificationType the verification type info (must not be {@code null})
        /// @return this builder
        public Builder stackSlot(final StackSlot slot, final VerificationTypeInfo verificationType) {
            Assert.checkNotNullParam("slot", slot);
            Assert.checkNotNullParam("verificationType", verificationType);
            stackSlots.put(slot, new StackSlotNode(Location.NONE, slot, verificationType));
            return this;
        }

        /// Registers an incoming stack slot node entering this block.
        ///
        /// @param node the stack slot node (must not be {@code null})
        /// @return this builder
        public Builder stackSlot(final StackSlotNode node) {
            Assert.checkNotNullParam("node", node);
            stackSlots.put(node.slot(), node);
            return this;
        }

        /// Registers an exception handler for this block.
        ///
        /// @param catchType the caught class descriptor (may be {@code null} for catch-all / finally)
        /// @param handlerBlock the target handler block reference (must not be {@code null})
        /// @return this builder
        public Builder onException(final ClassDesc catchType, final BlockRef handlerBlock) {
            Assert.checkNotNullParam("handlerBlock", handlerBlock);
            if (handlerBlock.body() != ref.body()) {
                throw new IllegalArgumentException("Handler block reference belongs to a different MethodBody");
            }
            exceptionHandlers.add(new ExceptionHandlerEntry(catchType, handlerBlock));
            return this;
        }

        /// {@return unmodifiable view of incoming local slot nodes registered on this builder}
        public Map<LocalSlot, LocalSlotNode> localSlots() {
            return Collections.unmodifiableMap(localSlots);
        }

        /// {@return unmodifiable view of incoming stack slot nodes registered on this builder}
        public Map<StackSlot, StackSlotNode> stackSlots() {
            return Collections.unmodifiableMap(stackSlots);
        }

        /// {@return unmodifiable view of instructions in this builder}
        public List<InstructionNode> instructions() {
            return Collections.unmodifiableList(instructions);
        }

        /// {@return unmodifiable view of exception handlers in this builder}
        public List<ExceptionHandlerEntry> exceptionHandlers() {
            return Collections.unmodifiableList(exceptionHandlers);
        }

        /// Appends an instruction to this block.
        ///
        /// @param instruction the instruction to append (must not be {@code null})
        /// @return this builder
        /// @throws IllegalStateException if this block already ends with a terminator instruction
        public Builder append(final InstructionNode instruction) {
            Assert.checkNotNullParam("instruction", instruction);
            if (!instructions.isEmpty() && isTerminator(instructions.getLast())) {
                throw new IllegalStateException("Cannot append instruction after terminator: " + instructions.getLast());
            }
            instructions.add(instruction);
            return this;
        }

        /// Inserts an instruction at the given index.
        ///
        /// @param index the index at which to insert
        /// @param instruction the instruction to insert (must not be {@code null})
        /// @return this builder
        /// @throws IllegalArgumentException if a terminator instruction is inserted before the end of the block
        /// @throws IllegalStateException if an instruction is inserted after an existing terminator instruction
        public Builder insert(final int index, final InstructionNode instruction) {
            Assert.checkNotNullParam("instruction", instruction);
            if (index < 0 || index > instructions.size()) {
                throw new IndexOutOfBoundsException("Index " + index + " out of bounds for length " + instructions.size());
            }
            if (isTerminator(instruction) && index < instructions.size()) {
                throw new IllegalArgumentException("Terminator instruction can only be placed at the end of a basic block");
            }
            if (index == instructions.size() && !instructions.isEmpty() && isTerminator(instructions.getLast())) {
                throw new IllegalStateException("Cannot insert instruction after terminator: " + instructions.getLast());
            }
            instructions.add(index, instruction);
            return this;
        }

        /// Replaces the instruction at the given index.
        ///
        /// @param index the index
        /// @param instruction the new instruction (must not be {@code null})
        /// @return this builder
        /// @throws IllegalArgumentException if a terminator instruction is placed at any index other than the last
        public Builder replace(final int index, final InstructionNode instruction) {
            Assert.checkNotNullParam("instruction", instruction);
            if (index < 0 || index >= instructions.size()) {
                throw new IndexOutOfBoundsException("Index " + index + " out of bounds for length " + instructions.size());
            }
            if (isTerminator(instruction) && index != instructions.size() - 1) {
                throw new IllegalArgumentException("Terminator instruction can only be placed at the end of a basic block");
            }
            instructions.set(index, instruction);
            return this;
        }

        /// Removes the instruction at the given index.
        ///
        /// @param index the index
        /// @return this builder
        public Builder remove(final int index) {
            instructions.remove(index);
            return this;
        }

        /// Removes the specified instruction from this block.
        ///
        /// @param instruction the instruction to remove
        /// @return this builder
        public Builder remove(final InstructionNode instruction) {
            instructions.remove(instruction);
            return this;
        }

        /// Replaces occurrences of an input node across all instructions in this builder,
        /// recursively rewriting nested expression trees and cascading rewritten block-local definitions.
        ///
        /// @param oldInput the old input node to replace (must not be {@code null})
        /// @param newInput the new input node (must not be {@code null})
        /// @return this builder
        public Builder replaceInput(final Node oldInput, final Node newInput) {
            Assert.checkNotNullParam("oldInput", oldInput);
            Assert.checkNotNullParam("newInput", newInput);
            if (oldInput == newInput) {
                return this;
            }
            final List<Map.Entry<Node, Node>> cascaded = new ArrayList<>();
            for (int i = 0; i < instructions.size(); i++) {
                final InstructionNode orig = instructions.get(i);
                InstructionNode current = orig;
                // Apply prior cascaded rewrites from newest to oldest so shared DAG edges preserve identity
                for (int c = cascaded.size() - 1; c >= 0; c--) {
                    final Map.Entry<Node, Node> entry = cascaded.get(c);
                    current = current.withReplacedInput(entry.getKey(), entry.getValue());
                }
                current = current.withReplacedInput(oldInput, newInput);
                if (orig != current) {
                    instructions.set(i, current);
                    cascaded.add(Map.entry(orig, current));
                }
            }
            return this;
        }

        // --- Fluent Instruction Helpers ---

        /// Appends an integer constant load instruction.
        ///
        /// @param value the int value
        /// @return the constant instruction node
        public ConstantInstructionNode iconst(final int value) {
            final Opcode op = switch (value) {
                case -1 -> Opcode.ICONST_M1;
                case 0 -> Opcode.ICONST_0;
                case 1 -> Opcode.ICONST_1;
                case 2 -> Opcode.ICONST_2;
                case 3 -> Opcode.ICONST_3;
                case 4 -> Opcode.ICONST_4;
                case 5 -> Opcode.ICONST_5;
                default -> {
                    if (value >= Byte.MIN_VALUE && value <= Byte.MAX_VALUE) {
                        yield Opcode.BIPUSH;
                    }
                    if (value >= Short.MIN_VALUE && value <= Short.MAX_VALUE) {
                        yield Opcode.SIPUSH;
                    }
                    yield Opcode.LDC;
                }
            };
            final ConstantInstructionNode node = new ConstantInstructionNode(Location.NONE, op, Integer.valueOf(value));
            return appendInstruction(node);
        }

        /// Appends a boolean constant load instruction.
        ///
        /// @param value the boolean value
        /// @return the constant instruction node
        public ConstantInstructionNode iconst(final boolean value) {
            return iconst(value ? 1 : 0);
        }

        /// Appends a long constant load instruction.
        ///
        /// @param value the long value
        /// @return the constant instruction node
        public ConstantInstructionNode lconst(final long value) {
            final Opcode op = (value == 0L) ? Opcode.LCONST_0 : (value == 1L) ? Opcode.LCONST_1 : Opcode.LDC2_W;
            final ConstantInstructionNode node = new ConstantInstructionNode(Location.NONE, op, Long.valueOf(value));
            return appendInstruction(node);
        }

        /// Appends a float constant load instruction.
        ///
        /// @param value the float value
        /// @return the constant instruction node
        public ConstantInstructionNode fconst(final float value) {
            final int bits = Float.floatToRawIntBits(value);
            final Opcode op = (bits == 0) ? Opcode.FCONST_0
                    : (value == 1.0f) ? Opcode.FCONST_1 : (value == 2.0f) ? Opcode.FCONST_2 : Opcode.LDC;
            final ConstantInstructionNode node = new ConstantInstructionNode(Location.NONE, op, Float.valueOf(value));
            return appendInstruction(node);
        }

        /// Appends a double constant load instruction.
        ///
        /// @param value the double value
        /// @return the constant instruction node
        public ConstantInstructionNode dconst(final double value) {
            final long bits = Double.doubleToRawLongBits(value);
            final Opcode op = (bits == 0L) ? Opcode.DCONST_0 : (value == 1.0d) ? Opcode.DCONST_1 : Opcode.LDC2_W;
            final ConstantInstructionNode node = new ConstantInstructionNode(Location.NONE, op, Double.valueOf(value));
            return appendInstruction(node);
        }

        /// Appends a String constant load instruction ({@code ldc}).
        ///
        /// @param value the String value
        /// @return the constant instruction node
        public ConstantInstructionNode sconst(final String value) {
            final ConstantInstructionNode node = new ConstantInstructionNode(Location.NONE, Opcode.LDC, value);
            return appendInstruction(node);
        }

        /// Appends an {@code aconst_null} instruction.
        ///
        /// @return the constant instruction node
        public ConstantInstructionNode aconst_null() {
            final ConstantInstructionNode node = new ConstantInstructionNode(Location.NONE, Opcode.ACONST_NULL, null);
            return appendInstruction(node);
        }

        /// Appends a local variable load instruction.
        ///
        /// @param slot the local slot to load (must not be {@code null})
        /// @return the created [LoadInstructionNode]
        public LoadInstructionNode load(final LocalSlot slot) {
            Assert.checkNotNullParam("slot", slot);
            activeLocalSlots.add(slot);
            final Opcode op = switch (slot.typeKind()) {
                case INT, BYTE, CHAR, SHORT, BOOLEAN -> Opcode.ILOAD;
                case LONG -> Opcode.LLOAD;
                case FLOAT -> Opcode.FLOAD;
                case DOUBLE -> Opcode.DLOAD;
                case REFERENCE -> Opcode.ALOAD;
                default -> throw new IllegalArgumentException("Unsupported type kind for load: " + slot.typeKind());
            };
            final LoadInstructionNode node = new LoadInstructionNode(Location.NONE, op, slot);
            return appendInstruction(node);
        }

        /// Appends a local variable store instruction.
        ///
        /// @param slot the local slot to store into (must not be {@code null})
        /// @param value the value node to store (must not be {@code null})
        /// @return the created [StoreInstructionNode]
        public StoreInstructionNode store(final LocalSlot slot, final Node value) {
            Assert.checkNotNullParam("slot", slot);
            Assert.checkNotNullParam("value", value);
            activeLocalSlots.add(slot);
            final Opcode op = switch (slot.typeKind()) {
                case INT, BYTE, CHAR, SHORT, BOOLEAN -> Opcode.ISTORE;
                case LONG -> Opcode.LSTORE;
                case FLOAT -> Opcode.FSTORE;
                case DOUBLE -> Opcode.DSTORE;
                case REFERENCE -> Opcode.ASTORE;
                default -> throw new IllegalArgumentException("Unsupported type kind for store: " + slot.typeKind());
            };
            final StoreInstructionNode node = new StoreInstructionNode(Location.NONE, op, slot, value);
            return appendInstruction(node);
        }

        /// Appends a local variable increment instruction ({@code iinc}).
        ///
        /// @param slot the local slot to increment (must not be {@code null})
        /// @param increment the amount to increment by
        /// @return the created [IncrementInstructionNode]
        public IncrementInstructionNode iinc(final LocalSlot slot, final int increment) {
            Assert.checkNotNullParam("slot", slot);
            activeLocalSlots.add(slot);
            final IncrementInstructionNode node = new IncrementInstructionNode(Location.NONE, slot, increment);
            return appendInstruction(node);
        }

        /// Appends an integer addition ({@code iadd}).
        ///
        /// @param a the left operand
        /// @param b the right operand
        /// @return the operator node
        public BinaryOperatorInstructionNode iadd(final Node a, final Node b) {
            final BinaryOperatorInstructionNode node = new BinaryOperatorInstructionNode(Location.NONE, Opcode.IADD, a, b);
            return appendInstruction(node);
        }

        /// Appends an integer subtraction ({@code isub}).
        ///
        /// @param a the left operand
        /// @param b the right operand
        /// @return the operator node
        public BinaryOperatorInstructionNode isub(final Node a, final Node b) {
            final BinaryOperatorInstructionNode node = new BinaryOperatorInstructionNode(Location.NONE, Opcode.ISUB, a, b);
            return appendInstruction(node);
        }

        /// Appends an integer multiplication ({@code imul}).
        ///
        /// @param a the left operand
        /// @param b the right operand
        /// @return the operator node
        public BinaryOperatorInstructionNode imul(final Node a, final Node b) {
            final BinaryOperatorInstructionNode node = new BinaryOperatorInstructionNode(Location.NONE, Opcode.IMUL, a, b);
            return appendInstruction(node);
        }

        /// Appends an integer division ({@code idiv}).
        ///
        /// @param a the left operand
        /// @param b the right operand
        /// @return the operator node
        public BinaryOperatorInstructionNode idiv(final Node a, final Node b) {
            final BinaryOperatorInstructionNode node = new BinaryOperatorInstructionNode(Location.NONE, Opcode.IDIV, a, b);
            return appendInstruction(node);
        }

        /// Appends an object instantiation ({@code new}) with a [JavaType].
        ///
        /// @param type the type to instantiate (must not be {@code null})
        /// @return the new object node
        public NewObjectInstructionNode newObject(final JavaType type) {
            final NewObjectInstructionNode node = new NewObjectInstructionNode(Location.NONE, type);
            return appendInstruction(node);
        }

        /// Appends an object instantiation ({@code new}).
        ///
        /// @param classDesc the class to instantiate
        /// @return the new object node
        public NewObjectInstructionNode newObject(final ClassDesc classDesc) {
            return newObject(JavaType.of(classDesc));
        }

        /// Appends an array instantiation with a [JavaType].
        ///
        /// @param arrayType the array type (must not be {@code null})
        /// @param length the array length node (must not be {@code null})
        /// @return the new array node
        public NewArrayInstructionNode newArray(final JavaType arrayType, final Node length) {
            final NewArrayInstructionNode node = new NewArrayInstructionNode(Location.NONE, arrayType, length);
            return appendInstruction(node);
        }

        /// Appends an instanceof check with a [JavaType].
        ///
        /// @param targetType the target type (must not be {@code null})
        /// @param targetNode the node to check (must not be {@code null})
        /// @return the type check node
        public TypeCheckInstructionNode instanceOf(final JavaType targetType, final Node targetNode) {
            final TypeCheckInstructionNode node = new TypeCheckInstructionNode(Location.NONE, Opcode.INSTANCEOF, targetType,
                    targetNode);
            return appendInstruction(node);
        }

        /// Appends a checkcast operation with a [JavaType].
        ///
        /// @param targetType the target type (must not be {@code null})
        /// @param targetNode the node to cast (must not be {@code null})
        /// @return the type check node
        public TypeCheckInstructionNode checkcast(final JavaType targetType, final Node targetNode) {
            final TypeCheckInstructionNode node = new TypeCheckInstructionNode(Location.NONE, Opcode.CHECKCAST, targetType,
                    targetNode);
            return appendInstruction(node);
        }

        /// Appends an instance method invocation ({@code invokevirtual}).
        ///
        /// @param owner the declaring class
        /// @param name the method name
        /// @param methodType the method type
        /// @param receiver the receiver node
        /// @param args the argument nodes
        /// @return the invoke node
        public InvokeInstructionNode invokevirtual(final ClassDesc owner, final String name, final MethodTypeDesc methodType,
                final Node receiver, final List<Node> args) {
            final InvokeInstructionNode node = new InvokeInstructionNode(Location.NONE, Opcode.INVOKEVIRTUAL, owner, name,
                    methodType, false, receiver, args);
            return appendInstruction(node);
        }

        /// Appends a static method invocation ({@code invokestatic}).
        ///
        /// @param owner the declaring class
        /// @param name the method name
        /// @param methodType the method type
        /// @param args the argument nodes
        /// @return the invoke node
        public InvokeInstructionNode invokestatic(final ClassDesc owner, final String name, final MethodTypeDesc methodType,
                final List<Node> args) {
            final InvokeInstructionNode node = new InvokeInstructionNode(Location.NONE, Opcode.INVOKESTATIC, owner, name,
                    methodType, false, null, args);
            return appendInstruction(node);
        }

        /// Appends a void return ({@code return}).
        ///
        /// @return the return node
        public ReturnInstructionNode returnVoid() {
            final ReturnInstructionNode node = new ReturnInstructionNode(Location.NONE);
            return appendInstruction(node);
        }

        /// Appends a value return (e.g. {@code ireturn}, {@code areturn}).
        ///
        /// @param opcode the return opcode
        /// @param value the return value node
        /// @return the return node
        public ReturnInstructionNode returnValue(final Opcode opcode, final Node value) {
            final ReturnInstructionNode node = new ReturnInstructionNode(Location.NONE, opcode, value);
            return appendInstruction(node);
        }

        /// Appends an unconditional jump ({@code goto}) to a target block reference.
        ///
        /// @param target the target basic block reference
        /// @param args the arguments passed to the target block's stack slots
        /// @return the goto node
        public GotoInstructionNode goto_(final BlockRef target, final Map<StackSlot, Node> args) {
            final GotoInstructionNode node = new GotoInstructionNode(Location.NONE, Opcode.GOTO, target, args);
            return appendInstruction(node);
        }

        /// Appends an unconditional jump to a target block reference without stack arguments.
        ///
        /// @param target the target basic block reference
        /// @return the goto node
        public GotoInstructionNode goto_(final BlockRef target) {
            return goto_(target, Map.of());
        }

        /// Appends a conditional branch instruction to a target block reference.
        ///
        /// @param opcode the branch opcode
        /// @param condition the condition node
        /// @param target the true target block reference
        /// @param elseBlock the false target block reference (or {@code null} for implicit fallthrough)
        /// @return the branch node
        public BranchInstructionNode branch(final Opcode opcode, final Node condition, final BlockRef target,
                final BlockRef elseBlock) {
            final BranchInstructionNode node = new BranchInstructionNode(Location.NONE, opcode, condition, target,
                    Map.of(), elseBlock, Map.of());
            return appendInstruction(node);
        }

        /// Appends an exception throw ({@code athrow}).
        ///
        /// @param exception the exception object node
        /// @return the throw node
        public ThrowInstructionNode athrow(final Node exception) {
            final ThrowInstructionNode node = new ThrowInstructionNode(Location.NONE, exception);
            return appendInstruction(node);
        }

        private <T extends InstructionNode> T appendInstruction(final T node) {
            append(node);
            return node;
        }

        private static boolean isTerminator(final InstructionNode node) {
            return node instanceof GotoInstructionNode || node instanceof BranchInstructionNode
                    || node instanceof SwitchInstructionNode || node instanceof ReturnInstructionNode
                    || node instanceof ThrowInstructionNode;
        }

        /// {@return the number of instructions in this builder}
        public int size() {
            return instructions.size();
        }

        /// {@return the instruction at the given index}
        ///
        /// @param index the index
        public InstructionNode get(final int index) {
            return instructions.get(index);
        }

        /// Builds and returns the immutable [BasicBlock].
        ///
        /// @return the constructed basic block
        public BasicBlock build() {
            return new BasicBlock(ref, activeLocalSlots, localSlots, stackSlots, instructions, exceptionHandlers);
        }

        /// Clears simulated instructions, stack slots, and local slots while keeping block identity and exception handlers.
        void clearForResimulation() {
            activeLocalSlots.clear();
            localSlots.clear();
            stackSlots.clear();
            instructions.clear();
        }
    }
}
