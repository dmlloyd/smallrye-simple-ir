package io.smallrye.simple_ir.node;

import java.lang.classfile.Opcode;

import io.smallrye.simple_ir.Location;
import io.smallrye.simple_ir.type.JavaTypes;

/// An instruction node representing a no-op instruction ({@code nop}).
public final class NopInstructionNode extends InstructionNode {

    /// Constructs a nop instruction node.
    ///
    /// @param location the location (must not be {@code null})
    public NopInstructionNode(final Location location) {
        super(location, JavaTypes.JT_VOID);
    }

    /// Constructs a nop instruction node with no location.
    public NopInstructionNode() {
        this(Location.NONE);
    }

    @Override
    public InstructionNode withReplacedInput(final Node oldInput, final Node newInput) {
        return this;
    }

    @Override
    public Opcode opcode() {
        return Opcode.NOP;
    }
}
