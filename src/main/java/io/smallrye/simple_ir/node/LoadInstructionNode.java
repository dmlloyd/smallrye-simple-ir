package io.smallrye.simple_ir.node;

import java.lang.classfile.Opcode;

import io.smallrye.common.constraint.Assert;
import io.smallrye.simple_ir.LocalSlot;
import io.smallrye.simple_ir.Location;

/// An instruction node representing a local variable load operation (e.g. {@code iload}, {@code aload}).
public final class LoadInstructionNode extends InstructionNode {
    private final Opcode opcode;
    private final LocalSlot slot;

    /// Constructs a load instruction node.
    ///
    /// @param location the location (must not be {@code null})
    /// @param opcode the load opcode (must not be {@code null})
    /// @param slot the local slot being loaded (must not be {@code null})
    public LoadInstructionNode(final Location location, final Opcode opcode, final LocalSlot slot) {
        super(location, slot.type());
        this.opcode = Assert.checkNotNullParam("opcode", opcode);
        this.slot = Assert.checkNotNullParam("slot", slot);
    }

    /// {@return the local slot token being loaded}
    public LocalSlot slot() {
        return slot;
    }

    @Override
    public InstructionNode withReplacedInput(final Node oldInput, final Node newInput) {
        return this;
    }

    @Override
    public Opcode opcode() {
        return opcode;
    }
}
