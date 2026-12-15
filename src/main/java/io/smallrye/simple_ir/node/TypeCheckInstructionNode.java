package io.smallrye.simple_ir.node;

import java.lang.classfile.Opcode;
import java.lang.constant.ClassDesc;

import io.smallrye.common.constraint.Assert;
import io.smallrye.simple_ir.Location;
import io.smallrye.simple_ir.type.JavaType;
import io.smallrye.simple_ir.type.JavaTypes;

/// An instruction node representing a type check operation ({@code instanceof} or {@code checkcast}).
public final class TypeCheckInstructionNode extends InstructionNode {
    private final Opcode opcode;
    private final JavaType targetType;
    private final Node targetNode;

    /// Constructs a type check instruction node with a [JavaType].
    ///
    /// @param location the location (must not be {@code null})
    /// @param opcode the type check opcode (must not be {@code null})
    /// @param targetType the target Java type (must not be {@code null})
    /// @param targetNode the object node being checked or cast (must not be {@code null})
    public TypeCheckInstructionNode(final Location location, final Opcode opcode,
            final JavaType targetType, final Node targetNode) {
        super(location, Assert.checkNotNullParam("opcode", opcode) == Opcode.INSTANCEOF ? JavaTypes.JT_INT : targetType);
        if (opcode != Opcode.INSTANCEOF && opcode != Opcode.CHECKCAST) {
            throw new IllegalArgumentException("Unsupported type check opcode: " + opcode);
        }
        Assert.checkNotNullParam("targetType", targetType);
        if (!targetType.isReference() || targetType.isNull() || targetType.isUninitialized()
                || targetType.isUninitializedThis()) {
            throw new IllegalArgumentException("Type check target must be a reference class/array type: " + targetType);
        }
        this.opcode = opcode;
        this.targetType = targetType;
        this.targetNode = Assert.checkNotNullParam("targetNode", targetNode);
    }

    /// Constructs a type check instruction node with a [ClassDesc].
    ///
    /// @param location the location (must not be {@code null})
    /// @param opcode the type check opcode (must not be {@code null})
    /// @param targetClass the target class descriptor (must not be {@code null})
    /// @param targetNode the object node being checked or cast (must not be {@code null})
    public TypeCheckInstructionNode(final Location location, final Opcode opcode,
            final ClassDesc targetClass, final Node targetNode) {
        this(location, opcode, JavaType.of(targetClass), targetNode);
    }

    /// {@return the target Java type being checked or cast}
    public JavaType targetType() {
        return targetType;
    }

    /// {@return the target class descriptor being checked or cast}
    public ClassDesc targetClass() {
        return targetType.classDesc();
    }

    /// {@return the object node being checked or cast}
    public Node targetNode() {
        return targetNode;
    }

    /// {@return {@code true} if this is an {@code instanceof} check, or {@code false} if it is a {@code checkcast}}
    public boolean isInstanceOf() {
        return opcode == Opcode.INSTANCEOF;
    }

    /// {@return {@code true} if this is a {@code checkcast} operation, or {@code false} if it is an {@code instanceof} check}
    public boolean isCheckCast() {
        return opcode == Opcode.CHECKCAST;
    }

    @Override
    public InstructionNode withReplacedInput(final Node oldInput, final Node newInput) {
        Assert.checkNotNullParam("oldInput", oldInput);
        Assert.checkNotNullParam("newInput", newInput);
        final Node newTarget = replaceInput(targetNode, oldInput, newInput);
        if (newTarget != targetNode) {
            return new TypeCheckInstructionNode(location(), opcode, targetType, newTarget);
        }
        return this;
    }

    @Override
    public Opcode opcode() {
        return opcode;
    }
}
