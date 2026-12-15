package io.smallrye.simple_ir.type;

import static java.lang.constant.ConstantDescs.*;

import java.lang.classfile.Annotation;
import java.lang.classfile.Label;
import java.lang.classfile.Signature;
import java.lang.classfile.TypeAnnotation;
import java.lang.classfile.TypeKind;
import java.lang.classfile.attribute.StackMapFrameInfo.ObjectVerificationTypeInfo;
import java.lang.classfile.attribute.StackMapFrameInfo.SimpleVerificationTypeInfo;
import java.lang.classfile.attribute.StackMapFrameInfo.UninitializedVerificationTypeInfo;
import java.lang.classfile.attribute.StackMapFrameInfo.VerificationTypeInfo;
import java.lang.constant.ClassDesc;
import java.lang.invoke.ConstantBootstraps;
import java.lang.invoke.MethodHandles;
import java.lang.invoke.VarHandle;
import java.lang.reflect.Modifier;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Objects;
import java.util.function.Function;

import io.smallrye.common.constraint.Assert;
import io.smallrye.simple_ir.impl.Util;
import io.smallrye.simple_ir.node.Node;

/// Represents a Java type, encompassing primitives, reference types, parameterized types,
/// type variables, arrays, intersection types, type annotations, and JVM bytecode verification states
/// ({@code null}, {@code top}, {@code uninitialized}, {@code uninitializedThis}).
///
/// All {@code JavaType} instances are immutable and thread-safe, and may be freely shared across threads.
public abstract sealed class JavaType {

    private static final VarHandle ARRAY_TYPE_VH = ConstantBootstraps.fieldVarHandle(
            MethodHandles.lookup(), "arrayType", VarHandle.class, JavaType.class, JavaType.Array.class);

    private final List<Annotation> visible;
    private final List<Annotation> invisible;
    @SuppressWarnings("unused")
    private volatile JavaType.Array arrayType;
    private volatile ClassDesc classDesc;
    private volatile VerificationTypeInfo verificationType;

    JavaType(final List<Annotation> visible, final List<Annotation> invisible) {
        this.visible = Assert.checkNotNullParam("visible", visible);
        this.invisible = Assert.checkNotNullParam("invisible", invisible);
    }

    // =========================================================================
    // Factory methods
    // =========================================================================

    /// {@return a Java type corresponding to the given class descriptor}
    ///
    /// @param desc the class descriptor (must not be {@code null})
    public static JavaType of(final ClassDesc desc) {
        Assert.checkNotNullParam("desc", desc);
        if (desc.isPrimitive()) {
            return ofPrimitive(desc);
        } else if (desc.isArray()) {
            int dims = 0;
            ClassDesc cur = desc;
            while (cur.isArray()) {
                dims++;
                cur = cur.componentType();
            }
            return of(cur).arrayType(dims);
        }
        return switch (desc.descriptorString()) {
            case "Ljava/lang/Object;" -> JavaTypes.JT_OBJECT;
            case "Ljava/lang/String;" -> JavaTypes.JT_STRING;
            case "Ljava/lang/Class;" -> JavaTypes.JT_CLASS;
            case "Ljava/lang/Throwable;" -> JavaTypes.JT_THROWABLE;
            case "Ljava/lang/Exception;" -> JavaTypes.JT_EXCEPTION;
            default -> ofClass(desc);
        };
    }

    /// {@return a Java type corresponding to the given Java {@link Class} object}
    ///
    /// @param clazz the class object (must not be {@code null})
    /// @throws IllegalArgumentException if {@code clazz} has no nominal class descriptor (such as a hidden class)
    public static JavaType of(final Class<?> clazz) {
        Assert.checkNotNullParam("clazz", clazz);
        if (clazz.isPrimitive()) {
            return ofPrimitive(clazz.describeConstable().orElseThrow());
        } else if (clazz.isArray()) {
            return of(clazz.getComponentType()).arrayType();
        } else if (clazz.isMemberClass() && !Modifier.isStatic(clazz.getModifiers())) {
            final JavaType enclosing = of(clazz.getEnclosingClass());
            if (enclosing instanceof JavaType.ClassType ct) {
                return ofInnerClass(ct, clazz.getSimpleName());
            }
            return of(clazz.describeConstable()
                    .orElseThrow(() -> new IllegalArgumentException("Class has no nominal descriptor: " + clazz)));
        } else {
            return of(clazz.describeConstable()
                    .orElseThrow(() -> new IllegalArgumentException("Class has no nominal descriptor: " + clazz)));
        }
    }

    /// {@return a root (top-level or static member) class type with no type arguments}
    ///
    /// @param desc the class descriptor (must not be {@code null} and must represent a class or interface)
    public static JavaType.RootClass ofClass(final ClassDesc desc) {
        Assert.checkNotNullParam("desc", desc);
        if (desc.isPrimitive() || desc.isArray()) {
            throw new IllegalArgumentException("Not a class or interface type: " + desc.displayName());
        }
        return switch (desc.descriptorString()) {
            case "Ljava/lang/Object;" -> JavaTypes.JT_OBJECT;
            case "Ljava/lang/String;" -> JavaTypes.JT_STRING;
            case "Ljava/lang/Class;" -> JavaTypes.JT_CLASS;
            case "Ljava/lang/Throwable;" -> JavaTypes.JT_THROWABLE;
            case "Ljava/lang/Exception;" -> JavaTypes.JT_EXCEPTION;
            default -> new RootClass(desc, List.of(), List.of(), List.of());
        };
    }

    /// {@return an inner member class type with no type arguments}
    ///
    /// @param enclosing the enclosing class type (must not be {@code null})
    /// @param simpleName the simple name of the inner class (must not be {@code null})
    public static JavaType.InnerClass ofInnerClass(final JavaType.ClassType enclosing, final String simpleName) {
        Assert.checkNotNullParam("enclosing", enclosing);
        Assert.checkNotNullParam("simpleName", simpleName);
        return new InnerClass(enclosing, simpleName, List.of(), List.of(), List.of());
    }

    /// {@return a primitive or void Java type for the given descriptor}
    ///
    /// @param desc the primitive descriptor (must not be {@code null})
    public static JavaType.Primitive ofPrimitive(final ClassDesc desc) {
        Assert.checkNotNullParam("desc", desc);
        return switch (desc.descriptorString()) {
            case "I" -> JavaTypes.JT_INT;
            case "J" -> JavaTypes.JT_LONG;
            case "F" -> JavaTypes.JT_FLOAT;
            case "D" -> JavaTypes.JT_DOUBLE;
            case "Z" -> JavaTypes.JT_BOOLEAN;
            case "C" -> JavaTypes.JT_CHAR;
            case "B" -> JavaTypes.JT_BYTE;
            case "S" -> JavaTypes.JT_SHORT;
            case "V" -> JavaTypes.JT_VOID;
            default -> throw new IllegalArgumentException("Not a primitive descriptor: " + desc.displayName());
        };
    }

    /// {@return an array type of the given component type}
    ///
    /// @param componentType the component type (must not be {@code null})
    public static JavaType.Array ofArray(final JavaType componentType) {
        Assert.checkNotNullParam("componentType", componentType);
        return componentType.arrayType();
    }

