package io.smallrye.simple_ir;

/// Represents a source and/or bytecode location for a node.
public interface Location {

    /// Represents an unknown or nonexistent location.
    Location NONE = of(-1, -1, -1, -1, -1);

    /// {@return the bytecode index (BCI) associated with this location, or -1 if unknown}
    int bci();

    /// {@return the 1-based start line number, or -1 if unknown}
    int startLineNumber();

    /// {@return the 1-based start column number, or -1 if unknown}
    int startColumnNumber();

    /// {@return the 1-based end line number, or -1 if unknown}
    int endLineNumber();

    /// {@return the 1-based end column number, or -1 if unknown}
    int endColumnNumber();

    /// Creates a location with the given BCI and no source coordinates.
    ///
    /// @param bci the bytecode index
    /// @return a location with the given BCI
    static Location ofBci(final int bci) {
        return of(bci, -1, -1, -1, -1);
    }

    /// Creates a location with the given line number and BCI.
    ///
    /// @param bci the bytecode index
    /// @param lineNumber the 1-based line number
    /// @return a location with the given line and BCI
    static Location ofLine(final int bci, final int lineNumber) {
        return of(bci, lineNumber, -1, -1, -1);
    }

    /// Creates a location with the given coordinates.
    ///
    /// @param bci the bytecode index
    /// @param startLine the 1-based start line number
    /// @param startColumn the 1-based start column number
    /// @param endLine the 1-based end line number
    /// @param endColumn the 1-based end column number
    /// @return a location with the given coordinates
    static Location of(final int bci, final int startLine, final int startColumn, final int endLine, final int endColumn) {
        return new LocationImpl(bci, startLine, startColumn, endLine, endColumn);
    }
}
