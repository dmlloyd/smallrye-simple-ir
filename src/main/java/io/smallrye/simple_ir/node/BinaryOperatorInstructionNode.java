package io.smallrye.simple_ir.node;

import java.lang.classfile.Opcode;

import io.smallrye.common.constraint.Assert;
import io.smallrye.simple_ir.Location;
import io.smallrye.simple_ir.impl.Util;

/// An instruction node representing a binary operator instruction (e.g. {@code iadd}, {@code lmul}, {@code lcmp}).
public final class BinaryOperatorInstructionNode extends InstructionNode {
    private final Opcode opcode;
    private final Node leftNode;
    private final Node rightNode;

    /// Constructs a binary operator instruction node.
    ///
    /// @param location the location (must not be {@code null})
    /// @param opcode the operator opcode (must not be {@code null})
    /// @param leftNode the left operand node (must not be {@code null})
    /// @param rightNode the right operand node (must not be {@code null})
    public BinaryOperatorInstructionNode(final Location location, final Opcode opcode, final Node leftNode,
            final Node rightNode) {
        super(location, Util.binaryOpType(opcode));
        this.opcode = Assert.checkNotNullParam("opcode", opcode);
        this.leftNode = Assert.checkNotNullParam("leftNode", leftNode);
        this.rightNode = Assert.checkNotNullParam("rightNode", rightNode);
    }

    /// {@return the left operand node}
    public Node leftNode() {
        return leftNode;
    }

    /// {@return the right operand node}
    public Node rightNode() {
        return rightNode;
    }

    @Override
    public InstructionNode withReplacedInput(final Node oldInput, final Node newInput) {
        Assert.checkNotNullParam("oldInput", oldInput);
        Assert.checkNotNullParam("newInput", newInput);
        final Node newLeft = leftNode == oldInput ? newInput : leftNode;
        final Node newRight = rightNode == oldInput ? newInput : rightNode;
        if (newLeft != leftNode || newRight != rightNode) {
            return new BinaryOperatorInstructionNode(location(), opcode, newLeft, newRight);
        }
        return this;
    }

    @Override
    public Opcode opcode() {
        return opcode;
    }
}
