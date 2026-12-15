package io.smallrye.simple_ir.node;

import java.lang.classfile.Opcode;
import java.lang.classfile.TypeKind;

import io.smallrye.simple_ir.Location;
import io.smallrye.simple_ir.type.JavaType;

/// The abstract sealed base class for all bytecode instruction nodes.
public abstract sealed class InstructionNode extends Node permits
        ArrayLengthInstructionNode,
        ArrayLoadInstructionNode,
        ArrayStoreInstructionNode,
        BinaryOperatorInstructionNode,
        BranchInstructionNode,
        ConstantInstructionNode,
        ConvertInstructionNode,
        FieldInstructionNode,
        GotoInstructionNode,
        IncrementInstructionNode,
        InvokeDynamicInstructionNode,
        InvokeInstructionNode,
        LoadInstructionNode,
        MonitorInstructionNode,
        NewArrayInstructionNode,
        NewMultiArrayInstructionNode,
        NewObjectInstructionNode,
        NopInstructionNode,
        ReturnInstructionNode,
        StoreInstructionNode,
        SwitchInstructionNode,
        ThrowInstructionNode,
        TypeCheckInstructionNode,
        UnaryOperatorInstructionNode {

    /// Constructs a new instruction node with a [JavaType].
    ///
    /// @param location the location (must not be {@code null})
    /// @param type the Java type produced by this instruction (must not be {@code null})
    protected InstructionNode(final Location location, final JavaType type) {
        super(location, type);
    }

    /// Constructs a new instruction node with a [TypeKind].
    ///
    /// @param location the location (must not be {@code null})
    /// @param typeKind the type kind produced by this instruction (must not be {@code null})
    protected InstructionNode(final Location location, final TypeKind typeKind) {
        super(location, typeKind);
    }

    /// {@return the opcode of this instruction}
    public abstract Opcode opcode();

    /// {@return the size of this instruction in bytes, or -1 if variable-sized}
    public int size() {
        return opcode().sizeIfFixed();
    }

    /// Returns a copy of this instruction node with occurrences of the given input node replaced.
    /// If no inputs match {@code oldInput}, returns {@code this}.
    ///
    /// @param oldInput the input node to find and replace (must not be {@code null})
    /// @param newInput the replacement input node (must not be {@code null})
    /// @return the updated instruction node, or {@code this} if unchanged
    public abstract InstructionNode withReplacedInput(Node oldInput, Node newInput);
}
