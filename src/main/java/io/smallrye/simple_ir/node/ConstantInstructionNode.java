package io.smallrye.simple_ir.node;

import java.lang.classfile.Opcode;
import java.lang.constant.ConstantDesc;

import io.smallrye.common.constraint.Assert;
import io.smallrye.simple_ir.Location;
import io.smallrye.simple_ir.impl.Util;

/// An instruction node representing a constant load instruction (e.g. {@code ldc}, {@code iconst_0}, {@code bipush}, {@code aconst_null}).
public final class ConstantInstructionNode extends InstructionNode {
    private final Opcode opcode;
    private final ConstantDesc constantValue;

    /// Constructs a constant instruction node.
    ///
    /// @param location the location (must not be {@code null})
    /// @param opcode the constant opcode (must not be {@code null})
    /// @param constantValue the constant value descriptor (may be {@code null} for {@code aconst_null})
    public ConstantInstructionNode(final Location location, final Opcode opcode, final ConstantDesc constantValue) {
        super(location, Util.constantType(opcode, constantValue));
        this.opcode = Assert.checkNotNullParam("opcode", opcode);
        this.constantValue = constantValue;
    }

    /// {@return the constant value descriptor, or {@code null} if representing {@code null}}
    public ConstantDesc constantValue() {
        return constantValue;
    }

    @Override
    public InstructionNode withReplacedInput(final Node oldInput, final Node newInput) {
        return this;
    }

    @Override
    public Opcode opcode() {
        return opcode;
    }
}
