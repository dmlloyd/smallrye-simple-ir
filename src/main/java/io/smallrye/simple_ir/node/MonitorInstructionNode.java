package io.smallrye.simple_ir.node;

import java.lang.classfile.Opcode;

import io.smallrye.common.constraint.Assert;
import io.smallrye.simple_ir.Location;
import io.smallrye.simple_ir.type.JavaTypes;

/// An instruction node representing a monitor synchronization operation ({@code monitorenter} or {@code monitorexit}).
public final class MonitorInstructionNode extends InstructionNode {
    private final Opcode opcode;
    private final Node objectNode;

    /// Constructs a monitor instruction node.
    ///
    /// @param location the location (must not be {@code null})
    /// @param opcode the monitor opcode (must not be {@code null})
    /// @param objectNode the object reference node (must not be {@code null})
    public MonitorInstructionNode(final Location location, final Opcode opcode, final Node objectNode) {
        super(location, JavaTypes.JT_VOID);
        this.opcode = Assert.checkNotNullParam("opcode", opcode);
        if (opcode != Opcode.MONITORENTER && opcode != Opcode.MONITOREXIT) {
            throw new IllegalArgumentException("Unsupported monitor opcode: " + opcode);
        }
        this.objectNode = Assert.checkNotNullParam("objectNode", objectNode);
    }

    /// {@return the object reference node}
    public Node objectNode() {
        return objectNode;
    }

    @Override
    public InstructionNode withReplacedInput(final Node oldInput, final Node newInput) {
        Assert.checkNotNullParam("oldInput", oldInput);
        Assert.checkNotNullParam("newInput", newInput);
        final Node newObj = replaceInput(objectNode, oldInput, newInput);
        if (newObj != objectNode) {
            return new MonitorInstructionNode(location(), opcode, newObj);
        }
        return this;
    }

    @Override
    public Opcode opcode() {
        return opcode;
    }
}
