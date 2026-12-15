package io.smallrye.simple_ir.node;

import java.lang.classfile.Opcode;
import java.lang.classfile.TypeKind;
import java.lang.constant.ClassDesc;

import io.smallrye.common.constraint.Assert;
import io.smallrye.simple_ir.Location;
import io.smallrye.simple_ir.impl.Util;
import io.smallrye.simple_ir.type.JavaType;
import io.smallrye.simple_ir.type.JavaTypes;

/// An instruction node representing single-dimensional array creation ({@code newarray} or {@code anewarray}).
public final class NewArrayInstructionNode extends InstructionNode {
    private final Opcode opcode;
    private final JavaType arrayType;
    private final Node lengthNode;

    /// Constructs an array creation node with a [JavaType].
    ///
    /// @param location the location (must not be {@code null})
    /// @param arrayType the array Java type (must not be {@code null})
    /// @param lengthNode the array length node (must not be {@code null})
    public NewArrayInstructionNode(final Location location, final JavaType arrayType, final Node lengthNode) {
        super(location, arrayType);
        Assert.checkNotNullParam("arrayType", arrayType);
        if (!(arrayType instanceof JavaType.Array arr)) {
            throw new IllegalArgumentException("arrayType must be a JavaType.Array: " + arrayType);
        }
        this.arrayType = arr;
        this.lengthNode = Assert.checkNotNullParam("lengthNode", lengthNode);
        this.opcode = arr.componentType().isPrimitive() ? Opcode.NEWARRAY : Opcode.ANEWARRAY;
    }

    /// Constructs a primitive array creation node ({@code newarray}).
    ///
    /// @param location the location (must not be {@code null})
    /// @param primitiveType the primitive element type kind (must not be {@code null})
    /// @param lengthNode the array length node (must not be {@code null})
    public NewArrayInstructionNode(final Location location, final TypeKind primitiveType, final Node lengthNode) {
        this(location, requirePrimitiveElementType(primitiveType).arrayType(), lengthNode);
    }

    private static JavaType requirePrimitiveElementType(final TypeKind primitiveType) {
        Assert.checkNotNullParam("primitiveType", primitiveType);
        if (primitiveType == TypeKind.VOID || primitiveType == TypeKind.REFERENCE) {
            throw new IllegalArgumentException("Expected a primitive array element TypeKind, got: " + primitiveType);
        }
        return Util.defaultTypeFor(primitiveType);
    }

    /// Constructs a reference array creation node ({@code anewarray}).
    ///
    /// @param location the location (must not be {@code null})
    /// @param elementClass the reference element class descriptor (must not be {@code null})
    /// @param lengthNode the array length node (must not be {@code null})
    public NewArrayInstructionNode(final Location location, final ClassDesc elementClass, final Node lengthNode) {
        this(location, JavaType.of(elementClass).arrayType(), lengthNode);
    }

    /// {@return the created array Java type}
    public JavaType arrayType() {
        return arrayType;
    }

    /// {@return the element component type}
    public JavaType componentType() {
        return arrayType instanceof JavaType.Array arr ? arr.componentType() : JavaTypes.JT_OBJECT;
    }

    /// {@return the length node}
    public Node lengthNode() {
        return lengthNode;
    }

    @Override
    public InstructionNode withReplacedInput(final Node oldInput, final Node newInput) {
        Assert.checkNotNullParam("oldInput", oldInput);
        Assert.checkNotNullParam("newInput", newInput);
        final Node newLen = replaceInput(lengthNode, oldInput, newInput);
        if (newLen != lengthNode) {
            return new NewArrayInstructionNode(location(), arrayType, newLen);
        }
        return this;
    }

    @Override
    public Opcode opcode() {
        return opcode;
    }
}
