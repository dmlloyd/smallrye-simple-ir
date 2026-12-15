package io.smallrye.simple_ir.node;

import java.lang.classfile.Opcode;
import java.lang.constant.ClassDesc;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;

import io.smallrye.common.constraint.Assert;
import io.smallrye.simple_ir.Location;
import io.smallrye.simple_ir.type.JavaType;

/// An instruction node representing multidimensional array creation ({@code multianewarray}).
public final class NewMultiArrayInstructionNode extends InstructionNode {
    private final ClassDesc arrayDesc;
    private final int dimensions;
    private final List<Node> dimensionNodes;

    /// Constructs a multidimensional array creation node.
    ///
    /// @param location the location (must not be {@code null})
    /// @param arrayDesc the array type descriptor (must not be {@code null})
    /// @param dimensions the number of dimensions to allocate (must be positive)
    /// @param dimensionNodes the dimension length nodes (must not be {@code null})
    public NewMultiArrayInstructionNode(final Location location, final ClassDesc arrayDesc, final int dimensions,
            final List<Node> dimensionNodes) {
        super(location, JavaType.of(arrayDesc));
        this.arrayDesc = Assert.checkNotNullParam("arrayDesc", arrayDesc);
        if (dimensions <= 0) {
            throw new IllegalArgumentException("Dimensions must be positive: " + dimensions);
        }
        this.dimensions = dimensions;
        this.dimensionNodes = List.copyOf(Assert.checkNotNullParam("dimensionNodes", dimensionNodes));
    }

    /// {@return the array type descriptor}
    public ClassDesc arrayDesc() {
        return arrayDesc;
    }

    /// {@return the number of dimensions being allocated}
    public int dimensions() {
        return dimensions;
    }

    /// {@return the immutable list of dimension length nodes}
    public List<Node> dimensionNodes() {
        return dimensionNodes;
    }

    @Override
    public InstructionNode withReplacedInput(final Node oldInput, final Node newInput) {
        Assert.checkNotNullParam("oldInput", oldInput);
        Assert.checkNotNullParam("newInput", newInput);
        final List<Node> newDims = replaceInList(dimensionNodes, oldInput, newInput);
        if (newDims != dimensionNodes) {
            return new NewMultiArrayInstructionNode(location(), arrayDesc, dimensions, newDims);
        }
        return this;
    }

    @Override
    public Opcode opcode() {
        return Opcode.MULTIANEWARRAY;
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
