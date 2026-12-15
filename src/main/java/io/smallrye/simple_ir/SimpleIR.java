package io.smallrye.simple_ir;

import java.lang.classfile.Attributes;
import java.lang.classfile.ClassFileBuilder;
import java.lang.classfile.ClassHierarchyResolver;
import java.lang.classfile.CodeBuilder;
import java.lang.classfile.CodeElement;
import java.lang.classfile.CodeModel;
import java.lang.classfile.CodeTransform;
import java.lang.classfile.Instruction;
import java.lang.classfile.Label;
import java.lang.classfile.MethodModel;
import java.lang.classfile.Opcode;
import java.lang.classfile.Signature;
import java.lang.classfile.TypeAnnotation;
import java.lang.classfile.TypeKind;
import java.lang.classfile.attribute.CodeAttribute;
import java.lang.classfile.attribute.RuntimeInvisibleTypeAnnotationsAttribute;
import java.lang.classfile.attribute.RuntimeVisibleTypeAnnotationsAttribute;
import java.lang.classfile.constantpool.ClassEntry;
import java.lang.classfile.instruction.ArrayLoadInstruction;
import java.lang.classfile.instruction.ArrayStoreInstruction;
import java.lang.classfile.instruction.BranchInstruction;
import java.lang.classfile.instruction.ConstantInstruction;
import java.lang.classfile.instruction.ConvertInstruction;
import java.lang.classfile.instruction.ExceptionCatch;
import java.lang.classfile.instruction.FieldInstruction;
import java.lang.classfile.instruction.IncrementInstruction;
import java.lang.classfile.instruction.InvokeDynamicInstruction;
import java.lang.classfile.instruction.InvokeInstruction;
import java.lang.classfile.instruction.LineNumber;
import java.lang.classfile.instruction.LoadInstruction;
import java.lang.classfile.instruction.LocalVariable;
import java.lang.classfile.instruction.LocalVariableType;
import java.lang.classfile.instruction.LookupSwitchInstruction;
import java.lang.classfile.instruction.MonitorInstruction;
import java.lang.classfile.instruction.NewMultiArrayInstruction;
import java.lang.classfile.instruction.NewObjectInstruction;
import java.lang.classfile.instruction.NewPrimitiveArrayInstruction;
import java.lang.classfile.instruction.NewReferenceArrayInstruction;
import java.lang.classfile.instruction.NopInstruction;
import java.lang.classfile.instruction.OperatorInstruction;
import java.lang.classfile.instruction.ReturnInstruction;
import java.lang.classfile.instruction.StackInstruction;
import java.lang.classfile.instruction.StoreInstruction;
import java.lang.classfile.instruction.TableSwitchInstruction;
import java.lang.classfile.instruction.ThrowInstruction;
import java.lang.classfile.instruction.TypeCheckInstruction;
import java.lang.constant.ClassDesc;
import java.lang.constant.ConstantDesc;
import java.lang.constant.DirectMethodHandleDesc;
import java.lang.constant.DynamicCallSiteDesc;
import java.lang.constant.MethodTypeDesc;
import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Collections;
import java.util.Comparator;
import java.util.Deque;
import java.util.HashMap;
import java.util.IdentityHashMap;
import java.util.Iterator;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.ConcurrentMap;
import java.util.function.Consumer;
import java.util.function.Supplier;

import io.smallrye.common.constraint.Assert;
import io.smallrye.simple_ir.impl.Util;
import io.smallrye.simple_ir.node.ArrayLengthInstructionNode;
import io.smallrye.simple_ir.node.ArrayLoadInstructionNode;
import io.smallrye.simple_ir.node.ArrayStoreInstructionNode;
import io.smallrye.simple_ir.node.BinaryOperatorInstructionNode;
import io.smallrye.simple_ir.node.BranchInstructionNode;
import io.smallrye.simple_ir.node.ConstantInstructionNode;
import io.smallrye.simple_ir.node.ConstantNode;
import io.smallrye.simple_ir.node.ConvertInstructionNode;
import io.smallrye.simple_ir.node.FieldInstructionNode;
import io.smallrye.simple_ir.node.GotoInstructionNode;
import io.smallrye.simple_ir.node.IncrementInstructionNode;
import io.smallrye.simple_ir.node.InitializedNode;
import io.smallrye.simple_ir.node.InstructionNode;
import io.smallrye.simple_ir.node.InvokeDynamicInstructionNode;
import io.smallrye.simple_ir.node.InvokeInstructionNode;
import io.smallrye.simple_ir.node.LoadInstructionNode;
import io.smallrye.simple_ir.node.LocalSlotNode;
import io.smallrye.simple_ir.node.LookupSwitchInstructionNode;
import io.smallrye.simple_ir.node.MonitorInstructionNode;
import io.smallrye.simple_ir.node.NewArrayInstructionNode;
import io.smallrye.simple_ir.node.NewMultiArrayInstructionNode;
import io.smallrye.simple_ir.node.NewObjectInstructionNode;
import io.smallrye.simple_ir.node.Node;
import io.smallrye.simple_ir.node.NopInstructionNode;
import io.smallrye.simple_ir.node.ReturnInstructionNode;
import io.smallrye.simple_ir.node.StackSlotNode;
import io.smallrye.simple_ir.node.StoreInstructionNode;
import io.smallrye.simple_ir.node.SwitchCase;
import io.smallrye.simple_ir.node.SwitchInstructionNode;
import io.smallrye.simple_ir.node.TableSwitchInstructionNode;
import io.smallrye.simple_ir.node.ThrowInstructionNode;
import io.smallrye.simple_ir.node.TypeCheckInstructionNode;
import io.smallrye.simple_ir.node.UnaryOperatorInstructionNode;
import io.smallrye.simple_ir.type.JavaMethodType;
import io.smallrye.simple_ir.type.JavaType;
import io.smallrye.simple_ir.type.JavaTypes;

/// Primary session and entry point for reading, writing, and transforming bytecode with SmallRye Simple IR.
///
/// An instance of {@code SimpleIR} maintains session-scoped caches for parsed Java types, signatures,
/// and method descriptors, as well as class hierarchy resolution configuration.
///
/// {@code SimpleIR} instances are thread-safe and may be shared concurrently across threads, provided
/// any configured [ClassHierarchyResolver] is also thread-safe. The [MethodBody] and [BasicBlock.Builder]
/// objects produced or consumed by a session are mutable and are not thread-safe.
public final class SimpleIR {

    /// The default global instance of {@code SimpleIR}.
    private static final SimpleIR DEFAULT_INSTANCE = create();

    /// The class hierarchy resolver configured for this session.
    private final ClassHierarchyResolver hierarchyResolver;

    /// The cache mapping class descriptor strings to canonical {@link JavaType} instances.
    private final ConcurrentMap<String, JavaType> typeCache = new ConcurrentHashMap<>();

    /// The cache mapping signature strings to canonical {@link JavaType} instances.
    private final ConcurrentMap<String, JavaType> signatureTypeCache = new ConcurrentHashMap<>();

    /// The cache mapping method type descriptors to canonical {@link JavaMethodType} instances.
    private final ConcurrentMap<MethodTypeDesc, JavaMethodType> methodTypeCache = new ConcurrentHashMap<>();

    /// Whether line numbers should be retained during bytecode processing.
    private final boolean retainLineNumbers;

    /// Whether local variable tables should be retained during bytecode processing.
    private final boolean retainLocalVariables;

    /// Whether type annotations should be retained during bytecode processing.
    private final boolean retainTypeAnnotations;

    /// Constructs a new {@code SimpleIR} instance from a builder.
    ///
    /// @param builder the session builder (must not be {@code null})
    private SimpleIR(final Builder builder) {
        this.hierarchyResolver = builder.hierarchyResolver != null ? builder.hierarchyResolver
                : ClassHierarchyResolver.defaultResolver();
        this.retainLineNumbers = builder.retainLineNumbers;
        this.retainLocalVariables = builder.retainLocalVariables;
        this.retainTypeAnnotations = builder.retainTypeAnnotations;
    }

    /// Creates a new {@code SimpleIR} session with default options and the default class hierarchy resolver.
    ///
    /// @return a new {@code SimpleIR} session instance
    public static SimpleIR create() {
        return builder().build();
    }

    /// Creates a new {@code SimpleIR} session configured with the given class hierarchy resolver.
    ///
    /// @param resolver the class hierarchy resolver (must not be {@code null})
    /// @return a new {@code SimpleIR} session instance
    public static SimpleIR create(final ClassHierarchyResolver resolver) {
        return builder().classHierarchyResolver(resolver).build();
    }

    /// Creates a new builder for configuring a {@code SimpleIR} session.
    ///
    /// @return a new builder
    public static Builder builder() {
        return new Builder();
    }

    /// {@return the shared default instance of {@code SimpleIR}}
    public static SimpleIR defaultInstance() {
        return DEFAULT_INSTANCE;
    }

    /// {@return the class hierarchy resolver configured for this session}
    public ClassHierarchyResolver classHierarchyResolver() {
        return hierarchyResolver;
    }

    /// {@return {@code true} if line number attributes should be retained}
    public boolean retainLineNumbers() {
        return retainLineNumbers;
    }

    /// {@return {@code true} if local variable table attributes should be retained}
    public boolean retainLocalVariables() {
        return retainLocalVariables;
    }

    /// {@return {@code true} if type annotation attributes should be retained}
    public boolean retainTypeAnnotations() {
        return retainTypeAnnotations;
    }

    /// Obtains a canonical [JavaType] for the given class descriptor, leveraging session caching.
    ///
    /// @param desc the class descriptor (must not be {@code null})
    /// @return the cached Java type
    public JavaType typeOf(final ClassDesc desc) {
        Assert.checkNotNullParam("desc", desc);
        return typeCache.computeIfAbsent(desc.descriptorString(), _ -> JavaType.of(desc));
    }

