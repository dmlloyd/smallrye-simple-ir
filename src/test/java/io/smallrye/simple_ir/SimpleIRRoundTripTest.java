package io.smallrye.simple_ir;

import static java.lang.constant.ConstantDescs.CD_Exception;
import static java.lang.constant.ConstantDescs.CD_String;
import static java.lang.constant.ConstantDescs.CD_int;
import static java.lang.constant.ConstantDescs.CD_void;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertInstanceOf;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.lang.classfile.Attributes;
import java.lang.classfile.ClassFile;
import java.lang.classfile.ClassModel;
import java.lang.classfile.Label;
import java.lang.classfile.MethodModel;
import java.lang.classfile.Opcode;
import java.lang.classfile.TypeKind;
import java.lang.constant.ClassDesc;
import java.lang.constant.ConstantDescs;
import java.lang.constant.DynamicConstantDesc;
import java.lang.constant.MethodTypeDesc;
import java.lang.invoke.MethodHandles;
import java.lang.invoke.MethodType;
import java.lang.reflect.Modifier;
import java.util.List;
import java.util.Map;

import org.junit.jupiter.api.Test;

import io.smallrye.simple_ir.node.BinaryOperatorInstructionNode;
import io.smallrye.simple_ir.node.BranchInstructionNode;
import io.smallrye.simple_ir.node.ConstantNode;
import io.smallrye.simple_ir.node.InitializedNode;
import io.smallrye.simple_ir.node.InvokeInstructionNode;
import io.smallrye.simple_ir.node.LoadInstructionNode;
import io.smallrye.simple_ir.node.ReturnInstructionNode;
import io.smallrye.simple_ir.type.JavaType;
import io.smallrye.simple_ir.type.JavaTypes;
import io.smallrye.simple_ir.type.TypeArgument;

/// Tests verifying the reading, writing, and execution round-tripping of Simple IR.
public final class SimpleIRRoundTripTest {

    /// Tests constructing a calculator method in Simple IR and executing the compiled class.
    @Test
    public void testCodeGenerationAndExecution() throws Throwable {
        final ClassDesc sampleClass = ClassDesc.of("io.smallrye.simple_ir.SampleCalculator");
        final MethodTypeDesc addMethodDesc = MethodTypeDesc.of(CD_int, CD_int, CD_int);

        // int add(int a, int b) { int temp = a + b; return temp; }
        final MethodBody body = MethodBody.create(addMethodDesc, Modifier.PUBLIC | Modifier.STATIC);
        final LocalSlot paramA = body.parameterSlot(0);
        final LocalSlot paramB = body.parameterSlot(1);
        final DynamicLocalSlot temp = body.allocateLocal(TypeKind.INT, "temp");

        body.createBlock(builder -> {
            // temp = a + b
            final LoadInstructionNode loadX = builder.load(paramA);
            final LoadInstructionNode loadY = builder.load(paramB);
            final BinaryOperatorInstructionNode addNode = builder.iadd(loadX, loadY);
            builder.store(temp, addNode);

            // return temp
            final LoadInstructionNode loadTemp = builder.load(temp);
            builder.returnValue(Opcode.IRETURN, loadTemp);
        });

        // Write to Classfile bytecode
        final byte[] classBytes = ClassFile.of().build(sampleClass, clb -> {
            clb.withFlags(Modifier.PUBLIC);
            clb.withMethod("add", addMethodDesc, Modifier.PUBLIC | Modifier.STATIC, mb -> {
                mb.withCode(cb -> SimpleIR.writeCode(body, cb));
            });
        });

        // Dynamically define class and invoke method
        final Class<?> loadedClass = MethodHandles.lookup().defineClass(classBytes);
        final var methodHandle = MethodHandles.lookup().findStatic(loadedClass, "add",
                MethodType.methodType(int.class, int.class, int.class));

        final int result = (int) methodHandle.invokeExact(15, 27);
        assertEquals(42, result);
    }

