package io.smallrye.simple_ir;

import java.lang.classfile.Attributes;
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
import java.lang.reflect.Modifier;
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
import io.smallrye.simple_ir.node.StartNode;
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

    /// The cache mapping non-static member {@link Class} objects to canonical {@link JavaType.InnerClass} instances.
    private final ConcurrentMap<Class<?>, JavaType> memberClassCache = new ConcurrentHashMap<>();

    /// The cache mapping signature strings to canonical {@link JavaType} instances.
    private final ConcurrentMap<String, JavaType> signatureTypeCache = new ConcurrentHashMap<>();

    /// The cache mapping method type descriptors to canonical {@link JavaMethodType} instances.
    private final ConcurrentMap<MethodTypeDesc, JavaMethodType> methodTypeCache = new ConcurrentHashMap<>();

    /// The cache mapping generic method signature strings to canonical {@link JavaMethodType} instances.
    private final ConcurrentMap<String, JavaMethodType> methodSignatureCache = new ConcurrentHashMap<>();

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
    /// @throws IllegalArgumentException if {@code clazz} has no nominal class descriptor (such as a hidden class)
    public JavaType typeOf(final Class<?> clazz) {
        Assert.checkNotNullParam("clazz", clazz);
        if (clazz.isArray()) {
            return typeOf(clazz.getComponentType()).arrayType();
        }
        if (clazz.isMemberClass() && !Modifier.isStatic(clazz.getModifiers())) {
            return memberClassCache.computeIfAbsent(clazz, JavaType::of);
        }
        return typeOf(clazz.describeConstable()
                .orElseThrow(() -> new IllegalArgumentException("Class has no nominal descriptor: " + clazz)));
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
        return method.findAttribute(Attributes.signature())
                .map(sigAttr -> methodSignatureCache.computeIfAbsent(sigAttr.signature().stringValue(),
                        _ -> JavaMethodType.of(method)))
                .orElseGet(() -> methodTypeOf(method.methodTypeSymbol()));
    }

    /// Reads a method's [CodeModel] into a [MethodBody] using this session.
    ///
    /// @param codeModel the classfile code model (must not be {@code null})
    /// @return the parsed method body
    /// @throws UnresolvedTargetException if a branch, jump, switch, or exception handler targets an unknown label
    public MethodBody read(final CodeModel codeModel) {
        Assert.checkNotNullParam("codeModel", codeModel);
        final MethodModel parentMethod = codeModel.parent().orElse(null);
        final CodeAttribute codeAttr = codeModel instanceof CodeAttribute ca ? ca : null;
        final RuntimeVisibleTypeAnnotationsAttribute visAnns = retainTypeAnnotations
                ? codeModel.findAttribute(Attributes.runtimeVisibleTypeAnnotations()).orElse(null)
                : null;
        final RuntimeInvisibleTypeAnnotationsAttribute invisAnns = retainTypeAnnotations
                ? codeModel.findAttribute(Attributes.runtimeInvisibleTypeAnnotations()).orElse(null)
                : null;
        return readElements(codeModel.elementList(), codeModel.exceptionHandlers(), codeAttr, parentMethod, visAnns,
                invisAnns);
    }

    private MethodBody readElements(final List<CodeElement> elements, final List<ExceptionCatch> exceptionHandlers,
            final CodeAttribute codeAttr, final MethodModel parentMethod,
            final RuntimeVisibleTypeAnnotationsAttribute visAnns,
            final RuntimeInvisibleTypeAnnotationsAttribute invisAnns) {
        final JavaMethodType methodType = parentMethod != null ? methodTypeOf(parentMethod)
                : JavaMethodType.of(JavaTypes.JT_VOID);
        final int accessFlags = parentMethod != null ? parentMethod.flags().flagsMask() : Modifier.STATIC;
        final ClassDesc declaringClass = parentMethod != null
                ? parentMethod.parent().map(cm -> cm.thisClass().asSymbol()).orElse(null)
                : null;

        // Collect upfront local slot type annotations from attributes
        final List<List<TypeAnnotationEntry>> slotTypeAnnotations = new ArrayList<>();
        if (retainTypeAnnotations) {
            if (visAnns != null) {
                for (final TypeAnnotation ta : visAnns.annotations()) {
                    collectSlotTypeAnnotations(slotTypeAnnotations, ta, true);
                }
            }
            if (invisAnns != null) {
                for (final TypeAnnotation ta : invisAnns.annotations()) {
                    collectSlotTypeAnnotations(slotTypeAnnotations, ta, false);
                }
            }
        }

        // Pre-collect LVT and LVTT entries so parameter and local variable metadata are available before simulation
        final List<LocalVariable> rawLocalVars = new ArrayList<>();
        final List<LocalVariableType> rawLocalVarTypes = new ArrayList<>();
        if (retainLocalVariables) {
            for (final CodeElement el : elements) {
                if (el instanceof LocalVariable lv) {
                    rawLocalVars.add(lv);
                } else if (el instanceof LocalVariableType lvt) {
                    rawLocalVarTypes.add(lvt);
                }
            }
        }

        final Map<String, Signature> typeSignatures = new HashMap<>();
        for (final LocalVariableType lvt : rawLocalVarTypes) {
            typeSignatures.put(lvt.name().stringValue() + "#" + lvt.slot(), lvt.signatureSymbol());
        }

        // Build enriched thisSlot and parameterSlots incorporating LVT names, generic types, and type annotations
        final boolean isStatic = Modifier.isStatic(accessFlags);
        final List<LocalSlotNode> formalNodes = new ArrayList<>();
        final List<LocalSlot> paramSlots = new ArrayList<>();
        final List<PinnedLocalSlot> pinnedSlots = new ArrayList<>();

        int formalSlotIdx = 0;
        final LocalSlot thisSlot;
        if (parentMethod != null && !isStatic) {
            final JavaType baseThis = declaringClass != null ? JavaType.ofClass(declaringClass) : JavaTypes.JT_OBJECT;
            final LocalVariable thisLv = findPrimaryLocalVar(rawLocalVars, formalSlotIdx, codeAttr);
            final String thisName = thisLv != null ? thisLv.name().stringValue() : "this";
            final PinnedLocalSlot actualThis = createPinnedSlotWithAnnotations(formalSlotIdx, baseThis, thisName,
                    slotTypeAnnotations);
            thisSlot = actualThis;
            formalNodes.add(new LocalSlotNode(Location.NONE, actualThis, actualThis.type()));
            Util.setAt(pinnedSlots, formalSlotIdx, actualThis);
            formalSlotIdx += 1;
        } else {
            thisSlot = null;
        }

        if (parentMethod != null) {
            for (int i = 0; i < methodType.parameterCount(); i++) {
                final JavaType pType = methodType.parameterType(i);
                final LocalVariable paramLv = findPrimaryLocalVar(rawLocalVars, formalSlotIdx, codeAttr);
                final String paramName = paramLv != null ? paramLv.name().stringValue() : "arg" + i;
                JavaType resolvedType = pType;
                if (paramLv != null) {
                    final Signature sig = typeSignatures.get(paramName + "#" + formalSlotIdx);
                    if (sig != null && !pType.hasGenericSignature()) {
                        resolvedType = fromSignature(sig);
                    }
                }
                final PinnedLocalSlot actualParam = createPinnedSlotWithAnnotations(formalSlotIdx, resolvedType, paramName,
                        slotTypeAnnotations);
                paramSlots.add(actualParam);
                formalNodes.add(new LocalSlotNode(Location.NONE, actualParam, actualParam.type()));
                Util.setAt(pinnedSlots, formalSlotIdx, actualParam);
                formalSlotIdx += pType.slotSize();
            }
        }

        final StartNode startNode = new StartNode(Location.NONE, formalNodes);
        final MethodBody body = MethodBody.create(methodType, accessFlags, thisSlot, paramSlots, startNode);

        // Pass 1: Partition CodeElements into basic block chunks at label/branch boundaries
        final Map<Label, BlockRef> labelToBlockRef = new IdentityHashMap<>();
        final Map<Label, Integer> labelToChunkIdx = new IdentityHashMap<>();
        final List<BlockParseChunk> chunks = new ArrayList<>();

        int currentBci = 0;
        BlockParseChunk currentChunk = new BlockParseChunk(BasicBlock.builder(body.newBlockRef()), 0, 0);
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
                    if (currentChunk.hasInstruction) {
                        currentChunk = new BlockParseChunk(BasicBlock.builder(body.newBlockRef()), currentBci, chunks.size());
                        chunks.add(currentChunk);
                    }
                    labelToBlockRef.put(lbl, currentChunk.builder.ref());
                    labelToChunkIdx.put(lbl, Integer.valueOf(currentChunk.chunkIndex));
                    currentChunk.labels.add(lbl);
                    currentChunk.startBci = Math.min(currentChunk.startBci, currentBci);
                    currentChunk.endBci = Math.max(currentChunk.endBci, currentBci);
                }
                case Instruction inst -> {
                    currentChunk.hasInstruction = true;
                    currentChunk.elements.add(el);
                    currentChunk.startBci = Math.min(currentChunk.startBci, currentBci);
                    currentBci += inst.sizeInBytes();
                    currentChunk.endBci = Math.max(currentChunk.endBci, currentBci);
                    if (isTerminalInstruction(inst)) {
                        currentChunk = new BlockParseChunk(BasicBlock.builder(body.newBlockRef()), currentBci, chunks.size());
                        chunks.add(currentChunk);
                    }
                }
                default -> currentChunk.elements.add(el);
            }
        }

        // Prune trailing empty unlabeled chunk left after a final terminal instruction
        if (chunks.size() > 1) {
            final BlockParseChunk last = chunks.getLast();
            if (!last.hasInstruction && last.labels.isEmpty()) {
                chunks.removeLast();
            }
        }

        // Pre-resolve LVT scopes to chunks and register slots before instruction simulation
        final List<LocalVarScope> localVarScopes = new ArrayList<>();
        for (final LocalVariable rawLv : rawLocalVars) {
            final String name = rawLv.name().stringValue();
            final int slotIdx = rawLv.slot();
            final String key = name + "#" + slotIdx;
            final Signature sig = typeSignatures.get(key);
            final JavaType baseType = sig != null ? fromSignature(sig) : typeOf(rawLv.typeSymbol());

            final PinnedLocalSlot existing = Util.getAt(pinnedSlots, slotIdx);
            final PinnedLocalSlot slot;
            if (existing != null && name.equals(existing.name())
                    && existing.type().typeKind().asLoadable() == baseType.typeKind().asLoadable()) {
                slot = existing;
            } else {
                slot = createPinnedSlotWithAnnotations(slotIdx, baseType, name, slotTypeAnnotations);
                if (existing == null) {
                    Util.setAt(pinnedSlots, slotIdx, slot);
                }
                body.registerSlot(slot);
            }

            final int startBci;
            final int endBci;
            final int startChunkIdx;
            final int endChunkIdx;
            if (codeAttr != null) {
                startBci = codeAttr.labelToBci(rawLv.startScope());
                endBci = codeAttr.labelToBci(rawLv.endScope());
                startChunkIdx = -1;
                endChunkIdx = -1;
            } else {
                startBci = -1;
                endBci = -1;
                startChunkIdx = labelToChunkIdx.getOrDefault(rawLv.startScope(), Integer.valueOf(0)).intValue();
                endChunkIdx = labelToChunkIdx.getOrDefault(rawLv.endScope(), Integer.valueOf(chunks.size())).intValue();
            }
            localVarScopes.add(new LocalVarScope(slot, slotIdx, startBci, endBci, startChunkIdx, endChunkIdx));
            for (final BlockParseChunk chunk : chunks) {
                if (scopeAppliesToChunk(chunk, codeAttr != null, startBci, endBci, startChunkIdx, endChunkIdx)) {
                    chunk.localScopes.add(slot);
                }
            }
        }

        // Seed CFG worklist and setup exception handlers
        final List<List<JavaType>> entryStackTypes = new ArrayList<>(Collections.nCopies(chunks.size(), null));
        final ArrayDeque<Integer> worklist = new ArrayDeque<>();
        final boolean[] inWorklist = new boolean[chunks.size()];
        if (!chunks.isEmpty()) {
            entryStackTypes.set(0, List.of());
            worklist.add(Integer.valueOf(0));
            inWorklist[0] = true;
        }

        for (final ExceptionCatch ec : exceptionHandlers) {
            final Label tryStart = ec.tryStart();
            final Label tryEnd = ec.tryEnd();
            final Label handler = ec.handler();
            final ClassDesc catchType = ec.catchType().map(ClassEntry::asSymbol).orElse(null);

            final Integer handlerIdxObj = labelToChunkIdx.get(handler);
            if (handlerIdxObj == null) {
                throw new UnresolvedTargetException("Unresolved exception handler label: " + handler);
            }
            final int handlerIdx = handlerIdxObj.intValue();
            final BlockRef handlerRef = chunks.get(handlerIdx).builder.ref();
            final JavaType exType = catchType != null ? typeOf(catchType) : JavaTypes.JT_THROWABLE;
            propagateStackTypes(handlerIdx, List.of(exType), entryStackTypes, worklist, inWorklist);

            if (codeAttr != null) {
                final int startBci = codeAttr.labelToBci(tryStart);
                final int endBci = codeAttr.labelToBci(tryEnd);
                if (startBci >= 0 && endBci >= 0) {
                    for (final BlockParseChunk chunk : chunks) {
                        if (chunk.hasInstruction && chunk.startBci >= startBci && chunk.endBci <= endBci) {
                            chunk.builder.onException(catchType, handlerRef);
                        }
                    }
                }
            } else {
                final int startIdx = labelToChunkIdx.getOrDefault(tryStart, Integer.valueOf(0)).intValue();
                final int endIdx = labelToChunkIdx.getOrDefault(tryEnd, Integer.valueOf(chunks.size())).intValue();
                for (int i = startIdx; i < endIdx && i < chunks.size(); i++) {
                    if (chunks.get(i).hasInstruction) {
                        chunks.get(i).builder.onException(catchType, handlerRef);
                    }
                }
            }
        }

        // Pass 2: Worklist-driven CFG symbolic evaluation stack simulation
        final ArrayDeque<Node> stack = new ArrayDeque<>();
        final List<Node> localValues = new ArrayList<>();
        for (final LocalSlotNode formal : body.startNode().formalParameters()) {
            if (formal.slot() instanceof PinnedLocalSlot p) {
                Util.setAt(localValues, p.physicalIndex(), formal);
            }
        }

        while (!worklist.isEmpty()) {
            final int cIdx = worklist.poll().intValue();
            inWorklist[cIdx] = false;
            final BlockParseChunk chunk = chunks.get(cIdx);
            final BasicBlock.Builder builder = chunk.builder;
            builder.clearForResimulation();

            for (final PinnedLocalSlot scopedSlot : chunk.localScopes) {
                builder.declareLocal(scopedSlot);
            }

            final BlockParseChunk nextChunk = cIdx + 1 < chunks.size() ? chunks.get(cIdx + 1) : null;
            final BlockRef nextBlockRef = nextChunk != null ? nextChunk.builder.ref() : null;
            final int nextChunkIdx = nextChunk != null ? cIdx + 1 : -1;
            int currentLine = -1;

            stack.clear();
            final List<JavaType> entryTypes = entryStackTypes.get(cIdx);
            if (entryTypes != null) {
                for (int s = 0; s < entryTypes.size(); s++) {
                    final StackSlot slot = StackSlot.of(s);
                    final StackSlotNode slotNode = new StackSlotNode(Location.NONE, slot, entryTypes.get(s));
                    builder.stackSlot(slotNode);
                    stack.push(slotNode);
                }
            }

            for (final CodeElement el : chunk.elements) {
                if (el instanceof LineNumber ln) {
                    currentLine = ln.line();
                } else if (el instanceof Instruction inst) {
                    final Location loc = Location.ofLine(-1, currentLine);
                    simulateInstruction(inst, loc, stack, localValues, builder, chunk, localVarScopes, pinnedSlots,
                            slotTypeAnnotations, body, labelToBlockRef, labelToChunkIdx, nextBlockRef, nextChunkIdx,
                            entryStackTypes, worklist, inWorklist);
                }
            }

            // Propagate fallthrough stack arguments to consecutive block when not terminated
            if (nextChunk != null) {
                final CodeElement lastEl = !chunk.elements.isEmpty() ? chunk.elements.getLast() : null;
                if (!(lastEl instanceof Instruction lastInst && isTerminalInstruction(lastInst))) {
                    final List<JavaType> outgoingTypes = stackTypesBottomToTop(stack);
                    propagateStackTypes(nextChunkIdx, outgoingTypes, entryStackTypes, worklist, inWorklist);
                    if (!stack.isEmpty()) {
                        final Map<StackSlot, Node> fallthroughArgs = stackToTargetArgs(stack);
                        for (final Node arg : fallthroughArgs.values()) {
                            if (arg instanceof InstructionNode instNode && !builder.instructions().contains(instNode)) {
                                builder.append(instNode);
                            }
                        }
                    }
                }
            }
        }

        // Build finalized basic blocks and add to MethodBody
        for (int cIdx = 0; cIdx < chunks.size(); cIdx++) {
            final BlockParseChunk chunk = chunks.get(cIdx);
            if (chunk.hasInstruction || entryStackTypes.get(cIdx) != null || chunks.size() == 1) {
                body.addBlock(chunk.builder.build());
            }
        }

        return body;
    }

    private static LocalVariable findPrimaryLocalVar(final List<LocalVariable> rawLocalVars, final int slotIdx,
            final CodeAttribute codeAttr) {
        LocalVariable best = null;
        int bestStartBci = Integer.MAX_VALUE;
        for (final LocalVariable lv : rawLocalVars) {
            if (lv.slot() == slotIdx) {
                final int bci = codeAttr != null ? Math.max(0, codeAttr.labelToBci(lv.startScope())) : 0;
                if (best == null || bci < bestStartBci) {
                    best = lv;
                    bestStartBci = bci;
                }
            }
        }
        return best;
    }

    private static boolean scopeAppliesToChunk(final BlockParseChunk chunk, final boolean hasCodeAttr,
            final int startBci, final int endBci, final int startChunkIdx, final int endChunkIdx) {
        if (!chunk.hasInstruction && chunk.labels.isEmpty()) {
            return false;
        }
        if (hasCodeAttr) {
            return startBci >= 0 && endBci >= 0 && chunk.startBci >= startBci && chunk.endBci <= endBci;
        }
        return chunk.chunkIndex >= startChunkIdx && chunk.chunkIndex < endChunkIdx;
    }

    private static List<JavaType> stackTypesBottomToTop(final Deque<Node> stack) {
        if (stack.isEmpty()) {
            return List.of();
        }
        final List<JavaType> types = new ArrayList<>(stack.size());
        final Iterator<Node> it = stack.descendingIterator();
        while (it.hasNext()) {
            types.add(it.next().type());
        }
        return types;
    }

    private static void propagateStackTypes(final int targetChunkIdx, final List<JavaType> incomingTypes,
            final List<List<JavaType>> entryStackTypes, final ArrayDeque<Integer> worklist, final boolean[] inWorklist) {
        if (targetChunkIdx < 0 || targetChunkIdx >= entryStackTypes.size()) {
            return;
        }
        final List<JavaType> existing = entryStackTypes.get(targetChunkIdx);
        if (existing == null) {
            entryStackTypes.set(targetChunkIdx, List.copyOf(incomingTypes));
            if (!inWorklist[targetChunkIdx]) {
                worklist.add(Integer.valueOf(targetChunkIdx));
                inWorklist[targetChunkIdx] = true;
            }
            return;
        }
        final int count = Math.min(existing.size(), incomingTypes.size());
        boolean changed = false;
        final List<JavaType> merged = new ArrayList<>(existing);
        for (int i = 0; i < count; i++) {
            final JavaType oldType = existing.get(i);
            final JavaType newType = mergeTypes(oldType, incomingTypes.get(i));
            if (!newType.equals(oldType)) {
                merged.set(i, newType);
                changed = true;
            }
        }
        if (changed) {
            entryStackTypes.set(targetChunkIdx, List.copyOf(merged));
            if (!inWorklist[targetChunkIdx]) {
                worklist.add(Integer.valueOf(targetChunkIdx));
                inWorklist[targetChunkIdx] = true;
            }
        }
    }

    private static JavaType mergeTypes(final JavaType a, final JavaType b) {
        if (a.equals(b)) {
            return a;
        }
        if (a.isNull() && b.isReference()) {
            return b;
        }
        if (b.isNull() && a.isReference()) {
            return a;
        }
        if (a instanceof JavaType.Array arrA && b instanceof JavaType.Array arrB) {
            if (arrA.componentType().isReference() && arrB.componentType().isReference()) {
                return mergeTypes(arrA.componentType(), arrB.componentType()).arrayType();
            }
            return JavaTypes.JT_OBJECT;
        }
        if (a.isReference() && b.isReference()) {
            if (Util.descEquals(a.classDesc(), b.classDesc())) {
                return JavaType.of(a.classDesc());
            }
            return JavaTypes.JT_OBJECT;
        }
        if (a.isPrimitive() && b.isPrimitive() && a.typeKind().asLoadable() == b.typeKind().asLoadable()) {
            return Util.defaultTypeFor(a.typeKind().asLoadable());
        }
        return JavaTypes.JT_TOP;
    }

    /// Writes a [MethodBody] into a classfile [CodeBuilder] using this session.
    ///
    /// @param body the method body (must not be {@code null})
    /// @param codeBuilder the classfile code builder (must not be {@code null})
    /// @throws UnresolvedTargetException if a branch, jump, switch, or exception handler targets a block not present in {@code body}
    /// @throws InvalidLocalSlotException if an instruction or block references a local slot not registered in {@code body}
    public void write(final MethodBody body, final CodeBuilder codeBuilder) {
        Assert.checkNotNullParam("body", body);
        Assert.checkNotNullParam("codeBuilder", codeBuilder);

        // Validate and assign physical slot indices to all declared local slots
        final SlotAssignment slotAssignment = assignPhysicalSlots(body);
        final Map<DynamicLocalSlot, PinnedLocalSlot> dynamicSlots = slotAssignment.dynamicSlots();
        final int baseMaxSlot = slotAssignment.nextFreeSlot();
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
            final BasicBlock nextBlock = i + 1 < blocks.size() ? blocks.get(i + 1) : null;
            final BlockRef nextBlockRef = nextBlock != null ? nextBlock.ref() : null;
            codeBuilder.labelBinding(blockLabels.get(b.ref()));

            final BlockEmitter emitter = new BlockEmitter(b, codeBuilder, dynamicSlots, baseMaxSlot, blockLabels,
                    nextBlockRef, nextBlock, retainLineNumbers);
            emitter.emit();

            codeBuilder.labelBinding(blockEndLabels.get(b.ref()));
        }

        // Emit exception handlers with contiguous range coalescing while preserving per-block priority
        emitExceptionHandlers(blocks, blockLabels, blockEndLabels, codeBuilder);

        // Emit local variables and local variable type table with contiguous range coalescing
        if (retainLocalVariables) {
            final List<TypeAnnotation> localVarVisibleAnns = new ArrayList<>();
            final List<TypeAnnotation> localVarInvisibleAnns = new ArrayList<>();

            for (final LocalSlot slot : body.localSlots()) {
                if (slot.name() == null) {
                    continue;
                }
                final int physSlot = resolvePhysicalIndex(slot, dynamicSlots);
                Label rangeStart = null;
                Label rangeEnd = null;

                for (final BasicBlock b : blocks) {
                    if (b.activeLocalSlots().contains(slot)) {
                        if (rangeStart == null) {
                            rangeStart = blockLabels.get(b.ref());
                        }
                        rangeEnd = blockEndLabels.get(b.ref());
                    } else if (rangeStart != null) {
                        emitLocalVariableEntry(codeBuilder, slot, physSlot, rangeStart, rangeEnd,
                                localVarVisibleAnns, localVarInvisibleAnns);
                        rangeStart = null;
                        rangeEnd = null;
                    }
                }
                if (rangeStart != null) {
                    emitLocalVariableEntry(codeBuilder, slot, physSlot, rangeStart, rangeEnd,
                            localVarVisibleAnns, localVarInvisibleAnns);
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

    private void emitLocalVariableEntry(final CodeBuilder codeBuilder, final LocalSlot slot, final int physSlot,
            final Label rangeStart, final Label rangeEnd, final List<TypeAnnotation> visibleAnns,
            final List<TypeAnnotation> invisibleAnns) {
        codeBuilder.localVariable(physSlot, slot.name(), slot.type().classDesc(), rangeStart, rangeEnd);
        if (slot.type().hasGenericSignature()) {
            codeBuilder.localVariableType(physSlot, slot.name(),
                    Signature.parseFrom(slot.type().signatureString()), rangeStart, rangeEnd);
        }
        if (retainTypeAnnotations) {
            final TypeAnnotation.LocalVarTargetInfo targetEntry = TypeAnnotation.LocalVarTargetInfo.of(
                    rangeStart, rangeEnd, physSlot);
            final TypeAnnotation.TargetInfo targetInfo = TypeAnnotation.TargetInfo
                    .ofLocalVariable(List.of(targetEntry));
            slot.type().collectTypeAnnotations(targetInfo, visibleAnns, invisibleAnns);
        }
    }

    private static void emitExceptionHandlers(final List<BasicBlock> blocks, final Map<BlockRef, Label> blockLabels,
            final Map<BlockRef, Label> blockEndLabels, final CodeBuilder codeBuilder) {
        if (blocks.isEmpty()) {
            return;
        }
        final List<HandlerSpan> spans = new ArrayList<>();
        final Map<ExceptionHandlerEntry, HandlerSpan> openSpans = new HashMap<>();

        for (int bIdx = 0; bIdx < blocks.size(); bIdx++) {
            final BasicBlock b = blocks.get(bIdx);
            for (final ExceptionHandlerEntry eh : b.exceptionHandlers()) {
                if (!blockLabels.containsKey(eh.handlerBlock())) {
                    throw new UnresolvedTargetException("Unresolved exception handler block: " + eh.handlerBlock());
                }
            }
            // Close spans not present in this block
            final Iterator<Map.Entry<ExceptionHandlerEntry, HandlerSpan>> it = openSpans.entrySet().iterator();
            while (it.hasNext()) {
                final Map.Entry<ExceptionHandlerEntry, HandlerSpan> entry = it.next();
                if (!b.exceptionHandlers().contains(entry.getKey())) {
                    spans.add(entry.getValue());
                    it.remove();
                } else {
                    entry.getValue().endIdx = bIdx;
                }
            }
            // Open new spans for handlers starting in this block
            for (final ExceptionHandlerEntry eh : b.exceptionHandlers()) {
                if (!openSpans.containsKey(eh)) {
                    openSpans.put(eh, new HandlerSpan(eh, bIdx, bIdx));
                }
            }
        }
        spans.addAll(openSpans.values());

        if (spans.isEmpty()) {
            return;
        }

        // Build per-block precedence edges among overlapping spans
        final int n = spans.size();
        final List<Set<Integer>> adj = new ArrayList<>(n);
        final int[] inDegree = new int[n];
        for (int i = 0; i < n; i++) {
            adj.add(new LinkedHashSet<>());
        }
        for (int bIdx = 0; bIdx < blocks.size(); bIdx++) {
            final List<ExceptionHandlerEntry> handlers = blocks.get(bIdx).exceptionHandlers();
            for (int i = 0; i + 1 < handlers.size(); i++) {
                final int u = findSpanCovering(spans, handlers.get(i), bIdx);
                final int v = findSpanCovering(spans, handlers.get(i + 1), bIdx);
                if (u >= 0 && v >= 0 && u != v && adj.get(u).add(Integer.valueOf(v))) {
                    inDegree[v]++;
                }
            }
        }

        final ArrayDeque<Integer> queue = new ArrayDeque<>();
        for (int i = 0; i < n; i++) {
            if (inDegree[i] == 0) {
                queue.add(Integer.valueOf(i));
            }
        }
        final List<HandlerSpan> ordered = new ArrayList<>(n);
        while (!queue.isEmpty()) {
            final int u = queue.poll().intValue();
            ordered.add(spans.get(u));
            for (final Integer vObj : adj.get(u)) {
                final int v = vObj.intValue();
                if (--inDegree[v] == 0) {
                    queue.add(vObj);
                }
            }
        }

        if (ordered.size() == n) {
            for (final HandlerSpan s : ordered) {
                emitSingleHandler(s.entry, blockLabels.get(blocks.get(s.startIdx).ref()),
                        blockEndLabels.get(blocks.get(s.endIdx).ref()), blockLabels.get(s.entry.handlerBlock()),
                        codeBuilder);
            }
        } else {
            // Cycle in handler order across blocks: emit per-block in exact priority order
            for (final BasicBlock b : blocks) {
                final Label start = blockLabels.get(b.ref());
                final Label end = blockEndLabels.get(b.ref());
                for (final ExceptionHandlerEntry eh : b.exceptionHandlers()) {
                    emitSingleHandler(eh, start, end, blockLabels.get(eh.handlerBlock()), codeBuilder);
                }
            }
        }
    }

    private static int findSpanCovering(final List<HandlerSpan> spans, final ExceptionHandlerEntry entry, final int bIdx) {
        for (int i = 0; i < spans.size(); i++) {
            final HandlerSpan s = spans.get(i);
            if (s.startIdx <= bIdx && bIdx <= s.endIdx && s.entry.equals(entry)) {
                return i;
            }
        }
        return -1;
    }

    private static void emitSingleHandler(final ExceptionHandlerEntry handler, final Label start, final Label end,
            final Label handlerLbl, final CodeBuilder codeBuilder) {
        if (handler.catchType() != null) {
            codeBuilder.exceptionCatch(start, end, handlerLbl, handler.catchType());
        } else {
            codeBuilder.exceptionCatchAll(start, end, handlerLbl);
        }
    }

    private static final class HandlerSpan {
        final ExceptionHandlerEntry entry;
        final int startIdx;
        int endIdx;

        HandlerSpan(final ExceptionHandlerEntry entry, final int startIdx, final int endIdx) {
            this.entry = entry;
            this.startIdx = startIdx;
            this.endIdx = endIdx;
        }
    }

    /// Creates a [CodeTransform] that applies the given Simple IR transformation to method code.
    ///
    /// @param transformation the transformation consumer (must not be {@code null})
    /// @return the code transform
    public CodeTransform transformCode(final Consumer<MethodBody> transformation) {
        Assert.checkNotNullParam("transformation", transformation);
        return CodeTransform.ofStateful(() -> new CodeTransform() {
            private final List<CodeElement> elements = new ArrayList<>();
            private final List<ExceptionCatch> exceptionHandlers = new ArrayList<>();
            private RuntimeVisibleTypeAnnotationsAttribute visAnns;
            private RuntimeInvisibleTypeAnnotationsAttribute invisAnns;

            @Override
            public void accept(final CodeBuilder builder, final CodeElement element) {
                elements.add(element);
                switch (element) {
                    case ExceptionCatch ec -> exceptionHandlers.add(ec);
                    case RuntimeVisibleTypeAnnotationsAttribute va -> visAnns = va;
                    case RuntimeInvisibleTypeAnnotationsAttribute ia -> invisAnns = ia;
                    default -> {
                    }
                }
            }

            @Override
            public void atEnd(final CodeBuilder builder) {
                final MethodBody body = readElements(elements, exceptionHandlers, null, null, visAnns, invisAnns);
                transformation.accept(body);
                write(body, builder);
            }
        });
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
    /// @param chunk the current block parse chunk
    /// @param localVarScopes the pre-collected local variable scopes
    /// @param pinnedSlots the registered pinned local slots indexed by physical index
    /// @param slotTypeAnnotations the slot type annotations list
    /// @param body the method body
    /// @param labelToBlockRef the label-to-block-ref mapping
    /// @param labelToChunkIdx the label-to-chunk-index mapping
    /// @param nextBlockRef the next consecutive block reference target
    /// @param nextChunkIdx the next consecutive chunk index, or -1 if none
    /// @param entryStackTypes the CFG worklist entry stack types per chunk
    /// @param worklist the CFG worklist queue
    /// @param inWorklist membership flags for {@code worklist}
    private static void simulateInstruction(final Instruction inst, final Location loc,
            final ArrayDeque<Node> stack, final List<Node> localValues,
            final BasicBlock.Builder builder, final BlockParseChunk chunk,
            final List<LocalVarScope> localVarScopes, final List<PinnedLocalSlot> pinnedSlots,
            final List<List<TypeAnnotationEntry>> slotTypeAnnotations,
            final MethodBody body, final Map<Label, BlockRef> labelToBlockRef,
            final Map<Label, Integer> labelToChunkIdx, final BlockRef nextBlockRef, final int nextChunkIdx,
            final List<List<JavaType>> entryStackTypes, final ArrayDeque<Integer> worklist,
            final boolean[] inWorklist) {

        switch (inst) {
            case LoadInstruction li -> {
                final int slotIdx = li.slot();
                final PinnedLocalSlot slot = resolveLocalSlot(chunk, localVarScopes, pinnedSlots, slotIdx,
                        li.typeKind(), false, slotTypeAnnotations, body);
                builder.declareLocal(slot);
                final LoadInstructionNode node = new LoadInstructionNode(loc, li.opcode(), slot);
                builder.append(node);
                stack.push(node);
            }
            case StoreInstruction si -> {
                final int slotIdx = si.slot();
                final PinnedLocalSlot slot = resolveLocalSlot(chunk, localVarScopes, pinnedSlots, slotIdx,
                        si.typeKind(), true, slotTypeAnnotations, body);
                builder.declareLocal(slot);
                final Node val = popStack(stack, si.opcode(), loc);
                final StoreInstructionNode node = new StoreInstructionNode(loc, si.opcode(), slot, val);
                builder.append(node);
                Util.setAt(localValues, slotIdx, val);
            }
            case IncrementInstruction ii -> {
                final int slotIdx = ii.slot();
                final PinnedLocalSlot slot = resolveLocalSlot(chunk, localVarScopes, pinnedSlots, slotIdx,
                        TypeKind.INT, false, slotTypeAnnotations, body);
                builder.declareLocal(slot);
                final IncrementInstructionNode node = new IncrementInstructionNode(loc, slot, ii.constant());
                builder.append(node);
            }
            case ConstantInstruction ci -> {
                final java.lang.constant.ConstantDesc val = ci.opcode() == Opcode.ACONST_NULL ? null : ci.constantValue();
                final ConstantInstructionNode node = new ConstantInstructionNode(loc, ci.opcode(), val);
                stack.push(node);
            }
            case OperatorInstruction oi -> {
                if (oi.opcode() == Opcode.ARRAYLENGTH) {
                    final Node array = popStack(stack, Opcode.ARRAYLENGTH, loc);
                    final ArrayLengthInstructionNode node = new ArrayLengthInstructionNode(loc, array);
                    builder.append(node);
                    stack.push(node);
                } else if (isBinaryOpcode(oi.opcode())) {
                    final Node right = popStack(stack, oi.opcode(), loc);
                    final Node left = popStack(stack, oi.opcode(), loc);
                    final BinaryOperatorInstructionNode node = new BinaryOperatorInstructionNode(loc, oi.opcode(), left, right);
                    builder.append(node);
                    stack.push(node);
                } else {
                    final Node operand = popStack(stack, oi.opcode(), loc);
                    final UnaryOperatorInstructionNode node = new UnaryOperatorInstructionNode(loc, oi.opcode(), operand);
                    builder.append(node);
                    stack.push(node);
                }
            }
            case ConvertInstruction ci -> {
                final Node operand = popStack(stack, ci.opcode(), loc);
                final ConvertInstructionNode node = new ConvertInstructionNode(loc, ci.opcode(), ci.fromType(), ci.toType(),
                        operand);
                builder.append(node);
                stack.push(node);
            }
            case ArrayLoadInstruction ali -> {
                final Node index = popStack(stack, ali.opcode(), loc);
                final Node array = popStack(stack, ali.opcode(), loc);
                final ArrayLoadInstructionNode node = new ArrayLoadInstructionNode(loc, ali.opcode(), array, index);
                builder.append(node);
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
                builder.append(node);
                stack.push(node);
            }
            case NewPrimitiveArrayInstruction npai -> {
                final Node len = popStack(stack, npai.opcode(), loc);
                final NewArrayInstructionNode node = new NewArrayInstructionNode(loc, npai.typeKind(), len);
                builder.append(node);
                stack.push(node);
            }
            case NewReferenceArrayInstruction nrai -> {
                final Node len = popStack(stack, nrai.opcode(), loc);
                final NewArrayInstructionNode node = new NewArrayInstructionNode(loc, nrai.componentType().asSymbol(), len);
                builder.append(node);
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
                builder.append(node);
                stack.push(node);
            }
            case TypeCheckInstruction tci -> {
                final Node target = popStack(stack, tci.opcode(), loc);
                final TypeCheckInstructionNode node = new TypeCheckInstructionNode(loc, tci.opcode(), tci.type().asSymbol(),
                        target);
                builder.append(node);
                stack.push(node);
            }
            case FieldInstruction fi -> {
                final ClassDesc owner = fi.owner().asSymbol();
                final String name = fi.name().stringValue();
                final ClassDesc fieldType = fi.typeSymbol();
                if (fi.opcode() == Opcode.GETFIELD) {
                    final Node receiver = popStack(stack, fi.opcode(), loc);
                    final FieldInstructionNode node = new FieldInstructionNode(loc, fi.opcode(), owner, name, fieldType,
                            receiver, null);
                    builder.append(node);
                    stack.push(node);
                } else if (fi.opcode() == Opcode.GETSTATIC) {
                    final FieldInstructionNode node = new FieldInstructionNode(loc, fi.opcode(), owner, name, fieldType, null,
                            null);
                    builder.append(node);
                    stack.push(node);
                } else if (fi.opcode() == Opcode.PUTFIELD) {
                    final Node val = popStack(stack, fi.opcode(), loc);
                    final Node receiver = popStack(stack, fi.opcode(), loc);
                    final FieldInstructionNode node = new FieldInstructionNode(loc, fi.opcode(), owner, name, fieldType,
                            receiver, val);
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
                    builder.append(node);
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
                builder.append(node);
                if (!methodType.returnType().descriptorString().equals("V")) {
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
                    final BlockRef targetRef = requireTargetBlockRef(bi.target(), labelToBlockRef);
                    final int targetChunkIdx = labelToChunkIdx.get(bi.target()).intValue();
                    final Map<StackSlot, Node> targetArgs = stackToTargetArgs(stack);
                    propagateStackTypes(targetChunkIdx, stackTypesBottomToTop(stack), entryStackTypes, worklist, inWorklist);
                    builder.append(new GotoInstructionNode(loc, bi.opcode(), targetRef, targetArgs));
                } else {
                    final Node right = isTwoOperandBranch(bi.opcode()) ? popStack(stack, bi.opcode(), loc) : null;
                    final Node left = popStack(stack, bi.opcode(), loc);
                    final BlockRef targetRef = requireTargetBlockRef(bi.target(), labelToBlockRef);
                    final int targetChunkIdx = labelToChunkIdx.get(bi.target()).intValue();
                    final Map<StackSlot, Node> targetArgs = stackToTargetArgs(stack);
                    final List<JavaType> outgoingTypes = stackTypesBottomToTop(stack);
                    propagateStackTypes(targetChunkIdx, outgoingTypes, entryStackTypes, worklist, inWorklist);
                    if (nextChunkIdx >= 0) {
                        propagateStackTypes(nextChunkIdx, outgoingTypes, entryStackTypes, worklist, inWorklist);
                    }
                    builder.append(new BranchInstructionNode(loc, bi.opcode(), left, right, targetRef, targetArgs,
                            nextBlockRef, targetArgs));
                }
            }
            case TableSwitchInstruction tsi -> {
                final Node key = popStack(stack, tsi.opcode(), loc);
                final BlockRef defRef = requireTargetBlockRef(tsi.defaultTarget(), labelToBlockRef);
                final int defChunkIdx = labelToChunkIdx.get(tsi.defaultTarget()).intValue();
                final Map<StackSlot, Node> defArgs = stackToTargetArgs(stack);
                final List<JavaType> outgoingTypes = stackTypesBottomToTop(stack);
                propagateStackTypes(defChunkIdx, outgoingTypes, entryStackTypes, worklist, inWorklist);
                final List<SwitchCase> cases = new ArrayList<>();
                for (final java.lang.classfile.instruction.SwitchCase sc : tsi.cases()) {
                    final BlockRef caseRef = requireTargetBlockRef(sc.target(), labelToBlockRef);
                    final int caseChunkIdx = labelToChunkIdx.get(sc.target()).intValue();
                    cases.add(new SwitchCase(sc.caseValue(), caseRef, defArgs));
                    propagateStackTypes(caseChunkIdx, outgoingTypes, entryStackTypes, worklist, inWorklist);
                }
                builder.append(
                        new TableSwitchInstructionNode(loc, key, tsi.lowValue(), tsi.highValue(), defRef, defArgs, cases));
            }
            case LookupSwitchInstruction lsi -> {
                final Node key = popStack(stack, lsi.opcode(), loc);
                final BlockRef defRef = requireTargetBlockRef(lsi.defaultTarget(), labelToBlockRef);
                final int defChunkIdx = labelToChunkIdx.get(lsi.defaultTarget()).intValue();
                final Map<StackSlot, Node> defArgs = stackToTargetArgs(stack);
                final List<JavaType> outgoingTypes = stackTypesBottomToTop(stack);
                propagateStackTypes(defChunkIdx, outgoingTypes, entryStackTypes, worklist, inWorklist);
                final List<SwitchCase> cases = new ArrayList<>();
                for (final java.lang.classfile.instruction.SwitchCase sc : lsi.cases()) {
                    final BlockRef caseRef = requireTargetBlockRef(sc.target(), labelToBlockRef);
                    final int caseChunkIdx = labelToChunkIdx.get(sc.target()).intValue();
                    cases.add(new SwitchCase(sc.caseValue(), caseRef, defArgs));
                    propagateStackTypes(caseChunkIdx, outgoingTypes, entryStackTypes, worklist, inWorklist);
                }
                builder.append(new LookupSwitchInstructionNode(loc, key, defRef, defArgs, cases));
            }
            default -> {
            }
        }
    }

    private static BlockRef requireTargetBlockRef(final Label target, final Map<Label, BlockRef> labelToBlockRef) {
        final BlockRef ref = labelToBlockRef.get(target);
        if (ref == null) {
            throw new UnresolvedTargetException("Unresolved target label in bytecode: " + target);
        }
        return ref;
    }

    private static PinnedLocalSlot resolveLocalSlot(final BlockParseChunk chunk, final List<LocalVarScope> scopes,
            final List<PinnedLocalSlot> pinnedSlots, final int slotIdx, final TypeKind kind, final boolean isStore,
            final List<List<TypeAnnotationEntry>> slotTypeAnnotations, final MethodBody body) {
        final TypeKind loadable = kind.asLoadable();
        for (final PinnedLocalSlot s : chunk.localScopes) {
            if (s.physicalIndex() == slotIdx && s.typeKind().asLoadable() == loadable) {
                return s;
            }
        }
        if (isStore) {
            for (final LocalVarScope scope : scopes) {
                if (scope.slotIdx == slotIdx && scope.slot.typeKind().asLoadable() == loadable
                        && (scope.startBci == chunk.endBci || scope.startChunkIdx == chunk.chunkIndex + 1)) {
                    return scope.slot;
                }
            }
        }
        PinnedLocalSlot uniqueMatch = null;
        int matchCount = 0;
        for (final LocalVarScope scope : scopes) {
            if (scope.slotIdx == slotIdx && scope.slot.typeKind().asLoadable() == loadable) {
                uniqueMatch = scope.slot;
                matchCount++;
            }
        }
        if (matchCount == 1) {
            return uniqueMatch;
        }
        return getOrCreatePinnedSlot(pinnedSlots, slotIdx, kind,
                () -> createPinnedSlotWithAnnotations(slotIdx, Util.defaultTypeFor(kind), "var" + slotIdx,
                        slotTypeAnnotations),
                body);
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
        if (inst instanceof BranchInstruction) {
            return true;
        }
        final Opcode op = inst.opcode();
        return switch (op) {
            case RETURN, IRETURN, LRETURN, FRETURN, DRETURN, ARETURN, ATHROW, TABLESWITCH, LOOKUPSWITCH -> true;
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

    /// Validation and physical slot assignment result for a method body.
    private record SlotAssignment(Map<DynamicLocalSlot, PinnedLocalSlot> dynamicSlots, int nextFreeSlot) {
    }

    /// Assigns physical local variable indices to dynamic local slots in a method body,
    /// validating that all referenced local slots are registered on {@code body}.
    ///
    /// @param body the method body
    /// @return the pinned mapping for dynamic slots and the next available physical index
    /// @throws InvalidLocalSlotException if an unregistered local slot is referenced
    private static SlotAssignment assignPhysicalSlots(final MethodBody body) {
        final Set<LocalSlot> registered = body.localSlots();
        final Map<DynamicLocalSlot, PinnedLocalSlot> dynamicMap = new IdentityHashMap<>();
        int maxSlot = 0;

        // Compute highest physical slot occupied by pinned slots first
        for (final LocalSlot slot : registered) {
            if (slot instanceof PinnedLocalSlot p) {
                maxSlot = Math.max(maxSlot, p.physicalIndex() + p.slotSize());
            }
        }

        // Pin dynamic slots
        for (final LocalSlot slot : registered) {
            if (slot instanceof DynamicLocalSlot d) {
                dynamicMap.put(d, PinnedLocalSlot.pinned(maxSlot, d.type(), d.name()));
                maxSlot += d.slotSize();
            }
        }

        // Validate every local slot referenced in blocks and instructions
        final Set<Node> visited = Collections.newSetFromMap(new IdentityHashMap<>());
        for (final BasicBlock b : body.basicBlocks()) {
            for (final LocalSlot s : b.activeLocalSlots()) {
                requireRegisteredSlot(s, registered);
            }
            for (final LocalSlot s : b.localSlots().keySet()) {
                requireRegisteredSlot(s, registered);
            }
            for (final InstructionNode inst : b.instructions()) {
                validateSlotsInNode(inst, registered, visited);
            }
        }

        return new SlotAssignment(dynamicMap.isEmpty() ? Map.of() : dynamicMap, maxSlot);
    }

    private static int resolvePhysicalIndex(final LocalSlot slot,
            final Map<DynamicLocalSlot, PinnedLocalSlot> dynamicSlots) {
        return switch (slot) {
            case PinnedLocalSlot p -> p.physicalIndex();
            case DynamicLocalSlot d -> dynamicSlots.get(d).physicalIndex();
        };
    }

    private static void requireRegisteredSlot(final LocalSlot slot, final Set<LocalSlot> registered) {
        if (!registered.contains(slot)) {
            throw new InvalidLocalSlotException("Local slot is not registered in MethodBody: " + slot);
        }
    }

    private static void validateSlotsInNode(final Node node, final Set<LocalSlot> registered, final Set<Node> visited) {
        if (node == null || !visited.add(node)) {
            return;
        }
        switch (node) {
            case LoadInstructionNode li -> requireRegisteredSlot(li.slot(), registered);
            case StoreInstructionNode si -> {
                requireRegisteredSlot(si.slot(), registered);
                validateSlotsInNode(si.valueNode(), registered, visited);
            }
            case IncrementInstructionNode ii -> requireRegisteredSlot(ii.slot(), registered);
            case LocalSlotNode lsn -> requireRegisteredSlot(lsn.slot(), registered);
            case InitializedNode in -> {
                validateSlotsInNode(in.uninitializedNode(), registered, visited);
                validateSlotsInNode(in.initInvokeNode(), registered, visited);
            }
            case InstructionNode inst -> {
                for (final Node op : operandsOf(inst)) {
                    validateSlotsInNode(op, registered, visited);
                }
                if (inst instanceof BranchInstructionNode bi) {
                    for (final Node v : bi.targetArgs().values()) {
                        validateSlotsInNode(v, registered, visited);
                    }
                    for (final Node v : bi.elseArgs().values()) {
                        validateSlotsInNode(v, registered, visited);
                    }
                } else if (inst instanceof SwitchInstructionNode sw) {
                    for (final Node v : sw.defaultArgs().values()) {
                        validateSlotsInNode(v, registered, visited);
                    }
                    for (final SwitchCase sc : sw.cases()) {
                        for (final Node v : sc.targetArgs().values()) {
                            validateSlotsInNode(v, registered, visited);
                        }
                    }
                }
            }
            default -> {
            }
        }
    }

    private static List<Node> operandsOf(final InstructionNode node) {
        return switch (node) {
            case StoreInstructionNode si -> List.of(si.valueNode());
            case ArrayStoreInstructionNode as -> List.of(as.arrayNode(), as.indexNode(), as.valueNode());
            case FieldInstructionNode fi -> switch (fi.opcode()) {
                case GETFIELD -> List.of(fi.receiverNode());
                case PUTSTATIC -> List.of(fi.valueNode());
                case PUTFIELD -> List.of(fi.receiverNode(), fi.valueNode());
                default -> List.of();
            };
            case ReturnInstructionNode ri -> ri.returnValueNode() != null ? List.of(ri.returnValueNode()) : List.of();
            case GotoInstructionNode gi -> sortedArgValues(gi.targetArgs());
            case BranchInstructionNode bi -> bi.isTwoOperand()
                    ? List.of(bi.leftNode(), bi.rightNode())
                    : List.of(bi.leftNode());
            case SwitchInstructionNode sw -> List.of(sw.keyNode());
            case MonitorInstructionNode mi -> List.of(mi.objectNode());
            case ThrowInstructionNode ti -> List.of(ti.exceptionNode());
            case BinaryOperatorInstructionNode bo -> List.of(bo.leftNode(), bo.rightNode());
            case UnaryOperatorInstructionNode uo -> List.of(uo.operandNode());
            case ConvertInstructionNode ci -> List.of(ci.operandNode());
            case ArrayLoadInstructionNode al -> List.of(al.arrayNode(), al.indexNode());
            case ArrayLengthInstructionNode al -> List.of(al.arrayNode());
            case InvokeInstructionNode ii -> {
                if (ii.receiverNode() == null) {
                    yield ii.arguments();
                }
                final List<Node> ops = new ArrayList<>(1 + ii.arguments().size());
                ops.add(ii.receiverNode());
                ops.addAll(ii.arguments());
                yield ops;
            }
            case InvokeDynamicInstructionNode idi -> idi.arguments();
            case TypeCheckInstructionNode tc -> List.of(tc.targetNode());
            case NewArrayInstructionNode na -> List.of(na.lengthNode());
            case NewMultiArrayInstructionNode nma -> nma.dimensionNodes();
            default -> List.of();
        };
    }

    private static List<Node> sortedArgValues(final Map<StackSlot, Node> targetArgs) {
        if (targetArgs == null || targetArgs.isEmpty()) {
            return List.of();
        }
        final List<Map.Entry<StackSlot, Node>> entries = new ArrayList<>(targetArgs.entrySet());
        entries.sort(Comparator.comparingInt(e -> e.getKey().index()));
        final List<Node> values = new ArrayList<>(entries.size());
        for (final Map.Entry<StackSlot, Node> entry : entries) {
            values.add(entry.getValue());
        }
        return values;
    }

    /// Plans stack placement/spilling and emits a single [BasicBlock] into a [CodeBuilder].
    private static final class BlockEmitter {
        private final BasicBlock block;
        private final CodeBuilder cb;
        private final Map<DynamicLocalSlot, PinnedLocalSlot> dynamicSlots;
        private int nextTempSlot;
        private final Map<BlockRef, Label> blockLabels;
        private final BlockRef nextConsecutiveBlockRef;
        private final BasicBlock nextConsecutiveBlock;
        private final boolean retainLineNumbers;

        private final Set<Node> blockInstructions = Collections.newSetFromMap(new IdentityHashMap<>());
        private final Map<Node, Integer> useCounts = new IdentityHashMap<>();
        private final Set<Node> scannedSubtrees = Collections.newSetFromMap(new IdentityHashMap<>());
        private final Map<InvokeInstructionNode, InitializedNode> canonicalInitByInvoke = new IdentityHashMap<>();
        private final Map<InitializedNode, InitializedNode> canonicalInitAlias = new IdentityHashMap<>();
        private final Map<NewObjectInstructionNode, InvokeInstructionNode> initInvokeByNew = new IdentityHashMap<>();
        private final List<StackSlotNode> entryStackSlots;
        private final Set<Node> needsSpill = Collections.newSetFromMap(new IdentityHashMap<>());
        private final Map<Node, Integer> spillSlots = new IdentityHashMap<>();
        private final List<Node> fallthroughOutputs = new ArrayList<>();
        private final List<Node> liveStack = new ArrayList<>();

        BlockEmitter(final BasicBlock block, final CodeBuilder cb, final Map<DynamicLocalSlot, PinnedLocalSlot> dynamicSlots,
                final int baseTempSlot, final Map<BlockRef, Label> blockLabels,
                final BlockRef nextConsecutiveBlockRef, final BasicBlock nextConsecutiveBlock,
                final boolean retainLineNumbers) {
            this.block = block;
            this.cb = cb;
            this.dynamicSlots = dynamicSlots;
            this.nextTempSlot = baseTempSlot;
            this.blockLabels = blockLabels;
            this.nextConsecutiveBlockRef = nextConsecutiveBlockRef;
            this.nextConsecutiveBlock = nextConsecutiveBlock;
            this.retainLineNumbers = retainLineNumbers;

            final List<Map.Entry<StackSlot, StackSlotNode>> sortedEntry = new ArrayList<>(block.stackSlots().entrySet());
            sortedEntry.sort(Comparator.comparingInt(e -> e.getKey().index()));
            this.entryStackSlots = new ArrayList<>(sortedEntry.size());
            for (final Map.Entry<StackSlot, StackSlotNode> e : sortedEntry) {
                this.entryStackSlots.add(e.getValue());
            }
        }

        void emit() {
            scanBlock();
            planSpills();
            emitBlock();
        }

        private Node canonical(final Node n) {
            if (n instanceof InitializedNode in) {
                final InitializedNode alias = canonicalInitAlias.get(in);
                return alias != null ? alias : in;
            }
            return n;
        }

        private int useCount(final Node n) {
            return useCounts.getOrDefault(canonical(n), Integer.valueOf(0)).intValue();
        }

        private static boolean isPureConstant(final Node n) {
            return n instanceof ConstantNode || n instanceof ConstantInstructionNode;
        }

        private static boolean isValueProducing(final InstructionNode inst) {
            return !inst.isVoid() && !(inst instanceof GotoInstructionNode) && !(inst instanceof BranchInstructionNode)
                    && !(inst instanceof SwitchInstructionNode) && !(inst instanceof ReturnInstructionNode)
                    && !(inst instanceof ThrowInstructionNode);
        }

        private static boolean isTerminator(final InstructionNode inst) {
            return inst instanceof GotoInstructionNode || inst instanceof BranchInstructionNode
                    || inst instanceof SwitchInstructionNode || inst instanceof ReturnInstructionNode
                    || inst instanceof ThrowInstructionNode;
        }

        private void scanBlock() {
            for (final InstructionNode inst : block.instructions()) {
                blockInstructions.add(inst);
            }
            for (final InstructionNode inst : block.instructions()) {
                scanInstruction(inst);
            }

            // Account for fallthrough values expected by the consecutive block
            final InstructionNode term = block.terminator();
            final boolean fallsThrough = term == null || !isTerminator(term);
            if (fallsThrough && nextConsecutiveBlock != null && !nextConsecutiveBlock.stackSlots().isEmpty()) {
                final int needed = nextConsecutiveBlock.stackSlots().size();
                final List<Node> candidates = new ArrayList<>();
                for (final StackSlotNode ssn : entryStackSlots) {
                    if (useCount(ssn) == 0) {
                        candidates.add(ssn);
                    }
                }
                for (final InstructionNode inst : block.instructions()) {
                    if (isValueProducing(inst) && useCount(inst) == 0) {
                        candidates.add(inst);
                    } else if (inst instanceof InvokeInstructionNode ii && "<init>".equals(ii.name())) {
                        final InitializedNode canonInit = canonicalInitByInvoke.get(ii);
                        if (canonInit != null && useCount(canonInit) == 0) {
                            candidates.add(canonInit);
                        }
                    }
                }
                final int start = Math.max(0, candidates.size() - needed);
                for (int i = start; i < candidates.size(); i++) {
                    final Node out = candidates.get(i);
                    fallthroughOutputs.add(out);
                    useCounts.merge(out, 1, Integer::sum);
                }
            }
        }

        private void scanInstruction(final InstructionNode inst) {
            if (inst instanceof InvokeInstructionNode ii && "<init>".equals(ii.name())
                    && ii.receiverNode() instanceof NewObjectInstructionNode no
                    && blockInstructions.contains(no)) {
                initInvokeByNew.put(no, ii);
            }
            if (inst instanceof BranchInstructionNode bi) {
                if (bi.targetArgs().equals(bi.elseArgs())) {
                    for (final Node arg : sortedArgValues(bi.targetArgs())) {
                        countEdge(arg);
                    }
                } else {
                    for (final Node arg : sortedArgValues(bi.targetArgs())) {
                        countEdge(arg);
                        if (!isPureConstant(arg)) {
                            needsSpill.add(canonical(arg));
                        }
                    }
                    for (final Node arg : sortedArgValues(bi.elseArgs())) {
                        countEdge(arg);
                        if (!isPureConstant(arg)) {
                            needsSpill.add(canonical(arg));
                        }
                    }
                }
            } else if (inst instanceof SwitchInstructionNode sw) {
                if (allCasesShareArgs(sw)) {
                    for (final Node arg : sortedArgValues(sw.defaultArgs())) {
                        countEdge(arg);
                    }
                } else {
                    for (final Node arg : sortedArgValues(sw.defaultArgs())) {
                        countEdge(arg);
                        if (!isPureConstant(arg)) {
                            needsSpill.add(canonical(arg));
                        }
                    }
                    for (final SwitchCase sc : sw.cases()) {
                        for (final Node arg : sortedArgValues(sc.targetArgs())) {
                            countEdge(arg);
                            if (!isPureConstant(arg)) {
                                needsSpill.add(canonical(arg));
                            }
                        }
                    }
                }
            }
            for (final Node op : operandsOf(inst)) {
                countEdge(op);
            }
        }

        private void countEdge(final Node rawChild) {
            if (rawChild == null) {
                return;
            }
            if (rawChild instanceof InitializedNode in) {
                final InitializedNode canon = canonicalInitByInvoke.computeIfAbsent(in.initInvokeNode(), _ -> in);
                canonicalInitAlias.put(in, canon);
                useCounts.merge(canon, 1, Integer::sum);
                return;
            }
            useCounts.merge(rawChild, 1, Integer::sum);
            if (!blockInstructions.contains(rawChild) && scannedSubtrees.add(rawChild)
                    && rawChild instanceof InstructionNode childInst) {
                scanInstruction(childInst);
            }
        }

        private static boolean allCasesShareArgs(final SwitchInstructionNode sw) {
            final Map<StackSlot, Node> def = sw.defaultArgs();
            for (final SwitchCase sc : sw.cases()) {
                if (!def.equals(sc.targetArgs())) {
                    return false;
                }
            }
            return true;
        }

        private void planSpills() {
            // Any non-constant node used more than once must be spilled (unless handled inline via spill)
            for (final Map.Entry<Node, Integer> entry : useCounts.entrySet()) {
                final Node n = entry.getKey();
                if (entry.getValue().intValue() > 1 && (!isPureConstant(n) || blockInstructions.contains(n))) {
                    needsSpill.add(n);
                }
            }

            // Fixed-point simulation to detect stack order mismatches requiring spills
            boolean changed = true;
            while (changed) {
                changed = false;
                final List<Node> simStack = new ArrayList<>();
                boolean anyEntrySpilled = false;
                for (final StackSlotNode ssn : entryStackSlots) {
                    if (needsSpill.contains(ssn)) {
                        anyEntrySpilled = true;
                        break;
                    }
                }
                if (anyEntrySpilled) {
                    for (final StackSlotNode ssn : entryStackSlots) {
                        if (needsSpill.add(ssn)) {
                            changed = true;
                        }
                    }
                } else {
                    simStack.addAll(entryStackSlots);
                }

                for (final InstructionNode inst : block.instructions()) {
                    if (inst instanceof InvokeInstructionNode ii && "<init>".equals(ii.name())
                            && ii.receiverNode() instanceof NewObjectInstructionNode no) {
                        final InitializedNode canonInit = canonicalInitByInvoke.get(ii);
                        final boolean initHasUses = canonInit != null && useCount(canonInit) > 0;
                        final List<Node> evalOps = new ArrayList<>();
                        if (blockInstructions.contains(no)) {
                            collectEvalLeaves(no, simStack, evalOps);
                        }
                        for (final Node arg : ii.arguments()) {
                            collectEvalLeaves(arg, simStack, evalOps);
                        }
                        if (consumeFromSimStack(simStack, evalOps)) {
                            changed = true;
                        }
                        if (initHasUses && !needsSpill.contains(canonInit)) {
                            simStack.add(canonInit);
                        }
                        continue;
                    }

                    if (inst instanceof NewObjectInstructionNode no && initInvokeByNew.containsKey(no)) {
                        final InvokeInstructionNode initInvoke = initInvokeByNew.get(no);
                        final InitializedNode canonInit = canonicalInitByInvoke.get(initInvoke);
                        final boolean initHasUses = canonInit != null && useCount(canonInit) > 0;
                        if (initHasUses && !needsSpill.contains(canonInit)) {
                            simStack.add(canonInit);
                        }
                        simStack.add(no);
                        continue;
                    }

                    final List<Node> evalOps = new ArrayList<>();
                    if (inst instanceof BranchInstructionNode bi && bi.targetArgs().equals(bi.elseArgs())) {
                        for (final Node arg : sortedArgValues(bi.targetArgs())) {
                            collectEvalLeaves(arg, simStack, evalOps);
                        }
                    } else if (inst instanceof SwitchInstructionNode sw && allCasesShareArgs(sw)) {
                        for (final Node arg : sortedArgValues(sw.defaultArgs())) {
                            collectEvalLeaves(arg, simStack, evalOps);
                        }
                    }
                    for (final Node op : operandsOf(inst)) {
                        collectEvalLeaves(op, simStack, evalOps);
                    }
                    if (consumeFromSimStack(simStack, evalOps)) {
                        changed = true;
                    }

                    if (isValueProducing(inst) && useCount(inst) > 0 && !needsSpill.contains(inst)) {
                        simStack.add(inst);
                    }
                }

                // Fallthrough outputs must match the top of simStack in order
                if (!fallthroughOutputs.isEmpty()) {
                    if (consumeFromSimStack(simStack, fallthroughOutputs)) {
                        changed = true;
                    }
                }
            }
        }

        private void collectEvalLeaves(final Node rawNode, final List<Node> simStack, final List<Node> out) {
            final Node node = canonical(rawNode);
            if (node == null) {
                return;
            }
            if (needsSpill.contains(node) || indexOfIdentity(simStack, node) >= 0 || blockInstructions.contains(node)
                    || !(node instanceof InstructionNode childInst) || isPureConstant(node)) {
                out.add(node);
                return;
            }
            final List<Node> ops = operandsOf(childInst);
            if (ops.isEmpty()) {
                out.add(node);
                return;
            }
            for (final Node op : ops) {
                collectEvalLeaves(op, simStack, out);
            }
        }

        private boolean consumeFromSimStack(final List<Node> simStack, final List<Node> evalOps) {
            boolean changed = false;
            int firstNotOnStack = 0;
            while (firstNotOnStack < evalOps.size()
                    && indexOfIdentity(simStack, evalOps.get(firstNotOnStack)) >= 0) {
                firstNotOnStack++;
            }
            // Any operand after a non-stack operand cannot stay on stack
            for (int j = firstNotOnStack + 1; j < evalOps.size(); j++) {
                final Node op = evalOps.get(j);
                if (indexOfIdentity(simStack, op) >= 0 && needsSpill.add(op)) {
                    changed = true;
                }
            }
            if (firstNotOnStack == 0) {
                return changed;
            }
            boolean matchesTop = simStack.size() >= firstNotOnStack;
            if (matchesTop) {
                final int base = simStack.size() - firstNotOnStack;
                for (int i = 0; i < firstNotOnStack; i++) {
                    if (simStack.get(base + i) != evalOps.get(i)) {
                        matchesTop = false;
                        break;
                    }
                }
            }
            if (matchesTop) {
                for (int i = 0; i < firstNotOnStack; i++) {
                    simStack.removeLast();
                }
            } else {
                for (int i = 0; i < firstNotOnStack; i++) {
                    if (needsSpill.add(evalOps.get(i))) {
                        changed = true;
                    }
                }
            }
            return changed;
        }

        private static int indexOfIdentity(final List<Node> list, final Node target) {
            for (int i = 0; i < list.size(); i++) {
                if (list.get(i) == target) {
                    return i;
                }
            }
            return -1;
        }

        private int spillSlotFor(final Node node) {
            final Node canon = canonical(node);
            final Integer existing = spillSlots.get(canon);
            if (existing != null) {
                return existing.intValue();
            }
            final int slot = nextTempSlot;
            nextTempSlot += Math.max(1, canon.type().slotSize());
            spillSlots.put(canon, Integer.valueOf(slot));
            return slot;
        }

        private void emitBlock() {
            boolean anyEntrySpilled = false;
            for (final StackSlotNode ssn : entryStackSlots) {
                if (needsSpill.contains(ssn)) {
                    anyEntrySpilled = true;
                    break;
                }
            }
            if (anyEntrySpilled) {
                for (int i = entryStackSlots.size() - 1; i >= 0; i--) {
                    final StackSlotNode ssn = entryStackSlots.get(i);
                    cb.storeLocal(ssn.typeKind(), spillSlotFor(ssn));
                }
            } else {
                liveStack.addAll(entryStackSlots);
            }

            for (final InstructionNode inst : block.instructions()) {
                if (retainLineNumbers && inst.location().startLineNumber() > 0) {
                    cb.lineNumber(inst.location().startLineNumber());
                }
                emitTopInstruction(inst);
            }

            // Ensure fallthrough stack outputs are on the JVM stack in order
            if (!fallthroughOutputs.isEmpty()) {
                emitOperands(fallthroughOutputs);
            }
        }

        private void emitTopInstruction(final InstructionNode node) {
            switch (node) {
                case StoreInstructionNode si -> {
                    emitOperand(si.valueNode());
                    final int slot = resolvePhysicalIndex(si.slot(), dynamicSlots);
                    cb.storeLocal(si.slot().typeKind(), slot);
                }
                case ArrayStoreInstructionNode as -> {
                    emitOperands(List.of(as.arrayNode(), as.indexNode(), as.valueNode()));
                    emitArrayStore(as.opcode(), cb);
                }
                case IncrementInstructionNode ii -> {
                    final int slot = resolvePhysicalIndex(ii.slot(), dynamicSlots);
                    cb.iinc(slot, ii.increment());
                }
                case FieldInstructionNode fi when fi.opcode() == Opcode.PUTFIELD || fi.opcode() == Opcode.PUTSTATIC -> {
                    if (fi.opcode() == Opcode.PUTFIELD) {
                        emitOperands(List.of(fi.receiverNode(), fi.valueNode()));
                    } else {
                        emitOperand(fi.valueNode());
                    }
                    cb.fieldAccess(fi.opcode(), fi.owner(), fi.name(), fi.fieldType().classDesc());
                }
                case ReturnInstructionNode ri -> {
                    if (ri.returnValueNode() != null) {
                        emitOperand(ri.returnValueNode());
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
                    emitOperands(sortedArgValues(gi.targetArgs()));
                    final Label targetLbl = requireLabel(gi.targetBlock());
                    if (gi.targetBlock() != nextConsecutiveBlockRef) {
                        cb.goto_(targetLbl);
                    }
                }
                case BranchInstructionNode bi -> {
                    final Label targetLbl = requireLabel(bi.targetBlock());
                    final Label elseLbl = bi.elseBlock() != null ? requireLabel(bi.elseBlock()) : null;
                    if (bi.targetArgs().equals(bi.elseArgs())) {
                        final List<Node> ops = new ArrayList<>(bi.targetArgs().size() + 2);
                        ops.addAll(sortedArgValues(bi.targetArgs()));
                        ops.add(bi.leftNode());
                        if (bi.isTwoOperand()) {
                            ops.add(bi.rightNode());
                        }
                        emitOperands(ops);
                        cb.branch(bi.opcode(), targetLbl);
                        if (bi.elseBlock() != null && bi.elseBlock() != nextConsecutiveBlockRef) {
                            cb.goto_(elseLbl);
                        }
                    } else {
                        final Label trueTrampoline = cb.newLabel();
                        emitBranchOperands(bi);
                        cb.branch(bi.opcode(), trueTrampoline);
                        emitTargetArgs(bi.elseArgs());
                        final Label falseDest = elseLbl != null
                                ? elseLbl
                                : (nextConsecutiveBlockRef != null ? blockLabels.get(nextConsecutiveBlockRef) : null);
                        if (falseDest != null) {
                            cb.goto_(falseDest);
                        }
                        cb.labelBinding(trueTrampoline);
                        emitTargetArgs(bi.targetArgs());
                        cb.goto_(targetLbl);
                    }
                }
                case SwitchInstructionNode sw -> {
                    final Label defLbl = requireLabel(sw.defaultBlock());
                    final boolean sharedArgs = allCasesShareArgs(sw);
                    if (sharedArgs) {
                        final List<Node> ops = new ArrayList<>(sw.defaultArgs().size() + 1);
                        ops.addAll(sortedArgValues(sw.defaultArgs()));
                        ops.add(sw.keyNode());
                        emitOperands(ops);
                        final List<java.lang.classfile.instruction.SwitchCase> classfileCases = new ArrayList<>(
                                sw.cases().size());
                        for (final SwitchCase sc : sw.cases()) {
                            classfileCases.add(java.lang.classfile.instruction.SwitchCase.of(sc.caseValue(),
                                    requireLabel(sc.targetBlock())));
                        }
                        emitSwitchOpcode(sw, defLbl, classfileCases);
                    } else {
                        emitOperand(sw.keyNode());
                        final Label defTrampoline = sw.defaultArgs().isEmpty() ? defLbl : cb.newLabel();
                        final List<java.lang.classfile.instruction.SwitchCase> classfileCases = new ArrayList<>(
                                sw.cases().size());
                        final List<Map.Entry<Label, SwitchCase>> caseTrampolines = new ArrayList<>();
                        for (final SwitchCase sc : sw.cases()) {
                            final Label realCaseLbl = requireLabel(sc.targetBlock());
                            if (sc.targetArgs().isEmpty()) {
                                classfileCases.add(java.lang.classfile.instruction.SwitchCase.of(sc.caseValue(), realCaseLbl));
                            } else {
                                final Label tramp = cb.newLabel();
                                classfileCases.add(java.lang.classfile.instruction.SwitchCase.of(sc.caseValue(), tramp));
                                caseTrampolines.add(Map.entry(tramp, sc));
                            }
                        }
                        emitSwitchOpcode(sw, defTrampoline, classfileCases);
                        if (!sw.defaultArgs().isEmpty()) {
                            cb.labelBinding(defTrampoline);
                            emitTargetArgs(sw.defaultArgs());
                            cb.goto_(defLbl);
                        }
                        for (final Map.Entry<Label, SwitchCase> entry : caseTrampolines) {
                            cb.labelBinding(entry.getKey());
                            emitTargetArgs(entry.getValue().targetArgs());
                            cb.goto_(requireLabel(entry.getValue().targetBlock()));
                        }
                    }
                }
                case MonitorInstructionNode mi -> {
                    emitOperand(mi.objectNode());
                    if (mi.opcode() == Opcode.MONITORENTER) {
                        cb.monitorenter();
                    } else {
                        cb.monitorexit();
                    }
                }
                case NopInstructionNode _ -> cb.nop();
                case ThrowInstructionNode ti -> {
                    emitOperand(ti.exceptionNode());
                    cb.athrow();
                }
                case InvokeInstructionNode ii when "<init>".equals(ii.name())
                        && ii.receiverNode() instanceof NewObjectInstructionNode no -> {
                    final InitializedNode canonInit = canonicalInitByInvoke.get(ii);
                    final boolean initHasUses = canonInit != null && useCount(canonInit) > 0;
                    if (blockInstructions.contains(no)) {
                        final List<Node> ops = new ArrayList<>(1 + ii.arguments().size());
                        ops.add(no);
                        ops.addAll(ii.arguments());
                        emitOperands(ops);
                    } else {
                        cb.new_(no.classDesc());
                        if (initHasUses) {
                            cb.dup();
                            liveStack.add(canonInit);
                        }
                        emitOperands(ii.arguments());
                    }
                    cb.invoke(ii.opcode(), ii.owner(), ii.name(), ii.methodType().toMethodTypeDesc(), ii.isInterface());
                    if (initHasUses && needsSpill.contains(canonInit)) {
                        if (!liveStack.isEmpty() && liveStack.getLast() == canonInit) {
                            liveStack.removeLast();
                        }
                        cb.storeLocal(TypeKind.REFERENCE, spillSlotFor(canonInit));
                    }
                }
                case NewObjectInstructionNode no when initInvokeByNew.containsKey(no) -> {
                    final InvokeInstructionNode initInvoke = initInvokeByNew.get(no);
                    final InitializedNode canonInit = canonicalInitByInvoke.get(initInvoke);
                    final boolean initHasUses = canonInit != null && useCount(canonInit) > 0;
                    cb.new_(no.classDesc());
                    if (initHasUses) {
                        cb.dup();
                        liveStack.add(canonInit);
                    }
                    liveStack.add(no);
                }
                default -> {
                    emitNodeOperation(node);
                    if (isValueProducing(node)) {
                        if (useCount(node) == 0) {
                            if (node.type().slotSize() == 2) {
                                cb.pop2();
                            } else {
                                cb.pop();
                            }
                        } else if (needsSpill.contains(node)) {
                            cb.storeLocal(node.typeKind(), spillSlotFor(node));
                        } else {
                            liveStack.add(node);
                        }
                    }
                }
            }
        }

        private void emitBranchOperands(final BranchInstructionNode bi) {
            if (bi.isTwoOperand()) {
                emitOperands(List.of(bi.leftNode(), bi.rightNode()));
            } else {
                emitOperand(bi.leftNode());
            }
        }

        private void emitOperands(final List<Node> ops) {
            if (ops.isEmpty()) {
                return;
            }
            int stackMatch = 0;
            if (!liveStack.isEmpty()) {
                final int maxMatch = Math.min(ops.size(), liveStack.size());
                for (int len = maxMatch; len >= 1; len--) {
                    boolean ok = true;
                    final int base = liveStack.size() - len;
                    for (int i = 0; i < len; i++) {
                        final Node op = canonical(ops.get(i));
                        if (spillSlots.containsKey(op) || liveStack.get(base + i) != op) {
                            ok = false;
                            break;
                        }
                    }
                    if (ok) {
                        stackMatch = len;
                        break;
                    }
                }
                for (int i = 0; i < stackMatch; i++) {
                    liveStack.removeLast();
                }
            }
            for (int i = stackMatch; i < ops.size(); i++) {
                emitOperand(ops.get(i));
            }
        }

        private void emitSwitchOpcode(final SwitchInstructionNode sw, final Label defLbl,
                final List<java.lang.classfile.instruction.SwitchCase> classfileCases) {
            if (sw instanceof TableSwitchInstructionNode tsi) {
                cb.tableswitch(tsi.lowValue(), tsi.highValue(), defLbl, classfileCases);
            } else {
                cb.lookupswitch(defLbl, classfileCases);
            }
        }

        private Label requireLabel(final BlockRef target) {
            final Label lbl = blockLabels.get(target);
            if (lbl == null) {
                throw new UnresolvedTargetException("Unresolved target block reference: " + target);
            }
            return lbl;
        }

        private void emitTargetArgs(final Map<StackSlot, Node> targetArgs) {
            emitOperands(sortedArgValues(targetArgs));
        }

        private void emitOperand(final Node rawExpr) {
            if (rawExpr == null) {
                return;
            }
            final Node expr = canonical(rawExpr);
            final Integer spill = spillSlots.get(expr);
            if (spill != null) {
                cb.loadLocal(expr.typeKind(), spill.intValue());
                return;
            }
            if (!liveStack.isEmpty() && liveStack.getLast() == expr) {
                liveStack.removeLast();
                return;
            }
            if (expr instanceof StackSlotNode) {
                return;
            }
            emitNodeOperation(expr);
            if (needsSpill.contains(expr)) {
                if (expr.type().slotSize() == 2) {
                    cb.dup2();
                } else {
                    cb.dup();
                }
                cb.storeLocal(expr.typeKind(), spillSlotFor(expr));
            }
        }

        private void emitNodeOperation(final Node expr) {
            switch (expr) {
                case LocalSlotNode lsn -> {
                    final int slot = resolvePhysicalIndex(lsn.slot(), dynamicSlots);
                    cb.loadLocal(lsn.slot().typeKind(), slot);
                }
                case LoadInstructionNode li -> {
                    final int slot = resolvePhysicalIndex(li.slot(), dynamicSlots);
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
                        default -> throw new IllegalArgumentException("Unsupported constant value: " + cn.value());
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
                    emitOperands(List.of(bo.leftNode(), bo.rightNode()));
                    emitBinaryOp(bo.opcode(), cb);
                }
                case UnaryOperatorInstructionNode uo -> {
                    emitOperand(uo.operandNode());
                    emitUnaryOp(uo.opcode(), cb);
                }
                case ConvertInstructionNode ci -> {
                    emitOperand(ci.operandNode());
                    cb.conversion(ci.fromType(), ci.toType());
                }
                case ArrayLoadInstructionNode al -> {
                    emitOperands(List.of(al.arrayNode(), al.indexNode()));
                    cb.arrayLoad(al.typeKind());
                }
                case ArrayLengthInstructionNode al -> {
                    emitOperand(al.arrayNode());
                    cb.arraylength();
                }
                case FieldInstructionNode fi -> {
                    if (fi.opcode() == Opcode.GETFIELD) {
                        emitOperand(fi.receiverNode());
                    }
                    cb.fieldAccess(fi.opcode(), fi.owner(), fi.name(), fi.fieldType().classDesc());
                }
                case InvokeInstructionNode ii -> {
                    if (ii.receiverNode() != null) {
                        final List<Node> ops = new ArrayList<>(1 + ii.arguments().size());
                        ops.add(ii.receiverNode());
                        ops.addAll(ii.arguments());
                        emitOperands(ops);
                    } else {
                        emitOperands(ii.arguments());
                    }
                    cb.invoke(ii.opcode(), ii.owner(), ii.name(), ii.methodType().toMethodTypeDesc(), ii.isInterface());
                }
                case InvokeDynamicInstructionNode idi -> {
                    emitOperands(idi.arguments());
                    cb.invokedynamic(DynamicCallSiteDesc.of(idi.bootstrapMethod(), idi.name(),
                            idi.methodType().toMethodTypeDesc(), idi.bootstrapArgs().toArray(ConstantDesc[]::new)));
                }
                case TypeCheckInstructionNode tc -> {
                    emitOperand(tc.targetNode());
                    if (tc.isInstanceOf()) {
                        cb.instanceOf(tc.targetClass());
                    } else {
                        cb.checkcast(tc.targetClass());
                    }
                }
                case NewObjectInstructionNode no -> cb.new_(no.classDesc());
                case NewArrayInstructionNode na -> {
                    emitOperand(na.lengthNode());
                    if (na.opcode() == Opcode.NEWARRAY) {
                        cb.newarray(na.componentType().typeKind());
                    } else {
                        cb.anewarray(na.componentType().classDesc());
                    }
                }
                case NewMultiArrayInstructionNode nma -> {
                    emitOperands(nma.dimensionNodes());
                    cb.multianewarray(nma.arrayDesc(), nma.dimensions());
                }
                default -> {
                }
            }
        }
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
            final TypeKind kind, final Supplier<PinnedLocalSlot> supplier, final MethodBody body) {
        final PinnedLocalSlot existing = Util.getAt(pinnedSlots, slotIdx);
        if (existing != null && existing.typeKind().asLoadable() == kind.asLoadable()) {
            return existing;
        }
        final PinnedLocalSlot created = supplier.get();
        if (existing == null) {
            Util.setAt(pinnedSlots, slotIdx, created);
        }
        body.registerSlot(created);
        return created;
    }

    private record LocalVarScope(PinnedLocalSlot slot, int slotIdx, int startBci, int endBci,
            int startChunkIdx, int endChunkIdx) {
    }

    /// Internal structure representing a partitioned slice of classfile code elements corresponding to a basic block.
    private static final class BlockParseChunk {
        /// The basic block builder for this chunk.
        final BasicBlock.Builder builder;

        /// The index of this chunk in the partitioned chunk list.
        final int chunkIndex;

        /// The labels associated with the start of this chunk.
        final List<Label> labels = new ArrayList<>();

        /// The code elements contained within this chunk.
        final List<CodeElement> elements = new ArrayList<>();

        /// Local variable slots whose scope covers this chunk.
        final List<PinnedLocalSlot> localScopes = new ArrayList<>();

        /// Whether this chunk contains at least one bytecode instruction.
        boolean hasInstruction;

        /// The minimum bytecode index (BCI) belonging to this chunk.
        int startBci;

        /// The maximum bytecode index (BCI) belonging to this chunk.
        int endBci;

        /// Constructs a new parse chunk with the given block builder, initial BCI, and chunk index.
        ///
        /// @param builder the block builder
        /// @param initialBci the initial bytecode index
        /// @param chunkIndex the chunk index
        BlockParseChunk(final BasicBlock.Builder builder, final int initialBci, final int chunkIndex) {
            this.builder = builder;
            this.startBci = initialBci;
            this.endBci = initialBci;
            this.chunkIndex = chunkIndex;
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