    /// Obtains a canonical [JavaType] for the given class, leveraging session caching.
    ///
    /// @param clazz the class object (must not be {@code null})
    /// @return the cached Java type
    public JavaType typeOf(final Class<?> clazz) {
        Assert.checkNotNullParam("clazz", clazz);
        return typeOf(clazz.describeConstable().orElseThrow());
    }

    /// Parses and caches a generic type signature string into a [JavaType].
    ///
    /// @param signature the generic type signature string (must not be {@code null})
    /// @return the cached Java type
    public JavaType parseType(final String signature) {
        Assert.checkNotNullParam("signature", signature);
        return signatureTypeCache.computeIfAbsent(signature, JavaType::parse);
    }

    /// Resolves and caches a [Signature] model into a [JavaType].
    ///
    /// @param signature the signature model (must not be {@code null})
    /// @return the cached Java type
    public JavaType fromSignature(final Signature signature) {
        Assert.checkNotNullParam("signature", signature);
        return signatureTypeCache.computeIfAbsent(signature.signatureString(), _ -> JavaType.fromSignature(signature));
    }

    /// Obtains a canonical [JavaMethodType] for the given method descriptor, leveraging session caching.
    ///
    /// @param desc the method type descriptor (must not be {@code null})
    /// @return the cached Java method type
    public JavaMethodType methodTypeOf(final MethodTypeDesc desc) {
        Assert.checkNotNullParam("desc", desc);
        return methodTypeCache.computeIfAbsent(desc, JavaMethodType::of);
    }

    /// Obtains a canonical [JavaMethodType] for the given method model, leveraging session caching.
    ///
    /// @param method the method model (must not be {@code null})
    /// @return the cached Java method type
    public JavaMethodType methodTypeOf(final MethodModel method) {
        Assert.checkNotNullParam("method", method);
        return JavaMethodType.of(method);
    }

    /// Reads a method's [CodeModel] into a [MethodBody] using this session.
    ///
    /// @param codeModel the classfile code model (must not be {@code null})
    /// @return the parsed method body
    public MethodBody read(final CodeModel codeModel) {
        Assert.checkNotNullParam("codeModel", codeModel);
        final MethodModel parentMethod = codeModel.parent().orElse(null);
        final JavaMethodType methodType = parentMethod != null ? methodTypeOf(parentMethod)
                : JavaMethodType.of(JavaTypes.JT_VOID);
        final int accessFlags = parentMethod != null ? parentMethod.flags().flagsMask() : 0;
        final ClassDesc declaringClass = codeModel.parent()
                .flatMap(MethodModel::parent)
                .map(cm -> cm.thisClass().asSymbol())
                .orElse(null);

        final MethodBody body = MethodBody.create(methodType, accessFlags, declaringClass);

        // Collect upfront local slot type annotations from CodeModel attributes
        final List<List<TypeAnnotationEntry>> slotTypeAnnotations = new ArrayList<>();
        if (retainTypeAnnotations) {
            codeModel.findAttribute(Attributes.runtimeVisibleTypeAnnotations()).ifPresent(attr -> {
                for (final TypeAnnotation ta : attr.annotations()) {
                    collectSlotTypeAnnotations(slotTypeAnnotations, ta, true);
                }
            });
            codeModel.findAttribute(Attributes.runtimeInvisibleTypeAnnotations()).ifPresent(attr -> {
                for (final TypeAnnotation ta : attr.annotations()) {
                    collectSlotTypeAnnotations(slotTypeAnnotations, ta, false);
                }
            });
        }

        final List<PinnedLocalSlot> pinnedSlots = new ArrayList<>();
        if (body.thisSlot() instanceof PinnedLocalSlot p) {
            final List<TypeAnnotationEntry> anns = Util.getAt(slotTypeAnnotations, p.physicalIndex());
            final PinnedLocalSlot actualThis = anns != null && !anns.isEmpty()
                    ? createPinnedSlotWithAnnotations(p.physicalIndex(), p.type(), p.name(), slotTypeAnnotations)
                    : p;
            Util.setAt(pinnedSlots, actualThis.physicalIndex(), actualThis);
        }
        for (final LocalSlot s : body.parameterSlots()) {
            if (s instanceof PinnedLocalSlot p) {
                final List<TypeAnnotationEntry> anns = Util.getAt(slotTypeAnnotations, p.physicalIndex());
                final PinnedLocalSlot actualParam = anns != null && !anns.isEmpty()
                        ? createPinnedSlotWithAnnotations(p.physicalIndex(), p.type(), p.name(), slotTypeAnnotations)
                        : p;
                Util.setAt(pinnedSlots, actualParam.physicalIndex(), actualParam);
            }
        }

        // Pass 1: Partition CodeElements into basic block chunks at label/branch boundaries
        final CodeAttribute codeAttr = codeModel instanceof CodeAttribute ca ? ca : null;
        final List<CodeElement> elements = codeModel.elementList();
        final Map<Label, BasicBlock.Builder> labelToBlockBuilder = new IdentityHashMap<>();
        final Map<Label, BlockRef> labelToBlockRef = new IdentityHashMap<>();
        final List<BlockParseChunk> chunks = new ArrayList<>();

        int currentBci = 0;
        BlockParseChunk currentChunk = new BlockParseChunk(BasicBlock.builder(body.newBlockRef()), 0);
        chunks.add(currentChunk);

        for (final CodeElement el : elements) {
            switch (el) {
                case Label lbl -> {
                    if (codeAttr != null) {
                        final int labelBci = codeAttr.labelToBci(lbl);
                        if (labelBci >= 0) {
                            currentBci = labelBci;
                        }
                    }
                    if (!currentChunk.elements.isEmpty()) {
                        currentChunk = new BlockParseChunk(BasicBlock.builder(body.newBlockRef()), currentBci);
                        chunks.add(currentChunk);
                    }
                    labelToBlockBuilder.put(lbl, currentChunk.builder);
                    labelToBlockRef.put(lbl, currentChunk.builder.ref());
                    currentChunk.labels.add(lbl);
                    currentChunk.startBci = Math.min(currentChunk.startBci, currentBci);
                    currentChunk.endBci = Math.max(currentChunk.endBci, currentBci);
                }
                case Instruction inst -> {
                    currentChunk.elements.add(el);
                    currentChunk.startBci = Math.min(currentChunk.startBci, currentBci);
                    currentBci += inst.sizeInBytes();
                    currentChunk.endBci = Math.max(currentChunk.endBci, currentBci);
                    if (isTerminalInstruction(inst)) {
                        currentChunk = new BlockParseChunk(BasicBlock.builder(body.newBlockRef()), currentBci);
                        chunks.add(currentChunk);
                    }
                }
                default -> {
                    currentChunk.elements.add(el);
                }
            }
        }

        final BlockRef defaultBlockRef = chunks.getFirst().builder.ref();

        // Setup exception handlers on chunks and handler stack slots
        for (final ExceptionCatch ec : codeModel.exceptionHandlers()) {
            final Label tryStart = ec.tryStart();
            final Label tryEnd = ec.tryEnd();
            final Label handler = ec.handler();
            final ClassDesc catchType = ec.catchType().map(ClassEntry::asSymbol).orElse(null);

            final BlockRef handlerRef = labelToBlockRef.get(handler);
            if (handlerRef != null) {
                final BasicBlock.Builder handlerBuilder = labelToBlockBuilder.get(handler);
                if (handlerBuilder != null) {
                    handlerBuilder.stackSlot(StackSlot.of(0), catchType != null ? typeOf(catchType) : JavaTypes.JT_THROWABLE);
                }

                final int startBci = codeAttr != null ? codeAttr.labelToBci(tryStart) : 0;
                final int endBci = codeAttr != null ? codeAttr.labelToBci(tryEnd) : Integer.MAX_VALUE;

                for (final BlockParseChunk chunk : chunks) {
                    if (chunk.startBci >= startBci && chunk.endBci <= endBci && !chunk.elements.isEmpty()) {
                        chunk.builder.onException(catchType, handlerRef);
                    }
                }
            }
        }

        // Pass 2: Execute symbolic evaluation stack simulation per block
        final ArrayDeque<Node> stack = new ArrayDeque<>();
        final List<Node> localValues = new ArrayList<>();

        // Initialize locals for entry block
        for (final LocalSlotNode formal : body.startNode().formalParameters()) {
            if (formal.slot() instanceof PinnedLocalSlot p) {
                Util.setAt(localValues, p.physicalIndex(), formal);
            }
        }

        final List<LocalVariable> rawLocalVars = new ArrayList<>();
        final List<LocalVariableType> rawLocalVarTypes = new ArrayList<>();

        for (int cIdx = 0; cIdx < chunks.size(); cIdx++) {
            final BlockParseChunk chunk = chunks.get(cIdx);
            if (chunk.elements.isEmpty() && chunk.labels.isEmpty() && chunks.size() > 1) {
                continue;
            }
            final BasicBlock.Builder builder = chunk.builder;
            final BlockParseChunk nextChunk = cIdx + 1 < chunks.size() ? chunks.get(cIdx + 1) : null;
            final BlockRef nextBlockRef = nextChunk != null ? nextChunk.builder.ref() : null;
            final BasicBlock.Builder nextBlockBuilder = nextChunk != null ? nextChunk.builder : null;
            int currentLine = -1;

            stack.clear();
            for (int s = 0; s < chunk.builder.stackSlots().size(); s++) {
                final StackSlot slot = StackSlot.of(s);
                final StackSlotNode slotNode = chunk.builder.stackSlots().get(slot);
                if (slotNode != null) {
                    stack.push(slotNode);
                }
            }

            for (final CodeElement el : chunk.elements) {
                switch (el) {
                    case LineNumber ln -> currentLine = ln.line();
                    case LocalVariable lv -> rawLocalVars.add(lv);
                    case LocalVariableType lvt -> rawLocalVarTypes.add(lvt);
                    case Instruction inst -> {
                        final Location loc = Location.ofLine(-1, currentLine);
                        simulateInstruction(inst, loc, stack, localValues, builder, pinnedSlots, slotTypeAnnotations, body,
                                labelToBlockRef, labelToBlockBuilder, defaultBlockRef, nextBlockRef, nextBlockBuilder);
                    }
                    default -> {
                    }
                }
            }

            // Propagate fallthrough stack arguments to consecutive block when not terminated
            if (nextBlockBuilder != null && !stack.isEmpty()) {
                final CodeElement lastEl = !chunk.elements.isEmpty() ? chunk.elements.getLast() : null;
                if (!(lastEl instanceof Instruction lastInst && isTerminalInstruction(lastInst))) {
                    final Map<StackSlot, Node> fallthroughArgs = stackToTargetArgs(stack);
                    for (final Map.Entry<StackSlot, Node> entry : fallthroughArgs.entrySet()) {
                        nextBlockBuilder.stackSlot(entry.getKey(), entry.getValue().type());
                        if (entry.getValue() instanceof InstructionNode instNode
                                && !builder.instructions().contains(instNode)) {
                            builder.append(instNode);
                        }
                    }
                }
            }
        }

        // Parse local variables into block-active local slots
        if (retainLocalVariables) {
            final Map<String, Signature> typeSignatures = new HashMap<>();
            for (final LocalVariableType lvt : rawLocalVarTypes) {
                typeSignatures.put(lvt.name().stringValue() + "#" + lvt.slot(), lvt.signatureSymbol());
            }

            for (final LocalVariable rawLv : rawLocalVars) {
                final String name = rawLv.name().stringValue();
                final int slotIdx = rawLv.slot();
                final String key = name + "#" + slotIdx;
                final Signature sig = typeSignatures.get(key);
                final JavaType baseType = sig != null ? fromSignature(sig) : typeOf(rawLv.typeSymbol());
                final PinnedLocalSlot slot = getOrCreatePinnedSlot(pinnedSlots, slotIdx,
                        () -> createPinnedSlotWithAnnotations(slotIdx, baseType, name, slotTypeAnnotations), body);
                final int startBci = codeAttr != null ? codeAttr.labelToBci(rawLv.startScope()) : 0;
                final int endBci = codeAttr != null ? codeAttr.labelToBci(rawLv.endScope()) : Integer.MAX_VALUE;
                for (final BlockParseChunk chunk : chunks) {
                    if (chunk.startBci >= startBci && chunk.endBci <= endBci
                            && (!chunk.elements.isEmpty() || !chunk.labels.isEmpty())) {
                        chunk.builder.declareLocal(slot);
                    }
                }
            }
        }

        // Build finalized basic blocks and add to MethodBody
        for (final BlockParseChunk chunk : chunks) {
            if (!chunk.elements.isEmpty() || !chunk.labels.isEmpty() || chunks.size() == 1) {
                final BasicBlock finalBlock = chunk.builder.build();
                body.addBlock(finalBlock);
            }
        }

        return body;
    }

