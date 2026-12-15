package io.smallrye.simple_ir;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.lang.classfile.Opcode;
import java.lang.constant.ClassDesc;
import java.lang.constant.MethodTypeDesc;
import java.util.List;

import org.junit.jupiter.api.Test;

import io.smallrye.simple_ir.node.ConstantNode;

/// Tests verifying the construction and successor/predecessor computation of [ControlFlowGraph].
public final class ControlFlowGraphTest {

    /// Tests that a branching diamond pattern correctly connects CFG predecessors and successors.
    @Test
    public void testBranchDiamondCfg() {
        final MethodBody body = MethodBody.create(MethodTypeDesc.of(ClassDesc.of("void")), 0);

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
        final MethodBody body = MethodBody.create(MethodTypeDesc.of(ClassDesc.of("void")), 0);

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
        final MethodBody body = MethodBody.create(MethodTypeDesc.of(ClassDesc.of("void")), 0);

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
        final MethodBody body = MethodBody.create(MethodTypeDesc.of(ClassDesc.of("void")), 0);

        final BlockRef handlerRef = body.newBlockRef();
        final BlockRef deadRef = body.newBlockRef();

        body.createBlock(b -> {
            b.onException(ClassDesc.of("java.lang.Exception"), handlerRef);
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
}
