package io.smallrye.simple_ir;

import java.util.ArrayList;
import java.util.Collections;
import java.util.IdentityHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

import io.smallrye.common.constraint.Assert;
import io.smallrye.simple_ir.node.BranchInstructionNode;
import io.smallrye.simple_ir.node.GotoInstructionNode;
import io.smallrye.simple_ir.node.InstructionNode;
import io.smallrye.simple_ir.node.ReturnInstructionNode;
import io.smallrye.simple_ir.node.SwitchCase;
import io.smallrye.simple_ir.node.SwitchInstructionNode;
import io.smallrye.simple_ir.node.ThrowInstructionNode;

/// Represents a computed control-flow graph (CFG) for a method body.
public final class ControlFlowGraph {
    private final List<BasicBlock> blocks;
    private final Map<BasicBlock, List<BasicBlock>> successors;
    private final Map<BasicBlock, List<BasicBlock>> predecessors;
    private final List<BasicBlock> reversePostOrder;

    private ControlFlowGraph(final List<BasicBlock> blocks, final Map<BasicBlock, List<BasicBlock>> successors,
            final Map<BasicBlock, List<BasicBlock>> predecessors, final List<BasicBlock> reversePostOrder) {
        this.blocks = blocks;
        this.successors = successors;
        this.predecessors = predecessors;
        this.reversePostOrder = reversePostOrder;
    }

    /// {@return the list of basic blocks in the method body}
    public List<BasicBlock> blocks() {
        return blocks;
    }

    /// {@return the successors of the given basic block}
    ///
    /// @param block the basic block (must not be {@code null})
    public List<BasicBlock> successorsOf(final BasicBlock block) {
        Assert.checkNotNullParam("block", block);
        return successors.getOrDefault(block, List.of());
    }

    /// {@return the predecessors of the given basic block}
    ///
    /// @param block the basic block (must not be {@code null})
    public List<BasicBlock> predecessorsOf(final BasicBlock block) {
        Assert.checkNotNullParam("block", block);
        return predecessors.getOrDefault(block, List.of());
    }

    /// {@return the basic blocks in reverse post-order (topological execution order)}
    public List<BasicBlock> reversePostOrder() {
        return reversePostOrder;
    }

    /// Computes the control flow graph for a method body.
    ///
    /// @param body the method body (must not be {@code null})
    /// @return the computed CFG
    public static ControlFlowGraph compute(final MethodBody body) {
        Assert.checkNotNullParam("body", body);
        return compute(body.basicBlocks());
    }

    /// Computes the control flow graph for the given list of blocks.
    ///
    /// @param blocks the basic blocks in program order (must not be {@code null})
    /// @return the computed CFG
    public static ControlFlowGraph compute(final List<BasicBlock> blocks) {
        Assert.checkNotNullParam("blocks", blocks);
        final Map<BasicBlock, Set<BasicBlock>> succMap = new IdentityHashMap<>();
        final Map<BasicBlock, Set<BasicBlock>> predMap = new IdentityHashMap<>();
        final Map<BlockRef, BasicBlock> refToBlock = new IdentityHashMap<>();

        for (final BasicBlock b : blocks) {
            succMap.put(b, new LinkedHashSet<>());
            predMap.put(b, new LinkedHashSet<>());
            refToBlock.put(b.ref(), b);
        }

        for (int i = 0; i < blocks.size(); i++) {
            final BasicBlock b = blocks.get(i);
            final Set<BasicBlock> bSuccs = succMap.get(b);
            final InstructionNode term = b.terminator();

            switch (term) {
                case GotoInstructionNode g -> {
                    final BasicBlock target = refToBlock.get(g.targetBlock());
                    if (target != null) {
                        bSuccs.add(target);
                    }
                }
                case BranchInstructionNode br -> {
                    final BasicBlock target = refToBlock.get(br.targetBlock());
                    if (target != null) {
                        bSuccs.add(target);
                    }
                    if (br.elseBlock() != null) {
                        final BasicBlock elseTarget = refToBlock.get(br.elseBlock());
                        if (elseTarget != null) {
                            bSuccs.add(elseTarget);
                        }
                    } else if (i + 1 < blocks.size()) {
                        bSuccs.add(blocks.get(i + 1));
                    }
                }
                case SwitchInstructionNode sw -> {
                    final BasicBlock defTarget = refToBlock.get(sw.defaultBlock());
                    if (defTarget != null) {
                        bSuccs.add(defTarget);
                    }
                    for (final SwitchCase sc : sw.cases()) {
                        final BasicBlock caseTarget = refToBlock.get(sc.targetBlock());
                        if (caseTarget != null) {
                            bSuccs.add(caseTarget);
                        }
                    }
                }
                case ReturnInstructionNode _,ThrowInstructionNode _ -> {
                    // No successors
                }
                case null, default -> {
                    // Fallthrough to the next sequential block if one exists
                    if (i + 1 < blocks.size()) {
                        bSuccs.add(blocks.get(i + 1));
                    }
                }
            }

            // Exceptional successors
            for (final ExceptionHandlerEntry eh : b.exceptionHandlers()) {
                final BasicBlock handlerTarget = refToBlock.get(eh.handlerBlock());
                if (handlerTarget != null) {
                    bSuccs.add(handlerTarget);
                }
            }
        }

        // Invert to compute predecessors
        for (final Map.Entry<BasicBlock, Set<BasicBlock>> entry : succMap.entrySet()) {
            final BasicBlock from = entry.getKey();
            for (final BasicBlock to : entry.getValue()) {
                final Set<BasicBlock> p = predMap.get(to);
                if (p != null) {
                    p.add(from);
                }
            }
        }

        // Freeze maps
        final Map<BasicBlock, List<BasicBlock>> finalSuccs = new IdentityHashMap<>();
        final Map<BasicBlock, List<BasicBlock>> finalPreds = new IdentityHashMap<>();
        for (final BasicBlock b : blocks) {
            finalSuccs.put(b, List.copyOf(succMap.get(b)));
            finalPreds.put(b, List.copyOf(predMap.get(b)));
        }

        // Compute Reverse Post-Order
        final List<BasicBlock> postOrder = new ArrayList<>(blocks.size());
        final Set<BasicBlock> visited = Collections.newSetFromMap(new IdentityHashMap<>());
        if (!blocks.isEmpty()) {
            dfsPostOrder(blocks.getFirst(), finalSuccs, visited, postOrder);
        }
        Collections.reverse(postOrder);

        return new ControlFlowGraph(List.copyOf(blocks), finalSuccs, finalPreds, List.copyOf(postOrder));
    }

    private static void dfsPostOrder(final BasicBlock current, final Map<BasicBlock, List<BasicBlock>> succs,
            final Set<BasicBlock> visited, final List<BasicBlock> postOrder) {
        if (!visited.add(current)) {
            return;
        }
        for (final BasicBlock succ : succs.getOrDefault(current, List.of())) {
            dfsPostOrder(succ, succs, visited, postOrder);
        }
        postOrder.add(current);
    }
}