    /// Tests constructing and executing a cyclic counting loop in Simple IR using [BlockRef]s.
    @Test
    public void testLoopExecution() throws Throwable {
        final ClassDesc sampleClass = ClassDesc.of("io.smallrye.simple_ir.SampleLoop");
        final MethodTypeDesc sumToMethodDesc = MethodTypeDesc.of(CD_int, CD_int);

        // int sumTo(int n) {
        //     int sum = 0;
        //     while (n > 0) {
        //         sum += n;
        //         n--;
        //     }
        //     return sum;
        // }
        final MethodBody body = MethodBody.create(sumToMethodDesc, Modifier.PUBLIC | Modifier.STATIC);
        final LocalSlot nSlot = body.parameterSlot(0);
        final DynamicLocalSlot sumSlot = body.allocateLocal(TypeKind.INT, "sum");

        final BlockRef bEntry = body.newBlockRef();
        final BlockRef bLoop = body.newBlockRef();
        final BlockRef bDone = body.newBlockRef();

        body.addBlockWithRef(bEntry, b -> {
            final var zero = b.iconst(0);
            b.store(sumSlot, zero);
            final var initialN = b.load(nSlot);
            b.branch(Opcode.IFGT, initialN, bLoop, bDone);
        });

        body.addBlockWithRef(bLoop, b -> {
            final var curSum = b.load(sumSlot);
            final var curN = b.load(nSlot);
            final var newSum = b.iadd(curSum, curN);
            b.store(sumSlot, newSum);

            b.iinc(nSlot, -1);

            final var checkN = b.load(nSlot);
            b.branch(Opcode.IFGT, checkN, bLoop, bDone);
        });

        body.addBlockWithRef(bDone, b -> {
            final var sumVal = b.load(sumSlot);
            b.returnValue(Opcode.IRETURN, sumVal);
        });

        // Write and execute
        final byte[] classBytes = ClassFile.of().build(sampleClass, clb -> {
            clb.withFlags(Modifier.PUBLIC);
            clb.withMethod("sumTo", sumToMethodDesc, Modifier.PUBLIC | Modifier.STATIC, mb -> {
                mb.withCode(cb -> SimpleIR.writeCode(body, cb));
            });
        });

        final Class<?> loadedClass = MethodHandles.lookup().defineClass(classBytes);
        final var methodHandle = MethodHandles.lookup().findStatic(loadedClass, "sumTo",
                MethodType.methodType(int.class, int.class));

        final int result = (int) methodHandle.invokeExact(5); // 5 + 4 + 3 + 2 + 1 = 15
        assertEquals(15, result);
    }

    /// Tests round-tripping local variable debug metadata and generic type information.
    @Test
    public void testLocalVariableRoundTrip() {
        final ClassDesc sampleClass = ClassDesc.of("io.smallrye.simple_ir.LocalVarSample");
        final MethodTypeDesc methodDesc = MethodTypeDesc.of(CD_void, CD_int);

        final MethodBody body = MethodBody.create(methodDesc, Modifier.PUBLIC | Modifier.STATIC);
        final LocalSlot param0 = body.parameterSlot(0);

        final JavaType stringListType = JavaType.ofClass(ClassDesc.of("java.util.List"))
                .withTypeArguments(TypeArgument.ofExact(JavaTypes.JT_STRING));
        final DynamicLocalSlot listSlot = body.allocateLocal(stringListType, "myList");

        body.createBlock(b -> {
            b.declareLocal(param0);
            b.store(listSlot, b.aconst_null());
            b.load(listSlot);
            b.returnVoid();
        });

        final byte[] classBytes = ClassFile.of().build(sampleClass, clb -> {
            clb.withFlags(Modifier.PUBLIC);
            clb.withMethod("process", methodDesc, Modifier.PUBLIC | Modifier.STATIC, mb -> {
                mb.withCode(cb -> SimpleIR.writeCode(body, cb));
            });
        });

        final ClassModel classModel = ClassFile.of().parse(classBytes);
        final MethodModel method = classModel.methods().getFirst();
        assertTrue(method.code().isPresent());

        final MethodBody ir = SimpleIR.readCode(method.code().get());
        assertTrue(ir.localSlots().size() >= 2);

        final LocalSlot listFound = ir.localSlots().stream().filter(v -> "myList".equals(v.name())).findFirst()
                .orElseThrow();
        assertEquals("List<String>", listFound.type().toString());
    }

    /// Tests round-tripping runtime type annotations on local variable slots.
    @Test
    public void testLocalVariableTypeAnnotationsRoundTrip() {
        final ClassDesc sampleClass = ClassDesc.of("io.smallrye.simple_ir.TypeAnnotationSample");
        final MethodTypeDesc methodDesc = MethodTypeDesc.of(CD_void);

        final MethodBody body = MethodBody.create(methodDesc, Modifier.PUBLIC | Modifier.STATIC);

        final java.lang.classfile.Annotation nonNullAnn = java.lang.classfile.Annotation
                .of(ClassDesc.of("org.jspecify.annotations.NonNull"));
        final JavaType nonNullString = JavaTypes.JT_STRING.withVisibleAnnotation(nonNullAnn);
        final DynamicLocalSlot textSlot = body.allocateLocal(nonNullString, "annotatedText");

        body.createBlock(b -> {
            b.store(textSlot, b.aconst_null());
            b.load(textSlot);
            b.returnVoid();
        });

        final byte[] classBytes = ClassFile.of().build(sampleClass, clb -> {
            clb.withFlags(Modifier.PUBLIC);
            clb.withMethod("annotatedMethod", methodDesc, Modifier.PUBLIC | Modifier.STATIC, mb -> {
                mb.withCode(cb -> SimpleIR.writeCode(body, cb));
            });
        });

        final ClassModel classModel = ClassFile.of().parse(classBytes);
        final MethodModel method = classModel.methods().getFirst();
        assertTrue(method.code().isPresent());

        final MethodBody ir = SimpleIR.readCode(method.code().get());
        final LocalSlot foundSlot = ir.localSlots().stream()
                .filter(v -> "annotatedText".equals(v.name()))
                .findFirst()
                .orElseThrow();

        assertEquals(1, foundSlot.type().visibleAnnotations().size());
        assertEquals(ClassDesc.of("org.jspecify.annotations.NonNull").descriptorString(),
                foundSlot.type().visibleAnnotations().getFirst().classSymbol().descriptorString());
    }

