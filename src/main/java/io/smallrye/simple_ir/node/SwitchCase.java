package io.smallrye.simple_ir.node;

import java.util.Map;

import io.smallrye.common.constraint.Assert;
import io.smallrye.simple_ir.BlockRef;
import io.smallrye.simple_ir.StackSlot;

/// Represents an individual case branch within a switch instruction.
///
/// @param caseValue the match integer value
/// @param targetBlock the target basic block reference for this case (must not be {@code null})
/// @param targetArgs the arguments passed to the target block's stack slots (must not be {@code null})
public record SwitchCase(int caseValue, BlockRef targetBlock, Map<StackSlot, Node> targetArgs) {

    /// Constructs a switch case.
    ///
    /// @param caseValue the match value
    /// @param targetBlock the target block reference (must not be {@code null})
    /// @param targetArgs the arguments passed to the target block (must not be {@code null})
    public SwitchCase {
        Assert.checkNotNullParam("targetBlock", targetBlock);
        targetArgs = Map.copyOf(Assert.checkNotNullParam("targetArgs", targetArgs));
    }

    /// Constructs a switch case with empty target arguments.
    ///
    /// @param caseValue the match value
    /// @param targetBlock the target block reference (must not be {@code null})
    public SwitchCase(final int caseValue, final BlockRef targetBlock) {
        this(caseValue, targetBlock, Map.of());
    }
}
