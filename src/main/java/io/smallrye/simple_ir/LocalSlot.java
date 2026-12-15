package io.smallrye.simple_ir;

import java.lang.classfile.TypeKind;

import io.smallrye.common.constraint.Assert;
import io.smallrye.simple_ir.impl.Util;
import io.smallrye.simple_ir.type.JavaType;

/// Represents a local variable slot token.
public abstract sealed class LocalSlot extends Slot permits DynamicLocalSlot, PinnedLocalSlot {
    private final JavaType type;
    private final String name;

    /// Constructs a new local slot token with a [JavaType].
    ///
    /// @param type the type of the variable in this slot (must not be {@code null})
    /// @param name an optional descriptive name for this slot (may be {@code null})
    protected LocalSlot(final JavaType type, final String name) {
        this.type = Assert.checkNotNullParam("type", type);
        this.name = name;
    }

    /// Constructs a new local slot token with a [TypeKind].
    ///
    /// @param typeKind the type kind of the variable in this slot (must not be {@code null})
    /// @param name an optional descriptive name for this slot (may be {@code null})
    protected LocalSlot(final TypeKind typeKind, final String name) {
        this(Util.defaultTypeFor(typeKind), name);
    }

    /// {@return the Java type of the value stored in this slot}
    public JavaType type() {
        return type;
    }

    /// {@return the type kind of the value stored in this slot}
    public TypeKind typeKind() {
        return type.typeKind();
    }

    /// {@return the optional descriptive name of this local variable, or {@code null} if unnamed}
    public String name() {
        return name;
    }

    /// {@return the number of JVM local variable slots occupied by this slot (1 or 2)}
    public int slotSize() {
        return type.slotSize();
    }

    /// Creates a pinned local slot with the given physical index, Java type, and optional name.
    ///
    /// @param physicalIndex the fixed physical slot index (must be non-negative)
    /// @param type the Java type (must not be {@code null})
    /// @param name the optional name (may be {@code null})
    /// @return the pinned local slot
    public static PinnedLocalSlot pinned(final int physicalIndex, final JavaType type, final String name) {
        return new PinnedLocalSlot(physicalIndex, type, name);
    }

    /// Creates a pinned local slot with the given physical index, type kind, and optional name.
    ///
    /// @param physicalIndex the fixed physical slot index (must be non-negative)
    /// @param typeKind the type kind (must not be {@code null})
    /// @param name the optional name (may be {@code null})
    /// @return the pinned local slot
    public static PinnedLocalSlot pinned(final int physicalIndex, final TypeKind typeKind, final String name) {
        return new PinnedLocalSlot(physicalIndex, Util.defaultTypeFor(typeKind), name);
    }

    /// Creates a dynamic local slot with the given Java type and optional name.
    ///
    /// @param type the Java type (must not be {@code null})
    /// @param name the optional name (may be {@code null})
    /// @return the dynamic local slot
    public static DynamicLocalSlot dynamic(final JavaType type, final String name) {
        return new DynamicLocalSlot(type, name);
    }

    /// Creates a dynamic local slot with the given type kind and optional name.
    ///
    /// @param typeKind the type kind (must not be {@code null})
    /// @param name the optional name (may be {@code null})
    /// @return the dynamic local slot
    public static DynamicLocalSlot dynamic(final TypeKind typeKind, final String name) {
        return new DynamicLocalSlot(Util.defaultTypeFor(typeKind), name);
    }

    /// Creates an unnamed dynamic local slot with the given Java type.
    ///
    /// @param type the Java type (must not be {@code null})
    /// @return the dynamic local slot
    public static DynamicLocalSlot dynamic(final JavaType type) {
        return new DynamicLocalSlot(type, null);
    }

    /// Creates an unnamed dynamic local slot with the given type kind.
    ///
    /// @param typeKind the type kind (must not be {@code null})
    /// @return the dynamic local slot
    public static DynamicLocalSlot dynamic(final TypeKind typeKind) {
        return new DynamicLocalSlot(typeKind, null);
    }
}
