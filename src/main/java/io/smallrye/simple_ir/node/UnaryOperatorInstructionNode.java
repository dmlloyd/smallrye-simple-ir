package io.smallrye.simple_ir.node;

import java.lang.classfile.Opcode;

import io.smallrye.common.constraint.Assert;
import io.smallrye.simple_ir.Location;
import io.smallrye.simple_ir.impl.Util;

/// An instruction node representing a unary operator instruction (e.g. {@code ineg}, {@code lneg}).
public final class UnaryOperatorInstructionNode extends InstructionNode {
    private final Opcode opcode;
    private final Node operandNode;

    /// Constructs a unary operator instruction node.
    ///
    /// @param location the location (must not be {@code null})
    /// @param opcode the unary operator opcode (must not be {@code null})
    /// @param operandNode the operand node (must not be {@code null})
    public UnaryOperatorInstructionNode(final Location location, final Opcode opcode, final Node operandNode) {
        super(location, Util.unaryOpType(opcode));
        this.opcode = Assert.checkNotNullParam("opcode", opcode);
        this.operandNode = Assert.checkNotNullParam("operandNode", operandNode);
    }

    /// {@return the operand node}
    public Node operandNode() {
        return operandNode;
    }

    @Override
    public InstructionNode withReplacedInput(final Node oldInput, final Node newInput) {
        Assert.checkNotNullParam("oldInput", oldInput);
        Assert.checkNotNullParam("newInput", newInput);
        final Node newOperand = replaceInput(operandNode, oldInput, newInput);
        if (newOperand != operandNode) {
            return new UnaryOperatorInstructionNode(location(), opcode, newOperand);
        }
        return this;
    }

    @Override
    public Opcode opcode() {
        return opcode;
    }
}