    /// Tests constructor initialization tracking and reference replacement in Simple IR.
    @Test
    public void testConstructorInitSimulation() throws Throwable {
        final ClassDesc sampleClass = ClassDesc.of("io.smallrye.simple_ir.ConstructorSample");
        final MethodTypeDesc methodDesc = MethodTypeDesc.of(CD_String);

        final byte[] classBytes = ClassFile.of().build(sampleClass, clb -> {
            clb.withFlags(Modifier.PUBLIC);
            clb.withMethod("createString", methodDesc, Modifier.PUBLIC | Modifier.STATIC, mb -> {
                mb.withCode(cb -> {
                    cb.new_(ClassDesc.of("java.lang.StringBuilder"));
                    cb.dup();
                    cb.ldc("hello world");
                    cb.invokespecial(ClassDesc.of("java.lang.StringBuilder"), "<init>", MethodTypeDesc.of(CD_void, CD_String));
                    cb.invokevirtual(ClassDesc.of("java.lang.StringBuilder"), "toString", MethodTypeDesc.of(CD_String));
                    cb.areturn();
                });
            });
        });

        final ClassModel classModel = ClassFile.of().parse(classBytes);
        final MethodModel method = classModel.methods().getFirst();
        assertTrue(method.code().isPresent());

        final MethodBody ir = SimpleIR.readCode(method.code().get());
        assertNotNull(ir);

        final BasicBlock block = ir.basicBlocks().getFirst();
        assertInstanceOf(ReturnInstructionNode.class, block.terminator());

        final ReturnInstructionNode ret = (ReturnInstructionNode) block.terminator();
        assertInstanceOf(InvokeInstructionNode.class, ret.returnValueNode());
        final InvokeInstructionNode toStringInvoke = (InvokeInstructionNode) ret.returnValueNode();
        assertEquals("toString", toStringInvoke.name());

        assertInstanceOf(InitializedNode.class, toStringInvoke.receiverNode());
        final InitializedNode initNode = (InitializedNode) toStringInvoke.receiverNode();
        assertEquals(ClassDesc.of("java.lang.StringBuilder").descriptorString(),
                initNode.type().classDesc().descriptorString());
        assertEquals("<init>", initNode.initInvokeNode().name());

        // Round-trip write and execute the constructor-initialized object
        final byte[] roundTrippedBytes = ClassFile.of().build(sampleClass, clb -> {
            clb.withFlags(Modifier.PUBLIC);
            clb.withMethod("createString", methodDesc, Modifier.PUBLIC | Modifier.STATIC, mb -> {
                mb.withCode(cb -> SimpleIR.writeCode(ir, cb));
            });
        });
        final Class<?> loaded = MethodHandles.lookup().defineClass(roundTrippedBytes);
        final var mh = MethodHandles.lookup().findStatic(loaded, "createString", MethodType.methodType(String.class));
        assertEquals("hello world", (String) mh.invokeExact());
    }

    /// Tests try-catch exception handler parsing, representation, and bytecode re-emission.
    @Test
    public void testTryCatchRoundTrip() {
        final ClassDesc sampleClass = ClassDesc.of("io.smallrye.simple_ir.TryCatchSample");
        final MethodTypeDesc methodDesc = MethodTypeDesc.of(CD_int, CD_int);

        final byte[] classBytes = ClassFile.of().build(sampleClass, clb -> {
            clb.withFlags(Modifier.PUBLIC);
            clb.withMethod("parseOrZero", methodDesc, Modifier.PUBLIC | Modifier.STATIC, mb -> {
                mb.withCode(cb -> {
                    final Label tryStart = cb.newLabel();
                    final Label tryEnd = cb.newLabel();
                    final Label handler = cb.newLabel();
                    final Label end = cb.newLabel();

                    cb.exceptionCatch(tryStart, tryEnd, handler, ClassDesc.of("java.lang.Exception"));

                    cb.labelBinding(tryStart);
                    cb.iload(0);
                    cb.labelBinding(tryEnd);
                    cb.goto_(end);

                    cb.labelBinding(handler);
                    cb.astore(1);
                    cb.iconst_0();
                    cb.goto_(end);

                    cb.labelBinding(end);
                    cb.ireturn();
                });
            });
        });

        final ClassModel classModel = ClassFile.of().parse(classBytes);
        final MethodModel method = classModel.methods().getFirst();
        assertTrue(method.code().isPresent());

        final MethodBody ir = SimpleIR.readCode(method.code().get());
        assertNotNull(ir);
        assertTrue(ir.blocks().size() >= 3);

        final boolean hasExceptionHandler = ir.basicBlocks().stream().anyMatch(b -> !b.exceptionHandlers().isEmpty());
        assertTrue(hasExceptionHandler);

        final byte[] roundTrippedBytes = ClassFile.of().build(sampleClass, clb -> {
            clb.withFlags(Modifier.PUBLIC);
            clb.withMethod("parseOrZero", methodDesc, Modifier.PUBLIC | Modifier.STATIC, mb -> {
                mb.withCode(cb -> SimpleIR.writeCode(ir, cb));
            });
        });
        assertNotNull(roundTrippedBytes);
        final ClassModel roundTrippedModel = ClassFile.of().parse(roundTrippedBytes);
        final MethodModel roundTrippedMethod = roundTrippedModel.methods().getFirst();
        assertTrue(roundTrippedMethod.code().isPresent());
        assertFalse(roundTrippedMethod.code().get().exceptionHandlers().isEmpty());
    }