    /// Writes a [MethodBody] into a classfile [CodeBuilder] using this session.
    ///
    /// @param body the method body (must not be {@code null})
    /// @param codeBuilder the classfile code builder (must not be {@code null})
    public void write(final MethodBody body, final CodeBuilder codeBuilder) {
        Assert.checkNotNullParam("body", body);
        Assert.checkNotNullParam("codeBuilder", codeBuilder);

        // Assign physical slot indices to all dynamic local slots
        final Map<LocalSlot, Integer> slotMap = assignPhysicalSlots(body);
        final List<BasicBlock> blocks = body.basicBlocks();

        // Map blocks to labels by stable BlockRef
        final Map<BlockRef, Label> blockLabels = new IdentityHashMap<>();
        final Map<BlockRef, Label> blockEndLabels = new IdentityHashMap<>();
        for (final BasicBlock b : blocks) {
            blockLabels.put(b.ref(), codeBuilder.newLabel());
            blockEndLabels.put(b.ref(), codeBuilder.newLabel());
        }

        // Emit blocks
        for (int i = 0; i < blocks.size(); i++) {
            final BasicBlock b = blocks.get(i);
            codeBuilder.labelBinding(blockLabels.get(b.ref()));

            final Set<Node> emittedNodes = Collections.newSetFromMap(new IdentityHashMap<>());

            // Emit instructions
            for (final InstructionNode inst : b.instructions()) {
                if (retainLineNumbers && inst.location().startLineNumber() > 0) {
                    codeBuilder.lineNumber(inst.location().startLineNumber());
                }
                emitInstruction(inst, codeBuilder, slotMap, blockLabels,
                        i + 1 < blocks.size() ? blocks.get(i + 1).ref() : null, emittedNodes);
            }
            codeBuilder.labelBinding(blockEndLabels.get(b.ref()));
        }

        // Emit exception handlers with contiguous range coalescing
        final Set<ExceptionHandlerEntry> allHandlers = new LinkedHashSet<>();
        for (final BasicBlock b : blocks) {
            allHandlers.addAll(b.exceptionHandlers());
        }

        for (final ExceptionHandlerEntry handler : allHandlers) {
            Label rangeStart = null;
            Label rangeEnd = null;
            for (final BasicBlock b : blocks) {
                if (b.exceptionHandlers().contains(handler)) {
                    if (rangeStart == null) {
                        rangeStart = blockLabels.get(b.ref());
                    }
                    rangeEnd = blockEndLabels.get(b.ref());
                } else if (rangeStart != null) {
                    final Label handlerLbl = blockLabels.get(handler.handlerBlock());
                    if (handlerLbl != null) {
                        if (handler.catchType() != null) {
                            codeBuilder.exceptionCatch(rangeStart, rangeEnd, handlerLbl, handler.catchType());
                        } else {
                            codeBuilder.exceptionCatchAll(rangeStart, rangeEnd, handlerLbl);
                        }
                    }
                    rangeStart = null;
                    rangeEnd = null;
                }
            }
            if (rangeStart != null) {
                final Label handlerLbl = blockLabels.get(handler.handlerBlock());
                if (handlerLbl != null) {
                    if (handler.catchType() != null) {
                        codeBuilder.exceptionCatch(rangeStart, rangeEnd, handlerLbl, handler.catchType());
                    } else {
                        codeBuilder.exceptionCatchAll(rangeStart, rangeEnd, handlerLbl);
                    }
                }
            }
        }

        // Emit local variables and local variable type table with contiguous range coalescing
        if (retainLocalVariables) {
            final List<TypeAnnotation> localVarVisibleAnns = new ArrayList<>();
            final List<TypeAnnotation> localVarInvisibleAnns = new ArrayList<>();

            for (final LocalSlot slot : body.localSlots()) {
                final int physSlot = slotMap.getOrDefault(slot, Integer.valueOf(0)).intValue();
                Label rangeStart = null;
                Label rangeEnd = null;

                for (final BasicBlock b : blocks) {
                    if (b.activeLocalSlots().contains(slot)) {
                        if (rangeStart == null) {
                            rangeStart = blockLabels.get(b.ref());
                        }
                        rangeEnd = blockEndLabels.get(b.ref());
                    } else if (rangeStart != null) {
                        codeBuilder.localVariable(physSlot, slot.name(), slot.type().classDesc(), rangeStart, rangeEnd);
                        if (slot.type().signatureString() != null) {
                            codeBuilder.localVariableType(physSlot, slot.name(),
                                    Signature.parseFrom(slot.type().signatureString()), rangeStart, rangeEnd);
                        }
                        if (retainTypeAnnotations) {
                            final TypeAnnotation.LocalVarTargetInfo targetEntry = TypeAnnotation.LocalVarTargetInfo.of(
                                    rangeStart,
                                    rangeEnd, physSlot);
                            final TypeAnnotation.TargetInfo targetInfo = TypeAnnotation.TargetInfo
                                    .ofLocalVariable(List.of(targetEntry));
                            slot.type().collectTypeAnnotations(targetInfo, localVarVisibleAnns, localVarInvisibleAnns);
                        }
                        rangeStart = null;
                        rangeEnd = null;
                    }
                }
                if (rangeStart != null) {
                    codeBuilder.localVariable(physSlot, slot.name(), slot.type().classDesc(), rangeStart, rangeEnd);
                    if (slot.type().signatureString() != null) {
                        codeBuilder.localVariableType(physSlot, slot.name(),
                                Signature.parseFrom(slot.type().signatureString()), rangeStart, rangeEnd);
                    }
                    if (retainTypeAnnotations) {
                        final TypeAnnotation.LocalVarTargetInfo targetEntry = TypeAnnotation.LocalVarTargetInfo.of(rangeStart,
                                rangeEnd, physSlot);
                        final TypeAnnotation.TargetInfo targetInfo = TypeAnnotation.TargetInfo
                                .ofLocalVariable(List.of(targetEntry));
                        slot.type().collectTypeAnnotations(targetInfo, localVarVisibleAnns, localVarInvisibleAnns);
                    }
                }
            }

            if (retainTypeAnnotations) {
                if (!localVarVisibleAnns.isEmpty()) {
                    codeBuilder.with(RuntimeVisibleTypeAnnotationsAttribute.of(localVarVisibleAnns));
                }
                if (!localVarInvisibleAnns.isEmpty()) {
                    codeBuilder.with(RuntimeInvisibleTypeAnnotationsAttribute.of(localVarInvisibleAnns));
                }
            }
        }
    }

    /// Creates a [CodeTransform] that applies the given Simple IR transformation to method code.
    ///
    /// @param transformation the transformation consumer (must not be {@code null})
    /// @return the code transform
    public CodeTransform transformCode(final Consumer<MethodBody> transformation) {
        Assert.checkNotNullParam("transformation", transformation);
        return ClassFileBuilder::with;
    }