    /// {@return an array type of the given component type with the specified dimensions}
    ///
    /// @param componentType the component type (must not be {@code null})
    /// @param dimensions the number of dimensions (must be positive)
    public static JavaType.Array ofArray(final JavaType componentType, final int dimensions) {
        Assert.checkNotNullParam("componentType", componentType);
        return componentType.arrayType(dimensions);
    }

    /// {@return a type variable with the given name and upper bounds}
    ///
    /// @param name the type variable name (must not be {@code null})
    /// @param bounds the upper bounds (must not be {@code null})
    public static JavaType.TypeVariable ofTypeVariable(final String name, final JavaType.Reference... bounds) {
        Assert.checkNotNullParam("name", name);
        Assert.checkNotNullParam("bounds", bounds);
        return ofTypeVariable(name, List.of(bounds));
    }

    /// {@return a type variable with the given name and upper bounds}
    ///
    /// @param name the type variable name (must not be {@code null})
    /// @param bounds the upper bounds (must not be {@code null})
    public static JavaType.TypeVariable ofTypeVariable(final String name, final List<? extends JavaType.Reference> bounds) {
        Assert.checkNotNullParam("name", name);
        Assert.checkNotNullParam("bounds", bounds);
        return new TypeVariable(name, List.copyOf(bounds), List.of(), List.of());
    }

    /// {@return an intersection type of the given bounds}
    ///
    /// @param bounds the bounds (must not be {@code null} and must contain at least 2 types)
    public static JavaType.Intersection ofIntersection(final JavaType.Reference... bounds) {
        Assert.checkNotNullParam("bounds", bounds);
        return ofIntersection(List.of(bounds));
    }

    /// {@return an intersection type of the given bounds}
    ///
    /// @param bounds the bounds (must not be {@code null} and must contain at least 2 types)
    public static JavaType.Intersection ofIntersection(final List<? extends JavaType.Reference> bounds) {
        Assert.checkNotNullParam("bounds", bounds);
        if (bounds.size() < 2) {
            throw new IllegalArgumentException("Intersection types require at least 2 bounds, got " + bounds.size());
        }
        return new Intersection(List.copyOf(bounds), List.of(), List.of());
    }

    /// {@return the verifier {@code null} type}
    public static JavaType.Null ofNull() {
        return JavaTypes.JT_NULL;
    }

    /// {@return the verifier {@code top} type}
    public static JavaType.Top ofTop() {
        return JavaTypes.JT_TOP;
    }

    /// {@return an uninitialized reference type allocated by the given target node}
    ///
    /// @param classDesc the class descriptor of the type being instantiated (must not be {@code null})
    /// @param targetNode the node that instantiated the object (may be {@code null})
    /// @param label the bytecode label of the allocation instruction (may be {@code null})
    public static JavaType.Uninitialized ofUninitialized(final ClassDesc classDesc, final Node targetNode, final Label label) {
        Assert.checkNotNullParam("classDesc", classDesc);
        return new Uninitialized(classDesc, targetNode, label);
    }

    /// {@return an uninitialized {@code this} receiver type in a constructor}
    ///
    /// @param classDesc the class descriptor of the enclosing constructor class (must not be {@code null})
    public static JavaType.UninitializedThis ofUninitializedThis(final ClassDesc classDesc) {
        Assert.checkNotNullParam("classDesc", classDesc);
        return new UninitializedThis(classDesc);
    }

    /// Parses a generic class or field signature string into a [JavaType].
    ///
    /// @param signatureString the signature string (must not be {@code null})
    /// @return the parsed Java type
    public static JavaType parse(final String signatureString) {
        Assert.checkNotNullParam("signatureString", signatureString);
        return fromSignature(Signature.parseFrom(signatureString));
    }

    /// Converts a [Signature] from the classfile API into a [JavaType].
    ///
    /// @param sig the signature (must not be {@code null})
    /// @return the corresponding Java type
    public static JavaType fromSignature(final Signature sig) {
        Assert.checkNotNullParam("sig", sig);
        return switch (sig) {
            case Signature.BaseTypeSig base -> ofPrimitive(ClassDesc.ofDescriptor(String.valueOf(base.baseType())));
            case Signature.ArrayTypeSig arr -> fromSignature(arr.componentSignature()).arrayType();
            case Signature.TypeVarSig tv -> ofTypeVariable(tv.identifier());
            case Signature.ClassTypeSig cls -> {
                final List<TypeArgument> args = cls.typeArgs().stream()
                        .map(TypeArgument::fromSignature)
                        .toList();
                if (cls.outerType().isPresent()) {
                    final JavaType outer = fromSignature(cls.outerType().get());
                    if (outer instanceof JavaType.ClassType outerClass) {
                        yield ofInnerClass(outerClass, cls.className()).withArguments(args);
                    }
                }
                yield ofClass(cls.classDesc()).withArguments(args);
            }
        };
    }

    // =========================================================================
    // Core Query Methods
    // =========================================================================

    /// {@return the computational [TypeKind] for this type}
    public abstract TypeKind typeKind();

    /// {@return the raw class descriptor of this Java type}
    public ClassDesc classDesc() {
        final ClassDesc desc = this.classDesc;
        if (desc != null) {
            return desc;
        }
        return this.classDesc = computeClassDesc();
    }

    /// Computes the raw class descriptor for this type.
    ///
    /// @return the computed class descriptor
    protected abstract ClassDesc computeClassDesc();

    /// {@return the standard JVM field descriptor string for this type}
    public String descriptorString() {
        return classDesc().descriptorString();
    }

    /// {@return the JVM generic signature attribute string for this type}
    public String signatureString() {
        return appendGenericSignature(new StringBuilder()).toString();
    }

    /// {@return {@code true} if this type requires a JVM generic signature attribute (such as parameterized classes or type variables)}
    public boolean hasGenericSignature() {
        return false;
    }

    /// Appends the generic signature fragment for this type to the given string builder.
    ///
    /// @param b the string builder (must not be {@code null})
    /// @return the string builder
    public abstract StringBuilder appendGenericSignature(StringBuilder b);

    /// {@return {@code true} if this is a primitive type (including {@code void}), or {@code false} otherwise}
    public boolean isPrimitive() {
        return false;
    }

    /// {@return {@code true} if this is the {@code void} type, or {@code false} otherwise}
    public boolean isVoid() {
        return false;
    }

    /// {@return {@code true} if this is a reference type, or {@code false} otherwise}
    public boolean isReference() {
        return false;
    }

    /// {@return {@code true} if this type is a class or interface type, or {@code false} otherwise}
    public boolean isClass() {
        return false;
    }

    /// {@return {@code true} if this is an array type, or {@code false} otherwise}
    public boolean isArray() {
        return false;
    }

    /// {@return {@code true} if this is the verifier {@code null} type, or {@code false} otherwise}
    public boolean isNull() {
        return false;
    }

    /// {@return {@code true} if this is the verifier {@code top} type, or {@code false} otherwise}
    public boolean isTop() {
        return false;
    }

