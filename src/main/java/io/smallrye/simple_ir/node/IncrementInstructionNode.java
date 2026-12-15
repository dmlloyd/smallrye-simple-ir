package io.smallrye.simple_ir.node;

import java.lang.classfile.Opcode;

import io.smallrye.common.constraint.Assert;
import io.smallrye.simple_ir.LocalSlot;
import io.smallrye.simple_ir.Location;
import io.smallrye.simple_ir.type.JavaTypes;

/// An instruction node representing a local variable increment operation ({@code iinc}).
public final class IncrementInstructionNode extends InstructionNode {
    private final LocalSlot slot;
    private final int increment;

    /// Constructs an increment instruction node.
    ///
    /// @param location the location (must not be {@code null})
    /// @param slot the local slot to increment (must not be {@code null})
    /// @param increment the signed constant amount to increment by
    public IncrementInstructionNode(final Location location, final LocalSlot slot, final int increment) {
        super(location, JavaTypes.JT_VOID);
        this.slot = Assert.checkNotNullParam("slot", slot);
        this.increment = increment;
    }

    /// {@return the local slot token being incremented}
    public LocalSlot slot() {
        return slot;
    }

    /// {@return the signed increment value}
    public int increment() {
        return increment;
    }

    @Override
    public InstructionNode withReplacedInput(final Node oldInput, final Node newInput) {
        return this;
    }

    @Override
    public Opcode opcode() {
        return Opcode.IINC;
    }
}