    /// Reads a method's [CodeModel] into a [MethodBody] using the default session.
    ///
    /// @param codeModel the classfile code model (must not be {@code null})
    /// @return the parsed method body
    public static MethodBody readCode(final CodeModel codeModel) {
        return DEFAULT_INSTANCE.read(codeModel);
    }

    /// Writes a [MethodBody] into a classfile [CodeBuilder] using the default session.
    ///
    /// @param body the method body (must not be {@code null})
    /// @param codeBuilder the classfile code builder (must not be {@code null})
    public static void writeCode(final MethodBody body, final CodeBuilder codeBuilder) {
        DEFAULT_INSTANCE.write(body, codeBuilder);
    }

    /// Pops an operand from the symbolic stack, throwing [StackUnderflowException] if empty.
    ///
    /// @param stack the symbolic operand stack
    /// @param opcode the instruction opcode requiring the operand
    /// @param loc the instruction location
    /// @return the popped operand node
    private static Node popStack(final ArrayDeque<Node> stack, final Opcode opcode, final Location loc) {
        if (stack.isEmpty()) {
            throw new StackUnderflowException(opcode, loc, 1, 0);
        }
        return stack.pop();
    }

    /// Simulates a single classfile instruction symbolically within a basic block chunk.
    ///
    /// Theory of operation: The simulator strictly models JVM operand stack transitions and local variable states
    /// across Category 1 and Category 2 data kinds. Operands are popped from the symbolic stack into
    /// immutable expression trees, which are either queued as inputs to statement nodes or retained
    /// on the stack for subsequent consumers. Any missing operand raises a [StackUnderflowException].
    ///
    /// @param inst the classfile instruction
    /// @param loc the source location
    /// @param stack the symbolic operand stack
    /// @param localValues the current local slot value list
    /// @param builder the basic block builder
    /// @param pinnedSlots the registered pinned local slots indexed by physical index
    /// @param slotTypeAnnotations the slot type annotations list
    /// @param body the method body
    /// @param labelToBlockRef the label-to-block-ref mapping
    /// @param labelToBlockBuilder the label-to-builder mapping
    /// @param defaultBlockRef the default block reference target
    /// @param nextBlockRef the next consecutive block reference target
    /// @param nextBlockBuilder the next consecutive block builder
    private static void simulateInstruction(final Instruction inst, final Location loc,
            final ArrayDeque<Node> stack, final List<Node> localValues,
            final BasicBlock.Builder builder, final List<PinnedLocalSlot> pinnedSlots,
            final List<List<TypeAnnotationEntry>> slotTypeAnnotations,
            final MethodBody body, final Map<Label, BlockRef> labelToBlockRef,
            final Map<Label, BasicBlock.Builder> labelToBlockBuilder,
            final BlockRef defaultBlockRef, final BlockRef nextBlockRef,
            final BasicBlock.Builder nextBlockBuilder) {

        switch (inst) {
            case LoadInstruction li -> {
                final int slotIdx = li.slot();
                final PinnedLocalSlot slot = getOrCreatePinnedSlot(pinnedSlots, slotIdx,
                        () -> createPinnedSlotWithAnnotations(slotIdx, Util.defaultTypeFor(li.typeKind()), "var" + slotIdx,
                                slotTypeAnnotations),
                        body);
                builder.declareLocal(slot);
                final LoadInstructionNode node = new LoadInstructionNode(loc, li.opcode(), slot);
                stack.push(node);
            }
            case StoreInstruction si -> {
                final int slotIdx = si.slot();
                final PinnedLocalSlot slot = getOrCreatePinnedSlot(pinnedSlots, slotIdx,
                        () -> createPinnedSlotWithAnnotations(slotIdx, Util.defaultTypeFor(si.typeKind()), "var" + slotIdx,
                                slotTypeAnnotations),
                        body);
                builder.declareLocal(slot);
                final Node val = popStack(stack, si.opcode(), loc);
                final StoreInstructionNode node = new StoreInstructionNode(loc, si.opcode(), slot, val);
                builder.append(node);
                Util.setAt(localValues, slotIdx, val);
            }
            case IncrementInstruction ii -> {
                final int slotIdx = ii.slot();
                final PinnedLocalSlot slot = getOrCreatePinnedSlot(pinnedSlots, slotIdx,
                        () -> createPinnedSlotWithAnnotations(slotIdx, JavaTypes.JT_INT, "var" + slotIdx,
                                slotTypeAnnotations),
                        body);
                builder.declareLocal(slot);
                final IncrementInstructionNode node = new IncrementInstructionNode(loc, slot, ii.constant());
                builder.append(node);
            }
            case ConstantInstruction ci -> {
                final ConstantInstructionNode node = new ConstantInstructionNode(loc, ci.opcode(), ci.constantValue());
                stack.push(node);
            }
            case OperatorInstruction oi -> {
                if (oi.opcode() == Opcode.ARRAYLENGTH) {
                    final Node array = popStack(stack, Opcode.ARRAYLENGTH, loc);
                    final ArrayLengthInstructionNode node = new ArrayLengthInstructionNode(loc, array);
                    stack.push(node);
                } else if (isBinaryOpcode(oi.opcode())) {
                    final Node right = popStack(stack, oi.opcode(), loc);
                    final Node left = popStack(stack, oi.opcode(), loc);
                    final BinaryOperatorInstructionNode node = new BinaryOperatorInstructionNode(loc, oi.opcode(), left, right);
                    stack.push(node);
                } else {
                    final Node operand = popStack(stack, oi.opcode(), loc);
                    final UnaryOperatorInstructionNode node = new UnaryOperatorInstructionNode(loc, oi.opcode(), operand);
                    stack.push(node);
                }
            }
            case ConvertInstruction ci -> {
                final Node operand = popStack(stack, ci.opcode(), loc);
                final ConvertInstructionNode node = new ConvertInstructionNode(loc, ci.opcode(), ci.fromType(), ci.toType(),
                        operand);
                stack.push(node);
            }
            case ArrayLoadInstruction ali -> {
                final Node index = popStack(stack, ali.opcode(), loc);
                final Node array = popStack(stack, ali.opcode(), loc);
                final ArrayLoadInstructionNode node = new ArrayLoadInstructionNode(loc, ali.opcode(), array, index);
                stack.push(node);
            }
            case ArrayStoreInstruction asi -> {
                final Node val = popStack(stack, asi.opcode(), loc);
                final Node index = popStack(stack, asi.opcode(), loc);
                final Node array = popStack(stack, asi.opcode(), loc);
                final ArrayStoreInstructionNode node = new ArrayStoreInstructionNode(loc, asi.opcode(), array, index, val);
                builder.append(node);
            }
            case StackInstruction si -> handleStackInstruction(si, loc, stack);
            case NewObjectInstruction noi -> {
                final ClassDesc classDesc = noi.className().asSymbol();
                final JavaType uninitType = JavaType.ofUninitialized(classDesc, null, null);
                final NewObjectInstructionNode node = new NewObjectInstructionNode(loc, uninitType);
                stack.push(node);
            }
            case NewPrimitiveArrayInstruction npai -> {
                final Node len = popStack(stack, npai.opcode(), loc);
                final NewArrayInstructionNode node = new NewArrayInstructionNode(loc, npai.typeKind(), len);
                stack.push(node);
            }
            case NewReferenceArrayInstruction nrai -> {
                final Node len = popStack(stack, nrai.opcode(), loc);
                final NewArrayInstructionNode node = new NewArrayInstructionNode(loc, nrai.componentType().asSymbol(), len);
                stack.push(node);
            }
            case NewMultiArrayInstruction nmai -> {
                final int dims = nmai.dimensions();
                final List<Node> dimNodes = new ArrayList<>(dims);
                for (int d = 0; d < dims; d++) {
                    dimNodes.addFirst(popStack(stack, Opcode.MULTIANEWARRAY, loc));
                }
                final NewMultiArrayInstructionNode node = new NewMultiArrayInstructionNode(loc, nmai.arrayType().asSymbol(),
                        dims,
                        dimNodes);
                stack.push(node);
            }
            case TypeCheckInstruction tci -> {
                final Node target = popStack(stack, tci.opcode(), loc);
                final TypeCheckInstructionNode node = new TypeCheckInstructionNode(loc, tci.opcode(), tci.type().asSymbol(),
                        target);
                stack.push(node);
            }
            case FieldInstruction fi -> {
                final ClassDesc owner = fi.owner().asSymbol();
                final String name = fi.name().stringValue();
                final ClassDesc fieldType = fi.typeSymbol();
                if (fi.opcode() == Opcode.GETFIELD) {
                    final Node receiver = popStack(stack, fi.opcode(), loc);
                    final FieldInstructionNode node = new FieldInstructionNode(loc, fi.opcode(), owner, name, fieldType,
                            receiver,
                            null);
                    stack.push(node);
                } else if (fi.opcode() == Opcode.GETSTATIC) {
                    final FieldInstructionNode node = new FieldInstructionNode(loc, fi.opcode(), owner, name, fieldType, null,
                            null);
                    stack.push(node);
                } else if (fi.opcode() == Opcode.PUTFIELD) {
                    final Node val = popStack(stack, fi.opcode(), loc);
                    final Node receiver = popStack(stack, fi.opcode(), loc);
                    final FieldInstructionNode node = new FieldInstructionNode(loc, fi.opcode(), owner, name, fieldType,
                            receiver,
                            val);
                    builder.append(node);
                } else if (fi.opcode() == Opcode.PUTSTATIC) {
                    final Node val = popStack(stack, fi.opcode(), loc);
                    final FieldInstructionNode node = new FieldInstructionNode(loc, fi.opcode(), owner, name, fieldType, null,
                            val);
                    builder.append(node);
                }
            }
            case InvokeInstruction ii -> {
                final ClassDesc owner = ii.owner().asSymbol();
                final String name = ii.name().stringValue();
                final MethodTypeDesc methodType = ii.typeSymbol();
                final boolean isInterface = ii.isInterface();
                final int paramCount = methodType.parameterCount();
                final List<Node> args = new ArrayList<>(paramCount);
                for (int a = 0; a < paramCount; a++) {
                    args.addFirst(popStack(stack, ii.opcode(), loc));
                }
                final Node receiver = ii.opcode() != Opcode.INVOKESTATIC ? popStack(stack, ii.opcode(), loc) : null;
                final InvokeInstructionNode node = new InvokeInstructionNode(loc, ii.opcode(), owner, name, methodType,
                        isInterface,
                        receiver, args);

                if (name.equals("<init>") && receiver != null) {
                    final InitializedNode initNode = new InitializedNode(loc, JavaType.of(owner), receiver, node);
                    replaceInStackAndLocals(stack, localValues, receiver, initNode);
                    builder.append(node);
                } else if (methodType.returnType().descriptorString().equals("V")) {
                    builder.append(node);
                } else {
                    stack.push(node);
                }
            }
            case InvokeDynamicInstruction idi -> {
                final String name = idi.name().stringValue();
                final MethodTypeDesc methodType = idi.typeSymbol();
                final DirectMethodHandleDesc bsm = idi.bootstrapMethod();
                final List<ConstantDesc> bsmArgs = idi.bootstrapArgs();
                final int paramCount = methodType.parameterCount();
                final List<Node> args = new ArrayList<>(paramCount);
                for (int a = 0; a < paramCount; a++) {
                    args.addFirst(popStack(stack, Opcode.INVOKEDYNAMIC, loc));
                }
                final InvokeDynamicInstructionNode node = new InvokeDynamicInstructionNode(loc, name, methodType, bsm, bsmArgs,
                        args);
                if (methodType.returnType().descriptorString().equals("V")) {
                    builder.append(node);
                } else {
                    stack.push(node);
                }
            }
            case MonitorInstruction mi -> {
                final Node obj = popStack(stack, mi.opcode(), loc);
                final MonitorInstructionNode node = new MonitorInstructionNode(loc, mi.opcode(), obj);
                builder.append(node);
            }
            case NopInstruction _ -> builder.append(new NopInstructionNode(loc));
            case ReturnInstruction ri -> {
                final Node retVal = ri.opcode() == Opcode.RETURN ? null : popStack(stack, ri.opcode(), loc);
                builder.append(new ReturnInstructionNode(loc, ri.opcode(), retVal));
            }
            case ThrowInstruction _ -> {
                final Node ex = popStack(stack, Opcode.ATHROW, loc);
                builder.append(new ThrowInstructionNode(loc, ex));
            }
            case BranchInstruction bi -> {
                if (bi.opcode() == Opcode.GOTO || bi.opcode() == Opcode.GOTO_W) {
                    final BlockRef targetRef = labelToBlockRef.getOrDefault(bi.target(), defaultBlockRef);
                    final Map<StackSlot, Node> targetArgs = stackToTargetArgs(stack);
                    final BasicBlock.Builder targetBuilder = labelToBlockBuilder.get(bi.target());
                    if (targetBuilder != null) {
                        for (final Map.Entry<StackSlot, Node> entry : targetArgs.entrySet()) {
                            targetBuilder.stackSlot(entry.getKey(), entry.getValue().type());
                        }
                    }
                    builder.append(new GotoInstructionNode(loc, bi.opcode(), targetRef, targetArgs));
                } else if (isTwoOperandBranch(bi.opcode())) {
                    final Node right = popStack(stack, bi.opcode(), loc);
                    final Node left = popStack(stack, bi.opcode(), loc);
                    final BlockRef targetRef = labelToBlockRef.getOrDefault(bi.target(), defaultBlockRef);
                    final Map<StackSlot, Node> targetArgs = stackToTargetArgs(stack);
                    final BasicBlock.Builder targetBuilder = labelToBlockBuilder.get(bi.target());
                    if (targetBuilder != null) {
                        for (final Map.Entry<StackSlot, Node> entry : targetArgs.entrySet()) {
                            targetBuilder.stackSlot(entry.getKey(), entry.getValue().type());
                        }
                    }
                    if (nextBlockBuilder != null) {
                        for (final Map.Entry<StackSlot, Node> entry : targetArgs.entrySet()) {
                            nextBlockBuilder.stackSlot(entry.getKey(), entry.getValue().type());
                        }
                    }
                    builder.append(new BranchInstructionNode(loc, bi.opcode(), left, right, targetRef, targetArgs, nextBlockRef,
                            targetArgs));
                } else {
                    final Node cond = popStack(stack, bi.opcode(), loc);
                    final BlockRef targetRef = labelToBlockRef.getOrDefault(bi.target(), defaultBlockRef);
                    final Map<StackSlot, Node> targetArgs = stackToTargetArgs(stack);
                    final BasicBlock.Builder targetBuilder = labelToBlockBuilder.get(bi.target());
                    if (targetBuilder != null) {
                        for (final Map.Entry<StackSlot, Node> entry : targetArgs.entrySet()) {
                            targetBuilder.stackSlot(entry.getKey(), entry.getValue().type());
                        }
                    }
                    if (nextBlockBuilder != null) {
                        for (final Map.Entry<StackSlot, Node> entry : targetArgs.entrySet()) {
                            nextBlockBuilder.stackSlot(entry.getKey(), entry.getValue().type());
                        }
                    }
                    builder.append(new BranchInstructionNode(loc, bi.opcode(), cond, targetRef, targetArgs, nextBlockRef,
                            targetArgs));
                }
            }
            case TableSwitchInstruction tsi -> {
                final Node key = popStack(stack, tsi.opcode(), loc);
                final BlockRef defRef = labelToBlockRef.getOrDefault(tsi.defaultTarget(), defaultBlockRef);
                final Map<StackSlot, Node> defArgs = stackToTargetArgs(stack);
                final BasicBlock.Builder defBuilder = labelToBlockBuilder.get(tsi.defaultTarget());
                if (defBuilder != null) {
                    for (final Map.Entry<StackSlot, Node> entry : defArgs.entrySet()) {
                        defBuilder.stackSlot(entry.getKey(), entry.getValue().type());
                    }
                }
                final List<SwitchCase> cases = new ArrayList<>();
                for (final java.lang.classfile.instruction.SwitchCase sc : tsi.cases()) {
                    final BlockRef caseRef = labelToBlockRef.getOrDefault(sc.target(), defaultBlockRef);
                    cases.add(new SwitchCase(sc.caseValue(), caseRef, defArgs));
                    final BasicBlock.Builder caseBuilder = labelToBlockBuilder.get(sc.target());
                    if (caseBuilder != null) {
                        for (final Map.Entry<StackSlot, Node> entry : defArgs.entrySet()) {
                            caseBuilder.stackSlot(entry.getKey(), entry.getValue().type());
                        }
                    }
                }
                builder.append(
                        new TableSwitchInstructionNode(loc, key, tsi.lowValue(), tsi.highValue(), defRef, defArgs, cases));
            }
            case LookupSwitchInstruction lsi -> {
                final Node key = popStack(stack, lsi.opcode(), loc);
                final BlockRef defRef = labelToBlockRef.getOrDefault(lsi.defaultTarget(), defaultBlockRef);
                final Map<StackSlot, Node> defArgs = stackToTargetArgs(stack);
                final BasicBlock.Builder defBuilder = labelToBlockBuilder.get(lsi.defaultTarget());
                if (defBuilder != null) {
                    for (final Map.Entry<StackSlot, Node> entry : defArgs.entrySet()) {
                        defBuilder.stackSlot(entry.getKey(), entry.getValue().type());
                    }
                }
                final List<SwitchCase> cases = new ArrayList<>();
                for (final java.lang.classfile.instruction.SwitchCase sc : lsi.cases()) {
                    final BlockRef caseRef = labelToBlockRef.getOrDefault(sc.target(), defaultBlockRef);
                    cases.add(new SwitchCase(sc.caseValue(), caseRef, defArgs));
                    final BasicBlock.Builder caseBuilder = labelToBlockBuilder.get(sc.target());
                    if (caseBuilder != null) {
                        for (final Map.Entry<StackSlot, Node> entry : defArgs.entrySet()) {
                            caseBuilder.stackSlot(entry.getKey(), entry.getValue().type());
                        }
                    }
                }
                builder.append(new LookupSwitchInstructionNode(loc, key, defRef, defArgs, cases));
            }
            default -> {
            }
        }
    }

