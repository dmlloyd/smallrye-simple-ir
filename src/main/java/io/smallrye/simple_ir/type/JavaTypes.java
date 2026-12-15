package io.smallrye.simple_ir.type;

import static java.lang.constant.ConstantDescs.*;

import java.lang.constant.ClassDesc;
import java.util.List;

/// Standard predefined constants for common [JavaType] instances.
public final class JavaTypes {

    private JavaTypes() {
    }

    /// The unannotated {@code int} primitive type.
    public static final JavaType.Primitive JT_INT = new JavaType.Primitive(CD_int, List.of(), List.of());

    /// The unannotated {@code long} primitive type.
    public static final JavaType.Primitive JT_LONG = new JavaType.Primitive(CD_long, List.of(), List.of());

    /// The unannotated {@code float} primitive type.
    public static final JavaType.Primitive JT_FLOAT = new JavaType.Primitive(CD_float, List.of(), List.of());

    /// The unannotated {@code double} primitive type.
    public static final JavaType.Primitive JT_DOUBLE = new JavaType.Primitive(CD_double, List.of(), List.of());

    /// The unannotated {@code boolean} primitive type.
    public static final JavaType.Primitive JT_BOOLEAN = new JavaType.Primitive(CD_boolean, List.of(), List.of());

    /// The unannotated {@code char} primitive type.
    public static final JavaType.Primitive JT_CHAR = new JavaType.Primitive(CD_char, List.of(), List.of());

    /// The unannotated {@code byte} primitive type.
    public static final JavaType.Primitive JT_BYTE = new JavaType.Primitive(CD_byte, List.of(), List.of());

    /// The unannotated {@code short} primitive type.
    public static final JavaType.Primitive JT_SHORT = new JavaType.Primitive(CD_short, List.of(), List.of());

    /// The unannotated {@code void} pseudo-primitive type.
    public static final JavaType.Primitive JT_VOID = new JavaType.Primitive(CD_void, List.of(), List.of());

    /// The unannotated raw {@link java.lang.Object} reference type.
    public static final JavaType.RootClass JT_OBJECT = new JavaType.RootClass(CD_Object, List.of(), List.of(), List.of());

    /// The unannotated raw {@link java.lang.String} reference type.
    public static final JavaType.RootClass JT_STRING = new JavaType.RootClass(CD_String, List.of(), List.of(), List.of());

    /// The unannotated raw {@link java.lang.Class} reference type.
    public static final JavaType.RootClass JT_CLASS = new JavaType.RootClass(CD_Class, List.of(), List.of(), List.of());

    /// The unannotated raw {@link java.lang.Throwable} reference type.
    public static final JavaType.RootClass JT_THROWABLE = new JavaType.RootClass(CD_Throwable, List.of(), List.of(), List.of());

    /// The unannotated raw {@link java.lang.Exception} reference type.
    public static final JavaType.RootClass JT_EXCEPTION = new JavaType.RootClass(CD_Exception, List.of(), List.of(), List.of());

    /// The unannotated raw {@link java.lang.RuntimeException} reference type.
    public static final JavaType.RootClass JT_RUNTIME_EXCEPTION = new JavaType.RootClass(
            ClassDesc.of("java.lang.RuntimeException"), List.of(), List.of(), List.of());

    /// The verifier {@code null} reference type.
    public static final JavaType.Null JT_NULL = new JavaType.Null();

    /// The verifier {@code top} type.
    public static final JavaType.Top JT_TOP = new JavaType.Top();
}
