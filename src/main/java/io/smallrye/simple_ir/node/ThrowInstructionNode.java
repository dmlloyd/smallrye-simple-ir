package io.smallrye.simple_ir.node;

import java.lang.classfile.Opcode;

import io.smallrye.common.constraint.Assert;
import io.smallrye.simple_ir.Location;
import io.smallrye.simple_ir.type.JavaTypes;

/// An instruction node representing explicit exception throwing ({@code athrow}).
public final class ThrowInstructionNode extends InstructionNode {
    private final Node exceptionNode;

    /// Constructs a throw instruction node.
    ///
    /// @param location the location (must not be {@code null})
    /// @param exceptionNode the exception object node (must not be {@code null})
    public ThrowInstructionNode(final Location location, final Node exceptionNode) {
        super(location, JavaTypes.JT_VOID);
        this.exceptionNode = Assert.checkNotNullParam("exceptionNode", exceptionNode);
    }

    /// {@return the exception object node}
    public Node exceptionNode() {
        return exceptionNode;
    }

    @Override
    public InstructionNode withReplacedInput(final Node oldInput, final Node newInput) {
        Assert.checkNotNullParam("oldInput", oldInput);
        Assert.checkNotNullParam("newInput", newInput);
        final Node newEx = replaceInput(exceptionNode, oldInput, newInput);
        if (newEx != exceptionNode) {
            return new ThrowInstructionNode(location(), newEx);
        }
        return this;
    }

    @Override
    public Opcode opcode() {
        return Opcode.ATHROW;
    }
}