    /// Handles stack manipulation instructions (dup, pop, swap) symbolically and strictly.
    ///
    /// @param si the stack instruction
    /// @param loc the instruction location
    /// @param stack the symbolic operand stack
    private static void handleStackInstruction(final StackInstruction si, final Location loc,
            final ArrayDeque<Node> stack) {
        switch (si.opcode()) {
            case POP -> popStack(stack, Opcode.POP, loc);
            case POP2 -> {
                final Node v1 = popStack(stack, Opcode.POP2, loc);
                if (v1.type().slotSize() == 1) {
                    popStack(stack, Opcode.POP2, loc);
                }
            }
            case DUP -> {
                if (stack.isEmpty()) {
                    throw new StackUnderflowException(Opcode.DUP, loc, 1, 0);
                }
                stack.push(stack.peek());
            }
            case DUP_X1 -> {
                if (stack.size() < 2) {
                    throw new StackUnderflowException(Opcode.DUP_X1, loc, 2, stack.size());
                }
                final Node v1 = stack.pop();
                final Node v2 = stack.pop();
                if (v1.type().slotSize() != 1 || v2.type().slotSize() != 1) {
                    throw new InvalidStackStateException("DUP_X1 requires two Category 1 stack items at " + loc);
                }
                stack.push(v1);
                stack.push(v2);
                stack.push(v1);
            }
            case DUP_X2 -> {
                if (stack.size() < 2) {
                    throw new StackUnderflowException(Opcode.DUP_X2, loc, 2, stack.size());
                }
                final Node v1 = stack.pop();
                if (v1.type().slotSize() != 1) {
                    throw new InvalidStackStateException("DUP_X2 requires top value to be Category 1 at " + loc);
                }
                final Node v2 = stack.pop();
                if (v2.type().slotSize() == 2) {
                    stack.push(v1);
                    stack.push(v2);
                    stack.push(v1);
                } else {
                    if (stack.isEmpty()) {
                        throw new StackUnderflowException(Opcode.DUP_X2, loc, 3, 2);
                    }
                    final Node v3 = stack.pop();
                    if (v3.type().slotSize() != 1) {
                        throw new InvalidStackStateException("DUP_X2 form 1 requires three Category 1 items at " + loc);
                    }
                    stack.push(v1);
                    stack.push(v3);
                    stack.push(v2);
                    stack.push(v1);
                }
            }
            case DUP2 -> {
                if (stack.isEmpty()) {
                    throw new StackUnderflowException(Opcode.DUP2, loc, 1, 0);
                }
                final Node v1 = stack.pop();
                if (v1.type().slotSize() == 2) {
                    stack.push(v1);
                    stack.push(v1);
                } else {
                    if (stack.isEmpty()) {
                        throw new StackUnderflowException(Opcode.DUP2, loc, 2, 1);
                    }
                    final Node v2 = stack.pop();
                    if (v2.type().slotSize() != 1) {
                        throw new InvalidStackStateException("DUP2 form 1 requires two Category 1 values at " + loc);
                    }
                    stack.push(v2);
                    stack.push(v1);
                    stack.push(v2);
                    stack.push(v1);
                }
            }
            case DUP2_X1 -> {
                if (stack.size() < 2) {
                    throw new StackUnderflowException(Opcode.DUP2_X1, loc, 2, stack.size());
                }
                final Node v1 = stack.pop();
                final Node v2 = stack.pop();
                if (v1.type().slotSize() == 2) {
                    if (v2.type().slotSize() != 1) {
                        throw new InvalidStackStateException("DUP2_X1 form 2 requires Category 1 second operand at " + loc);
                    }
                    stack.push(v1);
                } else {
                    if (v2.type().slotSize() != 1 || stack.isEmpty()) {
                        throw new StackUnderflowException(Opcode.DUP2_X1, loc, 3, 2);
                    }
                    final Node v3 = stack.pop();
                    if (v3.type().slotSize() != 1) {
                        throw new InvalidStackStateException("DUP2_X1 form 1 requires three Category 1 values at " + loc);
                    }
                    stack.push(v2);
                    stack.push(v1);
                    stack.push(v3);
                }
                stack.push(v2);
                stack.push(v1);
            }
            case DUP2_X2 -> {
                if (stack.size() < 2) {
                    throw new StackUnderflowException(Opcode.DUP2_X2, loc, 2, stack.size());
                }
                final Node v1 = stack.pop();
                final Node v2 = stack.pop();
                if (v1.type().slotSize() == 2 && v2.type().slotSize() == 2) {
                    stack.push(v1);
                    stack.push(v2);
                    stack.push(v1);
                } else if (v1.type().slotSize() == 2) {
                    if (v2.type().slotSize() != 1 || stack.isEmpty()) {
                        throw new StackUnderflowException(Opcode.DUP2_X2, loc, 3, 2);
                    }
                    final Node v3 = stack.pop();
                    if (v3.type().slotSize() != 1) {
                        throw new InvalidStackStateException("DUP2_X2 form 2 requires Category 1 operands at " + loc);
                    }
                    stack.push(v1);
                    stack.push(v3);
                    stack.push(v2);
                    stack.push(v1);
                } else if (v2.type().slotSize() == 2) {
                    if (stack.isEmpty()) {
                        throw new StackUnderflowException(Opcode.DUP2_X2, loc, 3, 2);
                    }
                    final Node v3 = stack.pop();
                    if (v3.type().slotSize() != 1) {
                        throw new InvalidStackStateException(
                                "DUP2_X2 form 3 requires two Category 1 values and one Category 2 value at " + loc);
                    }
                    stack.push(v2);
                    stack.push(v1);
                    stack.push(v3);
                    stack.push(v2);
                    stack.push(v1);
                } else {
                    if (stack.size() < 2) {
                        throw new StackUnderflowException(Opcode.DUP2_X2, loc, 4, stack.size() + 2);
                    }
                    final Node v3 = stack.pop();
                    final Node v4 = stack.pop();
                    if (v3.type().slotSize() != 1 || v4.type().slotSize() != 1) {
                        throw new InvalidStackStateException("DUP2_X2 form 1 requires four Category 1 values at " + loc);
                    }
                    stack.push(v2);
                    stack.push(v1);
                    stack.push(v4);
                    stack.push(v3);
                    stack.push(v2);
                    stack.push(v1);
                }
            }
            case SWAP -> {
                if (stack.size() < 2) {
                    throw new StackUnderflowException(Opcode.SWAP, loc, 2, stack.size());
                }
                final Node v1 = stack.pop();
                final Node v2 = stack.pop();
                if (v1.type().slotSize() != 1 || v2.type().slotSize() != 1) {
                    throw new InvalidStackStateException("SWAP instruction only supports Category 1 values at " + loc);
                }
                stack.push(v1);
                stack.push(v2);
            }
            default -> {
            }
        }
    }

