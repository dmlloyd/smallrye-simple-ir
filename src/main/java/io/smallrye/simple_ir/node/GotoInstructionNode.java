package io.smallrye.simple_ir.node;

import java.lang.classfile.Opcode;
import java.util.LinkedHashMap;
import java.util.Map;

import io.smallrye.common.constraint.Assert;
import io.smallrye.simple_ir.BlockRef;
import io.smallrye.simple_ir.Location;
import io.smallrye.simple_ir.StackSlot;
import io.smallrye.simple_ir.type.JavaTypes;

/// An instruction node representing an unconditional jump instruction (e.g. {@code goto}, {@code goto_w}).
public final class GotoInstructionNode extends InstructionNode {
    private final Opcode opcode;
    private final BlockRef targetBlock;
    private final Map<StackSlot, Node> targetArgs;

    /// Constructs an unconditional goto instruction node.
    ///
    /// @param location the location (must not be {@code null})
    /// @param opcode the goto opcode (must not be {@code null})
    /// @param targetBlock the target basic block reference (must not be {@code null})
    /// @param targetArgs the arguments passed to the target block's stack slots (must not be {@code null})
    public GotoInstructionNode(final Location location, final Opcode opcode, final BlockRef targetBlock,
            final Map<StackSlot, Node> targetArgs) {
        super(location, JavaTypes.JT_VOID);
        this.opcode = Assert.checkNotNullParam("opcode", opcode);
        if (opcode != Opcode.GOTO && opcode != Opcode.GOTO_W) {
            throw new IllegalArgumentException("Unsupported goto opcode: " + opcode);
        }
        this.targetBlock = Assert.checkNotNullParam("targetBlock", targetBlock);
        this.targetArgs = Map.copyOf(Assert.checkNotNullParam("targetArgs", targetArgs));
    }

    /// Constructs a standard {@code goto} instruction node without target arguments.
    ///
    /// @param location the location (must not be {@code null})
    /// @param targetBlock the target basic block reference (must not be {@code null})
    public GotoInstructionNode(final Location location, final BlockRef targetBlock) {
        this(location, Opcode.GOTO, targetBlock, Map.of());
    }

    /// {@return the target block reference}
    public BlockRef targetBlock() {
        return targetBlock;
    }

    /// {@return the arguments passed to the target block's stack parameters}
    public Map<StackSlot, Node> targetArgs() {
        return targetArgs;
    }

    @Override
    public InstructionNode withReplacedInput(final Node oldInput, final Node newInput) {
        Assert.checkNotNullParam("oldInput", oldInput);
        Assert.checkNotNullParam("newInput", newInput);
        final Map<StackSlot, Node> newArgs = replaceInMap(targetArgs, oldInput, newInput);
        if (newArgs != targetArgs) {
            return new GotoInstructionNode(location(), opcode, targetBlock, newArgs);
        }
        return this;
    }

    @Override
    public Opcode opcode() {
        return opcode;
    }

    private static Map<StackSlot, Node> replaceInMap(final Map<StackSlot, Node> map, final Node oldNode, final Node newNode) {
        if (!map.containsValue(oldNode)) {
            return map;
        }
        final Map<StackSlot, Node> result = new LinkedHashMap<>(map);
        for (final Map.Entry<StackSlot, Node> entry : result.entrySet()) {
            if (entry.getValue() == oldNode) {
                entry.setValue(newNode);
            }
        }
        return Map.copyOf(result);
    }
}
