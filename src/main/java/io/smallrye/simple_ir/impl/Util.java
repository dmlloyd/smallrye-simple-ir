package io.smallrye.simple_ir.impl;

import java.lang.classfile.Opcode;
import java.lang.classfile.TypeKind;
import java.lang.classfile.attribute.StackMapFrameInfo.ObjectVerificationTypeInfo;
import java.lang.classfile.attribute.StackMapFrameInfo.SimpleVerificationTypeInfo;
import java.lang.classfile.attribute.StackMapFrameInfo.UninitializedVerificationTypeInfo;
import java.lang.classfile.attribute.StackMapFrameInfo.VerificationTypeInfo;
import java.lang.constant.ClassDesc;
import java.lang.constant.ConstantDesc;
import java.util.Collections;
import java.util.List;
import java.util.function.Supplier;

import io.smallrye.common.constraint.Assert;
import io.smallrye.simple_ir.type.JavaType;
import io.smallrye.simple_ir.type.JavaTypes;

/// Internal utility methods for Simple IR.
public final class Util {

    private Util() {
    }

    /// {@return the canonical default [JavaType] for a given [TypeKind]}
    ///
    /// @param typeKind the computational type kind (must not be {@code null})
    public static JavaType defaultTypeFor(final TypeKind typeKind) {
        Assert.checkNotNullParam("typeKind", typeKind);
        return switch (typeKind) {
            case INT -> JavaTypes.JT_INT;
            case LONG -> JavaTypes.JT_LONG;
            case FLOAT -> JavaTypes.JT_FLOAT;
            case DOUBLE -> JavaTypes.JT_DOUBLE;
            case BOOLEAN -> JavaTypes.JT_BOOLEAN;
            case BYTE -> JavaTypes.JT_BYTE;
            case CHAR -> JavaTypes.JT_CHAR;
            case SHORT -> JavaTypes.JT_SHORT;
            case REFERENCE -> JavaTypes.JT_OBJECT;
            case VOID -> JavaTypes.JT_VOID;
        };
    }

    /// {@return a [JavaType] corresponding to the given [VerificationTypeInfo]}
    ///
    /// @param vti the verification type info (may be {@code null})
    public static JavaType fromVerificationType(final VerificationTypeInfo vti) {
        if (vti == null) {
            return JavaTypes.JT_OBJECT;
        }
        if (vti instanceof SimpleVerificationTypeInfo simple) {
            return switch (simple) {
                case INTEGER -> JavaTypes.JT_INT;
                case LONG -> JavaTypes.JT_LONG;
                case FLOAT -> JavaTypes.JT_FLOAT;
                case DOUBLE -> JavaTypes.JT_DOUBLE;
                case TOP -> JavaTypes.JT_TOP;
                case NULL -> JavaTypes.JT_NULL;
                case UNINITIALIZED_THIS -> JavaType.ofUninitializedThis(ClassDesc.of("java.lang.Object"));
            };
        } else if (vti instanceof ObjectVerificationTypeInfo obj) {
            return JavaType.of(obj.classSymbol());
        } else if (vti instanceof UninitializedVerificationTypeInfo uninit) {
            return JavaType.ofUninitialized(ClassDesc.of("java.lang.Object"), null, uninit.newTarget());
        }
        return JavaTypes.JT_OBJECT;
    }

    /// {@return the resulting [JavaType] produced by an array load opcode}
    ///
    /// @param opcode    the array load opcode (must not be {@code null})
    /// @param arrayType the Java type of the array being loaded from (may be {@code null})
    public static JavaType arrayLoadType(final Opcode opcode, final JavaType arrayType) {
        Assert.checkNotNullParam("opcode", opcode);
        if (opcode == Opcode.AALOAD && arrayType instanceof JavaType.Array arr) {
            return arr.componentType();
        }
        return switch (opcode) {
            case IALOAD -> JavaTypes.JT_INT;
            case LALOAD -> JavaTypes.JT_LONG;
            case FALOAD -> JavaTypes.JT_FLOAT;
            case DALOAD -> JavaTypes.JT_DOUBLE;
            case AALOAD -> JavaTypes.JT_OBJECT;
            case BALOAD -> JavaTypes.JT_BYTE;
            case CALOAD -> JavaTypes.JT_CHAR;
            case SALOAD -> JavaTypes.JT_SHORT;
            default -> throw new IllegalArgumentException("Invalid array load opcode: " + opcode);
        };
    }

    /// {@return the resulting [JavaType] produced by a binary operator opcode}
    ///
    /// @param opcode the binary operator opcode (must not be {@code null})
    public static JavaType binaryOpType(final Opcode opcode) {
        Assert.checkNotNullParam("opcode", opcode);
        return switch (opcode) {
            case IADD, ISUB, IMUL, IDIV, IREM, IAND, IOR, IXOR, ISHL, ISHR, IUSHR, LCMP, FCMPL, FCMPG, DCMPL, DCMPG ->
                JavaTypes.JT_INT;
            case LADD, LSUB, LMUL, LDIV, LREM, LAND, LOR, LXOR, LSHL, LSHR, LUSHR -> JavaTypes.JT_LONG;
            case FADD, FSUB, FMUL, FDIV, FREM -> JavaTypes.JT_FLOAT;
            case DADD, DSUB, DMUL, DDIV, DREM -> JavaTypes.JT_DOUBLE;
            default -> throw new IllegalArgumentException("Unsupported binary opcode: " + opcode);
        };
    }

