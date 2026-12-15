package io.smallrye.simple_ir;

import java.util.Arrays;
import java.util.IdentityHashMap;
import java.util.List;
import java.util.Map;

import io.smallrye.common.constraint.Assert;

/// Computes and provides dominance relationships for a method's control-flow graph.
public final class DominanceTree {
    private final ControlFlowGraph cfg;
    private final List<BasicBlock> rpoBlocks;
    private final Map<BasicBlock, Integer> rpoNumbers;
    private final int[] idoms;

    private DominanceTree(final ControlFlowGraph cfg, final List<BasicBlock> rpoBlocks,
            final Map<BasicBlock, Integer> rpoNumbers, final int[] idoms) {
        this.cfg = cfg;
        this.rpoBlocks = rpoBlocks;
        this.rpoNumbers = rpoNumbers;
        this.idoms = idoms;
    }

    /// {@return the immediate dominator of the given basic block, or {@code null} if the block is the entry block or unreachable}
    ///
    /// @param block the basic block (must not be {@code null})
    public BasicBlock immediateDominator(final BasicBlock block) {
        Assert.checkNotNullParam("block", block);
        final Integer idx = rpoNumbers.get(block);
        if (idx == null || idx == 0) {
            return null;
        }
        final int idomIdx = idoms[idx.intValue()];
        return idomIdx >= 0 ? rpoBlocks.get(idomIdx) : null;
    }

    /// {@return {@code true} if basic block {@code a} dominates basic block {@code b}, or {@code false} otherwise}
    ///
    /// @param a the candidate dominator block (must not be {@code null})
    /// @param b the candidate dominated block (must not be {@code null})
    public boolean dominates(final BasicBlock a, final BasicBlock b) {
        Assert.checkNotNullParam("a", a);
        Assert.checkNotNullParam("b", b);
        if (a == b) {
            return true;
        }
        final Integer aIdxObj = rpoNumbers.get(a);
        final Integer bIdxObj = rpoNumbers.get(b);
        if (aIdxObj == null || bIdxObj == null) {
            return false;
        }
        final int aIdx = aIdxObj.intValue();
        int bIdx = bIdxObj.intValue();
        if (aIdx > bIdx) {
            // Dominator must appear before dominated node in RPO
            return false;
        }
        while (bIdx > aIdx && bIdx > 0) {
            bIdx = idoms[bIdx];
            if (bIdx < 0) {
                return false;
            }
        }
        return bIdx == aIdx;
    }

    /// Computes the dominance tree for the given control-flow graph using the Cooper-Harvey-Kennedy algorithm.
    ///
    /// @param cfg the control-flow graph (must not be {@code null})
    /// @return the computed dominance tree
    public static DominanceTree compute(final ControlFlowGraph cfg) {
        Assert.checkNotNullParam("cfg", cfg);
        final List<BasicBlock> rpo = cfg.reversePostOrder();
        final int size = rpo.size();
        final Map<BasicBlock, Integer> rpoNumbers = new IdentityHashMap<>(size);
        for (int i = 0; i < size; i++) {
            rpoNumbers.put(rpo.get(i), Integer.valueOf(i));
        }

        final int[] doms = new int[size];
        Arrays.fill(doms, -1);
        if (size > 0) {
            doms[0] = 0; // Entry block dominates itself
        }

        boolean changed = true;
        while (changed) {
            changed = false;
            for (int i = 1; i < size; i++) {
                final BasicBlock b = rpo.get(i);
                int newIdom = -1;

                // Find the first already-processed predecessor
                for (final BasicBlock p : cfg.predecessorsOf(b)) {
                    final Integer pIdxObj = rpoNumbers.get(p);
                    if (pIdxObj != null) {
                        final int pIdx = pIdxObj.intValue();
                        if (doms[pIdx] != -1) {
                            newIdom = pIdx;
                            break;
                        }
                    }
                }

                if (newIdom != -1) {
                    for (final BasicBlock p : cfg.predecessorsOf(b)) {
                        final Integer pIdxObj = rpoNumbers.get(p);
                        if (pIdxObj != null) {
                            final int pIdx = pIdxObj.intValue();
                            if (pIdx != newIdom && doms[pIdx] != -1) {
                                newIdom = intersect(pIdx, newIdom, doms);
                            }
                        }
                    }

                    if (doms[i] != newIdom) {
                        doms[i] = newIdom;
                        changed = true;
                    }
                }
            }
        }

        return new DominanceTree(cfg, rpo, rpoNumbers, doms);
    }

    private static int intersect(int finger1, int finger2, final int[] doms) {
        while (finger1 != finger2) {
            while (finger1 > finger2) {
                finger1 = doms[finger1];
            }
            while (finger2 > finger1) {
                finger2 = doms[finger2];
            }
        }
        return finger1;
    }
}