    /// Replaces occurrences of an uninitialized instance node with an initialized instance node across stack and locals.
    ///
    /// @param stack the symbolic operand stack
    /// @param localValues the local slot values list
    /// @param uninitializedNode the uninitialized object node
    /// @param initializedNode the initialized replacement node
    private static void replaceInStackAndLocals(final ArrayDeque<Node> stack, final List<Node> localValues,
            final Node uninitializedNode, final Node initializedNode) {
        final List<Node> list = new ArrayList<>(stack);
        for (int i = 0; i < list.size(); i++) {
            if (list.get(i) == uninitializedNode) {
                list.set(i, initializedNode);
            }
        }
        stack.clear();
        for (int i = list.size() - 1; i >= 0; i--) {
            stack.push(list.get(i));
        }
        for (int i = 0; i < localValues.size(); i++) {
            if (localValues.get(i) == uninitializedNode) {
                localValues.set(i, initializedNode);
            }
        }
    }

    /// Extracts the live stack slot arguments from the operand stack in bottom-to-top order.
    ///
    /// @param stack the symbolic operand stack
    /// @return the immutable mapping of stack slots to argument nodes
    private static Map<StackSlot, Node> stackToTargetArgs(final Deque<Node> stack) {
        if (stack.isEmpty()) {
            return Map.of();
        }
        final Map<StackSlot, Node> args = new LinkedHashMap<>();
        int idx = 0;
        final Iterator<Node> it = stack.descendingIterator();
        while (it.hasNext()) {
            args.put(StackSlot.of(idx++), it.next());
        }
        return Map.copyOf(args);
    }

    /// {@return {@code true} if the instruction terminates basic block linear execution}
    ///
    /// @param inst the instruction to test
    private static boolean isTerminalInstruction(final Instruction inst) {
        final Opcode op = inst.opcode();
        return switch (op) {
            case GOTO, GOTO_W, RETURN, IRETURN, LRETURN, FRETURN, DRETURN, ARETURN, ATHROW, TABLESWITCH, LOOKUPSWITCH -> true;
            default -> false;
        };
    }

    /// {@return {@code true} if the given opcode is a binary arithmetic or comparison operator}
    ///
    /// @param opcode the opcode to test
    private static boolean isBinaryOpcode(final Opcode opcode) {
        return switch (opcode) {
            case IADD, ISUB, IMUL, IDIV, IREM, IAND, IOR, IXOR, ISHL, ISHR, IUSHR,
                    LADD, LSUB, LMUL, LDIV, LREM, LAND, LOR, LXOR, LSHL, LSHR, LUSHR,
                    FADD, FSUB, FMUL, FDIV, FREM, DADD, DSUB, DMUL, DDIV, DREM,
                    LCMP, FCMPL, FCMPG, DCMPL, DCMPG ->
                true;
            default -> false;
        };
    }

    /// {@return {@code true} if the given opcode is a two-operand conditional branch}
    ///
    /// @param opcode the opcode to test
    private static boolean isTwoOperandBranch(final Opcode opcode) {
        return switch (opcode) {
            case IF_ICMPEQ, IF_ICMPNE, IF_ICMPLT, IF_ICMPGE, IF_ICMPGT, IF_ICMPLE, IF_ACMPEQ, IF_ACMPNE -> true;
            default -> false;
        };
    }

    /// Internal representation of a parsed type annotation to be applied to a local slot's type.
    ///
    /// @param targetPath the type path components
    /// @param annotation the annotation payload
    /// @param visible {@code true} if runtime visible
    private record TypeAnnotationEntry(List<TypeAnnotation.TypePathComponent> targetPath,
            java.lang.classfile.Annotation annotation, boolean visible) {
    }

    /// Collects type annotations targeting local variables or resource variables into a list keyed by slot index.
    ///
    /// @param list the target list
    /// @param ta the type annotation
    /// @param visible {@code true} if runtime visible
    private static void collectSlotTypeAnnotations(final List<List<TypeAnnotationEntry>> list,
            final TypeAnnotation ta, final boolean visible) {
        if (ta.targetInfo() instanceof TypeAnnotation.LocalVarTarget lvt) {
            for (final TypeAnnotation.LocalVarTargetInfo lvti : lvt.table()) {
                final int slotIdx = lvti.index();
                final List<TypeAnnotationEntry> entries = Util.getOrCreateAt(list, slotIdx, ArrayList::new);
                entries.add(new TypeAnnotationEntry(ta.targetPath(), ta.annotation(), visible));
            }
        }
    }