    /// {@return {@code true} if this is an uninitialized object reference type, or {@code false} otherwise}
    public boolean isUninitialized() {
        return false;
    }

    /// {@return {@code true} if this is an uninitialized {@code this} receiver type, or {@code false} otherwise}
    public boolean isUninitializedThis() {
        return false;
    }

    /// {@return the number of local variable slots consumed by this type (0 for void, 2 for long/double, 1 otherwise)}
    public int slotSize() {
        return typeKind().slotSize();
    }

    /// {@return the runtime-visible type annotations on this type}
    public List<Annotation> visibleAnnotations() {
        return visible;
    }

    /// {@return the runtime-invisible type annotations on this type}
    public List<Annotation> invisibleAnnotations() {
        return invisible;
    }

    /// {@return a copy of this type with the specified annotations}
    ///
    /// @param visible runtime-visible type annotations (must not be {@code null})
    /// @param invisible runtime-invisible type annotations (must not be {@code null})
    public abstract JavaType withAnnotations(List<Annotation> visible, List<Annotation> invisible);

    /// {@return a copy of this type with an added runtime-visible type annotation}
    ///
    /// @param annotation the annotation to add (must not be {@code null})
    public JavaType withVisibleAnnotation(final Annotation annotation) {
        Assert.checkNotNullParam("annotation", annotation);
        final List<Annotation> newVis = new ArrayList<>(visible.size() + 1);
        newVis.addAll(visible);
        newVis.add(annotation);
        return withAnnotations(List.copyOf(newVis), invisible);
    }

    /// {@return a copy of this type with an added runtime-invisible type annotation}
    ///
    /// @param annotation the annotation to add (must not be {@code null})
    public JavaType withInvisibleAnnotation(final Annotation annotation) {
        Assert.checkNotNullParam("annotation", annotation);
        final List<Annotation> newInvis = new ArrayList<>(invisible.size() + 1);
        newInvis.addAll(invisible);
        newInvis.add(annotation);
        return withAnnotations(visible, List.copyOf(newInvis));
    }

    /// Recursively applies a type annotation along a type path.
    ///
    /// @param path the type path (must not be {@code null})
    /// @param annotation the annotation (must not be {@code null})
    /// @param visible {@code true} for runtime-visible, {@code false} for runtime-invisible
    /// @return the updated Java type
    public JavaType withTypeAnnotation(final List<TypeAnnotation.TypePathComponent> path, final Annotation annotation,
            final boolean visible) {
        Assert.checkNotNullParam("path", path);
        Assert.checkNotNullParam("annotation", annotation);
        return applyTypeAnnotation(this, path, 0, annotation, visible);
    }

    private static JavaType applyTypeAnnotation(final JavaType type, final List<TypeAnnotation.TypePathComponent> path,
            final int pathIndex, final Annotation annotation, final boolean visible) {
        if (type instanceof JavaType.ClassType ct) {
            return applyTypeAnnotationToClassChain(ct, path, pathIndex, annotation, visible);
        }
        if (pathIndex >= path.size()) {
            return visible ? type.withVisibleAnnotation(annotation) : type.withInvisibleAnnotation(annotation);
        }
        final TypeAnnotation.TypePathComponent comp = path.get(pathIndex);
        if (comp.typePathKind() == TypeAnnotation.TypePathComponent.Kind.ARRAY && type instanceof JavaType.Array arr) {
            final JavaType subComponent = applyTypeAnnotation(arr.componentType(), path, pathIndex + 1, annotation, visible);
            return new Array(subComponent, arr.visibleAnnotations(), arr.invisibleAnnotations());
        }
        return type;
    }

    private static ClassType applyTypeAnnotationToClassChain(final ClassType innermost,
            final List<TypeAnnotation.TypePathComponent> path, final int pathIndex, final Annotation annotation,
            final boolean visible) {
        final List<ClassType> chain = unwindClassChain(innermost);
        int depth = 0;
        int idx = pathIndex;
        while (idx < path.size() && path.get(idx).typePathKind() == TypeAnnotation.TypePathComponent.Kind.INNER_TYPE) {
            depth++;
            idx++;
        }
        if (depth >= chain.size()) {
            return innermost;
        }
        final ClassType target = chain.get(depth);
        final ClassType updated = applyTypeAnnotationToClassSegment(target, path, idx, annotation, visible);
        if (updated == target) {
            return innermost;
        }
        ClassType result = updated;
        for (int i = depth + 1; i < chain.size(); i++) {
            final InnerClass seg = (InnerClass) chain.get(i);
            result = new InnerClass(result, seg.simpleName(), seg.typeArguments(), seg.visibleAnnotations(),
                    seg.invisibleAnnotations());
        }
        return result;
    }

    private static ClassType applyTypeAnnotationToClassSegment(final ClassType segment,
            final List<TypeAnnotation.TypePathComponent> path, final int pathIndex, final Annotation annotation,
            final boolean visible) {
        if (pathIndex >= path.size()) {
            return (ClassType) (visible ? segment.withVisibleAnnotation(annotation)
                    : segment.withInvisibleAnnotation(annotation));
        }
        final TypeAnnotation.TypePathComponent comp = path.get(pathIndex);
        if (comp.typePathKind() == TypeAnnotation.TypePathComponent.Kind.TYPE_ARGUMENT) {
            final int argIdx = comp.typeArgumentIndex();
            final List<TypeArgument> args = segment.typeArguments();
            if (argIdx >= 0 && argIdx < args.size()) {
                final TypeArgument arg = args.get(argIdx);
                final TypeArgument subArg = applyTypeAnnotationToArg(arg, path, pathIndex + 1, annotation, visible);
                final List<TypeArgument> newArgs = new ArrayList<>(args);
                newArgs.set(argIdx, subArg);
                return segment.withArguments(newArgs);
            }
        }
        return segment;
    }

    private static List<ClassType> unwindClassChain(final ClassType innermost) {
        final List<ClassType> chain = new ArrayList<>();
        ClassType cur = innermost;
        while (cur instanceof InnerClass inner) {
            chain.add(inner);
            cur = inner.enclosing();
        }
        chain.add(cur);
        Collections.reverse(chain);
        return chain;
    }

