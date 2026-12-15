package io.smallrye.simple_ir.type;

/// Implemented by wildcard type arguments that have an upper or lower bound.
public sealed interface OfBounded extends OfTyped permits TypeArgument.OfExtends, TypeArgument.OfSuper {

    @Override
    default JavaType.Reference type() {
        return bound();
    }

    /// {@return the bound of this wildcard (not {@code null})}
    JavaType.Reference bound();
}
