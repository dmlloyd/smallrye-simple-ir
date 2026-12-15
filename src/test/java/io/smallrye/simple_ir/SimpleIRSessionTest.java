package io.smallrye.simple_ir;

import static java.lang.constant.ConstantDescs.CD_Object;
import static java.lang.constant.ConstantDescs.CD_String;
import static java.lang.constant.ConstantDescs.CD_int;
import static java.lang.constant.ConstantDescs.CD_void;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertInstanceOf;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertThrows;

import java.lang.classfile.ClassFile;
import java.lang.classfile.ClassHierarchyResolver;
import java.lang.classfile.ClassModel;
import java.lang.classfile.ClassTransform;
import java.lang.classfile.MethodModel;
import java.lang.classfile.MethodSignature;
import java.lang.classfile.Signature;
import java.lang.classfile.attribute.SignatureAttribute;
import java.lang.constant.ClassDesc;
import java.lang.constant.MethodTypeDesc;
import java.lang.invoke.MethodHandles;
import java.lang.invoke.MethodType;
import java.lang.reflect.Modifier;

import org.junit.jupiter.api.Test;

import io.smallrye.simple_ir.node.ConstantInstructionNode;
import io.smallrye.simple_ir.node.ConstantNode;
import io.smallrye.simple_ir.node.ReturnInstructionNode;
import io.smallrye.simple_ir.type.JavaMethodType;
import io.smallrye.simple_ir.type.JavaType;

/// Tests verifying the session state and caching capabilities of [SimpleIR].
public final class SimpleIRSessionTest {

    /// Non-static member class used to verify inner-class handling in [SimpleIR#typeOf(Class)].
    public final class MemberInner {
    }

    /// Tests type and method type caching within a [SimpleIR] session.
    @Test
    public void testSessionTypeCaching() throws Throwable {
        final SimpleIR session = SimpleIR.create();

        final ClassDesc stringDesc = ClassDesc.of("java.lang.String");
        final JavaType t1 = session.typeOf(stringDesc);
        final JavaType t2 = session.typeOf(stringDesc);
        assertSame(t1, t2);

        final JavaType tClass1 = session.typeOf(String.class);
        final JavaType tClass2 = session.typeOf(String.class);
        assertSame(tClass1, tClass2);
        assertSame(t1, tClass1);

        // Non-static member class & array of member class preserve InnerClass structure
        final JavaType inner1 = session.typeOf(MemberInner.class);
        final JavaType inner2 = session.typeOf(MemberInner.class);
        assertSame(inner1, inner2);
        assertInstanceOf(JavaType.InnerClass.class, inner1);
        final JavaType.Array innerArr = assertInstanceOf(JavaType.Array.class, session.typeOf(MemberInner[].class));
        assertSame(inner1, innerArr.componentType());

        // Anonymous class does not produce invalid empty-name InnerClass
        final Class<?> anonClass = new Object() {
        }.getClass();
        final JavaType anonType = session.typeOf(anonClass);
        assertInstanceOf(JavaType.RootClass.class, anonType);

        // Hidden class throws IllegalArgumentException rather than NoSuchElementException
        final byte[] hiddenBytes = ClassFile.of().build(ClassDesc.of("io.smallrye.simple_ir.HiddenSample"), clb -> {
            clb.withFlags(Modifier.PUBLIC);
        });
        final Class<?> hiddenClass = MethodHandles.lookup().defineHiddenClass(hiddenBytes, false).lookupClass();
        assertThrows(IllegalArgumentException.class, () -> session.typeOf(hiddenClass));

        final JavaType sigType1 = session.parseType("Ljava/util/List<Ljava/lang/String;>;");
        final JavaType sigType2 = session.parseType("Ljava/util/List<Ljava/lang/String;>;");
        assertSame(sigType1, sigType2);

        final Signature sig = Signature.parseFrom("Ljava/util/Map<Ljava/lang/String;Ljava/lang/Integer;>;");
        final JavaType parsedSig1 = session.fromSignature(sig);
        final JavaType parsedSig2 = session.fromSignature(sig);
        assertSame(parsedSig1, parsedSig2);

        final MethodTypeDesc mtDesc = MethodTypeDesc.of(CD_String, CD_int);
        final JavaMethodType jmt1 = session.methodTypeOf(mtDesc);
        final JavaMethodType jmt2 = session.methodTypeOf(mtDesc);
        assertSame(jmt1, jmt2);
        assertEquals(1, jmt1.parameterCount());
        assertEquals(CD_String.descriptorString(), jmt1.returnType().classDesc().descriptorString());

        // MethodModel caching (both non-generic and generic with SignatureAttribute)
        final byte[] methodBytes = ClassFile.of().build(ClassDesc.of("io.smallrye.simple_ir.MethodCacheSample"), clb -> {
            clb.withMethod("plain", mtDesc, Modifier.PUBLIC | Modifier.STATIC, mb -> mb.withCode(cb -> {
                cb.aconst_null();
                cb.areturn();
            }));
            clb.withMethod("generic", MethodTypeDesc.of(CD_Object, CD_Object), Modifier.PUBLIC | Modifier.STATIC, mb -> {
                mb.with(SignatureAttribute.of(MethodSignature.parseFrom("<T:Ljava/lang/Object;>(TT;)TT;")));
                mb.withCode(cb -> {
                    cb.aload(0);
                    cb.areturn();
                });
            });
        });
        final ClassModel methodModelClass = ClassFile.of().parse(methodBytes);
        final MethodModel plainMm = methodModelClass.methods().get(0);
        final MethodModel genericMm = methodModelClass.methods().get(1);
        assertSame(jmt1, session.methodTypeOf(plainMm));
        assertSame(session.methodTypeOf(genericMm), session.methodTypeOf(genericMm));
    }

