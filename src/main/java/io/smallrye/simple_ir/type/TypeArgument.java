package io.smallrye.simple_ir.type;

import java.lang.classfile.Annotation;
import java.lang.classfile.Signature;
import java.lang.constant.ClassDesc;
import java.util.ArrayList;
import java.util.List;
import java.util.Objects;
import java.util.function.Function;

import io.smallrye.common.constraint.Assert;

/// An actual type argument for a formal type parameter in a parameterized type.
///
/// All {@code TypeArgument} instances are immutable and thread-safe, and may be freely shared across threads.
public abstract sealed class TypeArgument {

    TypeArgument() {
    }

    /// {@return a type argument representing exactly the given type}
    ///
    /// @param desc the type descriptor (must not be {@code null} and must not be primitive)
    /// @throws IllegalArgumentException if the descriptor represents a primitive type
    public static TypeArgument.OfExact of(final ClassDesc desc) {
        Assert.checkNotNullParam("desc", desc);
        final JavaType jt = JavaType.of(desc);
        if (jt instanceof JavaType.Reference ref) {
            return ofExact(ref);
        }
        throw new IllegalArgumentException("Primitive types cannot be type arguments: " + desc.displayName());
    }

    /// {@return a type argument representing exactly the given reference type}
    ///
    /// @param type the reference type (must not be {@code null})
    public static TypeArgument.OfExact ofExact(final JavaType.Reference type) {
        Assert.checkNotNullParam("type", type);
        return type.asArgument();
    }

    /// {@return a wildcard type argument with the given upper bound and no annotations}
    ///
    /// @param bound the upper bound (must not be {@code null})
    public static TypeArgument.OfExtends ofExtends(final JavaType.Reference bound) {
        Assert.checkNotNullParam("bound", bound);
        return ofExtends(bound, List.of(), List.of());
    }

    /// {@return a wildcard type argument with the given upper bound and annotations}
    ///
    /// @param bound the upper bound (must not be {@code null})
    /// @param visible runtime-visible annotations (must not be {@code null})
    /// @param invisible runtime-invisible annotations (must not be {@code null})
    public static TypeArgument.OfExtends ofExtends(final JavaType.Reference bound, final List<Annotation> visible,
            final List<Annotation> invisible) {
        Assert.checkNotNullParam("bound", bound);
        Assert.checkNotNullParam("visible", visible);
        Assert.checkNotNullParam("invisible", invisible);
        return new OfExtends(bound, List.copyOf(visible), List.copyOf(invisible));
    }

    /// {@return a wildcard type argument with the given lower bound and no annotations}
    ///
    /// @param bound the lower bound (must not be {@code null})
    public static TypeArgument.OfSuper ofSuper(final JavaType.Reference bound) {
        Assert.checkNotNullParam("bound", bound);
        return ofSuper(bound, List.of(), List.of());
    }

    /// {@return a wildcard type argument with the given lower bound and annotations}
    ///
    /// @param bound the lower bound (must not be {@code null})
    /// @param visible runtime-visible annotations (must not be {@code null})
    /// @param invisible runtime-invisible annotations (must not be {@code null})
    public static TypeArgument.OfSuper ofSuper(final JavaType.Reference bound, final List<Annotation> visible,
            final List<Annotation> invisible) {
        Assert.checkNotNullParam("bound", bound);
        Assert.checkNotNullParam("visible", visible);
        Assert.checkNotNullParam("invisible", invisible);
        return new OfSuper(bound, List.copyOf(visible), List.copyOf(invisible));
    }

    /// {@return the unannotated unbounded wildcard type argument}
    public static TypeArgument.OfUnbounded ofUnbounded() {
        return OfUnbounded.UNANNOTATED;
    }

    /// {@return an unbounded wildcard type argument with annotations}
    ///
    /// @param visible runtime-visible annotations (must not be {@code null})
    /// @param invisible runtime-invisible annotations (must not be {@code null})
    public static TypeArgument.OfUnbounded ofUnbounded(final List<Annotation> visible, final List<Annotation> invisible) {
        Assert.checkNotNullParam("visible", visible);
        Assert.checkNotNullParam("invisible", invisible);
        if (visible.isEmpty() && invisible.isEmpty()) {
            return OfUnbounded.UNANNOTATED;
        }
        return new OfUnbounded(List.copyOf(visible), List.copyOf(invisible));
    }

    /// Converts a [Signature.TypeArg] from the classfile API into a [TypeArgument].
    ///
    /// @param arg the type argument signature (must not be {@code null})
    /// @return the corresponding type argument
    public static TypeArgument fromSignature(final Signature.TypeArg arg) {
        Assert.checkNotNullParam("arg", arg);
        return switch (arg) {
            case Signature.TypeArg.Unbounded _ -> ofUnbounded();
            case Signature.TypeArg.Bounded bounded -> switch (JavaType.fromSignature(bounded.boundType())) {
                case JavaType.Reference ref -> switch (bounded.wildcardIndicator()) {
                    case NONE -> ofExact(ref);
                    case EXTENDS -> ofExtends(ref);
                    case SUPER -> ofSuper(ref);
                };
                default -> throw new IllegalArgumentException(
                        "Type argument bound must be a reference type, got: " + bounded.boundType());
            };
        };
    }

