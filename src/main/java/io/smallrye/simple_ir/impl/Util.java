package io.smallrye.simple_ir.impl;

import java.lang.classfile.Opcode;
import java.lang.classfile.TypeKind;
import java.lang.classfile.attribute.StackMapFrameInfo.ObjectVerificationTypeInfo;
import java.lang.classfile.attribute.StackMapFrameInfo.SimpleVerificationTypeInfo;
import java.lang.classfile.attribute.StackMapFrameInfo.UninitializedVerificationTypeInfo;
import java.lang.classfile.attribute.StackMapFrameInfo.VerificationTypeInfo;
import java.lang.constant.ClassDesc;
import java.lang.constant.ConstantDesc;
import java.lang.constant.ConstantDescs;
import java.lang.constant.DynamicConstantDesc;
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
    /// @param desc   the constant value descriptor (may be {@code null} for {@code aconst_null})
    /// @throws IllegalArgumentException if {@code opcode} is unsupported or {@code desc} is incompatible with {@code opcode}
    public static JavaType constantType(final Opcode opcode, final ConstantDesc desc) {
        Assert.checkNotNullParam("opcode", opcode);
        return switch (opcode) {
            case ACONST_NULL -> {
                if (desc != null && !ConstantDescs.NULL.equals(desc)) {
                    throw new IllegalArgumentException("ACONST_NULL must have null constantValue, got: " + desc);
                }
                yield JavaTypes.JT_NULL;
            }
            case ICONST_M1 -> checkIntConstant(opcode, desc, -1, -1);
            case ICONST_0 -> checkIntConstant(opcode, desc, 0, 0);
            case ICONST_1 -> checkIntConstant(opcode, desc, 1, 1);
            case ICONST_2 -> checkIntConstant(opcode, desc, 2, 2);
            case ICONST_3 -> checkIntConstant(opcode, desc, 3, 3);
            case ICONST_4 -> checkIntConstant(opcode, desc, 4, 4);
            case ICONST_5 -> checkIntConstant(opcode, desc, 5, 5);
            case BIPUSH -> checkIntConstant(opcode, desc, Byte.MIN_VALUE, Byte.MAX_VALUE);
            case SIPUSH -> checkIntConstant(opcode, desc, Short.MIN_VALUE, Short.MAX_VALUE);
            case LCONST_0 -> checkLongConstant(opcode, desc, 0L);
            case LCONST_1 -> checkLongConstant(opcode, desc, 1L);
            case FCONST_0 -> checkFloatConstant(opcode, desc, 0.0f);
            case FCONST_1 -> checkFloatConstant(opcode, desc, 1.0f);
            case FCONST_2 -> checkFloatConstant(opcode, desc, 2.0f);
            case DCONST_0 -> checkDoubleConstant(opcode, desc, 0.0d);
            case DCONST_1 -> checkDoubleConstant(opcode, desc, 1.0d);
            case LDC, LDC_W, LDC2_W -> {
                if (desc == null) {
                    throw new IllegalArgumentException("Constant value cannot be null for opcode: " + opcode);
                }
                yield switch (desc) {
                    case Integer _ -> JavaTypes.JT_INT;
                    case Long _ -> JavaTypes.JT_LONG;
                    case Float _ -> JavaTypes.JT_FLOAT;
                    case Double _ -> JavaTypes.JT_DOUBLE;
                    case String _ -> JavaTypes.JT_STRING;
                    case ClassDesc _ -> JavaTypes.JT_CLASS;
                    case DynamicConstantDesc<?> dcd -> JavaType.of(dcd.constantType());
                    default -> JavaTypes.JT_OBJECT;
                };
            }
            default -> throw new IllegalArgumentException("Unsupported constant opcode: " + opcode);
        };
    }

    private static JavaType checkIntConstant(final Opcode opcode, final ConstantDesc desc, final int min, final int max) {
        if (!(desc instanceof Integer i) || i.intValue() < min || i.intValue() > max) {
            throw new IllegalArgumentException("Invalid constant value for " + opcode + ": " + desc);
        }
        return JavaTypes.JT_INT;
    }

    private static JavaType checkLongConstant(final Opcode opcode, final ConstantDesc desc, final long expected) {
        if (!(desc instanceof Long l) || l.longValue() != expected) {
            throw new IllegalArgumentException("Invalid constant value for " + opcode + ": " + desc);
        }
        return JavaTypes.JT_LONG;
    }

    private static JavaType checkFloatConstant(final Opcode opcode, final ConstantDesc desc, final float expected) {
        if (!(desc instanceof Float f) || Float.floatToRawIntBits(f.floatValue()) != Float.floatToRawIntBits(expected)) {
            throw new IllegalArgumentException("Invalid constant value for " + opcode + ": " + desc);
        }
        return JavaTypes.JT_FLOAT;
    }

    private static JavaType checkDoubleConstant(final Opcode opcode, final ConstantDesc desc, final double expected) {
        if (!(desc instanceof Double d)
                || Double.doubleToRawLongBits(d.doubleValue()) != Double.doubleToRawLongBits(expected)) {
            throw new IllegalArgumentException("Invalid constant value for " + opcode + ": " + desc);
        }
        return JavaTypes.JT_DOUBLE;
    }

    /// Validates that a [TypeKind] is compatible with a [VerificationTypeInfo].
    ///
    /// @param typeKind the declared type kind (must not be {@code null})
    /// @param verificationType the verification type info (must not be {@code null})
    /// @return the Java type derived from {@code verificationType}
    /// @throws IllegalArgumentException if {@code typeKind} is incompatible with {@code verificationType}
    public static JavaType fromVerificationType(final TypeKind typeKind, final VerificationTypeInfo verificationType) {
        Assert.checkNotNullParam("typeKind", typeKind);
        Assert.checkNotNullParam("verificationType", verificationType);
        final JavaType vtiType = fromVerificationType(verificationType);
        if (!vtiType.isTop() && vtiType.typeKind().asLoadable() != typeKind.asLoadable()) {
            throw new IllegalArgumentException(
                    "TypeKind " + typeKind + " is incompatible with verification type " + verificationType);
        }
        return vtiType;
    }

    /// {@return the computational loadable [TypeKind] for a local load opcode}
    ///
    /// @param opcode the load opcode (must not be {@code null})
    /// @throws IllegalArgumentException if {@code opcode} is not a local variable load opcode
    public static TypeKind loadOpcodeTypeKind(final Opcode opcode) {
        Assert.checkNotNullParam("opcode", opcode);
        return switch (opcode) {
            case ILOAD, ILOAD_0, ILOAD_1, ILOAD_2, ILOAD_3, ILOAD_W -> TypeKind.INT;
            case LLOAD, LLOAD_0, LLOAD_1, LLOAD_2, LLOAD_3, LLOAD_W -> TypeKind.LONG;
            case FLOAD, FLOAD_0, FLOAD_1, FLOAD_2, FLOAD_3, FLOAD_W -> TypeKind.FLOAT;
            case DLOAD, DLOAD_0, DLOAD_1, DLOAD_2, DLOAD_3, DLOAD_W -> TypeKind.DOUBLE;
            case ALOAD, ALOAD_0, ALOAD_1, ALOAD_2, ALOAD_3, ALOAD_W -> TypeKind.REFERENCE;
            default -> throw new IllegalArgumentException("Unsupported load opcode: " + opcode);
        };
    }

    /// {@return the computational loadable [TypeKind] for a local store opcode}
    ///
    /// @param opcode the store opcode (must not be {@code null})
    /// @throws IllegalArgumentException if {@code opcode} is not a local variable store opcode
    public static TypeKind storeOpcodeTypeKind(final Opcode opcode) {
        Assert.checkNotNullParam("opcode", opcode);
        return switch (opcode) {
            case ISTORE, ISTORE_0, ISTORE_1, ISTORE_2, ISTORE_3, ISTORE_W -> TypeKind.INT;
            case LSTORE, LSTORE_0, LSTORE_1, LSTORE_2, LSTORE_3, LSTORE_W -> TypeKind.LONG;
            case FSTORE, FSTORE_0, FSTORE_1, FSTORE_2, FSTORE_3, FSTORE_W -> TypeKind.FLOAT;
            case DSTORE, DSTORE_0, DSTORE_1, DSTORE_2, DSTORE_3, DSTORE_W -> TypeKind.DOUBLE;
            case ASTORE, ASTORE_0, ASTORE_1, ASTORE_2, ASTORE_3, ASTORE_W -> TypeKind.REFERENCE;
            default -> throw new IllegalArgumentException("Unsupported store opcode: " + opcode);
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
