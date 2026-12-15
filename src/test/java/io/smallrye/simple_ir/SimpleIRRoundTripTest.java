package io.smallrye.simple_ir;

import static java.lang.constant.ConstantDescs.CD_String;
import static java.lang.constant.ConstantDescs.CD_int;
import static java.lang.constant.ConstantDescs.CD_void;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertInstanceOf;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.lang.classfile.ClassFile;
import java.lang.classfile.ClassModel;
import java.lang.classfile.Label;
import java.lang.classfile.MethodModel;
import java.lang.classfile.Opcode;
import java.lang.classfile.TypeKind;
import java.lang.constant.ClassDesc;
import java.lang.constant.MethodTypeDesc;
import java.lang.invoke.MethodHandles;
import java.lang.invoke.MethodType;
import java.lang.reflect.Modifier;
import java.util.List;

import org.junit.jupiter.api.Test;

import io.smallrye.simple_ir.node.BinaryOperatorInstructionNode;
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
            b.declareLocal(listSlot);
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
            b.declareLocal(textSlot);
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
    public void testConstructorInitSimulation() {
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
}
