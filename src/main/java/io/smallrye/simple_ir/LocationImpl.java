package io.smallrye.simple_ir;

/// Internal immutable implementation of [Location].
record LocationImpl(int bci, int startLineNumber, int startColumnNumber, int endLineNumber,
        int endColumnNumber) implements Location {
    @Override
    public boolean equals(final Object obj) {
        return obj instanceof LocationImpl other && equals(other);
    }

    /// Checks equality against another [LocationImpl].
    ///
    /// @param other the other location
    /// @return {@code true} if equal, {@code false} otherwise
    public boolean equals(final LocationImpl other) {
        return this == other || other != null && bci == other.bci && startLineNumber == other.startLineNumber
                && startColumnNumber == other.startColumnNumber && endLineNumber == other.endLineNumber
                && endColumnNumber == other.endColumnNumber;
    }
}
