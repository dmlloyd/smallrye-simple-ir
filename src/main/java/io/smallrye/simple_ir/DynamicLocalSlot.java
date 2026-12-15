package io.smallrye.simple_ir;

import java.lang.classfile.TypeKind;

import io.smallrye.simple_ir.type.JavaType;

/// A local slot token allocated dynamically with deferred physical index assignment.
public final class DynamicLocalSlot extends LocalSlot {

    /// Constructs a dynamic local slot with a [JavaType].
    ///
    /// @param type the Java type (must not be {@code null})
    /// @param name the optional name (may be {@code null})
    public DynamicLocalSlot(final JavaType type, final String name) {
        super(type, name);
    }

    /// Constructs a dynamic local slot with a [TypeKind].
    ///
    /// @param typeKind the type kind (must not be {@code null})
    /// @param name the optional name (may be {@code null})
    public DynamicLocalSlot(final TypeKind typeKind, final String name) {
        super(typeKind, name);
    }

    @Override
    public boolean equals(final Object obj) {
        return this == obj;
    }

    @Override
    public int hashCode() {
        return System.identityHashCode(this);
    }

    @Override
    public String toString() {
        final String n = name();
        return n != null ? "var[" + n + "@" + Integer.toHexString(hashCode()) + "]"
                : "var[@" + Integer.toHexString(hashCode()) + "]";
    }
}