    /// {@return the list of runtime-visible type annotations on this type argument}
    public abstract List<Annotation> visibleAnnotations();

    /// {@return the list of runtime-invisible type annotations on this type argument}
    public abstract List<Annotation> invisibleAnnotations();

    /// {@return a copy of this type argument with the specified annotations}
    ///
    /// @param visible runtime-visible type annotations (must not be {@code null})
    /// @param invisible runtime-invisible type annotations (must not be {@code null})
    public abstract TypeArgument withAnnotations(List<Annotation> visible, List<Annotation> invisible);

    /// {@return a copy of this type argument with an added runtime-visible type annotation}
    ///
    /// @param annotation the annotation to add (must not be {@code null})
    public TypeArgument withVisibleAnnotation(final Annotation annotation) {
        Assert.checkNotNullParam("annotation", annotation);
        final List<Annotation> newVis = new ArrayList<>(visibleAnnotations().size() + 1);
        newVis.addAll(visibleAnnotations());
        newVis.add(annotation);
        return withAnnotations(List.copyOf(newVis), invisibleAnnotations());
    }

    /// {@return a copy of this type argument with an added runtime-invisible type annotation}
    ///
    /// @param annotation the annotation to add (must not be {@code null})
    public TypeArgument withInvisibleAnnotation(final Annotation annotation) {
        Assert.checkNotNullParam("annotation", annotation);
        final List<Annotation> newInvis = new ArrayList<>(invisibleAnnotations().size() + 1);
        newInvis.addAll(invisibleAnnotations());
        newInvis.add(annotation);
        return withAnnotations(visibleAnnotations(), List.copyOf(newInvis));
    }

    /// Maps type variables within this type argument using the provided mapping function.
    ///
    /// @param mapper the mapping function (must not be {@code null})
    /// @return the mapped type argument
    public abstract TypeArgument mapTypeVariables(Function<String, ? extends JavaType.Reference> mapper);

    /// Appends the generic signature fragment for this type argument to the given string builder.
    ///
    /// @param b the string builder (must not be {@code null})
    /// @return the string builder
    public abstract StringBuilder appendGenericSignature(StringBuilder b);

    /// {@return a string representation of this type argument}
    @Override
    public abstract String toString();

    /// An exact (non-wildcard) type argument wrapping a reference type.
    public static final class OfExact extends TypeArgument implements OfTyped {
        private final JavaType.Reference type;

        OfExact(final JavaType.Reference type) {
            this.type = Assert.checkNotNullParam("type", type);
        }

        @Override
        public JavaType.Reference type() {
            return type;
        }

        @Override
        public List<Annotation> visibleAnnotations() {
            return type.visibleAnnotations();
        }

        @Override
        public List<Annotation> invisibleAnnotations() {
            return type.invisibleAnnotations();
        }

        @Override
        public OfExact withAnnotations(final List<Annotation> visible, final List<Annotation> invisible) {
            return type.withAnnotations(visible, invisible).asArgument();
        }

        @Override
        public TypeArgument mapTypeVariables(final Function<String, ? extends JavaType.Reference> mapper) {
            final JavaType.Reference mapped = type.mapTypeVariables(mapper);
            return mapped == type ? this : mapped.asArgument();
        }

        @Override
        public boolean equals(final Object obj) {
            return obj instanceof OfExact other && equals(other);
        }

        /// Compares this exact type argument with another exact type argument for equality.
        ///
        /// @param other the other exact type argument
        /// @return {@code true} if equal, {@code false} otherwise
        public boolean equals(final OfExact other) {
            return this == other || other != null && type.equals(other.type);
        }

        @Override
        public int hashCode() {
            return type.hashCode();
        }

        @Override
        public String toString() {
            return type.toString();
        }

        @Override
        public StringBuilder appendGenericSignature(final StringBuilder b) {
            return type.appendGenericSignature(b);
        }
    }

    /// An upper-bounded wildcard type argument ({@code ? extends T}).
    public static final class OfExtends extends TypeArgument implements OfBounded {
        private final JavaType.Reference bound;
        private final List<Annotation> visible;
        private final List<Annotation> invisible;

        OfExtends(final JavaType.Reference bound, final List<Annotation> visible, final List<Annotation> invisible) {
            this.bound = Assert.checkNotNullParam("bound", bound);
            this.visible = Assert.checkNotNullParam("visible", visible);
            this.invisible = Assert.checkNotNullParam("invisible", invisible);
        }

        @Override
        public JavaType.Reference bound() {
            return bound;
        }

        @Override
        public List<Annotation> visibleAnnotations() {
            return visible;
        }

        @Override
        public List<Annotation> invisibleAnnotations() {
            return invisible;
        }

