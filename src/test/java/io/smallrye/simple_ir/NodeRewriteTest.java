package io.smallrye.simple_ir;

import static org.junit.jupiter.api.Assertions.assertInstanceOf;
import static org.junit.jupiter.api.Assertions.assertNotSame;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.lang.classfile.Opcode;
import java.lang.constant.ClassDesc;
import java.lang.constant.MethodTypeDesc;

import org.junit.jupiter.api.Test;

import io.smallrye.simple_ir.node.BinaryOperatorInstructionNode;
import io.smallrye.simple_ir.node.ConstantNode;
import io.smallrye.simple_ir.node.InstructionNode;
import io.smallrye.simple_ir.node.ReturnInstructionNode;

/// Tests verifying the functional rewrite mechanism and use replacement in [MethodBody].
public final class NodeRewriteTest {

    /// Tests functional input replacement on individual immutable instruction nodes.
    @Test
    public void testImmutableNodeRewrite() {
        final ConstantNode c1 = ConstantNode.of(10);
        final ConstantNode c2 = ConstantNode.of(20);
        final ConstantNode c3 = ConstantNode.of(30);

        final BinaryOperatorInstructionNode add = new BinaryOperatorInstructionNode(Location.NONE, Opcode.IADD, c1, c2);
        assertSame(c1, add.leftNode());
        assertSame(c2, add.rightNode());

        // Replace c1 with c3
        final InstructionNode rewritten = add.withReplacedInput(c1, c3);
        assertNotSame(add, rewritten);
        assertInstanceOf(BinaryOperatorInstructionNode.class, rewritten);
        final BinaryOperatorInstructionNode rewrittenAdd = (BinaryOperatorInstructionNode) rewritten;
        assertSame(c3, rewrittenAdd.leftNode());
        assertSame(c2, rewrittenAdd.rightNode());

        // Replace unmatched input returns same instance
        final InstructionNode unchanged = add.withReplacedInput(ConstantNode.ZERO, c3);
        assertSame(add, unchanged);
    }

    /// Tests replacing all uses of a node across basic blocks in a method body.
    @Test
    public void testMethodBodyReplaceAllUsesWith() {
        final MethodBody body = MethodBody.create(MethodTypeDesc.of(ClassDesc.of("int")), 0);
        final ConstantNode oldConst = ConstantNode.of(42);
        final ConstantNode newConst = ConstantNode.of(100);

        final BasicBlock b = body.createBlock(builder -> {
            builder.returnValue(Opcode.IRETURN, oldConst);
        });

        final ReturnInstructionNode ret = (ReturnInstructionNode) b.instructions().getFirst();
        assertSame(oldConst, ret.returnValueNode());

        final long versionBefore = body.version();
        body.replaceAllUsesWith(oldConst, newConst);
        assertTrue(body.version() > versionBefore);

        final BasicBlock updatedBlock = body.block(body.blocks().getFirst());
        final ReturnInstructionNode updatedRet = (ReturnInstructionNode) updatedBlock.instructions().getFirst();
        assertSame(newConst, updatedRet.returnValueNode());
    }
}
