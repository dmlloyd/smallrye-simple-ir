package io.smallrye.simple_ir.node;

import java.lang.classfile.TypeKind;
import java.lang.classfile.attribute.StackMapFrameInfo.VerificationTypeInfo;

import io.smallrye.common.constraint.Assert;
import io.smallrye.simple_ir.Location;
import io.smallrye.simple_ir.StackSlot;
import io.smallrye.simple_ir.impl.Util;
import io.smallrye.simple_ir.type.JavaType;

/// A node representing an incoming stack parameter at a basic block entry (a block phi).
public final class StackSlotNode extends Node {
    private final StackSlot slot;

    /// Constructs a stack slot node with a [JavaType].
    ///
    /// @param location the location (must not be {@code null})
    /// @param slot the stack slot (must not be {@code null})
    /// @param type the Java type for this slot (must not be {@code null})
    public StackSlotNode(final Location location, final StackSlot slot, final JavaType type) {
        super(location, type);
        this.slot = Assert.checkNotNullParam("slot", slot);
    }

    /// Constructs a stack slot node.
    ///
    /// @param location the location (must not be {@code null})
    /// @param slot the stack slot (must not be {@code null})
    /// @param verificationType the verification type info for this slot (must not be {@code null})
    public StackSlotNode(final Location location, final StackSlot slot, final VerificationTypeInfo verificationType) {
        super(location, Util.fromVerificationType(verificationType));
        this.slot = Assert.checkNotNullParam("slot", slot);
    }

    /// Constructs a stack slot node with explicit type kind and verification type.
    ///
    /// @param location the location (must not be {@code null})
    /// @param slot the stack slot (must not be {@code null})
    /// @param typeKind the type kind (must not be {@code null})
    /// @param verificationType the verification type info (must not be {@code null})
    public StackSlotNode(final Location location, final StackSlot slot, final TypeKind typeKind,
            final VerificationTypeInfo verificationType) {
        super(location, Util.fromVerificationType(typeKind, verificationType));
        this.slot = Assert.checkNotNullParam("slot", slot);
    }

    /// {@return the stack slot token associated with this node}
    public StackSlot slot() {
        return slot;
    }

    /// {@return the verification type info associated with this stack slot}
    public VerificationTypeInfo verificationType() {
        return type().verificationType();
    }
}
