package io.smallrye.simple_ir;

import static java.lang.constant.ConstantDescs.CD_void;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.lang.classfile.Opcode;
import java.lang.constant.MethodTypeDesc;

import org.junit.jupiter.api.Test;

import io.smallrye.simple_ir.node.ConstantNode;

/// Tests verifying the dominance tree computation and dominator queries in [DominanceTree].
public final class DominanceTreeTest {

    /// Tests dominance computation across a standard diamond-shaped control-flow graph.
    @Test
    public void testDiamondDominance() {
        final MethodBody body = MethodBody.create(MethodTypeDesc.of(CD_void), 0);

        final BlockRef b0Ref = body.newBlockRef();
        final BlockRef b1Ref = body.newBlockRef();
        final BlockRef b2Ref = body.newBlockRef();
        final BlockRef b3Ref = body.newBlockRef();
        final BlockRef deadRef = body.newBlockRef();

        final BasicBlock b0 = body.addBlockWithRef(b0Ref, b -> b.branch(Opcode.IFEQ, ConstantNode.ZERO, b1Ref, b2Ref));
        final BasicBlock b1 = body.addBlockWithRef(b1Ref, b -> b.goto_(b3Ref));
        final BasicBlock b2 = body.addBlockWithRef(b2Ref, b -> b.goto_(b3Ref));
        final BasicBlock b3 = body.addBlockWithRef(b3Ref, BasicBlock.Builder::returnVoid);
        final BasicBlock bDead = body.addBlockWithRef(deadRef, BasicBlock.Builder::returnVoid);

        final DominanceTree dom = body.dominance();

        // b0 dominates all reachable blocks
        assertTrue(dom.dominates(b0, b0));
        assertTrue(dom.dominates(b0, b1));
        assertTrue(dom.dominates(b0, b2));
        assertTrue(dom.dominates(b0, b3));

        // b1 and b2 do not dominate b3
        assertFalse(dom.dominates(b1, b3));
        assertFalse(dom.dominates(b2, b3));

        // Unreachable and foreign blocks are neither dominated nor self-dominating in the dominance tree
        assertNull(dom.immediateDominator(bDead));
        assertFalse(dom.dominates(b0, bDead));
        assertFalse(dom.dominates(bDead, bDead));
        assertFalse(dom.dominates(bDead, b3));

        final MethodBody otherBody = MethodBody.create(MethodTypeDesc.of(CD_void), 0);
        final BasicBlock foreign = otherBody.createBlock(BasicBlock.Builder::returnVoid);
        assertFalse(dom.dominates(foreign, foreign));

        // Immediate dominators
        assertNull(dom.immediateDominator(b0));
        assertEquals(b0, dom.immediateDominator(b1));
        assertEquals(b0, dom.immediateDominator(b2));
        assertEquals(b0, dom.immediateDominator(b3));
    }

    /// Tests dominance computation on a cyclic loop with a pre-header, header, body, and exit.
    @Test
    public void testLoopDominance() {
        final MethodBody body = MethodBody.create(MethodTypeDesc.of(CD_void), 0);

        final BlockRef headerRef = body.newBlockRef();
        final BlockRef loopBodyRef = body.newBlockRef();
        final BlockRef exitRef = body.newBlockRef();

        final BasicBlock entry = body.createBlock(b -> b.goto_(headerRef));
        final BasicBlock header = body.addBlockWithRef(headerRef,
                b -> b.branch(Opcode.IFEQ, ConstantNode.ZERO, exitRef, loopBodyRef));
        final BasicBlock loopBody = body.addBlockWithRef(loopBodyRef, b -> b.goto_(headerRef));
        final BasicBlock exit = body.addBlockWithRef(exitRef, BasicBlock.Builder::returnVoid);

        final DominanceTree dom = body.dominance();

        assertEquals(entry, dom.immediateDominator(header));
        assertEquals(header, dom.immediateDominator(loopBody));
        assertEquals(header, dom.immediateDominator(exit));
        assertTrue(dom.dominates(entry, loopBody));
        assertTrue(dom.dominates(header, exit));
        assertFalse(dom.dominates(loopBody, exit));
    }
}