    /// Tests reading and validating the basic block structure of a simple method.
    @Test
    public void testReadCompiledClass() {
        final byte[] classBytes = ClassFile.of().build(ClassDesc.of("io.smallrye.simple_ir.DummyTestClass"), clb -> {
            clb.withFlags(Modifier.PUBLIC);
            clb.withMethod("testMethod", MethodTypeDesc.of(CD_void), Modifier.PUBLIC | Modifier.STATIC, mb -> {
                mb.withCode(cb -> cb.return_());
            });
        });

        final ClassModel classModel = ClassFile.of().parse(classBytes);
        final MethodModel method = classModel.methods().getFirst();
        assertTrue(method.code().isPresent());

        final MethodBody ir = SimpleIR.readCode(method.code().get());
        assertNotNull(ir);
        assertEquals(1, ir.blocks().size());
        assertEquals(1, ir.basicBlocks().getFirst().instructions().size());
        assertInstanceOf(ReturnInstructionNode.class, ir.basicBlocks().getFirst().terminator());
    }

    /// Tests reading, rewriting, and executing a method with a {@code tableswitch} instruction.
    @Test
    public void testTableSwitchRoundTripAndExecution() throws Throwable {
        final ClassDesc sampleClass = ClassDesc.of("io.smallrye.simple_ir.TableSwitchSample");
        final MethodTypeDesc methodDesc = MethodTypeDesc.of(CD_int, CD_int);

        final byte[] origBytes = ClassFile.of().build(sampleClass, clb -> {
            clb.withFlags(Modifier.PUBLIC);
            clb.withMethod("choose", methodDesc, Modifier.PUBLIC | Modifier.STATIC, mb -> {
                mb.withCode(cb -> {
                    final Label c0 = cb.newLabel();
                    final Label c1 = cb.newLabel();
                    final Label c2 = cb.newLabel();
                    final Label def = cb.newLabel();

                    cb.iload(0);
                    cb.tableswitch(0, 2, def, List.of(
                            java.lang.classfile.instruction.SwitchCase.of(0, c0),
                            java.lang.classfile.instruction.SwitchCase.of(1, c1),
                            java.lang.classfile.instruction.SwitchCase.of(2, c2)));

                    cb.labelBinding(c0);
                    cb.bipush(100);
                    cb.ireturn();

                    cb.labelBinding(c1);
                    cb.sipush(200);
                    cb.ireturn();

                    cb.labelBinding(c2);
                    cb.sipush(300);
                    cb.ireturn();

                    cb.labelBinding(def);
                    cb.iconst_m1();
                    cb.ireturn();
                });
            });
        });

        final ClassModel origModel = ClassFile.of().parse(origBytes);
        final MethodBody ir = SimpleIR.readCode(origModel.methods().getFirst().code().get());
        assertNotNull(ir);
        assertTrue(ir.blocks().size() >= 5);

        final byte[] roundTrippedBytes = ClassFile.of().build(sampleClass, clb -> {
            clb.withFlags(Modifier.PUBLIC);
            clb.withMethod("choose", methodDesc, Modifier.PUBLIC | Modifier.STATIC, mb -> {
                mb.withCode(cb -> SimpleIR.writeCode(ir, cb));
            });
        });

        final Class<?> loaded = MethodHandles.lookup().defineClass(roundTrippedBytes);
        final var mh = MethodHandles.lookup().findStatic(loaded, "choose", MethodType.methodType(int.class, int.class));

        assertEquals(100, (int) mh.invokeExact(0));
        assertEquals(200, (int) mh.invokeExact(1));
        assertEquals(300, (int) mh.invokeExact(2));
        assertEquals(-1, (int) mh.invokeExact(99));
    }

