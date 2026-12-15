package io.smallrye.simple_ir.node;

import java.lang.classfile.Opcode;
import java.lang.constant.ClassDesc;

import io.smallrye.common.constraint.Assert;
import io.smallrye.simple_ir.Location;
import io.smallrye.simple_ir.type.JavaType;
import io.smallrye.simple_ir.type.JavaTypes;

/// An instruction node representing a field access operation (e.g. {@code getfield}, {@code putfield}, {@code getstatic}, {@code putstatic}).
public final class FieldInstructionNode extends InstructionNode {
    private final Opcode opcode;
    private final ClassDesc owner;
    private final String name;
    private final JavaType fieldType;
    private final Node receiverNode;
    private final Node valueNode;

    /// Constructs a field instruction node with a [JavaType].
    ///
    /// @param location the location (must not be {@code null})
    /// @param opcode the field opcode (must not be {@code null})
    /// @param owner the declaring class descriptor (must not be {@code null})
    /// @param name the field name (must not be {@code null})
    /// @param fieldType the field type (must not be {@code null})
    /// @param receiverNode the target instance node (must not be {@code null} for instance fields; {@code null} for static fields)
    /// @param valueNode the value node to write (must not be {@code null} for put operations; {@code null} for get operations)
    public FieldInstructionNode(final Location location, final Opcode opcode,
            final ClassDesc owner, final String name, final JavaType fieldType, final Node receiverNode,
            final Node valueNode) {
        super(location, isGet(Assert.checkNotNullParam("opcode", opcode)) ? fieldType : JavaTypes.JT_VOID);
        switch (opcode) {
            case GETSTATIC -> {
                if (receiverNode != null || valueNode != null) {
                    throw new IllegalArgumentException("GETSTATIC requires null receiverNode and valueNode");
                }
            }
            case PUTSTATIC -> {
                if (receiverNode != null || valueNode == null) {
                    throw new IllegalArgumentException("PUTSTATIC requires null receiverNode and non-null valueNode");
                }
            }
            case GETFIELD -> {
                if (receiverNode == null || valueNode != null) {
                    throw new IllegalArgumentException("GETFIELD requires non-null receiverNode and null valueNode");
                }
            }
            case PUTFIELD -> {
                if (receiverNode == null || valueNode == null) {
                    throw new IllegalArgumentException("PUTFIELD requires non-null receiverNode and non-null valueNode");
                }
            }
            default -> throw new IllegalArgumentException("Unsupported field opcode: " + opcode);
        }
        this.opcode = opcode;
        this.owner = Assert.checkNotNullParam("owner", owner);
        this.name = Assert.checkNotNullParam("name", name);
        this.fieldType = Assert.checkNotNullParam("fieldType", fieldType);
        this.receiverNode = receiverNode;
        this.valueNode = valueNode;
    }

    /// Constructs a field instruction node with a [ClassDesc].
    ///
    /// @param location the location (must not be {@code null})
    /// @param opcode the field opcode (must not be {@code null})
    /// @param owner the declaring class descriptor (must not be {@code null})
    /// @param name the field name (must not be {@code null})
    /// @param fieldType the field type descriptor (must not be {@code null})
    /// @param receiverNode the target instance node (must not be {@code null} for instance fields; {@code null} for static fields)
    /// @param valueNode the value node to write (must not be {@code null} for put operations; {@code null} for get operations)
    public FieldInstructionNode(final Location location, final Opcode opcode,
            final ClassDesc owner, final String name, final ClassDesc fieldType, final Node receiverNode,
            final Node valueNode) {
        this(location, opcode, owner, name, JavaType.of(fieldType), receiverNode, valueNode);
    }

    /// {@return the declaring class descriptor of the field}
    public ClassDesc owner() {
        return owner;
    }

    /// {@return the field name}
    public String name() {
        return name;
    }

    /// {@return the field type}
    public JavaType fieldType() {
        return fieldType;
    }

    /// {@return the receiver node for instance field access, or {@code null} for static field access}
    public Node receiverNode() {
        return receiverNode;
    }

    /// {@return the value node for field store operations, or {@code null} for field load operations}
    public Node valueNode() {
        return valueNode;
    }

    /// {@return {@code true} if this is a field get operation ({@code getfield} or {@code getstatic})}
    public boolean isGet() {
        return isGet(opcode);
    }

    /// {@return {@code true} if this is a field put operation ({@code putfield} or {@code putstatic})}
    public boolean isPut() {
        return !isGet(opcode);
    }

    /// {@return {@code true} if this is a static field operation, or {@code false} if it is an instance field operation}
    public boolean isStatic() {
        return opcode == Opcode.GETSTATIC || opcode == Opcode.PUTSTATIC;
    }

    @Override
    public InstructionNode withReplacedInput(final Node oldInput, final Node newInput) {
        Assert.checkNotNullParam("oldInput", oldInput);
        Assert.checkNotNullParam("newInput", newInput);
        final Node newRec = receiverNode == oldInput ? newInput : receiverNode;
        final Node newVal = valueNode == oldInput ? newInput : valueNode;
        if (newRec != receiverNode || newVal != valueNode) {
            return new FieldInstructionNode(location(), opcode, owner, name, fieldType, newRec, newVal);
        }
        return this;
    }

    @Override
    public Opcode opcode() {
        return opcode;
    }

    private static boolean isGet(final Opcode opcode) {
        return opcode == Opcode.GETFIELD || opcode == Opcode.GETSTATIC;
    }
}
