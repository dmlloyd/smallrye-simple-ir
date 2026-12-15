package io.smallrye.simple_ir.node;

import java.lang.classfile.Opcode;

import io.smallrye.common.constraint.Assert;
import io.smallrye.simple_ir.Location;
import io.smallrye.simple_ir.impl.Util;

/// An instruction node representing an array element load operation (e.g. {@code iaload}, {@code aaload}).
public final class ArrayLoadInstructionNode extends InstructionNode {
    private final Opcode opcode;
    private final Node arrayNode;
    private final Node indexNode;

    /// Constructs an array load instruction node.
    ///
    /// @param location the location (must not be {@code null})
    /// @param opcode the array load opcode (must not be {@code null})
    /// @param arrayNode the array reference node (must not be {@code null})
    /// @param indexNode the array index node (must not be {@code null})
    public ArrayLoadInstructionNode(final Location location, final Opcode opcode, final Node arrayNode, final Node indexNode) {
        super(location, Util.arrayLoadType(opcode, arrayNode != null ? arrayNode.type() : null));
        this.opcode = Assert.checkNotNullParam("opcode", opcode);
        this.arrayNode = Assert.checkNotNullParam("arrayNode", arrayNode);
        this.indexNode = Assert.checkNotNullParam("indexNode", indexNode);
    }

    /// {@return the array reference node}
    public Node arrayNode() {
        return arrayNode;
    }

    /// {@return the index node}
    public Node indexNode() {
        return indexNode;
    }

    @Override
    public InstructionNode withReplacedInput(final Node oldInput, final Node newInput) {
        Assert.checkNotNullParam("oldInput", oldInput);
        Assert.checkNotNullParam("newInput", newInput);
        final Node newArr = arrayNode == oldInput ? newInput : arrayNode;
        final Node newIdx = indexNode == oldInput ? newInput : indexNode;
        if (newArr != arrayNode || newIdx != indexNode) {
            return new ArrayLoadInstructionNode(location(), opcode, newArr, newIdx);
        }
        return this;
    }

    @Override
    public Opcode opcode() {
        return opcode;
    }
}