    /// Tests reading, rewriting, and executing a method with a {@code lookupswitch} instruction.
    @Test
    public void testLookupSwitchRoundTripAndExecution() throws Throwable {
        final ClassDesc sampleClass = ClassDesc.of("io.smallrye.simple_ir.LookupSwitchSample");
        final MethodTypeDesc methodDesc = MethodTypeDesc.of(CD_int, CD_int);

        final byte[] origBytes = ClassFile.of().build(sampleClass, clb -> {
            clb.withFlags(Modifier.PUBLIC);
            clb.withMethod("lookup", methodDesc, Modifier.PUBLIC | Modifier.STATIC, mb -> {
                mb.withCode(cb -> {
                    final Label c10 = cb.newLabel();
                    final Label c100 = cb.newLabel();
                    final Label c1000 = cb.newLabel();
                    final Label def = cb.newLabel();

                    cb.iload(0);
                    cb.lookupswitch(def, List.of(
                            java.lang.classfile.instruction.SwitchCase.of(10, c10),
                            java.lang.classfile.instruction.SwitchCase.of(100, c100),
                            java.lang.classfile.instruction.SwitchCase.of(1000, c1000)));

                    cb.labelBinding(c10);
                    cb.iconst_1();
                    cb.ireturn();

                    cb.labelBinding(c100);
                    cb.iconst_2();
                    cb.ireturn();

                    cb.labelBinding(c1000);
                    cb.iconst_3();
                    cb.ireturn();

                    cb.labelBinding(def);
                    cb.iconst_0();
                    cb.ireturn();
                });
            });
        });

        final ClassModel origModel = ClassFile.of().parse(origBytes);
        final MethodBody ir = SimpleIR.readCode(origModel.methods().getFirst().code().get());
        assertNotNull(ir);
        assertTrue(ir.blocks().size() >= 5);

        final byte[] roundTrippedBytes = ClassFile.of().build(sampleClass, clb -> {
            clb.withFlags(Modifier.PUBLIC);
            clb.withMethod("lookup", methodDesc, Modifier.PUBLIC | Modifier.STATIC, mb -> {
                mb.withCode(cb -> SimpleIR.writeCode(ir, cb));
            });
        });

        final Class<?> loaded = MethodHandles.lookup().defineClass(roundTrippedBytes);
        final var mh = MethodHandles.lookup().findStatic(loaded, "lookup", MethodType.methodType(int.class, int.class));

        assertEquals(1, (int) mh.invokeExact(10));
        assertEquals(2, (int) mh.invokeExact(100));
        assertEquals(3, (int) mh.invokeExact(1000));
        assertEquals(0, (int) mh.invokeExact(42));
    }

    /// Tests writing and executing expression DAGs (shared/`dup` nodes, out-of-order operands,
    /// unused value-producing calls, and unnamed local slots).
    @Test
    public void testWriteExpressionDagAndOrderingExecution() throws Throwable {
        final ClassDesc sampleClass = ClassDesc.of("io.smallrye.simple_ir.DagAndOrderSample");

        // 1. Read bytecode with DUP (x + x) and round-trip write + execute
        final byte[] dupOrig = ClassFile.of().build(sampleClass, clb -> {
            clb.withFlags(Modifier.PUBLIC);
            clb.withMethod("twice", MethodTypeDesc.of(CD_int, CD_int), Modifier.PUBLIC | Modifier.STATIC, mb -> {
                mb.withCode(cb -> {
                    cb.iload(0);
                    cb.dup();
                    cb.iadd();
                    cb.ireturn();
                });
            });
        });
        final MethodBody dupIr = SimpleIR.readCode(ClassFile.of().parse(dupOrig).methods().getFirst().code().get());

        // 2. Builder-constructed out-of-order operands + pre-store load + unused invoke + unnamed local slot
        final MethodBody builderIr = MethodBody.create(MethodTypeDesc.of(CD_int, CD_int), Modifier.PUBLIC | Modifier.STATIC);
        final LocalSlot p0 = builderIr.parameterSlot(0);
        final DynamicLocalSlot unnamed = builderIr.allocateLocal(TypeKind.INT);
        builderIr.createBlock(b -> {
            b.declareLocal(unnamed);
            final var a = b.iconst(1);
            final var bVal = b.iconst(2);
            final var diff = b.isub(bVal, a); // 2 - 1 = 1
            b.store(unnamed, diff);

            final var origP0 = b.load(p0);
            b.store(p0, b.iconst(999)); // overwrite p0 after loading origP0

            // Unused non-void invocation must not leak onto the operand stack
            b.invokestatic(CD_String, "valueOf", MethodTypeDesc.of(CD_String, CD_int), List.of(ConstantNode.ZERO));

            final var loadedUnnamed = b.load(unnamed);
            final var doubled = b.iadd(loadedUnnamed, loadedUnnamed); // shared multi-use node
            b.returnValue(Opcode.IRETURN, b.iadd(origP0, doubled)); // origP0 + 2
        });

        final byte[] builtBytes = ClassFile.of().build(sampleClass, clb -> {
            clb.withFlags(Modifier.PUBLIC);
            clb.withMethod("twice", MethodTypeDesc.of(CD_int, CD_int), Modifier.PUBLIC | Modifier.STATIC,
                    mb -> mb.withCode(cb -> SimpleIR.writeCode(dupIr, cb)));
            clb.withMethod("compute", MethodTypeDesc.of(CD_int, CD_int), Modifier.PUBLIC | Modifier.STATIC,
                    mb -> mb.withCode(cb -> SimpleIR.writeCode(builderIr, cb)));
        });

        // Verify no LocalVariableTypeTable was emitted for primitive/unnamed slots
        final ClassModel builtModel = ClassFile.of().parse(builtBytes);
        for (final MethodModel m : builtModel.methods()) {
            assertTrue(m.code().isPresent());
            assertTrue(m.code().get().findAttribute(Attributes.localVariableTypeTable()).isEmpty());
        }

        final Class<?> loaded = MethodHandles.lookup().defineClass(builtBytes);
        final var twiceMh = MethodHandles.lookup().findStatic(loaded, "twice", MethodType.methodType(int.class, int.class));
        final var computeMh = MethodHandles.lookup().findStatic(loaded, "compute",
                MethodType.methodType(int.class, int.class));

        assertEquals(42, (int) twiceMh.invokeExact(21));
        assertEquals(12, (int) computeMh.invokeExact(10));
    }