    /// {@return the resulting [JavaType] produced by a unary operator opcode}
    ///
    /// @param opcode the unary operator opcode (must not be {@code null})
    public static JavaType unaryOpType(final Opcode opcode) {
        Assert.checkNotNullParam("opcode", opcode);
        return switch (opcode) {
            case INEG -> JavaTypes.JT_INT;
            case LNEG -> JavaTypes.JT_LONG;
            case FNEG -> JavaTypes.JT_FLOAT;
            case DNEG -> JavaTypes.JT_DOUBLE;
            default -> throw new IllegalArgumentException("Unsupported unary opcode: " + opcode);
        };
    }

    /// {@return the resulting [JavaType] produced by a constant load opcode}
    ///
    /// @param opcode the constant opcode (must not be {@code null})
    /// @param desc   the constant value descriptor (may be {@code null})
    public static JavaType constantType(final Opcode opcode, final ConstantDesc desc) {
        Assert.checkNotNullParam("opcode", opcode);
        return switch (opcode) {
            case ACONST_NULL -> JavaTypes.JT_NULL;
            case ICONST_M1, ICONST_0, ICONST_1, ICONST_2, ICONST_3, ICONST_4, ICONST_5, BIPUSH, SIPUSH ->
                JavaTypes.JT_INT;
            case LCONST_0, LCONST_1 -> JavaTypes.JT_LONG;
            case FCONST_0, FCONST_1, FCONST_2 -> JavaTypes.JT_FLOAT;
            case DCONST_0, DCONST_1 -> JavaTypes.JT_DOUBLE;
            case LDC, LDC_W, LDC2_W -> switch (desc) {
                case Integer _ -> JavaTypes.JT_INT;
                case Long _ -> JavaTypes.JT_LONG;
                case Float _ -> JavaTypes.JT_FLOAT;
                case Double _ -> JavaTypes.JT_DOUBLE;
                case String _ -> JavaTypes.JT_STRING;
                case ClassDesc _ -> JavaTypes.JT_CLASS;
                default -> JavaTypes.JT_OBJECT;
            };
            default -> throw new IllegalArgumentException("Unsupported constant opcode: " + opcode);
        };
    }

    public static int hash(int base, int next) {
        return base * 31 + next;
    }

    public static int hash(int base, int next1, int next2) {
        return hash(base, next1) * 13 + next2;
    }

    public static int hash(int base, int next1, int next2, int next3) {
        return hash(base, next1, next2) * 31 + next3;
    }

    public static boolean descEquals(ClassDesc a, ClassDesc b) {
        return a == null ? b == null : b != null && a.descriptorString().equals(b.descriptorString());
    }

    /// Gets an element at the given index in a list, or returns {@code null} if the index is out of bounds.
    ///
    /// @param <E> the element type
    /// @param list the list (must not be {@code null})
    /// @param index the element index
    /// @return the element at the index, or {@code null} if out of bounds or negative
    public static <E> E getAt(final List<E> list, final int index) {
        Assert.checkNotNullParam("list", list);
        return index >= 0 && index < list.size() ? list.get(index) : null;
    }

    /// Sets an element at the given index in a list, dynamically padding intermediate elements with {@code null} if necessary.
    ///
    /// @param <E> the element type
    /// @param list the list (must not be {@code null})
    /// @param index the target element index (must be non-negative)
    /// @param value the value to set
    public static <E> void setAt(final List<E> list, final int index, final E value) {
        Assert.checkNotNullParam("list", list);
        if (index < 0) {
            throw new IndexOutOfBoundsException("Index cannot be negative: " + index);
        }
        final int size = list.size();
        if (index < size) {
            list.set(index, value);
        } else if (index == size) {
            list.add(value);
        } else if (index == size + 1) {
            list.add(null);
            list.add(value);
        } else {
            list.addAll(Collections.nCopies(index - size + 1, null));
            list.set(index, value);
        }
    }

    /// Gets an existing non-null element at the given index in a list, or creates, stores, and returns a new one via the supplier.
    ///
    /// @param <E> the element type
    /// @param list the list (must not be {@code null})
    /// @param index the target element index (must be non-negative)
    /// @param supplier the element supplier (must not be {@code null})
    /// @return the existing or newly created element
    public static <E> E getOrCreateAt(final List<E> list, final int index, final Supplier<E> supplier) {
        Assert.checkNotNullParam("supplier", supplier);
        final E existing = getAt(list, index);
        if (existing != null) {
            return existing;
        }
        final E created = supplier.get();
        setAt(list, index, created);
        return created;
    }
}
