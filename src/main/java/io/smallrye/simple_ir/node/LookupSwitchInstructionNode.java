package io.smallrye.simple_ir.node;

import java.lang.classfile.Opcode;
import java.util.List;
import java.util.Map;

import io.smallrye.common.constraint.Assert;
import io.smallrye.simple_ir.BlockRef;
import io.smallrye.simple_ir.Location;
import io.smallrye.simple_ir.StackSlot;

/// An instruction node representing a sparse integer lookup switch ({@code lookupswitch}).
public final class LookupSwitchInstructionNode extends SwitchInstructionNode {

    /// Constructs a lookupswitch instruction node.
    ///
    /// @param location the location (must not be {@code null})
    /// @param keyNode the switch selector key node (must not be {@code null})
    /// @param defaultBlock the default target block reference (must not be {@code null})
    /// @param defaultArgs the default target arguments (must not be {@code null})
    /// @param cases the sparse case branches (must not be {@code null})
    public LookupSwitchInstructionNode(final Location location, final Node keyNode,
            final BlockRef defaultBlock, final Map<StackSlot, Node> defaultArgs, final List<SwitchCase> cases) {
        super(location, keyNode, defaultBlock, defaultArgs, cases);
        final List<SwitchCase> validatedCases = cases();
        for (int i = 1; i < validatedCases.size(); i++) {
            final int prev = validatedCases.get(i - 1).caseValue();
            final int curr = validatedCases.get(i).caseValue();
            if (curr <= prev) {
                throw new IllegalArgumentException(
                        "LookupSwitch cases must be strictly ascending, found " + prev + " followed by " + curr);
            }
        }
    }

    @Override
    public InstructionNode withReplacedInput(final Node oldInput, final Node newInput) {
        Assert.checkNotNullParam("oldInput", oldInput);
        Assert.checkNotNullParam("newInput", newInput);
        final Node newKey = keyNode() == oldInput ? newInput : keyNode();
        final Map<StackSlot, Node> newDefArgs = replaceInMap(defaultArgs(), oldInput, newInput);
        final List<SwitchCase> newCases = replaceInCases(cases(), oldInput, newInput);
        if (newKey != keyNode() || newDefArgs != defaultArgs() || newCases != cases()) {
            return new LookupSwitchInstructionNode(location(), newKey, defaultBlock(), newDefArgs, newCases);
        }
        return this;
    }

    @Override
    public Opcode opcode() {
        return Opcode.LOOKUPSWITCH;
    }
}