    /// Tests writing and executing non-consecutive branch else-targets, differing branch stack args,
    /// and exception handler priority ordering across coalesced blocks.
    @Test
    public void testWriteBranchTargetsAndExceptionHandlerPriority() throws Throwable {
        final ClassDesc sampleClass = ClassDesc.of("io.smallrye.simple_ir.BranchAndExceptionSample");

        // Branch where trueRef immediately follows entry, and elseRef is placed later (non-consecutive)
        // with distinct targetArgs vs elseArgs
        final MethodBody branchBody = MethodBody.create(MethodTypeDesc.of(CD_int, CD_int), Modifier.PUBLIC | Modifier.STATIC);
        final BlockRef trueRef = branchBody.newBlockRef();
        final BlockRef elseRef = branchBody.newBlockRef();
        final StackSlot s0 = StackSlot.of(0);

        branchBody.createBlock(b -> b.append(new BranchInstructionNode(
                Location.NONE,
                Opcode.IFEQ,
                b.load(branchBody.parameterSlot(0)),
                trueRef,
                Map.of(s0, ConstantNode.of(100)),
                elseRef,
                Map.of(s0, ConstantNode.of(200)))));
        branchBody.addBlockWithRef(trueRef, b -> {
            final var s0Node = new io.smallrye.simple_ir.node.StackSlotNode(Location.NONE, s0, JavaTypes.JT_INT);
            b.stackSlot(s0Node);
            b.returnValue(Opcode.IRETURN, s0Node);
        });
        branchBody.addBlockWithRef(elseRef, b -> {
            final var s0Node = new io.smallrye.simple_ir.node.StackSlotNode(Location.NONE, s0, JavaTypes.JT_INT);
            b.stackSlot(s0Node);
            b.returnValue(Opcode.IRETURN, s0Node);
        });

        // Exception handler priority: block 0 has [Exception], block 1 has [IllegalArgumentException, Exception]
        final MethodBody exBody = MethodBody.create(MethodTypeDesc.of(CD_int, CD_int), Modifier.PUBLIC | Modifier.STATIC);
        final BlockRef b1Ref = exBody.newBlockRef();
        final BlockRef iaeHandlerRef = exBody.newBlockRef();
        final BlockRef genHandlerRef = exBody.newBlockRef();
        final ClassDesc iaeDesc = ClassDesc.of("java.lang.IllegalArgumentException");

        exBody.createBlock(b -> {
            b.onException(CD_Exception, genHandlerRef);
            b.branch(Opcode.IFEQ, b.load(exBody.parameterSlot(0)), b1Ref, null);
            // unreachable/fallthrough throws Exception
        });
        exBody.createBlock(b -> {
            b.onException(CD_Exception, genHandlerRef);
            final var ex = b.newObject(CD_Exception);
            b.append(new InvokeInstructionNode(Location.NONE, Opcode.INVOKESPECIAL, CD_Exception, "<init>",
                    MethodTypeDesc.of(CD_void), false, ex, List.of()));
            b.athrow(new InitializedNode(Location.NONE, JavaTypes.JT_EXCEPTION, ex,
                    (InvokeInstructionNode) b.get(b.size() - 1)));
        });
        exBody.addBlockWithRef(b1Ref, b -> {
            b.onException(iaeDesc, iaeHandlerRef);
            b.onException(CD_Exception, genHandlerRef);
            final var ex = b.newObject(iaeDesc);
            b.append(new InvokeInstructionNode(Location.NONE, Opcode.INVOKESPECIAL, iaeDesc, "<init>",
                    MethodTypeDesc.of(CD_void), false, ex, List.of()));
            b.athrow(new InitializedNode(Location.NONE, JavaType.of(iaeDesc), ex,
                    (InvokeInstructionNode) b.get(b.size() - 1)));
        });
        exBody.addBlockWithRef(iaeHandlerRef, b -> {
            b.stackSlot(s0, JavaType.of(iaeDesc));
            b.returnValue(Opcode.IRETURN, ConstantNode.of(1));
        });
        exBody.addBlockWithRef(genHandlerRef, b -> {
            b.stackSlot(s0, JavaTypes.JT_EXCEPTION);
            b.returnValue(Opcode.IRETURN, ConstantNode.of(2));
        });

        final byte[] bytes = ClassFile.of().build(sampleClass, clb -> {
            clb.withFlags(Modifier.PUBLIC);
            clb.withMethod("choose", MethodTypeDesc.of(CD_int, CD_int), Modifier.PUBLIC | Modifier.STATIC,
                    mb -> mb.withCode(cb -> SimpleIR.writeCode(branchBody, cb)));
            clb.withMethod("catchOrder", MethodTypeDesc.of(CD_int, CD_int), Modifier.PUBLIC | Modifier.STATIC,
                    mb -> mb.withCode(cb -> SimpleIR.writeCode(exBody, cb)));
        });

        final Class<?> loaded = MethodHandles.lookup().defineClass(bytes);
        final var chooseMh = MethodHandles.lookup().findStatic(loaded, "choose",
                MethodType.methodType(int.class, int.class));
        final var catchMh = MethodHandles.lookup().findStatic(loaded, "catchOrder",
                MethodType.methodType(int.class, int.class));

        assertEquals(100, (int) chooseMh.invokeExact(0));
        assertEquals(200, (int) chooseMh.invokeExact(5));
        assertEquals(1, (int) catchMh.invokeExact(0));
        assertEquals(2, (int) catchMh.invokeExact(1));
    }

