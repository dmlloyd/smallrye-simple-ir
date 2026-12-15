package io.smallrye.simple_ir.node;

import java.lang.classfile.Opcode;
import java.lang.classfile.TypeKind;

import io.smallrye.common.constraint.Assert;
import io.smallrye.simple_ir.Location;

/// An instruction node representing a primitive type conversion (e.g. {@code i2l}, {@code f2d}, {@code i2b}).
public final class ConvertInstructionNode extends InstructionNode {
    private final Opcode opcode;
    private final TypeKind fromType;
    private final TypeKind toType;
    private final Node operandNode;

    /// Constructs a convert instruction node.
    ///
    /// @param location the location (must not be {@code null})
    /// @param opcode the conversion opcode (must not be {@code null})
    /// @param fromType the source type kind (must not be {@code null})
    /// @param toType the target type kind (must not be {@code null})
    /// @param operandNode the operand node to convert (must not be {@code null})
    public ConvertInstructionNode(final Location location, final Opcode opcode,
            final TypeKind fromType, final TypeKind toType, final Node operandNode) {
        super(location, toType);
        this.opcode = Assert.checkNotNullParam("opcode", opcode);
        this.fromType = Assert.checkNotNullParam("fromType", fromType);
        this.toType = Assert.checkNotNullParam("toType", toType);
        this.operandNode = Assert.checkNotNullParam("operandNode", operandNode);
    }

    /// {@return the source type kind}
    public TypeKind fromType() {
        return fromType;
    }

    /// {@return the target type kind}
    public TypeKind toType() {
        return toType;
    }

    /// {@return the operand node}
    public Node operandNode() {
        return operandNode;
    }

    @Override
    public InstructionNode withReplacedInput(final Node oldInput, final Node newInput) {
        Assert.checkNotNullParam("oldInput", oldInput);
        Assert.checkNotNullParam("newInput", newInput);
        if (operandNode == oldInput) {
            return new ConvertInstructionNode(location(), opcode, fromType, toType, newInput);
        }
        return this;
    }

    @Override
    public Opcode opcode() {
        return opcode;
    }
}