    private static TypeArgument applyTypeAnnotationToArg(final TypeArgument arg,
            final List<TypeAnnotation.TypePathComponent> path,
            final int pathIndex, final Annotation annotation, final boolean visible) {
        if (pathIndex >= path.size()) {
            if (arg instanceof TypeArgument.OfExact exact) {
                final JavaType sub = applyTypeAnnotation(exact.type(), path, pathIndex, annotation, visible);
                return ((JavaType.Reference) sub).asArgument();
            } else {
                final List<Annotation> newVis = visible ? addAnnotation(arg.visibleAnnotations(), annotation)
                        : arg.visibleAnnotations();
                final List<Annotation> newInvis = visible ? arg.invisibleAnnotations()
                        : addAnnotation(arg.invisibleAnnotations(), annotation);
                return arg.withAnnotations(newVis, newInvis);
            }
        }
        final TypeAnnotation.TypePathComponent comp = path.get(pathIndex);
        if (comp.typePathKind() == TypeAnnotation.TypePathComponent.Kind.WILDCARD) {
            if (arg instanceof TypeArgument.OfExtends ext) {
                final JavaType sub = applyTypeAnnotation(ext.bound(), path, pathIndex + 1, annotation, visible);
                return TypeArgument.ofExtends((JavaType.Reference) sub, ext.visibleAnnotations(), ext.invisibleAnnotations());
            } else if (arg instanceof TypeArgument.OfSuper sup) {
                final JavaType sub = applyTypeAnnotation(sup.bound(), path, pathIndex + 1, annotation, visible);
                return TypeArgument.ofSuper((JavaType.Reference) sub, sup.visibleAnnotations(), sup.invisibleAnnotations());
            }
        } else if (arg instanceof TypeArgument.OfExact exact) {
            final JavaType sub = applyTypeAnnotation(exact.type(), path, pathIndex, annotation, visible);
            return ((JavaType.Reference) sub).asArgument();
        }
        return arg;
    }

    private static List<Annotation> addAnnotation(final List<Annotation> existing, final Annotation newAnn) {
        final List<Annotation> list = new ArrayList<>(existing.size() + 1);
        list.addAll(existing);
        list.add(newAnn);
        return List.copyOf(list);
    }

    /// Collects all type annotations from this type hierarchy into target lists.
    ///
    /// @param targetInfo the target info for the collected type annotations (must not be {@code null})
    /// @param visibleTarget the list to receive visible type annotations (must not be {@code null})
    /// @param invisibleTarget the list to receive invisible type annotations (must not be {@code null})
    public void collectTypeAnnotations(final TypeAnnotation.TargetInfo targetInfo, final List<TypeAnnotation> visibleTarget,
            final List<TypeAnnotation> invisibleTarget) {
        Assert.checkNotNullParam("targetInfo", targetInfo);
        Assert.checkNotNullParam("visibleTarget", visibleTarget);
        Assert.checkNotNullParam("invisibleTarget", invisibleTarget);
        collectTypeAnnotations(this, targetInfo, List.of(), visibleTarget, invisibleTarget);
    }

    private static void collectTypeAnnotations(final JavaType type, final TypeAnnotation.TargetInfo targetInfo,
            final List<TypeAnnotation.TypePathComponent> currentPath, final List<TypeAnnotation> visibleTarget,
            final List<TypeAnnotation> invisibleTarget) {
        if (type instanceof JavaType.ClassType ct) {
            final List<ClassType> chain = unwindClassChain(ct);
            final List<TypeAnnotation.TypePathComponent> segPath = new ArrayList<>(currentPath);
            for (int i = 0; i < chain.size(); i++) {
                if (i > 0) {
                    segPath.add(TypeAnnotation.TypePathComponent.INNER_TYPE);
                }
                final ClassType seg = chain.get(i);
                final List<TypeAnnotation.TypePathComponent> frozenSegPath = List.copyOf(segPath);
                for (final Annotation a : seg.visibleAnnotations()) {
                    visibleTarget.add(TypeAnnotation.of(targetInfo, frozenSegPath, a));
                }
                for (final Annotation a : seg.invisibleAnnotations()) {
                    invisibleTarget.add(TypeAnnotation.of(targetInfo, frozenSegPath, a));
                }
                final List<TypeArgument> args = seg.typeArguments();
                for (int a = 0; a < args.size(); a++) {
                    final List<TypeAnnotation.TypePathComponent> argPath = new ArrayList<>(segPath.size() + 1);
                    argPath.addAll(segPath);
                    argPath.add(TypeAnnotation.TypePathComponent.of(TypeAnnotation.TypePathComponent.Kind.TYPE_ARGUMENT, a));
                    collectTypeAnnotationsFromArg(args.get(a), targetInfo, List.copyOf(argPath), visibleTarget,
                            invisibleTarget);
                }
            }
            return;
        }
        for (final Annotation a : type.visibleAnnotations()) {
            visibleTarget.add(TypeAnnotation.of(targetInfo, currentPath, a));
        }
        for (final Annotation a : type.invisibleAnnotations()) {
            invisibleTarget.add(TypeAnnotation.of(targetInfo, currentPath, a));
        }
        if (type instanceof JavaType.Array arr) {
            final List<TypeAnnotation.TypePathComponent> nextPath = new ArrayList<>(currentPath.size() + 1);
            nextPath.addAll(currentPath);
            nextPath.add(TypeAnnotation.TypePathComponent.ARRAY);
            collectTypeAnnotations(arr.componentType(), targetInfo, List.copyOf(nextPath), visibleTarget, invisibleTarget);
        }
    }

    private static void collectTypeAnnotationsFromArg(final TypeArgument arg, final TypeAnnotation.TargetInfo targetInfo,
            final List<TypeAnnotation.TypePathComponent> currentPath, final List<TypeAnnotation> visibleTarget,
            final List<TypeAnnotation> invisibleTarget) {
        if (arg instanceof TypeArgument.OfExact exact) {
            collectTypeAnnotations(exact.type(), targetInfo, currentPath, visibleTarget, invisibleTarget);
            return;
        }
        for (final Annotation a : arg.visibleAnnotations()) {
            visibleTarget.add(TypeAnnotation.of(targetInfo, currentPath, a));
        }
        for (final Annotation a : arg.invisibleAnnotations()) {
            invisibleTarget.add(TypeAnnotation.of(targetInfo, currentPath, a));
        }
        if (arg instanceof OfBounded bounded) {
            final List<TypeAnnotation.TypePathComponent> nextPath = new ArrayList<>(currentPath.size() + 1);
            nextPath.addAll(currentPath);
            nextPath.add(TypeAnnotation.TypePathComponent.WILDCARD);
            collectTypeAnnotations(bounded.bound(), targetInfo, List.copyOf(nextPath), visibleTarget, invisibleTarget);
        }
    }

    /// {@return an array type having this type as its component type}
    ///
    /// @throws IllegalArgumentException if this type cannot be an array component or exceeds 255 dimensions
    public JavaType.Array arrayType() {
        final JavaType.Array array = this.arrayType;
        if (array != null) {
            return array;
        }
        final JavaType.Array created = new Array(this, List.of(), List.of());
        final JavaType.Array witness = (JavaType.Array) ARRAY_TYPE_VH.compareAndExchange(this, null, created);
        return witness != null ? witness : created;
    }

    /// {@return an array type having this type as its component type with the given dimensions}
    ///
    /// @param dimensions the number of dimensions (must be between 1 and 255)
    /// @throws IllegalArgumentException if {@code dimensions} is out of range, exceeds 255 total dimensions,
    ///         or this type cannot be an array element type
    public JavaType.Array arrayType(final int dimensions) {
        if (dimensions <= 0 || dimensions > 255) {
            throw new IllegalArgumentException("Array dimensions must be between 1 and 255: " + dimensions);
        }
        JavaType cur = this;
        for (int i = 0; i < dimensions; i++) {
            cur = cur.arrayType();
        }
        return (JavaType.Array) cur;
    }