    /// Tests that writing IR with unresolved block targets or unregistered local slots throws explicit exceptions.
    @Test
    public void testWriteValidationErrors() {
        final ClassDesc sampleClass = ClassDesc.of("io.smallrye.simple_ir.WriteValidationSample");

        final MethodBody badTargetBody = MethodBody.create(MethodTypeDesc.of(CD_void), Modifier.PUBLIC | Modifier.STATIC);
        final BlockRef missingRef = badTargetBody.newBlockRef();
        badTargetBody.createBlock(b -> b.goto_(missingRef));

        assertThrows(UnresolvedTargetException.class, () -> ClassFile.of().build(sampleClass, clb -> clb.withMethod(
                "badTarget", MethodTypeDesc.of(CD_void), Modifier.PUBLIC | Modifier.STATIC,
                mb -> mb.withCode(cb -> SimpleIR.writeCode(badTargetBody, cb)))));

        final MethodBody badSlotBody = MethodBody.create(MethodTypeDesc.of(CD_int), Modifier.PUBLIC | Modifier.STATIC);
        final DynamicLocalSlot unregistered = LocalSlot.dynamic(TypeKind.INT, "unregistered");
        badSlotBody.createBlock(b -> b.returnValue(Opcode.IRETURN, b.load(unregistered)));

        assertThrows(InvalidLocalSlotException.class, () -> ClassFile.of().build(sampleClass, clb -> clb.withMethod(
                "badSlot", MethodTypeDesc.of(CD_int), Modifier.PUBLIC | Modifier.STATIC,
                mb -> mb.withCode(cb -> SimpleIR.writeCode(badSlotBody, cb)))));
    }

    /// Tests reading and round-tripping non-trivial bytecode: pre-store load ordering,
    /// backward jumps with a non-empty stack, type merges at CFG joins, metadata before labels,
    /// and Category 2 dynamic constants ({@code condy}) with {@code dup2}/{@code pop2}.
    @Test
    public void testReadControlFlowAndOrderingRoundTrip() throws Throwable {
        final ClassDesc sampleClass = ClassDesc.of("io.smallrye.simple_ir.ReadComplexSample");

        // 1. Pre-store load: iload 0; bipush 42; istore 0; ireturn (must return original arg0, not 42)
        // 2. Backward jump with non-empty stack (entry jumps forward past target, then jumps back with value on stack)
        // 3. LineNumber immediately before Label (must not create spurious empty block) + condy(long) dup2/pop2
        final DynamicConstantDesc<Long> longCondy = DynamicConstantDesc.ofNamed(
                ConstantDescs.BSM_INVOKE,
                "condyLong",
                ConstantDescs.CD_long,
                ConstantDescs.ofConstantBootstrap(ClassDesc.of("java.lang.Long"), "valueOf",
                        ConstantDescs.CD_Long, ConstantDescs.CD_long),
                Long.valueOf(7L));

        final byte[] origBytes = ClassFile.of().build(sampleClass, clb -> {
            clb.withFlags(Modifier.PUBLIC);
            clb.withMethod("preStoreLoad", MethodTypeDesc.of(CD_int, CD_int), Modifier.PUBLIC | Modifier.STATIC, mb -> {
                mb.withCode(cb -> {
                    cb.iload(0);
                    cb.bipush(42);
                    cb.istore(0);
                    cb.ireturn();
                });
            });
            clb.withMethod("backwardStack", MethodTypeDesc.of(CD_int, CD_int), Modifier.PUBLIC | Modifier.STATIC, mb -> {
                mb.withCode(cb -> {
                    final Label start = cb.newLabel();
                    final Label backTarget = cb.newLabel();
                    cb.goto_(start);

                    cb.lineNumber(99);
                    cb.labelBinding(backTarget);
                    cb.ireturn();

                    cb.labelBinding(start);
                    cb.iload(0);
                    cb.goto_(backTarget);
                });
            });
            clb.withMethod("mergeAndCondy", MethodTypeDesc.of(ConstantDescs.CD_Object, CD_int),
                    Modifier.PUBLIC | Modifier.STATIC, mb -> {
                        mb.withCode(cb -> {
                            final Label elseLbl = cb.newLabel();
                            final Label joinLbl = cb.newLabel();

                            // condy of type long (slotSize 2): dup2 + pop2 must not underflow/fail
                            cb.loadConstant(longCondy);
                            cb.dup2();
                            cb.pop2();
                            cb.pop2();

                            cb.iload(0);
                            cb.ifeq(elseLbl);
                            cb.ldc("str");
                            cb.goto_(joinLbl);

                            cb.labelBinding(elseLbl);
                            cb.iconst_1();
                            cb.invokestatic(ConstantDescs.CD_Integer, "valueOf",
                                    MethodTypeDesc.of(ConstantDescs.CD_Integer, CD_int));

                            cb.labelBinding(joinLbl);
                            cb.areturn();
                        });
                    });
        });

        final ClassModel origModel = ClassFile.of().parse(origBytes);
        final MethodBody preStoreIr = SimpleIR.readCode(origModel.methods().get(0).code().get());
        final MethodBody backwardIr = SimpleIR.readCode(origModel.methods().get(1).code().get());
        final MethodBody mergeIr = SimpleIR.readCode(origModel.methods().get(2).code().get());

        // No spurious instruction-less block created by lineNumber(99) before backTarget
        assertTrue(backwardIr.basicBlocks().stream().noneMatch(b -> b.instructions().isEmpty()));

        final byte[] roundTripped = ClassFile.of().build(sampleClass, clb -> {
            clb.withFlags(Modifier.PUBLIC);
            clb.withMethod("preStoreLoad", MethodTypeDesc.of(CD_int, CD_int), Modifier.PUBLIC | Modifier.STATIC,
                    mb -> mb.withCode(cb -> SimpleIR.writeCode(preStoreIr, cb)));
            clb.withMethod("backwardStack", MethodTypeDesc.of(CD_int, CD_int), Modifier.PUBLIC | Modifier.STATIC,
                    mb -> mb.withCode(cb -> SimpleIR.writeCode(backwardIr, cb)));
            clb.withMethod("mergeAndCondy", MethodTypeDesc.of(ConstantDescs.CD_Object, CD_int),
                    Modifier.PUBLIC | Modifier.STATIC,
                    mb -> mb.withCode(cb -> SimpleIR.writeCode(mergeIr, cb)));
        });

        final Class<?> loaded = MethodHandles.lookup().defineClass(roundTripped);
        final var preStoreMh = MethodHandles.lookup().findStatic(loaded, "preStoreLoad",
                MethodType.methodType(int.class, int.class));
        final var backwardMh = MethodHandles.lookup().findStatic(loaded, "backwardStack",
                MethodType.methodType(int.class, int.class));
        final var mergeMh = MethodHandles.lookup().findStatic(loaded, "mergeAndCondy",
                MethodType.methodType(Object.class, int.class));

        assertEquals(7, (int) preStoreMh.invokeExact(7));
        assertEquals(13, (int) backwardMh.invokeExact(13));
        assertEquals("str", mergeMh.invokeExact(1));
        assertEquals(Integer.valueOf(1), mergeMh.invokeExact(0));
    }

