package io.smallrye.simple_ir.node;

import java.lang.classfile.Opcode;

import io.smallrye.common.constraint.Assert;
import io.smallrye.simple_ir.Location;
import io.smallrye.simple_ir.type.JavaTypes;

/// An instruction node representing the {@code arraylength} operation.
public final class ArrayLengthInstructionNode extends InstructionNode {
    private final Node arrayNode;

    /// Constructs an arraylength instruction node.
    ///
    /// @param location the location (must not be {@code null})
    /// @param arrayNode the array reference node (must not be {@code null})
    public ArrayLengthInstructionNode(final Location location, final Node arrayNode) {
        super(location, JavaTypes.JT_INT);
        this.arrayNode = Assert.checkNotNullParam("arrayNode", arrayNode);
    }

    /// {@return the array reference node}
    public Node arrayNode() {
        return arrayNode;
    }

    @Override
    public InstructionNode withReplacedInput(final Node oldInput, final Node newInput) {
        Assert.checkNotNullParam("oldInput", oldInput);
        Assert.checkNotNullParam("newInput", newInput);
        final Node newArr = replaceInput(arrayNode, oldInput, newInput);
        if (newArr != arrayNode) {
            return new ArrayLengthInstructionNode(location(), newArr);
        }
        return this;
    }

    @Override
    public Opcode opcode() {
        return Opcode.ARRAYLENGTH;
    }
}