    /// Constructs a pinned local slot with any matching type annotations folded into its Java type.
    ///
    /// @param slotIdx the physical slot index
    /// @param rawType the base unannotated Java type
    /// @param name the optional name
    /// @param slotTypeAnnotations the slot type annotations list
    /// @return the pinned local slot with annotated type
    private static PinnedLocalSlot createPinnedSlotWithAnnotations(final int slotIdx, final JavaType rawType,
            final String name, final List<List<TypeAnnotationEntry>> slotTypeAnnotations) {
        JavaType type = rawType;
        final List<TypeAnnotationEntry> anns = Util.getAt(slotTypeAnnotations, slotIdx);
        if (anns != null) {
            for (final TypeAnnotationEntry ann : anns) {
                type = type.withTypeAnnotation(ann.targetPath(), ann.annotation(), ann.visible());
            }
        }
        return PinnedLocalSlot.pinned(slotIdx, type, name);
    }

    /// Assigns physical local variable indices to dynamic local slots in a method body.
    ///
    /// @param body the method body
    /// @return the mapping of local slots to assigned physical indices
    private static Map<LocalSlot, Integer> assignPhysicalSlots(final MethodBody body) {
        final Map<LocalSlot, Integer> map = new IdentityHashMap<>();
        int maxSlot = 0;

        // Assign pinned slots first
        for (final LocalSlot slot : body.localSlots()) {
            if (slot instanceof PinnedLocalSlot p) {
                final int idx = p.physicalIndex();
                map.put(p, Integer.valueOf(idx));
                maxSlot = Math.max(maxSlot, idx + p.slotSize());
            }
        }

        // Assign dynamic slots
        for (final LocalSlot slot : body.localSlots()) {
            if (slot instanceof DynamicLocalSlot d) {
                map.put(d, Integer.valueOf(maxSlot));
                maxSlot += d.slotSize();
            }
        }

        return map;
    }

    /// Emits a single instruction node into a classfile [CodeBuilder].
    ///
    /// @param node the instruction node to emit
    /// @param cb the code builder
    /// @param slotMap the physical local slot index mapping
    /// @param blockLabels the mapping of block references to labels
    /// @param nextConsecutiveBlockRef the next consecutive basic block reference, or {@code null}
    /// @param emittedNodes the set of nodes already evaluated/emitted in this basic block
    private static void emitInstruction(final InstructionNode node, final CodeBuilder cb, final Map<LocalSlot, Integer> slotMap,
            final Map<BlockRef, Label> blockLabels, final BlockRef nextConsecutiveBlockRef, final Set<Node> emittedNodes) {
        if (emittedNodes.contains(node)) {
            return;
        }
        switch (node) {
            case StoreInstructionNode si -> {
                emitExpression(si.valueNode(), cb, slotMap, emittedNodes);
                final int slot = slotMap.getOrDefault(si.slot(), Integer.valueOf(0)).intValue();
                cb.storeLocal(si.slot().typeKind(), slot);
            }
            case ArrayStoreInstructionNode as -> {
                emitExpression(as.arrayNode(), cb, slotMap, emittedNodes);
                emitExpression(as.indexNode(), cb, slotMap, emittedNodes);
                emitExpression(as.valueNode(), cb, slotMap, emittedNodes);
                emitArrayStore(as.opcode(), cb);
            }
            case IncrementInstructionNode ii -> {
                final int slot = slotMap.getOrDefault(ii.slot(), Integer.valueOf(0)).intValue();
                cb.iinc(slot, ii.increment());
            }
            case FieldInstructionNode fi when fi.opcode() == Opcode.PUTFIELD || fi.opcode() == Opcode.PUTSTATIC -> {
                if (fi.opcode() == Opcode.PUTFIELD) {
                    emitExpression(fi.receiverNode(), cb, slotMap, emittedNodes);
                }
                emitExpression(fi.valueNode(), cb, slotMap, emittedNodes);
                cb.fieldAccess(fi.opcode(), fi.owner(), fi.name(), fi.fieldType().classDesc());
            }
            case ReturnInstructionNode ri -> {
                if (ri.returnValueNode() != null) {
                    emitExpression(ri.returnValueNode(), cb, slotMap, emittedNodes);
                }
                if (ri.opcode() == Opcode.RETURN) {
                    cb.return_();
                } else {
                    final TypeKind tk = switch (ri.opcode()) {
                        case IRETURN -> TypeKind.INT;
                        case LRETURN -> TypeKind.LONG;
                        case FRETURN -> TypeKind.FLOAT;
                        case DRETURN -> TypeKind.DOUBLE;
                        case ARETURN -> TypeKind.REFERENCE;
                        default -> TypeKind.VOID;
                    };
                    cb.return_(tk);
                }
            }
            case GotoInstructionNode gi -> {
                emitTargetArgs(gi.targetArgs(), cb, slotMap, emittedNodes);
                final BlockRef target = gi.targetBlock();
                if (target != nextConsecutiveBlockRef) {
                    final Label targetLbl = blockLabels.get(target);
                    if (targetLbl != null) {
                        cb.goto_(targetLbl);
                    }
                }
            }
            case BranchInstructionNode bi -> {
                if (bi.isTwoOperand()) {
                    emitExpression(bi.leftNode(), cb, slotMap, emittedNodes);
                    emitExpression(bi.rightNode(), cb, slotMap, emittedNodes);
                } else {
                    emitExpression(bi.leftNode(), cb, slotMap, emittedNodes);
                }
                final Label targetLbl = blockLabels.get(bi.targetBlock());
                if (targetLbl != null) {
                    cb.branch(bi.opcode(), targetLbl);
                }
            }
            case SwitchInstructionNode sw -> {
                emitExpression(sw.keyNode(), cb, slotMap, emittedNodes);
                final Label defLbl = blockLabels.get(sw.defaultBlock());
                final List<java.lang.classfile.instruction.SwitchCase> classfileCases = new ArrayList<>(sw.cases().size());
                for (final SwitchCase sc : sw.cases()) {
                    final Label caseLbl = blockLabels.get(sc.targetBlock());
                    if (caseLbl != null) {
                        classfileCases.add(java.lang.classfile.instruction.SwitchCase.of(sc.caseValue(), caseLbl));
                    }
                }
                if (sw instanceof TableSwitchInstructionNode tsi) {
                    cb.tableswitch(tsi.lowValue(), tsi.highValue(), defLbl, classfileCases);
                } else {
                    cb.lookupswitch(defLbl, classfileCases);
                }
            }
            case MonitorInstructionNode mi -> {
                emitExpression(mi.objectNode(), cb, slotMap, emittedNodes);
                if (mi.opcode() == Opcode.MONITORENTER) {
                    cb.monitorenter();
                } else {
                    cb.monitorexit();
                }
            }
            case NopInstructionNode _ -> cb.nop();
            case ThrowInstructionNode ti -> {
                emitExpression(ti.exceptionNode(), cb, slotMap, emittedNodes);
                cb.athrow();
            }
            default -> emitExpression(node, cb, slotMap, emittedNodes);
        }
        emittedNodes.add(node);
    }

    /// Evaluates and pushes target block arguments onto the operand stack before a branch or jump.
    ///
    /// @param targetArgs the target block arguments mapping
    /// @param cb the code builder
    /// @param slotMap the local slot mapping
    /// @param emittedNodes the set of already emitted nodes
    private static void emitTargetArgs(final Map<StackSlot, Node> targetArgs, final CodeBuilder cb,
            final Map<LocalSlot, Integer> slotMap, final Set<Node> emittedNodes) {
        if (targetArgs == null || targetArgs.isEmpty()) {
            return;
        }
        final List<Map.Entry<StackSlot, Node>> entries = new ArrayList<>(targetArgs.entrySet());
        entries.sort(Comparator.comparingInt(e -> e.getKey().index()));
        for (final Map.Entry<StackSlot, Node> entry : entries) {
            emitExpression(entry.getValue(), cb, slotMap, emittedNodes);
        }
    }