    /// {@return the [VerificationTypeInfo] for bytecode StackMapTable generation}
    public VerificationTypeInfo verificationType() {
        final VerificationTypeInfo vti = this.verificationType;
        if (vti != null) {
            return vti;
        }
        return this.verificationType = computeVerificationType();
    }

    /// Computes the [VerificationTypeInfo] for this type.
    ///
    /// @return the computed verification type info
    protected abstract VerificationTypeInfo computeVerificationType();

    // =========================================================================
    // Subtypes
    // =========================================================================

    /// A primitive Java type, including {@code void}.
    public static final class Primitive extends JavaType {
        private final ClassDesc desc;

        Primitive(final ClassDesc desc, final List<Annotation> visible, final List<Annotation> invisible) {
            super(visible, invisible);
            this.desc = Assert.checkNotNullParam("desc", desc);
        }

        /// {@return the class descriptor for this primitive type}
        public ClassDesc descriptor() {
            return desc;
        }

        @Override
        public Primitive withAnnotations(final List<Annotation> visible, final List<Annotation> invisible) {
            return new Primitive(desc, visible, invisible);
        }

        @Override
        protected ClassDesc computeClassDesc() {
            return desc;
        }

        @Override
        public TypeKind typeKind() {
            return TypeKind.fromDescriptor(desc.descriptorString());
        }

        @Override
        public boolean isPrimitive() {
            return true;
        }

        @Override
        public boolean isVoid() {
            return desc.descriptorString().equals("V");
        }

        @Override
        protected VerificationTypeInfo computeVerificationType() {
            return switch (desc.descriptorString()) {
                case "Z", "B", "C", "S", "I" -> SimpleVerificationTypeInfo.INTEGER;
                case "J" -> SimpleVerificationTypeInfo.LONG;
                case "F" -> SimpleVerificationTypeInfo.FLOAT;
                case "D" -> SimpleVerificationTypeInfo.DOUBLE;
                case "V" -> SimpleVerificationTypeInfo.TOP;
                default -> throw new IllegalStateException("Unknown primitive: " + desc);
            };
        }

        @Override
        public boolean equals(final Object obj) {
            return obj instanceof Primitive other && equals(other);
        }

        /// Compares this primitive type to another for equality.
        ///
        /// @param other the other primitive type
        /// @return {@code true} if equal, {@code false} otherwise
        public boolean equals(final Primitive other) {
            return this == other || other != null && desc.descriptorString().equals(other.desc.descriptorString())
                    && visibleAnnotations().equals(other.visibleAnnotations())
                    && invisibleAnnotations().equals(other.invisibleAnnotations());
        }

        @Override
        public int hashCode() {
            return Objects.hash(desc.descriptorString(), visibleAnnotations(), invisibleAnnotations());
        }

        @Override
        public String toString() {
            return desc.displayName();
        }

        @Override
        public StringBuilder appendGenericSignature(final StringBuilder b) {
            return b.append(descriptorString());
        }
    }

    /// The verifier {@code top} type, representing uninitialized or dead local slots.
    public static final class Top extends JavaType {
        Top() {
            super(List.of(), List.of());
        }

        /// Returns this {@code top} type unchanged because verifier pseudo-types do not carry type annotations.
        @Override
        public Top withAnnotations(final List<Annotation> visible, final List<Annotation> invisible) {
            return this;
        }

        @Override
        public TypeKind typeKind() {
            return TypeKind.VOID;
        }

        @Override
        protected ClassDesc computeClassDesc() {
            return CD_void;
        }

        @Override
        public boolean isTop() {
            return true;
        }

        @Override
        protected VerificationTypeInfo computeVerificationType() {
            return SimpleVerificationTypeInfo.TOP;
        }

        @Override
        public boolean equals(final Object obj) {
            return obj instanceof Top;
        }

        @Override
        public int hashCode() {
            return Top.class.hashCode();
        }

        @Override
        public String toString() {
            return "top";
        }

        @Override
        public StringBuilder appendGenericSignature(final StringBuilder b) {
            return b.append('V');
        }
    }

    /// Base class for all reference Java types.
    public static abstract sealed class Reference extends JavaType
            permits Array, Intersection, Throws, Null, Uninitialized, UninitializedThis {
        private static final VarHandle AS_ARGUMENT_VH = ConstantBootstraps.fieldVarHandle(
                MethodHandles.lookup(), "asArgument", VarHandle.class, Reference.class, TypeArgument.OfExact.class);

        @SuppressWarnings("unused")
        private volatile TypeArgument.OfExact asArgument;

        Reference(final List<Annotation> visible, final List<Annotation> invisible) {
            super(visible, invisible);
        }

        @Override
        public abstract Reference withAnnotations(List<Annotation> visible, List<Annotation> invisible);

        @Override
        public boolean isReference() {
            return true;
        }

        @Override
        public TypeKind typeKind() {
            return TypeKind.REFERENCE;
        }

        /// {@return this reference type represented as an exact [TypeArgument]}
        public TypeArgument.OfExact asArgument() {
            final TypeArgument.OfExact arg = this.asArgument;
            if (arg != null) {
                return arg;
            }
            final TypeArgument.OfExact created = new TypeArgument.OfExact(this);
            final TypeArgument.OfExact witness = (TypeArgument.OfExact) AS_ARGUMENT_VH.compareAndExchange(this, null, created);
            return witness != null ? witness : created;
        }

        /// Maps type variables within this reference type.
        ///
        /// @param mapper the mapping function (must not be {@code null})
        /// @return the mapped reference type
        public abstract Reference mapTypeVariables(Function<String, ? extends Reference> mapper);
    }

    /// An array type.
    public static final class Array extends Reference {
        private final JavaType componentType;
        private final int totalDimensions;

        Array(final JavaType componentType, final List<Annotation> visible, final List<Annotation> invisible) {
            super(visible, invisible);
            Assert.checkNotNullParam("componentType", componentType);
            if (componentType.isVoid() || componentType.isTop() || componentType.isNull()
                    || componentType.isUninitialized() || componentType.isUninitializedThis()
                    || componentType instanceof Intersection) {
                throw new IllegalArgumentException("Invalid array component type: " + componentType);
            }
            final int dims = 1 + (componentType instanceof Array arr ? arr.dimensions() : 0);
            if (dims > 255) {
                throw new IllegalArgumentException("Array dimensions cannot exceed 255: " + dims);
            }
            this.componentType = componentType;
            this.totalDimensions = dims;
        }

        /// {@return the component type of this array}
        public JavaType componentType() {
            return componentType;
        }

        /// {@return the total number of dimensions of this array}
        public int dimensions() {
            return totalDimensions;
        }

        /// {@return the outermost element type of this array}
        public JavaType elementType() {
            JavaType cur = this;
            while (cur instanceof Array arr) {
                cur = arr.componentType();
            }
            return cur;
        }

        @Override
        public Array withAnnotations(final List<Annotation> visible, final List<Annotation> invisible) {
            return new Array(componentType, visible, invisible);
        }

        @Override
        public boolean isArray() {
            return true;
        }

        @Override
        public boolean hasGenericSignature() {
            return componentType.hasGenericSignature();
        }

