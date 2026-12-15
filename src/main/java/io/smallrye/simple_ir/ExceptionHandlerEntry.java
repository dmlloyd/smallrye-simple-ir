package io.smallrye.simple_ir;

import java.lang.constant.ClassDesc;
import java.util.Objects;

import io.smallrye.common.constraint.Assert;
import io.smallrye.simple_ir.impl.Util;

/// Represents an in-scope exception handler entry for a basic block.
///
/// @param catchType the caught exception class descriptor, or {@code null} if this handler catches all throwables (such as a {@code finally} block)
/// @param handlerBlock the target basic block reference that handles the caught exception (must not be {@code null})
public record ExceptionHandlerEntry(ClassDesc catchType, BlockRef handlerBlock) {

    /// Constructs a new exception handler entry.
    ///
    /// @param catchType the caught exception class descriptor (may be {@code null})
    /// @param handlerBlock the target handler block reference (must not be {@code null})
    public ExceptionHandlerEntry {
        Assert.checkNotNullParam("handlerBlock", handlerBlock);
    }

    @Override
    public boolean equals(final Object obj) {
        return obj instanceof ExceptionHandlerEntry other && equals(other);
    }

    /// Compares this exception handler entry to another for equality.
    ///
    /// @param other the other exception handler entry
    /// @return {@code true} if equal, {@code false} otherwise
    public boolean equals(final ExceptionHandlerEntry other) {
        return this == other || other != null && Objects.equals(handlerBlock, other.handlerBlock)
                && Util.descEquals(catchType, other.catchType);
    }

    @Override
    public int hashCode() {
        return Objects.hash(catchType != null ? catchType.descriptorString() : null, handlerBlock);
    }
}
