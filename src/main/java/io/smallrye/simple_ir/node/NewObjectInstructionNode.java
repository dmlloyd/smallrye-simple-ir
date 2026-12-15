package io.smallrye.simple_ir.node;

import java.lang.classfile.Opcode;
import java.lang.constant.ClassDesc;

import io.smallrye.common.constraint.Assert;
import io.smallrye.simple_ir.Location;
import io.smallrye.simple_ir.type.JavaType;

/// An instruction node representing object instantiation ({@code new}).
public final class NewObjectInstructionNode extends InstructionNode {
    private final JavaType objectType;

    /// Constructs a new object instruction node with a [JavaType].
    ///
    /// @param location the location (must not be {@code null})
    /// @param objectType the type of the object to instantiate (must not be {@code null})
    public NewObjectInstructionNode(final Location location, final JavaType objectType) {
        super(location, objectType);
        Assert.checkNotNullParam("objectType", objectType);
        if (!objectType.isClass() && !objectType.isUninitialized()) {
            throw new IllegalArgumentException("NewObject target must be a class or uninitialized type: " + objectType);
        }
        this.objectType = objectType;
    }

    /// Constructs a new object instruction node with a [ClassDesc].
    ///
    /// @param location the location (must not be {@code null})
    /// @param classDesc the descriptor of the class to instantiate (must not be {@code null})
    public NewObjectInstructionNode(final Location location, final ClassDesc classDesc) {
        this(location, JavaType.of(classDesc));
    }

    /// {@return the Java type of the instantiated object}
    public JavaType objectType() {
        return objectType;
    }

    /// {@return the class descriptor of the instantiated type}
    public ClassDesc classDesc() {
        return objectType.classDesc();
    }

    @Override
    public InstructionNode withReplacedInput(final Node oldInput, final Node newInput) {
        return this;
    }

    @Override
    public Opcode opcode() {
        return Opcode.NEW;
    }
}