        @Override
        protected ClassDesc computeClassDesc() {
            return componentType.classDesc().arrayType();
        }

        @Override
        protected VerificationTypeInfo computeVerificationType() {
            return ObjectVerificationTypeInfo.of(classDesc());
        }

        @Override
        public Reference mapTypeVariables(final Function<String, ? extends Reference> mapper) {
            if (componentType instanceof Reference ref) {
                final Reference mapped = ref.mapTypeVariables(mapper);
                return mapped == ref ? this : new Array(mapped, visibleAnnotations(), invisibleAnnotations());
            }
            return this;
        }

        @Override
        public boolean equals(final Object obj) {
            return obj instanceof Array other && equals(other);
        }

        /// Compares this array type to another array type.
        ///
        /// @param other the other array type
        /// @return {@code true} if equal, {@code false} otherwise
        public boolean equals(final Array other) {
            return this == other || other != null && componentType.equals(other.componentType)
                    && visibleAnnotations().equals(other.visibleAnnotations())
                    && invisibleAnnotations().equals(other.invisibleAnnotations());
        }

        @Override
        public int hashCode() {
            return Util.hash(componentType.hashCode(), visibleAnnotations().hashCode(),
                    invisibleAnnotations().hashCode());
        }

        @Override
        public String toString() {
            return componentType.toString() + "[]";
        }

        @Override
        public StringBuilder appendGenericSignature(final StringBuilder b) {
            b.append('[');
            return componentType.appendGenericSignature(b);
        }
    }

    /// An intersection type ({@code T1 & T2 & ...}).
    public static final class Intersection extends Reference {
        private final List<Reference> bounds;

        Intersection(final List<Reference> bounds, final List<Annotation> visible, final List<Annotation> invisible) {
            super(visible, invisible);
            this.bounds = Assert.checkNotNullParam("bounds", bounds);
        }

        /// {@return the bounds comprising this intersection type}
        public List<Reference> bounds() {
            return bounds;
        }

        /// {@return the primary bound}
        public Reference primaryBound() {
            return bounds.getFirst();
        }

        @Override
        public Intersection withAnnotations(final List<Annotation> visible, final List<Annotation> invisible) {
            return new Intersection(bounds, visible, invisible);
        }

        @Override
        protected ClassDesc computeClassDesc() {
            return primaryBound().classDesc();
        }

        @Override
        protected VerificationTypeInfo computeVerificationType() {
            return primaryBound().verificationType();
        }

        @Override
        public Reference mapTypeVariables(final Function<String, ? extends Reference> mapper) {
            final List<Reference> mappedBounds = bounds.stream().map(b -> b.mapTypeVariables(mapper)).toList();
            return mappedBounds.equals(bounds) ? this
                    : new Intersection(mappedBounds, visibleAnnotations(), invisibleAnnotations());
        }

        @Override
        public boolean equals(final Object obj) {
            return obj instanceof Intersection other && equals(other);
        }

        /// Compares this intersection type to another.
        ///
        /// @param other the other intersection type
        /// @return {@code true} if equal, {@code false} otherwise
        public boolean equals(final Intersection other) {
            return this == other
                    || other != null && bounds.equals(other.bounds) && visibleAnnotations().equals(other.visibleAnnotations())
                            && invisibleAnnotations().equals(other.invisibleAnnotations());
        }

        @Override
        public int hashCode() {
            return Objects.hash(bounds, visibleAnnotations(), invisibleAnnotations());
        }

        @Override
        public String toString() {
            return String.join(" & ", bounds.stream().map(Object::toString).toList());
        }

        @Override
        public StringBuilder appendGenericSignature(final StringBuilder b) {
            return primaryBound().appendGenericSignature(b);
        }
    }

    /// Base class for types that can appear in a {@code throws} clause (classes and type variables).
    public static abstract sealed class Throws extends Reference permits ClassType, TypeVariable {
        Throws(final List<Annotation> visible, final List<Annotation> invisible) {
            super(visible, invisible);
        }

        @Override
        public abstract Throws withAnnotations(List<Annotation> visible, List<Annotation> invisible);
    }

    /// A type variable (e.g. {@code T}).
    public static final class TypeVariable extends Throws {
        private final String name;
        private final List<Reference> bounds;

        TypeVariable(final String name, final List<Reference> bounds, final List<Annotation> visible,
                final List<Annotation> invisible) {
            super(visible, invisible);
            this.name = Assert.checkNotNullParam("name", name);
            this.bounds = Assert.checkNotNullParam("bounds", bounds);
        }

        /// {@return the type variable identifier name}
        public String name() {
            return name;
        }

        /// {@return the upper bounds for this type variable}
        public List<Reference> bounds() {
            return bounds;
        }

        /// Converts a [Signature.TypeParam] from the classfile API into a [TypeVariable].
        ///
        /// @param param the type parameter signature (must not be {@code null})
        /// @return the corresponding type variable
        public static TypeVariable fromSignature(final Signature.TypeParam param) {
            Assert.checkNotNullParam("param", param);
            final List<JavaType.Reference> bounds = new ArrayList<>();
            if (param.classBound().isPresent()) {
                final JavaType bound = JavaType.fromSignature(param.classBound().get());
                if (bound instanceof JavaType.Reference ref) {
                    bounds.add(ref);
                }
            }
            for (final Signature interfaceBound : param.interfaceBounds()) {
                final JavaType bound = JavaType.fromSignature(interfaceBound);
                if (bound instanceof JavaType.Reference ref) {
                    bounds.add(ref);
                }
            }
            return JavaType.ofTypeVariable(param.identifier(), bounds);
        }

        @Override
        public TypeVariable withAnnotations(final List<Annotation> visible, final List<Annotation> invisible) {
            return new TypeVariable(name, bounds, visible, invisible);
        }

        @Override
        protected ClassDesc computeClassDesc() {
            return bounds.isEmpty() ? CD_Object : bounds.getFirst().classDesc();
        }

        @Override
        protected VerificationTypeInfo computeVerificationType() {
            return ObjectVerificationTypeInfo.of(classDesc());
        }

        @Override
        public Reference mapTypeVariables(final Function<String, ? extends Reference> mapper) {
            final Reference mapped = mapper.apply(name);
            return mapped != null ? mapped : this;
        }

        @Override
        public boolean hasGenericSignature() {
            return true;
        }

        @Override
        public boolean equals(final Object obj) {
            return obj instanceof TypeVariable other && equals(other);
        }

        /// Compares this type variable to another.
        ///
        /// @param other the other type variable
        /// @return {@code true} if equal, {@code false} otherwise
        public boolean equals(final TypeVariable other) {
            return this == other || other != null && name.equals(other.name) && bounds.equals(other.bounds)
                    && visibleAnnotations().equals(other.visibleAnnotations())
                    && invisibleAnnotations().equals(other.invisibleAnnotations());
        }

        @Override
        public int hashCode() {
            return Objects.hash(name, bounds, visibleAnnotations(), invisibleAnnotations());
        }

        @Override
        public String toString() {
            return name;
        }

        @Override
        public StringBuilder appendGenericSignature(final StringBuilder b) {
            return b.append('T').append(name).append(';');
        }
    }

