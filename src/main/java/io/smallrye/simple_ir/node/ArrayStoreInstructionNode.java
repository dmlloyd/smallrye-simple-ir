package io.smallrye.simple_ir.node;

import java.lang.classfile.Opcode;

import io.smallrye.common.constraint.Assert;
import io.smallrye.simple_ir.Location;
import io.smallrye.simple_ir.type.JavaTypes;

/// An instruction node representing an array element store operation (e.g. {@code iastore}, {@code aastore}).
public final class ArrayStoreInstructionNode extends InstructionNode {
    private final Opcode opcode;
    private final Node arrayNode;
    private final Node indexNode;
    private final Node valueNode;

    /// Constructs an array store instruction node.
    ///
    /// @param location the location (must not be {@code null})
    /// @param opcode the array store opcode (must not be {@code null})
    /// @param arrayNode the array reference node (must not be {@code null})
    /// @param indexNode the array index node (must not be {@code null})
    /// @param valueNode the value node to store (must not be {@code null})
    public ArrayStoreInstructionNode(final Location location, final Opcode opcode, final Node arrayNode, final Node indexNode,
            final Node valueNode) {
        super(location, JavaTypes.JT_VOID);
        this.opcode = Assert.checkNotNullParam("opcode", opcode);
        switch (opcode) {
            case IASTORE, LASTORE, FASTORE, DASTORE, AASTORE, BASTORE, CASTORE, SASTORE -> {
            }
            default -> throw new IllegalArgumentException("Unsupported array store opcode: " + opcode);
        }
        this.arrayNode = Assert.checkNotNullParam("arrayNode", arrayNode);
        this.indexNode = Assert.checkNotNullParam("indexNode", indexNode);
        this.valueNode = Assert.checkNotNullParam("valueNode", valueNode);
    }

    /// {@return the array reference node}
    public Node arrayNode() {
        return arrayNode;
    }

    /// {@return the index node}
    public Node indexNode() {
        return indexNode;
    }

    /// {@return the value node being stored}
    public Node valueNode() {
        return valueNode;
    }

    @Override
    public InstructionNode withReplacedInput(final Node oldInput, final Node newInput) {
        Assert.checkNotNullParam("oldInput", oldInput);
        Assert.checkNotNullParam("newInput", newInput);
        final Node newArr = arrayNode == oldInput ? newInput : arrayNode;
        final Node newIdx = indexNode == oldInput ? newInput : indexNode;
        final Node newVal = valueNode == oldInput ? newInput : valueNode;
        if (newArr != arrayNode || newIdx != indexNode || newVal != valueNode) {
            return new ArrayStoreInstructionNode(location(), opcode, newArr, newIdx, newVal);
        }
        return this;
    }

    @Override
    public Opcode opcode() {
        return opcode;
    }
}
