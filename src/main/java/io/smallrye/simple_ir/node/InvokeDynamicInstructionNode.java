package io.smallrye.simple_ir.node;

import java.lang.classfile.Opcode;
import java.lang.constant.ConstantDesc;
import java.lang.constant.DirectMethodHandleDesc;
import java.lang.constant.MethodTypeDesc;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;

import io.smallrye.common.constraint.Assert;
import io.smallrye.simple_ir.Location;
import io.smallrye.simple_ir.type.JavaMethodType;

/// An instruction node representing a dynamically-computed call site ({@code invokedynamic}).
public final class InvokeDynamicInstructionNode extends InstructionNode {
    private final String name;
    private final JavaMethodType methodType;
    private final DirectMethodHandleDesc bootstrapMethod;
    private final List<ConstantDesc> bootstrapArgs;
    private final List<Node> arguments;

    /// Constructs an invokedynamic instruction node with a [JavaMethodType].
    ///
    /// @param location the location (must not be {@code null})
    /// @param name the invocation name (must not be {@code null})
    /// @param methodType the invocation method type (must not be {@code null})
    /// @param bootstrapMethod the bootstrap method handle (must not be {@code null})
    /// @param bootstrapArgs the bootstrap arguments (must not be {@code null})
    /// @param arguments the call site argument nodes (must not be {@code null})
    public InvokeDynamicInstructionNode(final Location location, final String name,
            final JavaMethodType methodType, final DirectMethodHandleDesc bootstrapMethod,
            final List<ConstantDesc> bootstrapArgs, final List<Node> arguments) {
        super(location, Assert.checkNotNullParam("methodType", methodType).returnType());
        this.name = Assert.checkNotNullParam("name", name);
        this.methodType = methodType;
        this.bootstrapMethod = Assert.checkNotNullParam("bootstrapMethod", bootstrapMethod);
        this.bootstrapArgs = List.copyOf(Assert.checkNotNullParam("bootstrapArgs", bootstrapArgs));
        this.arguments = List.copyOf(Assert.checkNotNullParam("arguments", arguments));
        if (this.arguments.size() != methodType.parameterCount()) {
            throw new IllegalArgumentException(
                    "Expected " + methodType.parameterCount() + " arguments, got " + this.arguments.size());
        }
    }

    /// Constructs an invokedynamic instruction node with a [MethodTypeDesc].
    ///
    /// @param location the location (must not be {@code null})
    /// @param name the invocation name (must not be {@code null})
    /// @param methodType the invocation method type descriptor (must not be {@code null})
    /// @param bootstrapMethod the bootstrap method handle (must not be {@code null})
    /// @param bootstrapArgs the bootstrap arguments (must not be {@code null})
    /// @param arguments the call site argument nodes (must not be {@code null})
    public InvokeDynamicInstructionNode(final Location location, final String name,
            final MethodTypeDesc methodType, final DirectMethodHandleDesc bootstrapMethod,
            final List<ConstantDesc> bootstrapArgs, final List<Node> arguments) {
        this(location, name, JavaMethodType.of(methodType), bootstrapMethod, bootstrapArgs, arguments);
    }

    /// {@return the invocation name}
    public String name() {
        return name;
    }

    /// {@return the invocation method type}
    public JavaMethodType methodType() {
        return methodType;
    }

    /// {@return the bootstrap method handle}
    public DirectMethodHandleDesc bootstrapMethod() {
        return bootstrapMethod;
    }

    /// {@return the immutable list of bootstrap constant arguments}
    public List<ConstantDesc> bootstrapArgs() {
        return bootstrapArgs;
    }

    /// {@return the immutable list of call site argument nodes}
    public List<Node> arguments() {
        return arguments;
    }

    @Override
    public InstructionNode withReplacedInput(final Node oldInput, final Node newInput) {
        Assert.checkNotNullParam("oldInput", oldInput);
        Assert.checkNotNullParam("newInput", newInput);
        final List<Node> newArgs = replaceInList(arguments, oldInput, newInput);
        if (newArgs != arguments) {
            return new InvokeDynamicInstructionNode(location(), name, methodType, bootstrapMethod, bootstrapArgs, newArgs);
        }
        return this;
    }

    @Override
    public Opcode opcode() {
        return Opcode.INVOKEDYNAMIC;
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
