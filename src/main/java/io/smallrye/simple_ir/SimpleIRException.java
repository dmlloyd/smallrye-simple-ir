package io.smallrye.simple_ir;

/// Root exception representing errors encountered during SmallRye Simple IR parsing, simulation, or transformation.
public class SimpleIRException extends IllegalStateException {

    /// Constructs a new {@code SimpleIRException} with the specified message.
    ///
    /// @param message the detail message
    public SimpleIRException(final String message) {
        super(message);
    }

    /// Constructs a new {@code SimpleIRException} with the specified message and cause.
    ///
    /// @param message the detail message
    /// @param cause the cause
    public SimpleIRException(final String message, final Throwable cause) {
        super(message, cause);
    }
}
