package io.smallrye.simple_ir;

import static java.lang.constant.ConstantDescs.CD_Object;
import static java.lang.constant.ConstantDescs.CD_String;
import static java.lang.constant.ConstantDescs.CD_int;
import static java.lang.constant.ConstantDescs.CD_void;
import static org.junit.jupiter.api.Assertions.assertInstanceOf;
import static org.junit.jupiter.api.Assertions.assertNotSame;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.lang.classfile.Opcode;
import java.lang.classfile.TypeKind;
import java.lang.classfile.attribute.StackMapFrameInfo.SimpleVerificationTypeInfo;
import java.lang.constant.ClassDesc;
import java.lang.constant.ConstantDescs;
import java.lang.constant.DirectMethodHandleDesc;
import java.lang.constant.MethodTypeDesc;
import java.util.List;
import java.util.Map;

import org.junit.jupiter.api.Test;

import io.smallrye.simple_ir.node.ArrayStoreInstructionNode;
import io.smallrye.simple_ir.node.BinaryOperatorInstructionNode;
import io.smallrye.simple_ir.node.BranchInstructionNode;
import io.smallrye.simple_ir.node.ConstantInstructionNode;
import io.smallrye.simple_ir.node.ConstantNode;
import io.smallrye.simple_ir.node.ConvertInstructionNode;
import io.smallrye.simple_ir.node.FieldInstructionNode;
import io.smallrye.simple_ir.node.GotoInstructionNode;
import io.smallrye.simple_ir.node.InstructionNode;
import io.smallrye.simple_ir.node.InvokeDynamicInstructionNode;
import io.smallrye.simple_ir.node.InvokeInstructionNode;
import io.smallrye.simple_ir.node.LoadInstructionNode;
import io.smallrye.simple_ir.node.LocalSlotNode;
import io.smallrye.simple_ir.node.LookupSwitchInstructionNode;
import io.smallrye.simple_ir.node.MonitorInstructionNode;
import io.smallrye.simple_ir.node.NewArrayInstructionNode;
import io.smallrye.simple_ir.node.NewMultiArrayInstructionNode;
import io.smallrye.simple_ir.node.NewObjectInstructionNode;
import io.smallrye.simple_ir.node.ReturnInstructionNode;
import io.smallrye.simple_ir.node.StackSlotNode;
import io.smallrye.simple_ir.node.StoreInstructionNode;
import io.smallrye.simple_ir.node.SwitchCase;
import io.smallrye.simple_ir.node.TableSwitchInstructionNode;
import io.smallrye.simple_ir.node.TypeCheckInstructionNode;
import io.smallrye.simple_ir.type.JavaTypes;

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
        final MethodBody body = MethodBody.create(MethodTypeDesc.of(CD_int), 0);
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

    /// Tests constructor validation invariants across instruction and slot nodes.
    @Test
    public void testNodeValidationInvariants() {
        final MethodBody body = MethodBody.create(MethodTypeDesc.of(CD_void), 0);
        final BlockRef target = body.newBlockRef();
        final LocalSlot intSlot = body.allocateLocal(TypeKind.INT, "i");
        final LocalSlot longSlot = body.allocateLocal(TypeKind.LONG, "l");
        final LocalSlot refSlot = body.allocateLocal(TypeKind.REFERENCE, "r");

        // Branch validation
        assertThrows(IllegalArgumentException.class,
                () -> new BranchInstructionNode(Location.NONE, Opcode.GOTO, ConstantNode.ZERO, target, Map.of(), null,
                        Map.of()));
        assertThrows(IllegalArgumentException.class,
                () -> new BranchInstructionNode(Location.NONE, Opcode.IF_ICMPEQ, ConstantNode.ZERO, null, target, Map.of(),
                        null, Map.of()));
        assertThrows(IllegalArgumentException.class,
                () -> new BranchInstructionNode(Location.NONE, Opcode.IFEQ, ConstantNode.ZERO, ConstantNode.ONE, target,
                        Map.of(), null, Map.of()));

        // Return & Goto validation
        assertThrows(IllegalArgumentException.class,
                () -> new ReturnInstructionNode(Location.NONE, Opcode.NOP, null));
        assertThrows(IllegalArgumentException.class,
                () -> new ReturnInstructionNode(Location.NONE, Opcode.RETURN, ConstantNode.ZERO));
        assertThrows(IllegalArgumentException.class,
                () -> new GotoInstructionNode(Location.NONE, Opcode.IFEQ, target, Map.of()));

        // Field validation
        assertThrows(IllegalArgumentException.class,
                () -> new FieldInstructionNode(Location.NONE, Opcode.INVOKEVIRTUAL, CD_Object, "f", CD_int, null, null));
        assertThrows(IllegalArgumentException.class,
                () -> new FieldInstructionNode(Location.NONE, Opcode.GETFIELD, CD_Object, "f", CD_int, null, null));
        assertThrows(IllegalArgumentException.class,
                () -> new FieldInstructionNode(Location.NONE, Opcode.GETSTATIC, CD_Object, "f", CD_int, ConstantNode.NULL,
                        null));
        assertThrows(IllegalArgumentException.class,
                () -> new FieldInstructionNode(Location.NONE, Opcode.PUTFIELD, CD_Object, "f", CD_int, ConstantNode.NULL,
                        null));
        assertThrows(IllegalArgumentException.class,
                () -> new FieldInstructionNode(Location.NONE, Opcode.PUTSTATIC, CD_Object, "f", CD_int, ConstantNode.NULL,
                        ConstantNode.ZERO));

        // Invoke & InvokeDynamic validation
        final MethodTypeDesc unaryInt = MethodTypeDesc.of(CD_void, CD_int);
        assertThrows(IllegalArgumentException.class,
                () -> new InvokeInstructionNode(Location.NONE, Opcode.INVOKEDYNAMIC, CD_Object, "m", unaryInt, false, null,
                        List.of(ConstantNode.ZERO)));
        assertThrows(IllegalArgumentException.class,
                () -> new InvokeInstructionNode(Location.NONE, Opcode.INVOKESTATIC, CD_Object, "m", unaryInt, false,
                        ConstantNode.NULL, List.of(ConstantNode.ZERO)));
        assertThrows(IllegalArgumentException.class,
                () -> new InvokeInstructionNode(Location.NONE, Opcode.INVOKEVIRTUAL, CD_Object, "m", unaryInt, false, null,
                        List.of(ConstantNode.ZERO)));
        assertThrows(IllegalArgumentException.class,
                () -> new InvokeInstructionNode(Location.NONE, Opcode.INVOKESTATIC, CD_Object, "m", unaryInt, false, null,
                        List.of()));

        final DirectMethodHandleDesc bsm = ConstantDescs.ofCallsiteBootstrap(
                CD_Object, "bsm", CD_Object);
        assertThrows(IllegalArgumentException.class,
                () -> new InvokeDynamicInstructionNode(Location.NONE, "dyn", unaryInt, bsm, List.of(), List.of()));

        // Load, Store, ArrayStore, Convert, Monitor, TypeCheck validation
        assertThrows(IllegalArgumentException.class,
                () -> new LoadInstructionNode(Location.NONE, Opcode.IADD, intSlot));
        assertThrows(IllegalArgumentException.class,
                () -> new LoadInstructionNode(Location.NONE, Opcode.ILOAD, longSlot));
        assertThrows(IllegalArgumentException.class,
                () -> new StoreInstructionNode(Location.NONE, Opcode.IADD, intSlot, ConstantNode.ZERO));
        assertThrows(IllegalArgumentException.class,
                () -> new StoreInstructionNode(Location.NONE, Opcode.ASTORE, intSlot, ConstantNode.ZERO));
        assertThrows(IllegalArgumentException.class,
                () -> new ArrayStoreInstructionNode(Location.NONE, Opcode.IALOAD, ConstantNode.NULL, ConstantNode.ZERO,
                        ConstantNode.ZERO));
        assertThrows(IllegalArgumentException.class,
                () -> new ConvertInstructionNode(Location.NONE, Opcode.IADD, TypeKind.INT, TypeKind.LONG, ConstantNode.ZERO));
        assertThrows(IllegalArgumentException.class,
                () -> new ConvertInstructionNode(Location.NONE, Opcode.I2L, TypeKind.LONG, TypeKind.INT, ConstantNode.ZERO));
        assertThrows(IllegalArgumentException.class,
                () -> new MonitorInstructionNode(Location.NONE, Opcode.NOP, ConstantNode.NULL));
        assertThrows(IllegalArgumentException.class,
                () -> new TypeCheckInstructionNode(Location.NONE, Opcode.NEW, JavaTypes.JT_STRING, ConstantNode.NULL));
        assertThrows(IllegalArgumentException.class,
                () -> new TypeCheckInstructionNode(Location.NONE, Opcode.CHECKCAST, JavaTypes.JT_INT, ConstantNode.NULL));

        // NewObject, NewArray, NewMultiArray validation
        assertThrows(IllegalArgumentException.class,
                () -> new NewObjectInstructionNode(Location.NONE, JavaTypes.JT_INT));
        assertThrows(IllegalArgumentException.class,
                () -> new NewObjectInstructionNode(Location.NONE, JavaTypes.JT_STRING.arrayType()));
        assertThrows(IllegalArgumentException.class,
                () -> new NewArrayInstructionNode(Location.NONE, JavaTypes.JT_INT, ConstantNode.ZERO));
        assertThrows(IllegalArgumentException.class,
                () -> new NewArrayInstructionNode(Location.NONE, TypeKind.VOID, ConstantNode.ZERO));
        assertThrows(IllegalArgumentException.class,
                () -> new NewArrayInstructionNode(Location.NONE, TypeKind.REFERENCE, ConstantNode.ZERO));
        assertThrows(IllegalArgumentException.class,
                () -> new NewMultiArrayInstructionNode(Location.NONE, CD_String, 1, List.of(ConstantNode.ZERO)));
        assertThrows(IllegalArgumentException.class,
                () -> new NewMultiArrayInstructionNode(Location.NONE, ClassDesc.ofDescriptor("[I"), 2,
                        List.of(ConstantNode.ZERO, ConstantNode.ZERO)));
        assertThrows(IllegalArgumentException.class,
                () -> new NewMultiArrayInstructionNode(Location.NONE, ClassDesc.ofDescriptor("[[I"), 2,
                        List.of(ConstantNode.ZERO)));

        // Switch validation
        assertThrows(IllegalArgumentException.class,
                () -> new TableSwitchInstructionNode(Location.NONE, ConstantNode.ZERO, 5, 1, target, Map.of(), List.of()));
        assertThrows(IllegalArgumentException.class,
                () -> new TableSwitchInstructionNode(Location.NONE, ConstantNode.ZERO, 0, 2, target, Map.of(),
                        List.of(new SwitchCase(99, target))));
        assertThrows(IllegalArgumentException.class,
                () -> new LookupSwitchInstructionNode(Location.NONE, ConstantNode.ZERO, target, Map.of(),
                        List.of(new SwitchCase(10, target), new SwitchCase(5, target))));
        assertThrows(IllegalArgumentException.class,
                () -> new LookupSwitchInstructionNode(Location.NONE, ConstantNode.ZERO, target, Map.of(),
                        List.of(new SwitchCase(5, target), new SwitchCase(5, target))));

        // ConstantInstructionNode validation
        assertThrows(IllegalArgumentException.class,
                () -> new ConstantInstructionNode(Location.NONE, Opcode.ACONST_NULL, Integer.valueOf(0)));
        assertThrows(IllegalArgumentException.class,
                () -> new ConstantInstructionNode(Location.NONE, Opcode.LDC, null));
        assertThrows(IllegalArgumentException.class,
                () -> new ConstantInstructionNode(Location.NONE, Opcode.ICONST_0, "bad"));
        assertThrows(IllegalArgumentException.class,
                () -> new ConstantInstructionNode(Location.NONE, Opcode.BIPUSH, Integer.valueOf(300)));

        // LocalSlotNode & StackSlotNode TypeKind/VerificationTypeInfo consistency
        assertThrows(IllegalArgumentException.class,
                () -> new LocalSlotNode(Location.NONE, refSlot, TypeKind.LONG, SimpleVerificationTypeInfo.INTEGER));
        assertThrows(IllegalArgumentException.class,
                () -> new StackSlotNode(Location.NONE, StackSlot.of(0), TypeKind.LONG, SimpleVerificationTypeInfo.INTEGER));
    }
}
