package io.smallrye.simple_ir.node;

import java.lang.classfile.TypeKind;
import java.lang.classfile.attribute.StackMapFrameInfo.VerificationTypeInfo;

import io.smallrye.common.constraint.Assert;
import io.smallrye.simple_ir.LocalSlot;
import io.smallrye.simple_ir.Location;
import io.smallrye.simple_ir.impl.Util;
import io.smallrye.simple_ir.type.JavaType;

/// A node representing the state and verification type of a local variable slot entering a basic block.
public final class LocalSlotNode extends Node {
    private final LocalSlot slot;

    /// Constructs a local slot node with a [JavaType].
    ///
    /// @param location the location (must not be {@code null})
    /// @param slot the local slot token (must not be {@code null})
    /// @param type the Java type for this slot (must not be {@code null})
    public LocalSlotNode(final Location location, final LocalSlot slot, final JavaType type) {
        super(location, type);
        this.slot = Assert.checkNotNullParam("slot", slot);
    }

    /// Constructs a local slot node.
    ///
    /// @param location the location (must not be {@code null})
    /// @param slot the local slot token (must not be {@code null})
    /// @param verificationType the verification type info for this slot (must not be {@code null})
    public LocalSlotNode(final Location location, final LocalSlot slot, final VerificationTypeInfo verificationType) {
        super(location, Util.fromVerificationType(verificationType));
        this.slot = Assert.checkNotNullParam("slot", slot);
    }

    /// Constructs a local slot node with explicit type kind and verification type.
    ///
    /// @param location the location (must not be {@code null})
    /// @param slot the local slot token (must not be {@code null})
    /// @param typeKind the type kind (must not be {@code null})
    /// @param verificationType the verification type info (must not be {@code null})
    public LocalSlotNode(final Location location, final LocalSlot slot, final TypeKind typeKind,
            final VerificationTypeInfo verificationType) {
        super(location, Util.fromVerificationType(typeKind, verificationType));
        this.slot = Assert.checkNotNullParam("slot", slot);
    }

    /// {@return the local slot token associated with this node}
    public LocalSlot slot() {
        return slot;
    }

    /// {@return the verification type info for this local slot at block entry}
    public VerificationTypeInfo verificationType() {
        return type().verificationType();
    }
}
