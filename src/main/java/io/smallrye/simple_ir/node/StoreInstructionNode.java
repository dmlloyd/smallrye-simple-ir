package io.smallrye.simple_ir.node;

import java.lang.classfile.Opcode;

import io.smallrye.common.constraint.Assert;
import io.smallrye.simple_ir.LocalSlot;
import io.smallrye.simple_ir.Location;
import io.smallrye.simple_ir.impl.Util;
import io.smallrye.simple_ir.type.JavaTypes;

/// An instruction node representing a local variable store operation (e.g. {@code istore}, {@code astore}).
public final class StoreInstructionNode extends InstructionNode {
    private final Opcode opcode;
    private final LocalSlot slot;
    private final Node valueNode;

    /// Constructs a store instruction node.
    ///
    /// @param location the location (must not be {@code null})
    /// @param opcode the store opcode (must not be {@code null})
    /// @param slot the target local slot (must not be {@code null})
    /// @param valueNode the value node to store (must not be {@code null})
    public StoreInstructionNode(final Location location, final Opcode opcode, final LocalSlot slot, final Node valueNode) {
        super(location, JavaTypes.JT_VOID);
        this.opcode = Assert.checkNotNullParam("opcode", opcode);
        this.slot = Assert.checkNotNullParam("slot", slot);
        if (Util.storeOpcodeTypeKind(opcode) != slot.typeKind().asLoadable()) {
            throw new IllegalArgumentException("Store opcode " + opcode + " is incompatible with slot type " + slot.type());
        }
        this.valueNode = Assert.checkNotNullParam("valueNode", valueNode);
    }

    /// {@return the target local slot token}
    public LocalSlot slot() {
        return slot;
    }

    /// {@return the value node being stored}
    public Node valueNode() {
        return valueNode;
    }

    @Override
    public InstructionNode withReplacedInput(final Node oldInput, final Node newInput) {
        Assert.checkNotNullParam("oldInput", oldInput);
        Assert.checkNotNullParam("newInput", newInput);
        final Node newVal = replaceInput(valueNode, oldInput, newInput);
        if (newVal != valueNode) {
            return new StoreInstructionNode(location(), opcode, slot, newVal);
        }
        return this;
    }

    @Override
    public Opcode opcode() {
        return opcode;
    }
}
