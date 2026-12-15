package io.smallrye.simple_ir;

import java.lang.classfile.TypeKind;
import java.util.Objects;

import io.smallrye.simple_ir.impl.Util;
import io.smallrye.simple_ir.type.JavaType;

/// A local slot token pinned to a specific physical JVM local variable slot index.
public final class PinnedLocalSlot extends LocalSlot {
    private final int physicalIndex;

    /// Constructs a pinned local slot with a [JavaType].
    ///
    /// @param physicalIndex the physical index (must be non-negative)
    /// @param type the Java type (must not be {@code null})
    /// @param name the optional name (may be {@code null})
    /// @throws IllegalArgumentException if {@code physicalIndex} is negative
    public PinnedLocalSlot(final int physicalIndex, final JavaType type, final String name) {
        super(type, name);
        if (physicalIndex < 0) {
            throw new IllegalArgumentException("Physical slot index cannot be negative: " + physicalIndex);
        }
        this.physicalIndex = physicalIndex;
    }

    /// Constructs a pinned local slot with a [TypeKind].
    ///
    /// @param physicalIndex the physical index (must be non-negative)
    /// @param typeKind the type kind (must not be {@code null})
    /// @param name the optional name (may be {@code null})
    /// @throws IllegalArgumentException if {@code physicalIndex} is negative
    public PinnedLocalSlot(final int physicalIndex, final TypeKind typeKind, final String name) {
        this(physicalIndex, Util.defaultTypeFor(typeKind), name);
    }

    /// {@return the fixed physical slot index}
    public int physicalIndex() {
        return physicalIndex;
    }

    @Override
    public boolean equals(final Object obj) {
        return obj instanceof PinnedLocalSlot other && equals(other);
    }

    /// Checks equality against another [PinnedLocalSlot].
    ///
    /// @param other the other pinned local slot
    /// @return {@code true} if both slots have the same physical index, type, and name
    public boolean equals(final PinnedLocalSlot other) {
        return this == other || other != null && physicalIndex == other.physicalIndex
                && type().equals(other.type()) && Objects.equals(name(), other.name());
    }

    @Override
    public int hashCode() {
        return Objects.hash(Integer.valueOf(physicalIndex), type(), name());
    }

    @Override
    public String toString() {
        return name() != null ? name() + "@p" + physicalIndex : "p" + physicalIndex;
    }
}
