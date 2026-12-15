package io.smallrye.simple_ir.node;

import java.lang.classfile.TypeKind;

import io.smallrye.common.constraint.Assert;
import io.smallrye.simple_ir.Location;
import io.smallrye.simple_ir.impl.Util;
import io.smallrye.simple_ir.type.JavaType;

/// The abstract base class for all nodes in the Simple IR graph.
public abstract sealed class Node
        permits ConstantNode, InitializedNode, InstructionNode, LocalSlotNode, StackSlotNode, StartNode {
    private final Location location;
    private final JavaType type;

    /// Constructs a new node with a [JavaType].
    ///
    /// @param location the location of this node (must not be {@code null})
    /// @param type the Java type produced by this node (must not be {@code null})
    protected Node(final Location location, final JavaType type) {
        this.location = Assert.checkNotNullParam("location", location);
        this.type = Assert.checkNotNullParam("type", type);
    }

    /// Constructs a new node with a [TypeKind].
    ///
    /// @param location the location of this node (must not be {@code null})
    /// @param typeKind the type kind produced by this node (must not be {@code null})
    protected Node(final Location location, final TypeKind typeKind) {
        this(location, Util.defaultTypeFor(typeKind));
    }

    /// {@return the location of this node}
    public Location location() {
        return location;
    }

    /// {@return the Java type produced by this node}
    public JavaType type() {
        return type;
    }

    /// {@return the computational type kind of the value produced by this node}
    public TypeKind typeKind() {
        return type.typeKind();
    }

    /// {@return {@code true} if this node produces no value (i.e. has {@link TypeKind#VOID}), or {@code false} otherwise}
    public boolean isVoid() {
        return type.isVoid();
    }

    /// {@return the bytecode index associated with this node's location, or -1 if unknown}
    public int bci() {
        return location.bci();
    }
}
