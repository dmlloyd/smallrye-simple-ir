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

    /// Returns a copy of this node with occurrences of {@code oldInput} replaced by {@code newInput}.
    ///
    /// @param oldInput the input node to replace (must not be {@code null})
    /// @param newInput the replacement node (must not be {@code null})
    /// @return the updated node, or {@code this} if unchanged
    public InitializedNode withReplacedInput(final Node oldInput, final Node newInput) {
        Assert.checkNotNullParam("oldInput", oldInput);
        Assert.checkNotNullParam("newInput", newInput);
        final Node newUninit = InstructionNode.replaceInput(uninitializedNode, oldInput, newInput);
        final Node replacedInvoke = InstructionNode.replaceInput(initInvokeNode, oldInput, newInput);
        if (!(replacedInvoke instanceof InvokeInstructionNode newInitInvoke)) {
            throw new IllegalArgumentException(
                    "Replacement for initInvokeNode must be an InvokeInstructionNode: " + replacedInvoke);
        }
        if (newUninit != uninitializedNode || newInitInvoke != initInvokeNode) {
            return new InitializedNode(location(), type(), newUninit, newInitInvoke);
        }
        return this;
    }
}
