package io.smallrye.simple_ir;

import static java.lang.constant.ConstantDescs.CD_Exception;
import static java.lang.constant.ConstantDescs.CD_void;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.lang.classfile.Opcode;
import java.lang.constant.MethodTypeDesc;
import java.util.List;

import org.junit.jupiter.api.Test;

import io.smallrye.simple_ir.node.ConstantInstructionNode;
import io.smallrye.simple_ir.node.ConstantNode;
import io.smallrye.simple_ir.node.ReturnInstructionNode;
import io.smallrye.simple_ir.type.JavaMethodType;
import io.smallrye.simple_ir.type.JavaTypes;

/// Tests verifying the construction and successor/predecessor computation of [ControlFlowGraph].
public final class ControlFlowGraphTest {

    /// Tests that a branching diamond pattern correctly connects CFG predecessors and successors.
    @Test
    public void testBranchDiamondCfg() {
        final MethodBody body = MethodBody.create(MethodTypeDesc.of(CD_void), 0);

        final BlockRef mergeRef = body.newBlockRef();
        final BlockRef trueRef = body.newBlockRef();
        final BlockRef falseRef = body.newBlockRef();

        final BasicBlock bEntry = body.createBlock(b -> b.branch(Opcode.IFEQ, ConstantNode.ZERO, trueRef, falseRef));
        final BasicBlock bTrue = body.addBlockWithRef(trueRef, b -> b.goto_(mergeRef));
        final BasicBlock bFalse = body.addBlockWithRef(falseRef, b -> b.goto_(mergeRef));
        final BasicBlock bMerge = body.addBlockWithRef(mergeRef, BasicBlock.Builder::returnVoid);

        final ControlFlowGraph cfg = body.cfg();

        // Check successors
        final List<BasicBlock> entrySuccs = cfg.successorsOf(bEntry);
        assertEquals(2, entrySuccs.size());
        assertTrue(entrySuccs.contains(bTrue));
        assertTrue(entrySuccs.contains(bFalse));

        final List<BasicBlock> trueSuccs = cfg.successorsOf(bTrue);
        assertEquals(List.of(bMerge), trueSuccs);

        final List<BasicBlock> falseSuccs = cfg.successorsOf(bFalse);
        assertEquals(List.of(bMerge), falseSuccs);

        // Check predecessors
        final List<BasicBlock> mergePreds = cfg.predecessorsOf(bMerge);
        assertEquals(2, mergePreds.size());
        assertTrue(mergePreds.contains(bTrue));
        assertTrue(mergePreds.contains(bFalse));
    }

    /// Tests that a cyclic loop correctly registers back-edge predecessors in the CFG.
    @Test
    public void testLoopCfg() {
        final MethodBody body = MethodBody.create(MethodTypeDesc.of(CD_void), 0);

        final BlockRef exitRef = body.newBlockRef();
        final BlockRef bodyRef = body.newBlockRef();
        final BlockRef headerRef = body.newBlockRef();

        final BasicBlock bEntry = body.createBlock(b -> b.goto_(headerRef));
        final BasicBlock bHeader = body.addBlockWithRef(headerRef,
                b -> b.branch(Opcode.IFNE, ConstantNode.ONE, bodyRef, exitRef));
        final BasicBlock bBody = body.addBlockWithRef(bodyRef, b -> b.goto_(headerRef));
        final BasicBlock bExit = body.addBlockWithRef(exitRef, BasicBlock.Builder::returnVoid);

        final ControlFlowGraph cfg = body.cfg();

        // Header has 2 predecessors: entry and body
        final List<BasicBlock> headerPreds = cfg.predecessorsOf(bHeader);
        assertEquals(2, headerPreds.size());
        assertTrue(headerPreds.contains(bEntry));
        assertTrue(headerPreds.contains(bBody));

        // Exit has header as predecessor
        final List<BasicBlock> exitPreds = cfg.predecessorsOf(bExit);
        assertEquals(List.of(bHeader), exitPreds);
    }

