package io.smallrye.simple_ir.node;

import java.lang.classfile.Opcode;
import java.lang.classfile.TypeKind;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

import io.smallrye.simple_ir.Location;
import io.smallrye.simple_ir.StackSlot;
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

    /// Recursively replaces occurrences of {@code oldInput} with {@code newInput} within {@code node}.
    ///
    /// @param node the candidate node (may be {@code null})
    /// @param oldInput the node to replace (must not be {@code null})
    /// @param newInput the replacement node (must not be {@code null})
    /// @return the updated node, or {@code node} if unchanged
    protected static Node replaceInput(final Node node, final Node oldInput, final Node newInput) {
        if (node == null) {
            return null;
        }
        if (node == oldInput) {
            return newInput;
        }
        return switch (node) {
            case InstructionNode inst -> inst.withReplacedInput(oldInput, newInput);
            case InitializedNode init -> init.withReplacedInput(oldInput, newInput);
            default -> node;
        };
    }

    /// Recursively replaces occurrences of {@code oldNode} with {@code newNode} in an ordered list of nodes.
    ///
    /// @param list the node list (must not be {@code null})
    /// @param oldNode the node to replace (must not be {@code null})
    /// @param newNode the replacement node (must not be {@code null})
    /// @return the updated immutable list, or {@code list} if unchanged
    protected static List<Node> replaceInList(final List<Node> list, final Node oldNode, final Node newNode) {
        List<Node> updated = null;
        for (int i = 0; i < list.size(); i++) {
            final Node orig = list.get(i);
            final Node replaced = replaceInput(orig, oldNode, newNode);
            if (replaced != orig) {
                if (updated == null) {
                    updated = new ArrayList<>(list);
                }
                updated.set(i, replaced);
            }
        }
        return updated != null ? List.copyOf(updated) : list;
    }

    /// Recursively replaces occurrences of {@code oldNode} with {@code newNode} in a stack-slot argument map.
    ///
    /// @param map the argument map (must not be {@code null})
    /// @param oldNode the node to replace (must not be {@code null})
    /// @param newNode the replacement node (must not be {@code null})
    /// @return the updated immutable map, or {@code map} if unchanged
    protected static Map<StackSlot, Node> replaceInMap(final Map<StackSlot, Node> map, final Node oldNode,
            final Node newNode) {
        if (map.isEmpty()) {
            return map;
        }
        Map<StackSlot, Node> updated = null;
        for (final Map.Entry<StackSlot, Node> entry : map.entrySet()) {
            final Node orig = entry.getValue();
            final Node replaced = replaceInput(orig, oldNode, newNode);
            if (replaced != orig) {
                if (updated == null) {
                    updated = new LinkedHashMap<>(map);
                }
                updated.put(entry.getKey(), replaced);
            }
        }
        return updated != null ? Map.copyOf(updated) : map;
    }
}
