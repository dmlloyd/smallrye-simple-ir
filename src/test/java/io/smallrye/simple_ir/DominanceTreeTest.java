package io.smallrye.simple_ir;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.lang.classfile.Opcode;
import java.lang.constant.ClassDesc;
import java.lang.constant.MethodTypeDesc;

import org.junit.jupiter.api.Test;

import io.smallrye.simple_ir.node.ConstantNode;

/// Tests verifying the dominance tree computation and dominator queries in [DominanceTree].
public final class DominanceTreeTest {

    /// Tests dominance computation across a standard diamond-shaped control-flow graph.
    @Test
    public void testDiamondDominance() {
        final MethodBody body = MethodBody.create(MethodTypeDesc.of(ClassDesc.of("void")), 0);

        final BlockRef b0Ref = body.newBlockRef();
        final BlockRef b1Ref = body.newBlockRef();
        final BlockRef b2Ref = body.newBlockRef();
        final BlockRef b3Ref = body.newBlockRef();

        final BasicBlock b0 = body.addBlockWithRef(b0Ref, b -> b.branch(Opcode.IFEQ, ConstantNode.ZERO, b1Ref, b2Ref));
        final BasicBlock b1 = body.addBlockWithRef(b1Ref, b -> b.goto_(b3Ref));
        final BasicBlock b2 = body.addBlockWithRef(b2Ref, b -> b.goto_(b3Ref));
        final BasicBlock b3 = body.addBlockWithRef(b3Ref, BasicBlock.Builder::returnVoid);

        final DominanceTree dom = body.dominance();

        // b0 dominates all blocks
        assertTrue(dom.dominates(b0, b0));
        assertTrue(dom.dominates(b0, b1));
        assertTrue(dom.dominates(b0, b2));
        assertTrue(dom.dominates(b0, b3));

        // b1 and b2 do not dominate b3
        assertFalse(dom.dominates(b1, b3));
        assertFalse(dom.dominates(b2, b3));

        // Immediate dominators
        assertNull(dom.immediateDominator(b0));
        assertEquals(b0, dom.immediateDominator(b1));
        assertEquals(b0, dom.immediateDominator(b2));
        assertEquals(b0, dom.immediateDominator(b3));
    }
}
