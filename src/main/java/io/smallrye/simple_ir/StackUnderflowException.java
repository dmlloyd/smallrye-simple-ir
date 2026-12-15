package io.smallrye.simple_ir;

import java.lang.classfile.Opcode;

/// Exception thrown when a bytecode instruction or stack operation attempts to pop more operands
/// than are currently available on the symbolic evaluation stack.
public final class StackUnderflowException extends SimpleIRException {

    /// Constructs a new {@code StackUnderflowException} with the specified message.
    ///
    /// @param message the detail message
    public StackUnderflowException(final String message) {
        super(message);
    }

    /// Constructs a new {@code StackUnderflowException} indicating opcode, location, and operand counts.
    ///
    /// @param opcode the instruction opcode
    /// @param location the instruction location
    /// @param required the number of required stack operands
    /// @param available the number of available stack operands
    public StackUnderflowException(final Opcode opcode, final Location location, final int required, final int available) {
        super("Operand stack underflow for opcode " + opcode + " at " + location
                + " (required " + required + ", available " + available + ")");
    }
}
