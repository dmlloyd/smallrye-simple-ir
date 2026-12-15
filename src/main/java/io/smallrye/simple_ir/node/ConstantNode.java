package io.smallrye.simple_ir.node;

import java.lang.classfile.TypeKind;
import java.lang.constant.ClassDesc;

import io.smallrye.common.constraint.Assert;
import io.smallrye.simple_ir.Location;
import io.smallrye.simple_ir.type.JavaType;
import io.smallrye.simple_ir.type.JavaTypes;

/// A node representing a constant value.
public final class ConstantNode extends Node {

    /// The {@code null} constant node.
    public static final ConstantNode NULL = new ConstantNode(Location.NONE, JavaTypes.JT_NULL, null);

    /// The integer 0 constant node.
    public static final ConstantNode ZERO = new ConstantNode(Location.NONE, JavaTypes.JT_INT, Integer.valueOf(0));

    /// The integer 1 constant node.
    public static final ConstantNode ONE = new ConstantNode(Location.NONE, JavaTypes.JT_INT, Integer.valueOf(1));

    /// The boolean {@code true} constant node.
    public static final ConstantNode TRUE = ONE;

    /// The boolean {@code false} constant node.
    public static final ConstantNode FALSE = ZERO;

    private final Object value;

    /// Constructs a constant node with a [JavaType].
    ///
    /// @param location the location (must not be {@code null})
    /// @param type the Java type of this constant (must not be {@code null})
    /// @param value the constant value (may be {@code null})
    public ConstantNode(final Location location, final JavaType type, final Object value) {
        super(location, type);
        this.value = value;
    }

    /// Constructs a constant node with a [TypeKind].
    ///
    /// @param location the location (must not be {@code null})
    /// @param typeKind the type kind of this constant (must not be {@code null})
    /// @param value the constant value (may be {@code null})
    public ConstantNode(final Location location, final TypeKind typeKind, final Object value) {
        super(location, typeKind);
        this.value = value;
    }

    /// {@return the constant value, or {@code null} if representing the {@code null} reference}
    public Object value() {
        return value;
    }

    /// {@return the constant value as an integer}
    /// @throws ClassCastException if the value is not an [Integer]
    public int intValue() {
        return ((Integer) value).intValue();
    }

    /// {@return the constant value as a long}
    /// @throws ClassCastException if the value is not a [Long]
    public long longValue() {
        return ((Long) value).longValue();
    }

    /// {@return the constant value as a float}
    /// @throws ClassCastException if the value is not a [Float]
    public float floatValue() {
        return ((Float) value).floatValue();
    }

    /// {@return the constant value as a double}
    /// @throws ClassCastException if the value is not a [Double]
    public double doubleValue() {
        return ((Double) value).doubleValue();
    }

    /// {@return the constant value as a string}
    /// @throws ClassCastException if the value is not a [String]
    public String stringValue() {
        return (String) value;
    }

    /// {@return the constant value as a [ClassDesc]}
    /// @throws ClassCastException if the value is not a [ClassDesc]
    public ClassDesc classDescValue() {
        return (ClassDesc) value;
    }

    /// Obtains an integer constant node.
    ///
    /// @param value the integer value
    /// @return the constant node
    public static ConstantNode of(final int value) {
        if (value == 0) {
            return ZERO;
        }
        if (value == 1) {
            return ONE;
        }
        return new ConstantNode(Location.NONE, JavaTypes.JT_INT, Integer.valueOf(value));
    }

    /// Obtains a boolean constant node.
    ///
    /// @param value the boolean value
    /// @return the constant node
    public static ConstantNode of(final boolean value) {
        return value ? TRUE : FALSE;
    }

    /// Obtains a long constant node.
    ///
    /// @param value the long value
    /// @return the constant node
    public static ConstantNode of(final long value) {
        return new ConstantNode(Location.NONE, JavaTypes.JT_LONG, Long.valueOf(value));
    }

    /// Obtains a float constant node.
    ///
    /// @param value the float value
    /// @return the constant node
    public static ConstantNode of(final float value) {
        return new ConstantNode(Location.NONE, JavaTypes.JT_FLOAT, Float.valueOf(value));
    }

    /// Obtains a double constant node.
    ///
    /// @param value the double value
    /// @return the constant node
    public static ConstantNode of(final double value) {
        return new ConstantNode(Location.NONE, JavaTypes.JT_DOUBLE, Double.valueOf(value));
    }

    /// Obtains a string constant node.
    ///
    /// @param value the string value (must not be {@code null})
    /// @return the constant node
    public static ConstantNode of(final String value) {
        Assert.checkNotNullParam("value", value);
        return new ConstantNode(Location.NONE, JavaTypes.JT_STRING, value);
    }

    /// Obtains a class constant node.
    ///
    /// @param classDesc the class descriptor (must not be {@code null})
    /// @return the constant node
    public static ConstantNode of(final ClassDesc classDesc) {
        Assert.checkNotNullParam("classDesc", classDesc);
        return new ConstantNode(Location.NONE, JavaTypes.JT_CLASS, classDesc);
    }

    /// Obtains a {@code null} constant node.
    ///
    /// @return the {@code null} constant node
    public static ConstantNode nullConstant() {
        return NULL;
    }
}
