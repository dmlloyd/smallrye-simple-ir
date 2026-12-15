package io.smallrye.simple_ir;

/// Exception thrown when accessing an invalid or uninitialized local variable slot during simulation.
public final class InvalidLocalSlotException extends SimpleIRException {

    /// Constructs a new {@code InvalidLocalSlotException} with the specified message.
    ///
    /// @param message the detail message
    public InvalidLocalSlotException(final String message) {
        super(message);
    }

    /// Constructs a new {@code InvalidLocalSlotException} with the specified message and cause.
    ///
    /// @param message the detail message
    /// @param cause the cause
    public InvalidLocalSlotException(final String message, final Throwable cause) {
        super(message, cause);
    }
}