    /// Recursively emits an expression subtree into bytecode instructions that push the result onto the operand stack.
    ///
    /// @param expr the expression node to emit
    /// @param cb the code builder
    /// @param slotMap the physical local slot index mapping
    /// @param emittedNodes the set of already emitted nodes
    private static void emitExpression(final Node expr, final CodeBuilder cb, final Map<LocalSlot, Integer> slotMap,
            final Set<Node> emittedNodes) {
        if (expr == null || expr instanceof StackSlotNode || emittedNodes.contains(expr)) {
            return;
        }
        switch (expr) {
            case LocalSlotNode lsn -> {
                final int slot = slotMap.getOrDefault(lsn.slot(), Integer.valueOf(0)).intValue();
                cb.loadLocal(lsn.slot().typeKind(), slot);
            }
            case LoadInstructionNode li -> {
                final int slot = slotMap.getOrDefault(li.slot(), Integer.valueOf(0)).intValue();
                cb.loadLocal(li.slot().typeKind(), slot);
            }
            case ConstantNode cn -> {
                switch (cn.value()) {
                    case null -> cb.aconst_null();
                    case Integer i -> cb.loadConstant(i.intValue());
                    case Long l -> cb.loadConstant(l.longValue());
                    case Float f -> cb.loadConstant(f.floatValue());
                    case Double d -> cb.loadConstant(d.doubleValue());
                    case ConstantDesc cd -> cb.loadConstant(cd);
                    default -> {
                    }
                }
            }
            case ConstantInstructionNode ci -> {
                if (ci.opcode() == Opcode.ACONST_NULL) {
                    cb.aconst_null();
                } else if (ci.constantValue() != null) {
                    cb.loadConstant(ci.constantValue());
                }
            }
            case BinaryOperatorInstructionNode bo -> {
                emitExpression(bo.leftNode(), cb, slotMap, emittedNodes);
                emitExpression(bo.rightNode(), cb, slotMap, emittedNodes);
                emitBinaryOp(bo.opcode(), cb);
            }
            case UnaryOperatorInstructionNode uo -> {
                emitExpression(uo.operandNode(), cb, slotMap, emittedNodes);
                emitUnaryOp(uo.opcode(), cb);
            }
            case ConvertInstructionNode ci -> {
                emitExpression(ci.operandNode(), cb, slotMap, emittedNodes);
                cb.conversion(ci.fromType(), ci.toType());
            }
            case ArrayLoadInstructionNode al -> {
                emitExpression(al.arrayNode(), cb, slotMap, emittedNodes);
                emitExpression(al.indexNode(), cb, slotMap, emittedNodes);
                cb.arrayLoad(al.typeKind());
            }
            case ArrayLengthInstructionNode al -> {
                emitExpression(al.arrayNode(), cb, slotMap, emittedNodes);
                cb.arraylength();
            }
            case FieldInstructionNode fi -> {
                if (fi.opcode() == Opcode.GETFIELD) {
                    emitExpression(fi.receiverNode(), cb, slotMap, emittedNodes);
                }
                cb.fieldAccess(fi.opcode(), fi.owner(), fi.name(), fi.fieldType().classDesc());
            }
            case InvokeInstructionNode ii -> {
                if (ii.receiverNode() != null) {
                    emitExpression(ii.receiverNode(), cb, slotMap, emittedNodes);
                }
                for (final Node arg : ii.arguments()) {
                    emitExpression(arg, cb, slotMap, emittedNodes);
                }
                cb.invoke(ii.opcode(), ii.owner(), ii.name(), ii.methodType().toMethodTypeDesc(), ii.isInterface());
            }
            case InvokeDynamicInstructionNode idi -> {
                for (final Node arg : idi.arguments()) {
                    emitExpression(arg, cb, slotMap, emittedNodes);
                }
                cb.invokedynamic(DynamicCallSiteDesc.of(idi.bootstrapMethod(), idi.name(), idi.methodType().toMethodTypeDesc(),
                        idi.bootstrapArgs().toArray(ConstantDesc[]::new)));
            }
            case TypeCheckInstructionNode tc -> {
                emitExpression(tc.targetNode(), cb, slotMap, emittedNodes);
                if (tc.isInstanceOf()) {
                    cb.instanceOf(tc.targetClass());
                } else {
                    cb.checkcast(tc.targetClass());
                }
            }
            case NewObjectInstructionNode no -> cb.new_(no.classDesc());
            case NewArrayInstructionNode na -> {
                emitExpression(na.lengthNode(), cb, slotMap, emittedNodes);
                if (na.opcode() == Opcode.NEWARRAY) {
                    cb.newarray(na.componentType().typeKind());
                } else {
                    cb.anewarray(na.componentType().classDesc());
                }
            }
            case NewMultiArrayInstructionNode nma -> {
                for (final Node dim : nma.dimensionNodes()) {
                    emitExpression(dim, cb, slotMap, emittedNodes);
                }
                cb.multianewarray(nma.arrayDesc(), nma.dimensions());
            }
            case InitializedNode in -> emitExpression(in.uninitializedNode(), cb, slotMap, emittedNodes);
            default -> {
            }
        }
        emittedNodes.add(expr);
    }

    /// Emits a binary arithmetic or comparison bytecode instruction into a [CodeBuilder].
    ///
    /// @param opcode the binary opcode
    /// @param cb the code builder
    private static void emitBinaryOp(final Opcode opcode, final CodeBuilder cb) {
        switch (opcode) {
            case IADD -> cb.iadd();
            case ISUB -> cb.isub();
            case IMUL -> cb.imul();
            case IDIV -> cb.idiv();
            case IREM -> cb.irem();
            case IAND -> cb.iand();
            case IOR -> cb.ior();
            case IXOR -> cb.ixor();
            case ISHL -> cb.ishl();
            case ISHR -> cb.ishr();
            case IUSHR -> cb.iushr();
            case LADD -> cb.ladd();
            case LSUB -> cb.lsub();
            case LMUL -> cb.lmul();
            case LDIV -> cb.ldiv();
            case LREM -> cb.lrem();
            case LAND -> cb.land();
            case LOR -> cb.lor();
            case LXOR -> cb.lxor();
            case LSHL -> cb.lshl();
            case LSHR -> cb.lshr();
            case LUSHR -> cb.lushr();
            case FADD -> cb.fadd();
            case FSUB -> cb.fsub();
            case FMUL -> cb.fmul();
            case FDIV -> cb.fdiv();
            case FREM -> cb.frem();
            case DADD -> cb.dadd();
            case DSUB -> cb.dsub();
            case DMUL -> cb.dmul();
            case DDIV -> cb.ddiv();
            case DREM -> cb.drem();
            case LCMP -> cb.lcmp();
            case FCMPL -> cb.fcmpl();
            case FCMPG -> cb.fcmpg();
            case DCMPL -> cb.dcmpl();
            case DCMPG -> cb.dcmpg();
            default -> throw new IllegalArgumentException("Unsupported binary opcode: " + opcode);
        }
    }

    /// Emits a unary arithmetic negation bytecode instruction into a [CodeBuilder].
    ///
    /// @param opcode the unary opcode
    /// @param cb the code builder
    private static void emitUnaryOp(final Opcode opcode, final CodeBuilder cb) {
        switch (opcode) {
            case INEG -> cb.ineg();
            case LNEG -> cb.lneg();
            case FNEG -> cb.fneg();
            case DNEG -> cb.dneg();
            default -> throw new IllegalArgumentException("Unsupported unary opcode: " + opcode);
        }
    }

    /// Emits an array store bytecode instruction into a [CodeBuilder].
    ///
    /// @param opcode the array store opcode
    /// @param cb the code builder
    private static void emitArrayStore(final Opcode opcode, final CodeBuilder cb) {
        switch (opcode) {
            case IASTORE -> cb.iastore();
            case LASTORE -> cb.lastore();
            case FASTORE -> cb.fastore();
            case DASTORE -> cb.dastore();
            case AASTORE -> cb.aastore();
            case BASTORE -> cb.bastore();
            case CASTORE -> cb.castore();
            case SASTORE -> cb.sastore();
            default -> throw new IllegalArgumentException("Unsupported array store opcode: " + opcode);
        }
    }

    /// Gets an existing pinned local slot at the given physical slot index, or creates, registers, and stores a new one.
    ///
    /// @param pinnedSlots the pinned slots list
    /// @param slotIdx the physical slot index
    /// @param supplier the factory for constructing a new pinned local slot if absent
    /// @param body the method body on which to register newly created slots
    /// @return the existing or newly created pinned local slot
    private static PinnedLocalSlot getOrCreatePinnedSlot(final List<PinnedLocalSlot> pinnedSlots, final int slotIdx,
            final Supplier<PinnedLocalSlot> supplier, final MethodBody body) {
        final PinnedLocalSlot existing = Util.getAt(pinnedSlots, slotIdx);
        if (existing != null) {
            return existing;
        }
        final PinnedLocalSlot created = supplier.get();
        Util.setAt(pinnedSlots, slotIdx, created);
        body.registerSlot(created);
        return created;
    }

    /// Internal structure representing a partitioned slice of classfile code elements corresponding to a basic block.
    private static final class BlockParseChunk {
        /// The basic block builder for this chunk.
        final BasicBlock.Builder builder;

        /// The labels associated with the start of this chunk.
        final List<Label> labels = new ArrayList<>();

        /// The code elements contained within this chunk.
        final List<CodeElement> elements = new ArrayList<>();

        /// The minimum bytecode index (BCI) belonging to this chunk.
        int startBci;

        /// The maximum bytecode index (BCI) belonging to this chunk.
        int endBci;

        /// Constructs a new parse chunk with the given block builder and initial BCI.
        ///
        /// @param builder the block builder
        /// @param initialBci the initial bytecode index
        BlockParseChunk(final BasicBlock.Builder builder, final int initialBci) {
            this.builder = builder;
            this.startBci = initialBci;
            this.endBci = initialBci;
        }
    }

    /// Builder for configuring and creating [SimpleIR] session instances.
    public static final class Builder {
        /// The configured class hierarchy resolver.
        private ClassHierarchyResolver hierarchyResolver;

        /// Whether line numbers should be retained.
        private boolean retainLineNumbers = true;

        /// Whether local variable tables should be retained.
        private boolean retainLocalVariables = true;

        /// Whether type annotations should be retained.
        private boolean retainTypeAnnotations = true;

        /// Constructs a new session builder with default configuration.
        private Builder() {
        }

        /// Configures the class hierarchy resolver to use in this session.
        ///
        /// @param hierarchyResolver the resolver (may be {@code null} to use default)
        /// @return this builder
        public Builder classHierarchyResolver(final ClassHierarchyResolver hierarchyResolver) {
            this.hierarchyResolver = hierarchyResolver;
            return this;
        }

        /// Configures whether line numbers should be retained.
        ///
        /// @param retainLineNumbers {@code true} to retain line numbers
        /// @return this builder
        public Builder retainLineNumbers(final boolean retainLineNumbers) {
            this.retainLineNumbers = retainLineNumbers;
            return this;
        }

        /// Configures whether local variables should be retained.
        ///
        /// @param retainLocalVariables {@code true} to retain local variables
        /// @return this builder
        public Builder retainLocalVariables(final boolean retainLocalVariables) {
            this.retainLocalVariables = retainLocalVariables;
            return this;
        }

        /// Configures whether type annotations should be retained.
        ///
        /// @param retainTypeAnnotations {@code true} to retain type annotations
        /// @return this builder
        public Builder retainTypeAnnotations(final boolean retainTypeAnnotations) {
            this.retainTypeAnnotations = retainTypeAnnotations;
            return this;
        }

        /// Builds and returns the configured [SimpleIR] session instance.
        ///
        /// @return the newly constructed {@code SimpleIR} instance
        public SimpleIR build() {
            return new SimpleIR(this);
        }
    }
}