    /// Tests custom hierarchy resolver configuration on a [SimpleIR] session.
    @Test
    public void testCustomHierarchyResolver() {
        final ClassHierarchyResolver customResolver = ClassHierarchyResolver.defaultResolver();
        final SimpleIR session = SimpleIR.builder()
                .classHierarchyResolver(customResolver)
                .retainLineNumbers(false)
                .retainLocalVariables(false)
                .retainTypeAnnotations(false)
                .build();

        assertNotNull(session.classHierarchyResolver());
        assertEquals(false, session.retainLineNumbers());
        assertEquals(false, session.retainLocalVariables());
        assertEquals(false, session.retainTypeAnnotations());
    }

    /// Tests that operand stack underflow throws [StackUnderflowException].
    @Test
    public void testStackUnderflowThrows() {
        final byte[] badBytes = ClassFile.of(ClassFile.StackMapsOption.DROP_STACK_MAPS)
                .build(ClassDesc.of("io.smallrye.simple_ir.BadStack"), clb -> {
                    clb.withFlags(Modifier.PUBLIC);
                    clb.withMethod("underflow", MethodTypeDesc.of(CD_int), Modifier.PUBLIC | Modifier.STATIC, mb -> {
                        mb.withCode(cb -> {
                            cb.iadd();
                            cb.ireturn();
                        });
                    });
                });

        final ClassModel model = ClassFile.of().parse(badBytes);
        assertThrows(StackUnderflowException.class, () -> SimpleIR.readCode(model.methods().getFirst().code().get()));
    }

    /// Tests that stack state violations (e.g. Category 2 swap) throw [InvalidStackStateException].
    @Test
    public void testInvalidStackStateThrows() {
        final byte[] badBytes = ClassFile.of(ClassFile.StackMapsOption.DROP_STACK_MAPS)
                .build(ClassDesc.of("io.smallrye.simple_ir.BadSwap"), clb -> {
                    clb.withFlags(Modifier.PUBLIC);
                    clb.withMethod("badSwap", MethodTypeDesc.of(CD_void), Modifier.PUBLIC | Modifier.STATIC, mb -> {
                        mb.withCode(cb -> {
                            cb.lconst_0();
                            cb.iconst_0();
                            cb.swap();
                            cb.return_();
                        });
                    });
                });

        final ClassModel model = ClassFile.of().parse(badBytes);
        assertThrows(InvalidStackStateException.class, () -> SimpleIR.readCode(model.methods().getFirst().code().get()));
    }

    /// Tests transforming method bytecode via [SimpleIR#transformCode].
    @Test
    public void testTransformCode() throws Throwable {
        final ClassDesc sampleClass = ClassDesc.of("io.smallrye.simple_ir.TransformSample");
        final MethodTypeDesc methodDesc = MethodTypeDesc.of(CD_int, CD_int);

        final byte[] origBytes = ClassFile.of().build(sampleClass, clb -> {
            clb.withFlags(Modifier.PUBLIC);
            clb.withMethod("addConstant", methodDesc, Modifier.PUBLIC | Modifier.STATIC, mb -> mb.withCode(cb -> {
                cb.iload(0);
                cb.bipush(10);
                cb.iadd();
                cb.ireturn();
            }));
        });

        final SimpleIR session = SimpleIR.create();
        final ClassModel origModel = ClassFile.of().parse(origBytes);
        final byte[] transformedBytes = ClassFile.of().transformClass(origModel,
                ClassTransform.transformingMethodBodies(session.transformCode(body -> {
                    for (final BasicBlock block : body.basicBlocks()) {
                        if (block.terminator() instanceof ReturnInstructionNode ret
                                && ret.returnValueNode() instanceof io.smallrye.simple_ir.node.BinaryOperatorInstructionNode add
                                && add.rightNode() instanceof ConstantInstructionNode ci
                                && Integer.valueOf(10).equals(ci.constantValue())) {
                            body.replaceAllUsesWith(ci, ConstantNode.of(99));
                        }
                    }
                })));

        final Class<?> loaded = MethodHandles.lookup().defineClass(transformedBytes);
        final var mh = MethodHandles.lookup().findStatic(loaded, "addConstant",
                MethodType.methodType(int.class, int.class));
        assertEquals(104, (int) mh.invokeExact(5));
    }
}
