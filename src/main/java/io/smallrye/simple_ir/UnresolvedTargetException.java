package io.smallrye.simple_ir;

/// Exception thrown when a branch or jump target label cannot be resolved to a valid basic block.
public final class UnresolvedTargetException extends SimpleIRException {

    /// Constructs a new {@code UnresolvedTargetException} with the specified message.
    ///
    /// @param message the detail message
    public UnresolvedTargetException(final String message) {
        super(message);
    }

    /// Constructs a new {@code UnresolvedTargetException} with the specified message and cause.
    ///
    /// @param message the detail message
    /// @param cause the cause
    public UnresolvedTargetException(final String message, final Throwable cause) {
        super(message, cause);
    }
}
