package io.smallrye.simple_ir;

/// Exception thrown when the symbolic evaluation stack is in an invalid state for a stack manipulation operation
/// (e.g. mismatched Category 1/2 slot sizes during {@code swap} or {@code dup2_x2}).
public final class InvalidStackStateException extends SimpleIRException {

    /// Constructs a new {@code InvalidStackStateException} with the specified message.
    ///
    /// @param message the detail message
    public InvalidStackStateException(final String message) {
        super(message);
    }

    /// Constructs a new {@code InvalidStackStateException} with the specified message and cause.
    ///
    /// @param message the detail message
    /// @param cause the cause
    public InvalidStackStateException(final String message, final Throwable cause) {
        super(message, cause);
    }
}
