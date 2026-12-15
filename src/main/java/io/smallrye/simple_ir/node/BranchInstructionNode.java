package io.smallrye.simple_ir.node;

import java.lang.classfile.Opcode;
import java.util.LinkedHashMap;
import java.util.Map;

import io.smallrye.common.constraint.Assert;
import io.smallrye.simple_ir.BlockRef;
import io.smallrye.simple_ir.Location;
import io.smallrye.simple_ir.StackSlot;
import io.smallrye.simple_ir.type.JavaTypes;

/// An instruction node representing a conditional branch instruction (e.g. {@code ifeq}, {@code if_icmpne}, {@code ifnull}).
public final class BranchInstructionNode extends InstructionNode {
    private final Opcode opcode;
    private final Node leftNode;
    private final Node rightNode;
    private final BlockRef targetBlock;
    private final Map<StackSlot, Node> targetArgs;
    private final BlockRef elseBlock;
    private final Map<StackSlot, Node> elseArgs;

    /// Constructs a single-operand conditional branch instruction node.
    ///
    /// @param location the location (must not be {@code null})
    /// @param opcode the branch opcode (must not be {@code null})
    /// @param operandNode the condition operand node (must not be {@code null})
    /// @param targetBlock the target block reference when the condition is true (must not be {@code null})
    /// @param targetArgs the arguments passed to the true target block's stack slots (must not be {@code null})
    /// @param elseBlock the target block reference when the condition is false (may be {@code null} for implicit fallthrough)
    /// @param elseArgs the arguments passed to the false target block's stack slots (must not be {@code null})
    public BranchInstructionNode(final Location location, final Opcode opcode,
            final Node operandNode, final BlockRef targetBlock, final Map<StackSlot, Node> targetArgs,
            final BlockRef elseBlock, final Map<StackSlot, Node> elseArgs) {
        this(location, opcode, operandNode, null, targetBlock, targetArgs, elseBlock, elseArgs);
    }

    /// Constructs a two-operand conditional branch instruction node.
    ///
    /// @param location the location (must not be {@code null})
    /// @param opcode the branch opcode (must not be {@code null})
    /// @param leftNode the left condition operand node (must not be {@code null})
    /// @param rightNode the right condition operand node (may be {@code null} for single-operand branches)
    /// @param targetBlock the target block reference when the condition is true (must not be {@code null})
    /// @param targetArgs the arguments passed to the true target block's stack slots (must not be {@code null})
    /// @param elseBlock the target block reference when the condition is false (may be {@code null} for implicit fallthrough)
    /// @param elseArgs the arguments passed to the false target block's stack slots (must not be {@code null})
    public BranchInstructionNode(final Location location, final Opcode opcode,
            final Node leftNode, final Node rightNode, final BlockRef targetBlock, final Map<StackSlot, Node> targetArgs,
            final BlockRef elseBlock, final Map<StackSlot, Node> elseArgs) {
        super(location, JavaTypes.JT_VOID);
        this.opcode = Assert.checkNotNullParam("opcode", opcode);
        final boolean twoOperand = switch (opcode) {
            case IF_ICMPEQ, IF_ICMPNE, IF_ICMPLT, IF_ICMPGE, IF_ICMPGT, IF_ICMPLE, IF_ACMPEQ, IF_ACMPNE -> true;
            case IFEQ, IFNE, IFLT, IFGE, IFGT, IFLE, IFNULL, IFNONNULL -> false;
            default -> throw new IllegalArgumentException("Unsupported branch opcode: " + opcode);
        };
        if (twoOperand && rightNode == null) {
            throw new IllegalArgumentException("Two-operand branch opcode requires non-null rightNode: " + opcode);
        }
        if (!twoOperand && rightNode != null) {
            throw new IllegalArgumentException("Single-operand branch opcode must have null rightNode: " + opcode);
        }
        this.leftNode = Assert.checkNotNullParam("leftNode", leftNode);
        this.rightNode = rightNode;
        this.targetBlock = Assert.checkNotNullParam("targetBlock", targetBlock);
        this.targetArgs = Map.copyOf(Assert.checkNotNullParam("targetArgs", targetArgs));
        this.elseBlock = elseBlock;
        this.elseArgs = elseArgs != null ? Map.copyOf(elseArgs) : Map.of();
    }

    /// {@return the left operand node (or single condition operand)}
    public Node leftNode() {
        return leftNode;
    }

    /// {@return the right operand node, or {@code null} for single-operand branches}
    public Node rightNode() {
        return rightNode;
    }

    /// {@return the target block reference taken when the condition evaluates to true}
    public BlockRef targetBlock() {
        return targetBlock;
    }

    /// {@return the arguments passed to the true target block's stack slots}
    public Map<StackSlot, Node> targetArgs() {
        return targetArgs;
    }

    /// {@return the false fallthrough/else block reference, or {@code null} if implicit fallthrough}
    public BlockRef elseBlock() {
        return elseBlock;
    }

    /// {@return the arguments passed to the false target block's stack slots}
    public Map<StackSlot, Node> elseArgs() {
        return elseArgs;
    }

    /// {@return {@code true} if this branch compares two operands, or {@code false} if it tests a single operand against zero/null}
    public boolean isTwoOperand() {
        return rightNode != null;
    }

    @Override
    public InstructionNode withReplacedInput(final Node oldInput, final Node newInput) {
        Assert.checkNotNullParam("oldInput", oldInput);
        Assert.checkNotNullParam("newInput", newInput);
        final Node newLeft = leftNode == oldInput ? newInput : leftNode;
        final Node newRight = rightNode == oldInput ? newInput : rightNode;
        final Map<StackSlot, Node> newTargetArgs = replaceInMap(targetArgs, oldInput, newInput);
        final Map<StackSlot, Node> newElseArgs = replaceInMap(elseArgs, oldInput, newInput);

        if (newLeft != leftNode || newRight != rightNode || newTargetArgs != targetArgs || newElseArgs != elseArgs) {
            return new BranchInstructionNode(location(), opcode, newLeft, newRight, targetBlock, newTargetArgs, elseBlock,
                    newElseArgs);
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
