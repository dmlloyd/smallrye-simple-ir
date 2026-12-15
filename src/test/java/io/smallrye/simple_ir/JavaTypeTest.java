package io.smallrye.simple_ir;

import static java.lang.constant.ConstantDescs.CD_Integer;
import static java.lang.constant.ConstantDescs.CD_Number;
import static org.junit.jupiter.api.Assertions.*;

import java.lang.classfile.Annotation;
import java.lang.classfile.TypeAnnotation;
import java.lang.classfile.TypeAnnotation.TargetInfo;
import java.lang.classfile.TypeAnnotation.TypePathComponent;
import java.lang.classfile.TypeKind;
import java.lang.classfile.attribute.StackMapFrameInfo.ObjectVerificationTypeInfo;
import java.lang.classfile.attribute.StackMapFrameInfo.SimpleVerificationTypeInfo;
import java.lang.classfile.attribute.StackMapFrameInfo.VerificationTypeInfo;
import java.lang.constant.ClassDesc;
import java.util.ArrayList;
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
        assertEquals(2, ((JavaType.Array) int2DArray).dimensions());
        assertEquals(JavaTypes.JT_INT.arrayType(), ((JavaType.Array) int2DArray).componentType());
        assertEquals(JavaTypes.JT_INT, ((JavaType.Array) int2DArray).elementType());
        assertEquals(JavaTypes.JT_INT.arrayType().arrayType(), int2DArray);

        // Invalid array component types must be rejected
        assertThrows(IllegalArgumentException.class, () -> JavaTypes.JT_VOID.arrayType());
        assertThrows(IllegalArgumentException.class, () -> JavaTypes.JT_TOP.arrayType());
        assertThrows(IllegalArgumentException.class, () -> JavaTypes.JT_NULL.arrayType());
        assertThrows(IllegalArgumentException.class, () -> JavaTypes.JT_VOID.arrayType(2));
        assertThrows(IllegalArgumentException.class, () -> JavaTypes.JT_INT.arrayType(0));
        assertThrows(IllegalArgumentException.class, () -> JavaTypes.JT_INT.arrayType(256));
    }

    @Test
    public void testInnerClassTypesAndSignatures() {
        final JavaType.RootClass outer = JavaType.ofClass(ClassDesc.of("com.example.Outer"))
                .withTypeArguments(TypeArgument.ofExact(JavaTypes.JT_STRING));
        final JavaType.InnerClass middle = JavaType.ofInnerClass(outer, "Middle")
                .withTypeArguments(TypeArgument.ofExact(JavaTypes.JT_OBJECT));
        final JavaType.InnerClass inner = JavaType.ofInnerClass(middle, "Inner")
                .withTypeArguments(TypeArgument.ofExtends(JavaType.ofClass(CD_Number)));

        assertEquals(ClassDesc.of("com.example", "Outer$Middle$Inner").descriptorString(),
                inner.classDesc().descriptorString());
        assertEquals("Lcom/example/Outer<Ljava/lang/String;>.Middle<Ljava/lang/Object;>.Inner<+Ljava/lang/Number;>;",
                inner.signatureString());

        final JavaType parsed = JavaType.parse(inner.signatureString());
        assertEquals(inner, parsed);
    }

    @Test
    public void testGenericSignatures() {
        final JavaType parsed = JavaType.parse("Ljava/util/Map<Ljava/lang/String;Ljava/util/List<Ljava/lang/Integer;>;>;");
        assertInstanceOf(JavaType.ClassType.class, parsed);
        final JavaType.ClassType mapType = (JavaType.ClassType) parsed;
        assertEquals(2, mapType.typeArguments().size());
        assertEquals("Map<String, List<Integer>>", mapType.toString());

        // Type variable substitution across class, wildcard, and array types
        final JavaType.TypeVariable tVar = JavaType.ofTypeVariable("T");
        final JavaType.RootClass listOfWildcard = JavaType.ofClass(ClassDesc.of("java.util.List"))
                .withTypeArguments(TypeArgument.ofExtends(tVar));
        final JavaType mapped = listOfWildcard.arrayType().mapTypeVariables(
                name -> "T".equals(name) ? JavaTypes.JT_STRING : null);
        assertEquals("List<? extends String>[]", mapped.toString());
    }

    @Test
    public void testTypeAnnotations() {
        final Annotation annA = Annotation.of(ClassDesc.of("com.example.AnnA"));
        final Annotation annB = Annotation.of(ClassDesc.of("com.example.AnnB"));
        final Annotation annC = Annotation.of(ClassDesc.of("com.example.AnnC"));
        final Annotation annD = Annotation.of(ClassDesc.of("com.example.AnnD"));
        final Annotation annE = Annotation.of(ClassDesc.of("com.example.AnnE"));

        final JavaType base = JavaTypes.JT_STRING;
        final JavaType annotated = base.withVisibleAnnotation(annA);

        assertEquals(1, annotated.visibleAnnotations().size());
        assertEquals(0, annotated.invisibleAnnotations().size());
        assertEquals(ClassDesc.of("com.example.AnnA").descriptorString(),
                annotated.visibleAnnotations().getFirst().classSymbol().descriptorString());

        // Array type annotations: @B String @A [] [] -> @A on outer array ([]), @B on element ([ARRAY, ARRAY])
        JavaType arrayType = JavaTypes.JT_STRING.arrayType(2);
        arrayType = arrayType.withTypeAnnotation(List.of(), annA, true);
        arrayType = arrayType.withTypeAnnotation(List.of(TypePathComponent.ARRAY, TypePathComponent.ARRAY), annB, false);

        final List<TypeAnnotation> arrVisible = new ArrayList<>();
        final List<TypeAnnotation> arrInvisible = new ArrayList<>();
        arrayType.collectTypeAnnotations(TargetInfo.ofField(), arrVisible, arrInvisible);
        assertEquals(1, arrVisible.size());
        assertEquals(List.of(), arrVisible.getFirst().targetPath());
        assertEquals(annA, arrVisible.getFirst().annotation());
        assertEquals(1, arrInvisible.size());
        assertEquals(List.of(TypePathComponent.ARRAY, TypePathComponent.ARRAY), arrInvisible.getFirst().targetPath());
        assertEquals(annB, arrInvisible.getFirst().annotation());

        // Wildcard type annotations: List<@A ? extends @B Number>
        JavaType listWildcard = JavaType.ofClass(ClassDesc.of("java.util.List"))
                .withTypeArguments(TypeArgument.ofExtends(JavaType.ofClass(CD_Number)));
        listWildcard = listWildcard.withTypeAnnotation(
                List.of(TypePathComponent.of(TypePathComponent.Kind.TYPE_ARGUMENT, 0)), annA, true);
        listWildcard = listWildcard.withTypeAnnotation(
                List.of(TypePathComponent.of(TypePathComponent.Kind.TYPE_ARGUMENT, 0), TypePathComponent.WILDCARD),
                annB, true);

        final List<TypeAnnotation> wildVisible = new ArrayList<>();
        listWildcard.collectTypeAnnotations(TargetInfo.ofField(), wildVisible, new ArrayList<>());
        assertEquals(2, wildVisible.size());
        assertEquals(List.of(TypePathComponent.of(TypePathComponent.Kind.TYPE_ARGUMENT, 0)),
                wildVisible.get(0).targetPath());
        assertEquals(annA, wildVisible.get(0).annotation());
        assertEquals(List.of(TypePathComponent.of(TypePathComponent.Kind.TYPE_ARGUMENT, 0), TypePathComponent.WILDCARD),
                wildVisible.get(1).targetPath());
        assertEquals(annB, wildVisible.get(1).annotation());

        // Nested inner class type annotations per JVMS 4.7.20.2 (outward-in):
        // (@A Outer<@D String>.@B Middle.@C Inner<@E Integer>)[]
        // [] -> array
        // [ARRAY] -> @A on Outer
        // [ARRAY, TYPE_ARGUMENT(0)] -> @D on String in Outer
        // [ARRAY, INNER_TYPE] -> @B on Middle
        // [ARRAY, INNER_TYPE, INNER_TYPE] -> @C on Inner
        // [ARRAY, INNER_TYPE, INNER_TYPE, TYPE_ARGUMENT(0)] -> @E on Integer in Inner
        final JavaType.RootClass outer = JavaType.ofClass(ClassDesc.of("com.example.Outer"))
                .withTypeArguments(TypeArgument.ofExact(JavaTypes.JT_STRING));
        final JavaType.InnerClass middle = JavaType.ofInnerClass(outer, "Middle");
        final JavaType.InnerClass inner = JavaType.ofInnerClass(middle, "Inner")
                .withTypeArguments(TypeArgument.ofExact(JavaType.ofClass(CD_Integer)));
        JavaType nestedArr = inner.arrayType();

        final List<TypePathComponent> pathOuter = List.of(TypePathComponent.ARRAY);
        final List<TypePathComponent> pathOuterArg = List.of(TypePathComponent.ARRAY,
                TypePathComponent.of(TypePathComponent.Kind.TYPE_ARGUMENT, 0));
        final List<TypePathComponent> pathMiddle = List.of(TypePathComponent.ARRAY, TypePathComponent.INNER_TYPE);
        final List<TypePathComponent> pathInner = List.of(TypePathComponent.ARRAY, TypePathComponent.INNER_TYPE,
                TypePathComponent.INNER_TYPE);
        final List<TypePathComponent> pathInnerArg = List.of(TypePathComponent.ARRAY, TypePathComponent.INNER_TYPE,
                TypePathComponent.INNER_TYPE, TypePathComponent.of(TypePathComponent.Kind.TYPE_ARGUMENT, 0));

        nestedArr = nestedArr.withTypeAnnotation(pathOuter, annA, true);
        nestedArr = nestedArr.withTypeAnnotation(pathOuterArg, annD, true);
        nestedArr = nestedArr.withTypeAnnotation(pathMiddle, annB, true);
        nestedArr = nestedArr.withTypeAnnotation(pathInner, annC, true);
        nestedArr = nestedArr.withTypeAnnotation(pathInnerArg, annE, true);

        final JavaType.Array resArr = assertInstanceOf(JavaType.Array.class, nestedArr);
        final JavaType.InnerClass resInner = assertInstanceOf(JavaType.InnerClass.class, resArr.componentType());
        final JavaType.InnerClass resMiddle = assertInstanceOf(JavaType.InnerClass.class, resInner.enclosing());
        final JavaType.RootClass resOuter = assertInstanceOf(JavaType.RootClass.class, resMiddle.enclosing());

        assertEquals(List.of(annA), resOuter.visibleAnnotations());
        assertEquals(List.of(annD), resOuter.typeArguments().getFirst().visibleAnnotations());
        assertEquals(List.of(annB), resMiddle.visibleAnnotations());
        assertEquals(List.of(annC), resInner.visibleAnnotations());
        assertEquals(List.of(annE), resInner.typeArguments().getFirst().visibleAnnotations());

        final List<TypeAnnotation> collected = new ArrayList<>();
        nestedArr.collectTypeAnnotations(TargetInfo.ofField(), collected, new ArrayList<>());
        assertEquals(5, collected.size());
        assertTrue(collected.stream().anyMatch(ta -> ta.annotation().equals(annA) && ta.targetPath().equals(pathOuter)));
        assertTrue(collected.stream().anyMatch(ta -> ta.annotation().equals(annD) && ta.targetPath().equals(pathOuterArg)));
        assertTrue(collected.stream().anyMatch(ta -> ta.annotation().equals(annB) && ta.targetPath().equals(pathMiddle)));
        assertTrue(collected.stream().anyMatch(ta -> ta.annotation().equals(annC) && ta.targetPath().equals(pathInner)));
        assertTrue(collected.stream().anyMatch(ta -> ta.annotation().equals(annE) && ta.targetPath().equals(pathInnerArg)));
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