    /// Static helper used to test interleaved constant operands between stack-resident operands.
    public static String combineArgs(final String prefix, final int index, final String[] suffix) {
        return prefix + ":" + index + ":" + suffix[0];
    }

    /// Tests round-tripping calls where a pure constant operand ([io.smallrye.simple_ir.node.ConstantInstructionNode])
    /// appears between stack-resident instruction operands (such as `Load` and `Checkcast`).
    @Test
    public void testInterleavedConstantOperandRoundTrip() throws Throwable {
        final ClassDesc sampleClass = ClassDesc.of("io.smallrye.simple_ir.InterleavedConstSample");
        final ClassDesc listDesc = ClassDesc.of("java.util.List");
        final ClassDesc stringArrayDesc = CD_String.arrayType();
        final MethodTypeDesc methodDesc = MethodTypeDesc.of(CD_String, CD_String, listDesc);

        final byte[] origBytes = ClassFile.of().build(sampleClass, clb -> {
            clb.withFlags(Modifier.PUBLIC);
            clb.withMethod("call", methodDesc, Modifier.PUBLIC | Modifier.STATIC, mb -> mb.withCode(cb -> {
                cb.aload(0); // stack: [Load(p0)]
                cb.iconst_0(); // constant between two stack-resident operands
                cb.aload(1);
                cb.iconst_0();
                cb.anewarray(CD_String);
                cb.invokeinterface(listDesc, "toArray",
                        MethodTypeDesc.of(ConstantDescs.CD_Object.arrayType(),
                                ConstantDescs.CD_Object.arrayType()));
                cb.checkcast(stringArrayDesc); // simStack: [Load(p0), Checkcast]
                cb.invokestatic(ClassDesc.of(SimpleIRRoundTripTest.class.getName()), "combineArgs",
                        MethodTypeDesc.of(CD_String, CD_String, CD_int, stringArrayDesc));
                cb.astore(0);
                cb.aload(0);
                cb.areturn();
            }));
        });

        final ClassModel origModel = ClassFile.of().parse(origBytes);
        final byte[] transformed = ClassFile.of().transformClass(origModel,
                java.lang.classfile.ClassTransform.transformingMethodBodies(
                        SimpleIR.defaultInstance().transformCode(_ -> {
                        })));

        final Class<?> loaded = MethodHandles.lookup().defineClass(transformed);
        final var mh = MethodHandles.lookup().findStatic(loaded, "call",
                MethodType.methodType(String.class, String.class, java.util.List.class));
        assertEquals("a:0:b", (String) mh.invokeExact("a", java.util.List.of("b")));
    }
}