    /// Tests pruning unreachable blocks from a method body via [MethodBody#removeUnusedBlocks].
    @Test
    public void testRemoveUnusedBlocks() {
        final MethodBody body = MethodBody.create(MethodTypeDesc.of(CD_void), 0);

        final BlockRef bTarget = body.newBlockRef();
        final BlockRef bDead = body.newBlockRef();

        final BasicBlock bEntry = body.createBlock(b -> b.goto_(bTarget));
        final BasicBlock bReachable = body.addBlockWithRef(bTarget, BasicBlock.Builder::returnVoid);
        final BasicBlock bUnreachable = body.addBlockWithRef(bDead, BasicBlock.Builder::returnVoid);

        assertEquals(3, body.blocks().size());

        final long versionBefore = body.version();
        final int removed = body.removeUnusedBlocks();

        assertEquals(1, removed);
        assertEquals(2, body.blocks().size());
        assertTrue(body.blocks().contains(bEntry.ref()));
        assertTrue(body.blocks().contains(bTarget));
        assertFalse(body.blocks().contains(bDead));
        assertTrue(body.version() > versionBefore);
    }

    /// Tests that exception handler blocks are preserved as reachable when pruning unused blocks.
    @Test
    public void testRemoveUnusedBlocksPreservesExceptionHandlers() {
        final MethodBody body = MethodBody.create(MethodTypeDesc.of(CD_void), 0);

        final BlockRef handlerRef = body.newBlockRef();
        final BlockRef deadRef = body.newBlockRef();

        body.createBlock(b -> {
            b.onException(CD_Exception, handlerRef);
            b.returnVoid();
        });
        body.addBlockWithRef(handlerRef, BasicBlock.Builder::returnVoid);
        body.addBlockWithRef(deadRef, BasicBlock.Builder::returnVoid);

        assertEquals(3, body.blocks().size());

        final int removed = body.removeUnusedBlocks();
        assertEquals(1, removed);
        assertEquals(2, body.blocks().size());
        assertTrue(body.blocks().contains(handlerRef));
        assertFalse(body.blocks().contains(deadRef));
    }

    /// Tests structural validation invariants on [MethodBody] and [BasicBlock.Builder].
    @Test
    public void testMethodBodyAndBlockValidation() {
        // Void/top formal parameters must be rejected
        assertThrows(IllegalArgumentException.class,
                () -> MethodBody.create(JavaMethodType.of(JavaTypes.JT_VOID, List.of(JavaTypes.JT_VOID)), 0, null));
        assertThrows(IllegalArgumentException.class,
                () -> MethodBody.create(JavaMethodType.of(JavaTypes.JT_VOID, List.of(JavaTypes.JT_TOP)), 0, null));

        final MethodBody body = MethodBody.create(MethodTypeDesc.of(CD_void), 0);
        final BlockRef ref = body.newBlockRef();
        final BasicBlock first = body.addBlockWithRef(ref, BasicBlock.Builder::returnVoid);

        // blocks() must not expose mutable internal list
        assertThrows(UnsupportedOperationException.class, () -> body.blocks().clear());

        // Duplicate BlockRef in addBlock / addBlockAfter / addBlockWithRef must be rejected
        assertThrows(IllegalArgumentException.class, () -> body.addBlock(first));
        assertThrows(IllegalArgumentException.class, () -> body.addBlockAfter(ref, first));
        assertThrows(IllegalArgumentException.class, () -> body.addBlockWithRef(ref, BasicBlock.Builder::returnVoid));

        // Foreign exception handler BlockRef must be rejected
        final MethodBody otherBody = MethodBody.create(MethodTypeDesc.of(CD_void), 0);
        final BlockRef foreignRef = otherBody.newBlockRef();
        assertThrows(IllegalArgumentException.class,
                () -> body.createBlock(b -> b.onException(CD_Exception, foreignRef)));

        // Instructions after a terminator must be rejected
        assertThrows(IllegalStateException.class, () -> body.createBlock(b -> {
            b.returnVoid();
            b.iconst(1);
        }));
        assertThrows(IllegalArgumentException.class, () -> body.createBlock(b -> {
            b.iconst(1);
            b.returnVoid();
            b.insert(0, new ReturnInstructionNode(Location.NONE));
        }));

        // Negative zero float/double constants must not collapse to FCONST_0 / DCONST_0
        final BasicBlock negZeroBlock = body.createBlock(b -> {
            final ConstantInstructionNode fNegZero = b.fconst(-0.0f);
            final ConstantInstructionNode dNegZero = b.dconst(-0.0d);
            assertEquals(Opcode.LDC, fNegZero.opcode());
            assertEquals(Opcode.LDC2_W, dNegZero.opcode());
            b.returnVoid();
        });
        assertEquals(3, negZeroBlock.instructions().size());
    }
}
