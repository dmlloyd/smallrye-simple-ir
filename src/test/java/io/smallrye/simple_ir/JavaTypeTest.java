package io.smallrye.simple_ir;

import static org.junit.jupiter.api.Assertions.*;

import java.lang.classfile.Annotation;
import java.lang.classfile.TypeKind;
import java.lang.classfile.attribute.StackMapFrameInfo.ObjectVerificationTypeInfo;
import java.lang.classfile.attribute.StackMapFrameInfo.SimpleVerificationTypeInfo;
import java.lang.classfile.attribute.StackMapFrameInfo.VerificationTypeInfo;
import java.lang.constant.ClassDesc;
import java.util.List;

import org.junit.jupiter.api.Test;

import io.smallrye.simple_ir.type.JavaMethodType;
import io.smallrye.simple_ir.type.JavaType;
import io.smallrye.simple_ir.type.JavaTypes;
import io.smallrye.simple_ir.type.TypeArgument;

public class JavaTypeTest {

    @Test
    public void testPrimitiveTypes() {
        assertEquals(TypeKind.INT, JavaTypes.JT_INT.typeKind());
        assertTrue(JavaTypes.JT_INT.isPrimitive());
        assertFalse(JavaTypes.JT_INT.isVoid());
        assertEquals(SimpleVerificationTypeInfo.INTEGER, JavaTypes.JT_INT.verificationType());

        assertEquals(TypeKind.VOID, JavaTypes.JT_VOID.typeKind());
        assertTrue(JavaTypes.JT_VOID.isVoid());
        assertEquals(SimpleVerificationTypeInfo.TOP, JavaTypes.JT_VOID.verificationType());

        assertEquals(TypeKind.LONG, JavaTypes.JT_LONG.typeKind());
        assertEquals(2, JavaTypes.JT_LONG.slotSize());
        assertEquals(SimpleVerificationTypeInfo.LONG, JavaTypes.JT_LONG.verificationType());
    }

    @Test
    public void testVerifierTypes() {
        final JavaType.Null nullType = JavaTypes.JT_NULL;
        assertTrue(nullType.isNull());
        assertTrue(nullType.isReference());
        assertEquals(SimpleVerificationTypeInfo.NULL, nullType.verificationType());

        final JavaType.Top topType = JavaTypes.JT_TOP;
        assertTrue(topType.isTop());
        assertEquals(SimpleVerificationTypeInfo.TOP, topType.verificationType());

        final JavaType.Uninitialized uninit = JavaType.ofUninitialized(ClassDesc.of("com.example.Foo"), null, null);
        assertTrue(uninit.isUninitialized());
        assertTrue(uninit.isReference());
        assertEquals("uninitialized(Foo)", uninit.toString());

        final JavaType.UninitializedThis uninitThis = JavaType.ofUninitializedThis(ClassDesc.of("com.example.Foo"));
        assertTrue(uninitThis.isUninitializedThis());
        assertEquals(SimpleVerificationTypeInfo.UNINITIALIZED_THIS, uninitThis.verificationType());
    }

    @Test
    public void testClassAndParameterizedTypes() {
        final JavaType.RootClass listType = JavaType.ofClass(ClassDesc.of("java.util.List"));
        final JavaType.ClassType stringList = listType.withTypeArguments(TypeArgument.ofExact(JavaTypes.JT_STRING));

        assertTrue(stringList.isParameterized());
        assertEquals("List<String>", stringList.toString());
        assertEquals(TypeKind.REFERENCE, stringList.typeKind());
        assertEquals(ClassDesc.of("java.util.List").descriptorString(), stringList.classDesc().descriptorString());

        final VerificationTypeInfo vti = stringList.verificationType();
        assertInstanceOf(ObjectVerificationTypeInfo.class, vti);
        assertEquals(ClassDesc.of("java.util.List").descriptorString(),
                ((ObjectVerificationTypeInfo) vti).classSymbol().descriptorString());
    }

    @Test
    public void testArrayTypes() {
        final JavaType stringArray = JavaTypes.JT_STRING.arrayType();
        assertTrue(stringArray.isArray());
        assertEquals("[Ljava/lang/String;", stringArray.descriptorString());

        final JavaType int2DArray = JavaTypes.JT_INT.arrayType(2);
        assertTrue(int2DArray.isArray());
        assertEquals("[[I", int2DArray.descriptorString());
    }

    @Test
    public void testGenericSignatures() {
        final JavaType parsed = JavaType.parse("Ljava/util/Map<Ljava/lang/String;Ljava/util/List<Ljava/lang/Integer;>;>;");
        assertInstanceOf(JavaType.ClassType.class, parsed);
        final JavaType.ClassType mapType = (JavaType.ClassType) parsed;
        assertEquals(2, mapType.typeArguments().size());
        assertEquals("Map<String, List<Integer>>", mapType.toString());
    }

    @Test
    public void testTypeAnnotations() {
        final Annotation ann = Annotation.of(ClassDesc.of("com.example.MyAnnotation"));
        final JavaType base = JavaTypes.JT_STRING;
        final JavaType annotated = base.withVisibleAnnotation(ann);

        assertEquals(1, annotated.visibleAnnotations().size());
        assertEquals(0, annotated.invisibleAnnotations().size());
        assertEquals(ClassDesc.of("com.example.MyAnnotation").descriptorString(),
                annotated.visibleAnnotations().getFirst().classSymbol().descriptorString());

        // Test array type annotation
        final JavaType.Array arr = (JavaType.Array) annotated.arrayType();
        assertEquals(0, arr.visibleAnnotations().size()); // Array itself is unannotated
        assertEquals(1, arr.componentType().visibleAnnotations().size()); // Element type is annotated
    }

    @Test
    public void testMethodType() {
        final JavaMethodType mt = JavaMethodType.of(JavaTypes.JT_VOID,
                List.of(JavaTypes.JT_INT, JavaTypes.JT_LONG, JavaTypes.JT_STRING));
        assertEquals(3, mt.parameterCount());
        // static slot count: int(1) + long(2) + string(1) = 4
        assertEquals(4, mt.parameterSlotCount(true));
        // instance slot count: this(1) + 4 = 5
        assertEquals(5, mt.parameterSlotCount(false));
    }
}
