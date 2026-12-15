package io.smallrye.simple_ir;

import java.util.List;
import java.util.stream.IntStream;

/// A slot token representing an evaluation stack parameter at a block entry.
public final class StackSlot extends Slot {
    private static final int CACHE_SIZE = 128;
    private static final List<StackSlot> CACHE = IntStream.range(0, CACHE_SIZE).mapToObj(StackSlot::new).toList();

    private final int index;

    private StackSlot(final int index) {
        this.index = index;
    }

    /// {@return the 0-based index of this stack slot at block entry}
    public int index() {
        return index;
    }

    /// Obtains a [StackSlot] for the given stack index, using cached instances for common indices.
    ///
    /// @param index the stack index (must be non-negative)
    /// @return the stack slot instance
    /// @throws IllegalArgumentException if {@code index} is negative
    public static StackSlot of(final int index) {
        if (index < 0) {
            throw new IllegalArgumentException("Stack slot index cannot be negative: " + index);
        }
        if (index < CACHE_SIZE) {
            return CACHE.get(index);
        }
        return new StackSlot(index);
    }

    @Override
    public boolean equals(final Object obj) {
        return obj instanceof StackSlot other && equals(other);
    }

    /// Checks equality against another [StackSlot].
    ///
    /// @param other the other stack slot
    /// @return {@code true} if equal, {@code false} otherwise
    public boolean equals(final StackSlot other) {
        return this == other || other != null && index == other.index;
    }

    @Override
    public int hashCode() {
        return index ^ 0x55555555;
    }

    @Override
    public String toString() {
        return "s" + index;
    }
}