    /// Base class for class and interface types (both root and inner classes).
    public static abstract sealed class ClassType extends Throws permits RootClass, InnerClass {
        private final List<TypeArgument> typeArguments;

        ClassType(final List<TypeArgument> typeArguments, final List<Annotation> visible, final List<Annotation> invisible) {
            super(visible, invisible);
            this.typeArguments = Assert.checkNotNullParam("typeArguments", typeArguments);
        }

        @Override
        public abstract ClassType withAnnotations(List<Annotation> visible, List<Annotation> invisible);

        @Override
        public boolean isClass() {
            return true;
        }

        /// {@return the type arguments parameterizing this class type}
        public List<TypeArgument> typeArguments() {
            return typeArguments;
        }

        /// {@return {@code true} if this class type has type arguments}
        public boolean isParameterized() {
            return !typeArguments.isEmpty();
        }

        @Override
        public boolean hasGenericSignature() {
            return isParameterized();
        }

        /// {@return a copy of this class type with the specified type arguments}
        ///
        /// @param typeArguments the type arguments (must not be {@code null})
        public abstract ClassType withArguments(List<TypeArgument> typeArguments);

        /// {@return a copy of this class type with the specified type arguments}
        ///
        /// @param typeArguments the type arguments (must not be {@code null})
        public ClassType withTypeArguments(final List<TypeArgument> typeArguments) {
            return withArguments(typeArguments);
        }

        /// {@return a copy of this class type with the specified type arguments}
        ///
        /// @param typeArguments the type arguments (must not be {@code null})
        public ClassType withTypeArguments(final TypeArgument... typeArguments) {
            return withArguments(List.of(typeArguments));
        }

        @Override
        protected VerificationTypeInfo computeVerificationType() {
            return ObjectVerificationTypeInfo.of(classDesc());
        }
    }

    /// A root (top-level or static member) class or interface type.
    public static final class RootClass extends ClassType {
        private final ClassDesc desc;

        RootClass(final ClassDesc desc, final List<TypeArgument> typeArguments, final List<Annotation> visible,
                final List<Annotation> invisible) {
            super(typeArguments, visible, invisible);
            this.desc = Assert.checkNotNullParam("desc", desc);
        }

        /// {@return the class descriptor}
        public ClassDesc descriptor() {
            return desc;
        }

        @Override
        public RootClass withAnnotations(final List<Annotation> visible, final List<Annotation> invisible) {
            return new RootClass(desc, typeArguments(), visible, invisible);
        }

        @Override
        protected ClassDesc computeClassDesc() {
            return desc;
        }

        @Override
        public RootClass withArguments(final List<TypeArgument> typeArguments) {
            return new RootClass(desc, List.copyOf(typeArguments), visibleAnnotations(), invisibleAnnotations());
        }

        @Override
        public RootClass withTypeArguments(final List<TypeArgument> typeArguments) {
            return withArguments(typeArguments);
        }

        @Override
        public RootClass withTypeArguments(final TypeArgument... typeArguments) {
            return withArguments(List.of(typeArguments));
        }

        @Override
        public Reference mapTypeVariables(final Function<String, ? extends Reference> mapper) {
            if (typeArguments().isEmpty()) {
                return this;
            }
            final List<TypeArgument> mapped = typeArguments().stream().map(a -> a.mapTypeVariables(mapper)).toList();
            return mapped.equals(typeArguments()) ? this : withArguments(mapped);
        }

        @Override
        public boolean equals(final Object obj) {
            return obj instanceof RootClass other && equals(other);
        }

        /// Compares this root class to another.
        ///
        /// @param other the other root class
        /// @return {@code true} if equal, {@code false} otherwise
        public boolean equals(final RootClass other) {
            return this == other || other != null && desc.descriptorString().equals(other.desc.descriptorString())
                    && typeArguments().equals(other.typeArguments()) && visibleAnnotations().equals(other.visibleAnnotations())
                    && invisibleAnnotations().equals(other.invisibleAnnotations());
        }

        @Override
        public int hashCode() {
            return Objects.hash(desc.descriptorString(), typeArguments(), visibleAnnotations(), invisibleAnnotations());
        }

        @Override
        public String toString() {
            if (typeArguments().isEmpty()) {
                return desc.displayName();
            }
            return desc.displayName() + "<" + String.join(", ", typeArguments().stream().map(Object::toString).toList()) + ">";
        }

        @Override
        public StringBuilder appendGenericSignature(final StringBuilder b) {
            final String ds = classDesc().descriptorString();
            final String internalName = ds.startsWith("L") && ds.endsWith(";") ? ds.substring(1, ds.length() - 1) : ds;
            b.append('L').append(internalName);
            if (!typeArguments().isEmpty()) {
                b.append('<');
                for (final TypeArgument arg : typeArguments()) {
                    arg.appendGenericSignature(b);
                }
                b.append('>');
            }
            return b.append(';');
        }
    }

    /// An inner (non-static member) class type.
    public static final class InnerClass extends ClassType {
        private final ClassType enclosing;
        private final String simpleName;

        InnerClass(final ClassType enclosing, final String simpleName, final List<TypeArgument> typeArguments,
                final List<Annotation> visible, final List<Annotation> invisible) {
            super(typeArguments, visible, invisible);
            this.enclosing = Assert.checkNotNullParam("enclosing", enclosing);
            this.simpleName = Assert.checkNotNullParam("simpleName", simpleName);
        }

        /// {@return the enclosing class type}
        public ClassType enclosing() {
            return enclosing;
        }

        /// {@return the simple name of this inner class}
        public String simpleName() {
            return simpleName;
        }

        @Override
        public InnerClass withAnnotations(final List<Annotation> visible, final List<Annotation> invisible) {
            return new InnerClass(enclosing, simpleName, typeArguments(), visible, invisible);
        }

        @Override
        protected ClassDesc computeClassDesc() {
            return ClassDesc.of(enclosing.classDesc().packageName(), enclosing.classDesc().displayName() + "$" + simpleName);
        }

        @Override
        public boolean hasGenericSignature() {
            return isParameterized() || enclosing.hasGenericSignature();
        }

        @Override
        public InnerClass withArguments(final List<TypeArgument> typeArguments) {
            return new InnerClass(enclosing, simpleName, List.copyOf(typeArguments), visibleAnnotations(),
                    invisibleAnnotations());
        }

        @Override
        public InnerClass withTypeArguments(final List<TypeArgument> typeArguments) {
            return withArguments(typeArguments);
        }

        @Override
        public InnerClass withTypeArguments(final TypeArgument... typeArguments) {
            return withArguments(List.of(typeArguments));
        }

        @Override
        public Reference mapTypeVariables(final Function<String, ? extends Reference> mapper) {
            final Reference mappedEnclosing = enclosing.mapTypeVariables(mapper);
            final List<TypeArgument> mappedArgs = typeArguments().stream().map(a -> a.mapTypeVariables(mapper)).toList();
            if (mappedEnclosing == enclosing && mappedArgs.equals(typeArguments())) {
                return this;
            }
            return new InnerClass((ClassType) mappedEnclosing, simpleName, mappedArgs, visibleAnnotations(),
                    invisibleAnnotations());
        }

