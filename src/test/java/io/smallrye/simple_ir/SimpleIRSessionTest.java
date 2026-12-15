package io.smallrye.simple_ir;

import static java.lang.constant.ConstantDescs.CD_String;
import static java.lang.constant.ConstantDescs.CD_int;
import static java.lang.constant.ConstantDescs.CD_void;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertThrows;

import java.lang.classfile.ClassFile;
import java.lang.classfile.ClassHierarchyResolver;
import java.lang.classfile.ClassModel;
import java.lang.classfile.Signature;
import java.lang.constant.ClassDesc;
import java.lang.constant.MethodTypeDesc;
import java.lang.reflect.Modifier;

import org.junit.jupiter.api.Test;

import io.smallrye.simple_ir.type.JavaMethodType;
import io.smallrye.simple_ir.type.JavaType;

/// Tests verifying the session state and caching capabilities of [SimpleIR].
public final class SimpleIRSessionTest {

    /// Tests type and method type caching within a [SimpleIR] session.
    @Test
    public void testSessionTypeCaching() {
        final SimpleIR session = SimpleIR.create();

        final ClassDesc stringDesc = ClassDesc.of("java.lang.String");
        final JavaType t1 = session.typeOf(stringDesc);
        final JavaType t2 = session.typeOf(stringDesc);
        assertSame(t1, t2);

        final JavaType tClass1 = session.typeOf(String.class);
        final JavaType tClass2 = session.typeOf(String.class);
        assertSame(tClass1, tClass2);
        assertSame(t1, tClass1);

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
}
