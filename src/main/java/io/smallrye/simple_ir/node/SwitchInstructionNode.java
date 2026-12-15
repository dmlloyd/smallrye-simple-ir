package io.smallrye.simple_ir.node;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;

import io.smallrye.common.constraint.Assert;
import io.smallrye.simple_ir.BlockRef;
import io.smallrye.simple_ir.Location;
import io.smallrye.simple_ir.StackSlot;
import io.smallrye.simple_ir.type.JavaTypes;

/// Abstract base instruction node representing an integer switch branching construct.
public abstract sealed class SwitchInstructionNode extends InstructionNode
        permits TableSwitchInstructionNode, LookupSwitchInstructionNode {

    private final Node keyNode;
    private final BlockRef defaultBlock;
    private final Map<StackSlot, Node> defaultArgs;
    private final List<SwitchCase> cases;

    /// Constructs a switch instruction node.
    ///
    /// @param location the location (must not be {@code null})
    /// @param keyNode the switch selector key node (must not be {@code null})
    /// @param defaultBlock the default target block reference (must not be {@code null})
    /// @param defaultArgs the default target arguments (must not be {@code null})
    /// @param cases the case branches (must not be {@code null})
    protected SwitchInstructionNode(final Location location, final Node keyNode,
            final BlockRef defaultBlock, final Map<StackSlot, Node> defaultArgs, final List<SwitchCase> cases) {
        super(location, JavaTypes.JT_VOID);
        this.keyNode = Assert.checkNotNullParam("keyNode", keyNode);
        this.defaultBlock = Assert.checkNotNullParam("defaultBlock", defaultBlock);
        this.defaultArgs = Map.copyOf(Assert.checkNotNullParam("defaultArgs", defaultArgs));
        this.cases = List.copyOf(Assert.checkNotNullParam("cases", cases));
    }

    /// {@return the switch key node}
    public Node keyNode() {
        return keyNode;
    }

    /// {@return the default target block reference}
    public BlockRef defaultBlock() {
        return defaultBlock;
    }

    /// {@return the arguments passed to the default target block}
    public Map<StackSlot, Node> defaultArgs() {
        return defaultArgs;
    }

    /// {@return the immutable list of case branches}
    public List<SwitchCase> cases() {
        return cases;
    }

    /// Replaces occurrences of {@code oldNode} with {@code newNode} in a list of switch cases.
    ///
    /// @param cases the list of switch cases
    /// @param oldNode the node to replace
    /// @param newNode the replacement node
    /// @return the updated list of switch cases, or the original list if unchanged
    protected static List<SwitchCase> replaceInCases(final List<SwitchCase> cases, final Node oldNode, final Node newNode) {
        final List<SwitchCase> newCases = new ArrayList<>(cases.size());
        boolean caseChanged = false;
        for (final SwitchCase sc : cases) {
            final Map<StackSlot, Node> newArgs = replaceInMap(sc.targetArgs(), oldNode, newNode);
            if (newArgs != sc.targetArgs()) {
                caseChanged = true;
                newCases.add(new SwitchCase(sc.caseValue(), sc.targetBlock(), newArgs));
            } else {
                newCases.add(sc);
            }
        }
        return caseChanged ? List.copyOf(newCases) : cases;
    }
}