        @Override
        public OfExtends withAnnotations(final List<Annotation> visible, final List<Annotation> invisible) {
            return new OfExtends(bound, visible, invisible);
        }

        @Override
        public TypeArgument mapTypeVariables(final Function<String, ? extends JavaType.Reference> mapper) {
            final JavaType.Reference mappedBound = bound.mapTypeVariables(mapper);
            return mappedBound == bound ? this : new OfExtends(mappedBound, visible, invisible);
        }

        @Override
        public boolean equals(final Object obj) {
            return obj instanceof OfExtends other && equals(other);
        }

        /// Compares this wildcard with another for equality.
        ///
        /// @param other the other wildcard
        /// @return {@code true} if equal, {@code false} otherwise
        public boolean equals(final OfExtends other) {
            return this == other || other != null && bound.equals(other.bound) && visible.equals(other.visible)
                    && invisible.equals(other.invisible);
        }

        @Override
        public int hashCode() {
            return Objects.hash(bound, visible, invisible);
        }

        @Override
        public String toString() {
            return "? extends " + bound;
        }

        @Override
        public StringBuilder appendGenericSignature(final StringBuilder b) {
            b.append('+');
            return bound.appendGenericSignature(b);
        }
    }

    /// A lower-bounded wildcard type argument ({@code ? super T}).
    public static final class OfSuper extends TypeArgument implements OfBounded {
        private final JavaType.Reference bound;
        private final List<Annotation> visible;
        private final List<Annotation> invisible;

        OfSuper(final JavaType.Reference bound, final List<Annotation> visible, final List<Annotation> invisible) {
            this.bound = Assert.checkNotNullParam("bound", bound);
            this.visible = Assert.checkNotNullParam("visible", visible);
            this.invisible = Assert.checkNotNullParam("invisible", invisible);
        }

        @Override
        public JavaType.Reference bound() {
            return bound;
        }

        @Override
        public List<Annotation> visibleAnnotations() {
            return visible;
        }

        @Override
        public List<Annotation> invisibleAnnotations() {
            return invisible;
        }

        @Override
        public OfSuper withAnnotations(final List<Annotation> visible, final List<Annotation> invisible) {
            return new OfSuper(bound, visible, invisible);
        }

        @Override
        public TypeArgument mapTypeVariables(final Function<String, ? extends JavaType.Reference> mapper) {
            final JavaType.Reference mappedBound = bound.mapTypeVariables(mapper);
            return mappedBound == bound ? this : new OfSuper(mappedBound, visible, invisible);
        }

        @Override
        public boolean equals(final Object obj) {
            return obj instanceof OfSuper other && equals(other);
        }

        /// Compares this wildcard with another for equality.
        ///
        /// @param other the other wildcard
        /// @return {@code true} if equal, {@code false} otherwise
        public boolean equals(final OfSuper other) {
            return this == other || other != null && bound.equals(other.bound) && visible.equals(other.visible)
                    && invisible.equals(other.invisible);
        }

        @Override
        public int hashCode() {
            return Objects.hash(bound, visible, invisible);
        }

        @Override
        public String toString() {
            return "? super " + bound;
        }

        @Override
        public StringBuilder appendGenericSignature(final StringBuilder b) {
            b.append('-');
            return bound.appendGenericSignature(b);
        }
    }

    /// An unbounded wildcard type argument ({@code ?}).
    public static final class OfUnbounded extends TypeArgument {
        static final OfUnbounded UNANNOTATED = new OfUnbounded(List.of(), List.of());

        private final List<Annotation> visible;
        private final List<Annotation> invisible;

        OfUnbounded(final List<Annotation> visible, final List<Annotation> invisible) {
            this.visible = Assert.checkNotNullParam("visible", visible);
            this.invisible = Assert.checkNotNullParam("invisible", invisible);
        }

        @Override
        public List<Annotation> visibleAnnotations() {
            return visible;
        }

        @Override
        public List<Annotation> invisibleAnnotations() {
            return invisible;
        }

        @Override
        public OfUnbounded withAnnotations(final List<Annotation> visible, final List<Annotation> invisible) {
            return ofUnbounded(visible, invisible);
        }

        @Override
        public TypeArgument mapTypeVariables(final Function<String, ? extends JavaType.Reference> mapper) {
            return this;
        }

        @Override
        public boolean equals(final Object obj) {
            return obj instanceof OfUnbounded other && equals(other);
        }

        /// Compares this unbounded wildcard with another for equality.
        ///
        /// @param other the other unbounded wildcard
        /// @return {@code true} if equal, {@code false} otherwise
        public boolean equals(final OfUnbounded other) {
            return this == other || other != null && visible.equals(other.visible) && invisible.equals(other.invisible);
        }

        @Override
        public int hashCode() {
            return Objects.hash(visible, invisible);
        }

        @Override
        public String toString() {
            return "?";
        }

        @Override
        public StringBuilder appendGenericSignature(final StringBuilder b) {
            return b.append('*');
        }
    }
}
