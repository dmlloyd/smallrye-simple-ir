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
        super(location, Assert.checkNotNullParam("toType", toType));
        this.opcode = Assert.checkNotNullParam("opcode", opcode);
        this.fromType = Assert.checkNotNullParam("fromType", fromType);
        this.toType = toType;
        final boolean valid = switch (opcode) {
            case I2L -> fromType == TypeKind.INT && toType == TypeKind.LONG;
            case I2F -> fromType == TypeKind.INT && toType == TypeKind.FLOAT;
            case I2D -> fromType == TypeKind.INT && toType == TypeKind.DOUBLE;
            case L2I -> fromType == TypeKind.LONG && toType == TypeKind.INT;
            case L2F -> fromType == TypeKind.LONG && toType == TypeKind.FLOAT;
            case L2D -> fromType == TypeKind.LONG && toType == TypeKind.DOUBLE;
            case F2I -> fromType == TypeKind.FLOAT && toType == TypeKind.INT;
            case F2L -> fromType == TypeKind.FLOAT && toType == TypeKind.LONG;
            case F2D -> fromType == TypeKind.FLOAT && toType == TypeKind.DOUBLE;
            case D2I -> fromType == TypeKind.DOUBLE && toType == TypeKind.INT;
            case D2L -> fromType == TypeKind.DOUBLE && toType == TypeKind.LONG;
            case D2F -> fromType == TypeKind.DOUBLE && toType == TypeKind.FLOAT;
            case I2B -> fromType == TypeKind.INT && toType == TypeKind.BYTE;
            case I2C -> fromType == TypeKind.INT && toType == TypeKind.CHAR;
            case I2S -> fromType == TypeKind.INT && toType == TypeKind.SHORT;
            default -> throw new IllegalArgumentException("Unsupported conversion opcode: " + opcode);
        };
        if (!valid) {
            throw new IllegalArgumentException(
                    "Conversion opcode " + opcode + " is incompatible with " + fromType + " -> " + toType);
        }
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
        final Node newOperand = replaceInput(operandNode, oldInput, newInput);
        if (newOperand != operandNode) {
            return new ConvertInstructionNode(location(), opcode, fromType, toType, newOperand);
        }
        return this;
    }

    @Override
    public Opcode opcode() {
        return opcode;
    }
}
