package io.smallrye.simple_ir.node;

import java.lang.classfile.Opcode;
import java.lang.constant.ClassDesc;
import java.lang.constant.MethodTypeDesc;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;

import io.smallrye.common.constraint.Assert;
import io.smallrye.simple_ir.Location;
import io.smallrye.simple_ir.type.JavaMethodType;

/// An instruction node representing a method invocation (e.g. {@code invokevirtual}, {@code invokestatic}, {@code invokespecial}, {@code invokeinterface}).
public final class InvokeInstructionNode extends InstructionNode {
    private final Opcode opcode;
    private final ClassDesc owner;
    private final String name;
    private final JavaMethodType methodType;
    private final boolean isInterface;
    private final Node receiverNode;
    private final List<Node> arguments;

    /// Constructs an invoke instruction node with a [JavaMethodType].
    ///
    /// @param location the location (must not be {@code null})
    /// @param opcode the invocation opcode (must not be {@code null})
    /// @param owner the declaring class descriptor (must not be {@code null})
    /// @param name the method name (must not be {@code null})
    /// @param methodType the method type (must not be {@code null})
    /// @param isInterface {@code true} if the declaring type is an interface
    /// @param receiverNode the target instance receiver node (must not be {@code null} for instance invocations; {@code null} for static invocations)
    /// @param arguments the argument nodes (must not be {@code null})
    public InvokeInstructionNode(final Location location, final Opcode opcode,
            final ClassDesc owner, final String name, final JavaMethodType methodType, final boolean isInterface,
            final Node receiverNode, final List<Node> arguments) {
        super(location, Assert.checkNotNullParam("methodType", methodType).returnType());
        this.opcode = Assert.checkNotNullParam("opcode", opcode);
        switch (opcode) {
            case INVOKESTATIC -> {
                if (receiverNode != null) {
                    throw new IllegalArgumentException("INVOKESTATIC must have null receiverNode");
                }
            }
            case INVOKEVIRTUAL, INVOKESPECIAL, INVOKEINTERFACE -> {
                if (receiverNode == null) {
                    throw new IllegalArgumentException(opcode + " requires non-null receiverNode");
                }
            }
            default -> throw new IllegalArgumentException("Unsupported invoke opcode: " + opcode);
        }
        this.owner = Assert.checkNotNullParam("owner", owner);
        this.name = Assert.checkNotNullParam("name", name);
        this.methodType = methodType;
        this.isInterface = isInterface;
        this.receiverNode = receiverNode;
        this.arguments = List.copyOf(Assert.checkNotNullParam("arguments", arguments));
        if (this.arguments.size() != methodType.parameterCount()) {
            throw new IllegalArgumentException(
                    "Expected " + methodType.parameterCount() + " arguments, got " + this.arguments.size());
        }
    }

    /// Constructs an invoke instruction node with a [MethodTypeDesc].
    ///
    /// @param location the location (must not be {@code null})
    /// @param opcode the invocation opcode (must not be {@code null})
    /// @param owner the declaring class descriptor (must not be {@code null})
    /// @param name the method name (must not be {@code null})
    /// @param methodType the method type descriptor (must not be {@code null})
    /// @param isInterface {@code true} if the declaring type is an interface
    /// @param receiverNode the target instance receiver node (must not be {@code null} for instance invocations; {@code null} for static invocations)
    /// @param arguments the argument nodes (must not be {@code null})
    public InvokeInstructionNode(final Location location, final Opcode opcode,
            final ClassDesc owner, final String name, final MethodTypeDesc methodType, final boolean isInterface,
            final Node receiverNode, final List<Node> arguments) {
        this(location, opcode, owner, name, JavaMethodType.of(methodType), isInterface, receiverNode, arguments);
    }

    /// {@return the invocation opcode}
    @Override
    public Opcode opcode() {
        return opcode;
    }

    /// {@return the declaring class descriptor of the target method}
    public ClassDesc owner() {
        return owner;
    }

    /// {@return the name of the target method}
    public String name() {
        return name;
    }

    /// {@return the method type}
    public JavaMethodType methodType() {
        return methodType;
    }

    /// {@return {@code true} if the target method is declared on an interface}
    public boolean isInterface() {
        return isInterface;
    }

    /// {@return the receiver node for instance invocations, or {@code null} for static invocations}
    public Node receiverNode() {
        return receiverNode;
    }

    /// {@return the immutable list of argument nodes}
    public List<Node> arguments() {
        return arguments;
    }

    /// {@return {@code true} if this is a static invocation, or {@code false} if it is an instance invocation}
    public boolean isStatic() {
        return opcode == Opcode.INVOKESTATIC;
    }

    @Override
    public InstructionNode withReplacedInput(final Node oldInput, final Node newInput) {
        Assert.checkNotNullParam("oldInput", oldInput);
        Assert.checkNotNullParam("newInput", newInput);
        final Node newRec = receiverNode == oldInput ? newInput : receiverNode;
        final List<Node> newArgs = replaceInList(arguments, oldInput, newInput);
        if (newRec != receiverNode || newArgs != arguments) {
            return new InvokeInstructionNode(location(), opcode, owner, name, methodType, isInterface, newRec, newArgs);
        }
        return this;
    }

    private static List<Node> replaceInList(final List<Node> list, final Node oldNode, final Node newNode) {
        if (!list.contains(oldNode)) {
            return list;
        }
        final List<Node> updated = new ArrayList<>(list);
        Collections.replaceAll(updated, oldNode, newNode);
        return List.copyOf(updated);
    }
}
