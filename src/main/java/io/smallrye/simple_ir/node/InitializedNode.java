package io.smallrye.simple_ir.node;

import io.smallrye.common.constraint.Assert;
import io.smallrye.simple_ir.Location;
import io.smallrye.simple_ir.type.JavaType;

/// A value node representing an object instance after its constructor ({@code <init>}) has executed,
/// transitioning the object reference from an uninitialized state to an initialized type.
public final class InitializedNode extends Node {
    private final Node uninitializedNode;
    private final InvokeInstructionNode initInvokeNode;

    /// Constructs an initialized object value node.
    ///
    /// @param location the location (must not be {@code null})
    /// @param type the initialized Java type (must not be {@code null})
    /// @param uninitializedNode the original uninitialized object reference node (must not be {@code null})
    /// @param initInvokeNode the constructor invocation node (must not be {@code null})
    public InitializedNode(final Location location, final JavaType type, final Node uninitializedNode,
            final InvokeInstructionNode initInvokeNode) {
        super(location, type);
        this.uninitializedNode = Assert.checkNotNullParam("uninitializedNode", uninitializedNode);
        this.initInvokeNode = Assert.checkNotNullParam("initInvokeNode", initInvokeNode);
    }

    /// {@return the original uninitialized object reference node}
    public Node uninitializedNode() {
        return uninitializedNode;
    }

    /// {@return the constructor invocation node that initialized this object}
    public InvokeInstructionNode initInvokeNode() {
        return initInvokeNode;
    }
}
