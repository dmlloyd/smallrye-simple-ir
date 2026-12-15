package io.smallrye.simple_ir.type;

/// Implemented by type arguments that contain a reference type.
public sealed interface OfTyped permits TypeArgument.OfExact, OfBounded {

    /// {@return the reference type contained by this type argument (not {@code null})}
    JavaType.Reference type();
}
