package io.smallrye.simple_ir.node;

import java.lang.classfile.Opcode;

import io.smallrye.common.constraint.Assert;
import io.smallrye.simple_ir.Location;
import io.smallrye.simple_ir.type.JavaTypes;

/// An instruction node representing a method return operation (e.g. {@code return}, {@code ireturn}, {@code areturn}).
public final class ReturnInstructionNode extends InstructionNode {
    private final Opcode opcode;
    private final Node returnValueNode;

    /// Constructs a return instruction node.
    ///
    /// @param location the location (must not be {@code null})
    /// @param opcode the return opcode (must not be {@code null})
    /// @param returnValueNode the return value node (must not be {@code null} for value-returning opcodes; {@code null} for {@code return})
    public ReturnInstructionNode(final Location location, final Opcode opcode, final Node returnValueNode) {
        super(location, JavaTypes.JT_VOID);
        this.opcode = Assert.checkNotNullParam("opcode", opcode);
        switch (opcode) {
            case RETURN -> {
                if (returnValueNode != null) {
                    throw new IllegalArgumentException("RETURN instruction cannot have a return value");
                }
            }
            case IRETURN, LRETURN, FRETURN, DRETURN, ARETURN -> {
                if (returnValueNode == null) {
                    throw new IllegalArgumentException("Return value cannot be null for opcode: " + opcode);
                }
            }
            default -> throw new IllegalArgumentException("Unsupported return opcode: " + opcode);
        }
        this.returnValueNode = returnValueNode;
    }

    /// Constructs a {@code return} void instruction node.
    ///
    /// @param location the location (must not be {@code null})
    public ReturnInstructionNode(final Location location) {
        this(location, Opcode.RETURN, null);
    }

    /// {@return the return value node, or {@code null} if this is a void return}
    public Node returnValueNode() {
        return returnValueNode;
    }

    @Override
    public InstructionNode withReplacedInput(final Node oldInput, final Node newInput) {
        Assert.checkNotNullParam("oldInput", oldInput);
        Assert.checkNotNullParam("newInput", newInput);
        final Node newRet = replaceInput(returnValueNode, oldInput, newInput);
        if (newRet != returnValueNode) {
            return new ReturnInstructionNode(location(), opcode, newRet);
        }
        return this;
    }

    @Override
    public Opcode opcode() {
        return opcode;
    }
}
