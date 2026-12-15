package io.smallrye.simple_ir.node;

import java.lang.classfile.Opcode;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

import io.smallrye.common.constraint.Assert;
import io.smallrye.simple_ir.BlockRef;
import io.smallrye.simple_ir.Location;
import io.smallrye.simple_ir.StackSlot;

/// An instruction node representing a contiguous integer table switch ({@code tableswitch}).
public final class TableSwitchInstructionNode extends SwitchInstructionNode {
    private final int lowValue;
    private final int highValue;

    /// Constructs a tableswitch instruction node.
    ///
    /// @param location the location (must not be {@code null})
    /// @param keyNode the switch selector key node (must not be {@code null})
    /// @param lowValue the minimum case index
    /// @param highValue the maximum case index
    /// @param defaultBlock the default target block reference (must not be {@code null})
    /// @param defaultArgs the default target arguments (must not be {@code null})
    /// @param cases the case branches (must not be {@code null})
    public TableSwitchInstructionNode(final Location location, final Node keyNode,
            final int lowValue, final int highValue, final BlockRef defaultBlock, final Map<StackSlot, Node> defaultArgs,
            final List<SwitchCase> cases) {
        super(location, keyNode, defaultBlock, defaultArgs, cases);
        if (lowValue > highValue) {
            throw new IllegalArgumentException("lowValue (" + lowValue + ") cannot exceed highValue (" + highValue + ")");
        }
        final Set<Integer> seen = new HashSet<>(cases().size());
        for (final SwitchCase sc : cases()) {
            final int val = sc.caseValue();
            if (val < lowValue || val > highValue) {
                throw new IllegalArgumentException(
                        "Switch case value " + val + " out of range [" + lowValue + ", " + highValue + "]");
            }
            if (!seen.add(Integer.valueOf(val))) {
                throw new IllegalArgumentException("Duplicate switch case value: " + val);
            }
        }
        this.lowValue = lowValue;
        this.highValue = highValue;
    }

    /// {@return the minimum case value}
    public int lowValue() {
        return lowValue;
    }

    /// {@return the maximum case value}
    public int highValue() {
        return highValue;
    }

    @Override
    public InstructionNode withReplacedInput(final Node oldInput, final Node newInput) {
        Assert.checkNotNullParam("oldInput", oldInput);
        Assert.checkNotNullParam("newInput", newInput);
        final Node newKey = keyNode() == oldInput ? newInput : keyNode();
        final Map<StackSlot, Node> newDefArgs = replaceInMap(defaultArgs(), oldInput, newInput);
        final List<SwitchCase> newCases = replaceInCases(cases(), oldInput, newInput);

        if (newKey != keyNode() || newDefArgs != defaultArgs() || newCases != cases()) {
            return new TableSwitchInstructionNode(location(), newKey, lowValue, highValue, defaultBlock(), newDefArgs,
                    newCases);
        }
        return this;
    }

    @Override
    public Opcode opcode() {
        return Opcode.TABLESWITCH;
    }
}
