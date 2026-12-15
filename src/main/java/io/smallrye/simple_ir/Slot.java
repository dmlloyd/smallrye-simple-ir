package io.smallrye.simple_ir;

/// Represents an abstract slot token used to identify block parameters and variable locations.
public abstract sealed class Slot permits LocalSlot, StackSlot {

    /// Constructs a new slot token.
    protected Slot() {
    }

    @Override
    public abstract boolean equals(Object obj);

    @Override
    public abstract int hashCode();
}