        @Override
        public boolean equals(final Object obj) {
            return obj instanceof InnerClass other && equals(other);
        }

        /// Compares this inner class to another.
        ///
        /// @param other the other inner class
        /// @return {@code true} if equal, {@code false} otherwise
        public boolean equals(final InnerClass other) {
            return this == other || other != null && enclosing.equals(other.enclosing) && simpleName.equals(other.simpleName)
                    && typeArguments().equals(other.typeArguments()) && visibleAnnotations().equals(other.visibleAnnotations())
                    && invisibleAnnotations().equals(other.invisibleAnnotations());
        }

        @Override
        public int hashCode() {
            return Objects.hash(enclosing, simpleName, typeArguments(), visibleAnnotations(), invisibleAnnotations());
        }

        @Override
        public String toString() {
            final String base = enclosing + "." + simpleName;
            if (typeArguments().isEmpty()) {
                return base;
            }
            return base + "<" + String.join(", ", typeArguments().stream().map(Object::toString).toList()) + ">";
        }

        @Override
        public StringBuilder appendGenericSignature(final StringBuilder b) {
            enclosing.appendGenericSignature(b);
            if (b.charAt(b.length() - 1) == ';') {
                b.setLength(b.length() - 1);
            }
            b.append('.').append(simpleName);
            if (!typeArguments().isEmpty()) {
                b.append('<');
                for (final TypeArgument arg : typeArguments()) {
                    arg.appendGenericSignature(b);
                }
                b.append('>');
            }
            return b.append(';');
        }
    }

    /// The verifier {@code null} reference type.
    public static final class Null extends Reference {
        Null() {
            super(List.of(), List.of());
        }

        /// Returns this {@code null} type unchanged because verifier pseudo-types do not carry type annotations.
        @Override
        public Null withAnnotations(final List<Annotation> visible, final List<Annotation> invisible) {
            return this;
        }

        @Override
        public boolean isNull() {
            return true;
        }

        @Override
        protected ClassDesc computeClassDesc() {
            return CD_Object;
        }

        @Override
        protected VerificationTypeInfo computeVerificationType() {
            return SimpleVerificationTypeInfo.NULL;
        }

        @Override
        public Reference mapTypeVariables(final Function<String, ? extends Reference> mapper) {
            return this;
        }

        @Override
        public boolean equals(final Object obj) {
            return obj instanceof Null;
        }

        @Override
        public int hashCode() {
            return Null.class.hashCode();
        }

        @Override
        public String toString() {
            return "null";
        }

        @Override
        public StringBuilder appendGenericSignature(final StringBuilder b) {
            return b.append("Ljava/lang/Object;");
        }
    }

    /// An uninitialized object reference type created by a {@code new} instruction.
    public static final class Uninitialized extends Reference {
        private final ClassDesc classDesc;
        private final Node targetNode;
        private final Label label;

        Uninitialized(final ClassDesc classDesc, final Node targetNode, final Label label) {
            super(List.of(), List.of());
            this.classDesc = Assert.checkNotNullParam("classDesc", classDesc);
            this.targetNode = targetNode;
            this.label = label;
        }

        /// Returns this {@code uninitialized} type unchanged because verifier pseudo-types do not carry type annotations.
        @Override
        public Uninitialized withAnnotations(final List<Annotation> visible, final List<Annotation> invisible) {
            return this;
        }

        /// {@return the class descriptor of the uninitialized object type}
        public ClassDesc instantiatedClass() {
            return classDesc;
        }

        /// {@return the target node that created the uninitialized object, or {@code null} if unknown}
        public Node targetNode() {
            return targetNode;
        }

        /// {@return the label corresponding to the instantiation instruction, or {@code null} if not bound}
        public Label label() {
            return label;
        }

        @Override
        public boolean isUninitialized() {
            return true;
        }

        @Override
        protected ClassDesc computeClassDesc() {
            return classDesc;
        }

        @Override
        protected VerificationTypeInfo computeVerificationType() {
            if (label != null) {
                return UninitializedVerificationTypeInfo.of(label);
            }
            return ObjectVerificationTypeInfo.of(classDesc);
        }

        @Override
        public Reference mapTypeVariables(final Function<String, ? extends Reference> mapper) {
            return this;
        }

        @Override
        public boolean equals(final Object obj) {
            return obj instanceof Uninitialized other && equals(other);
        }

        /// Compares this uninitialized reference to another.
        ///
        /// @param other the other uninitialized reference
        /// @return {@code true} if equal, {@code false} otherwise
        public boolean equals(final Uninitialized other) {
            return this == other || other != null && classDesc.descriptorString().equals(other.classDesc.descriptorString())
                    && Objects.equals(targetNode, other.targetNode) && Objects.equals(label, other.label);
        }

        @Override
        public int hashCode() {
            return Objects.hash(classDesc.descriptorString(), targetNode, label);
        }

        @Override
        public String toString() {
            return "uninitialized(" + classDesc.displayName() + ")";
        }

        @Override
        public StringBuilder appendGenericSignature(final StringBuilder b) {
            return b.append(classDesc().descriptorString());
        }
    }

    /// An uninitialized {@code this} receiver reference type inside a constructor.
    public static final class UninitializedThis extends Reference {
        private final ClassDesc classDesc;

        UninitializedThis(final ClassDesc classDesc) {
            super(List.of(), List.of());
            this.classDesc = Assert.checkNotNullParam("classDesc", classDesc);
        }

        /// Returns this {@code uninitializedThis} type unchanged because verifier pseudo-types do not carry type annotations.
        @Override
        public UninitializedThis withAnnotations(final List<Annotation> visible, final List<Annotation> invisible) {
            return this;
        }

        /// {@return the class descriptor of the enclosing class}
        public ClassDesc constructorClass() {
            return classDesc;
        }

        @Override
        public boolean isUninitializedThis() {
            return true;
        }

        @Override
        protected ClassDesc computeClassDesc() {
            return classDesc;
        }

        @Override
        protected VerificationTypeInfo computeVerificationType() {
            return SimpleVerificationTypeInfo.UNINITIALIZED_THIS;
        }

        @Override
        public Reference mapTypeVariables(final Function<String, ? extends Reference> mapper) {
            return this;
        }

        @Override
        public boolean equals(final Object obj) {
            return obj instanceof UninitializedThis other && equals(other);
        }

        /// Compares this uninitialized this receiver to another.
        ///
        /// @param other the other uninitialized this receiver
        /// @return {@code true} if equal, {@code false} otherwise
        public boolean equals(final UninitializedThis other) {
            return this == other || other != null && classDesc.descriptorString().equals(other.classDesc.descriptorString());
        }

        @Override
        public int hashCode() {
            return Objects.hash(classDesc.descriptorString());
        }

        @Override
        public String toString() {
            return "uninitializedThis(" + classDesc.displayName() + ")";
        }

        @Override
        public StringBuilder appendGenericSignature(final StringBuilder b) {
            return b.append(classDesc().descriptorString());
        }
    }
}
