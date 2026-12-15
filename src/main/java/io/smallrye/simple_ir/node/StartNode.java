package io.smallrye.simple_ir.node;

import java.util.List;

import io.smallrye.common.constraint.Assert;
import io.smallrye.simple_ir.Location;
import io.smallrye.simple_ir.type.JavaTypes;

/// Represents the entry point of a method body, establishing the formal parameters and initial local slots.
public final class StartNode extends Node {
    private final List<LocalSlotNode> formalParameters;

    /// Constructs a start node.
    ///
    /// @param location the location (must not be {@code null})
    /// @param formalParameters the formal parameter local slot nodes (must not be {@code null})
    public StartNode(final Location location, final List<LocalSlotNode> formalParameters) {
        super(location, JavaTypes.JT_VOID);
        this.formalParameters = List.copyOf(Assert.checkNotNullParam("formalParameters", formalParameters));
    }

    /// {@return the immutable list of formal parameter local slot nodes}
    public List<LocalSlotNode> formalParameters() {
        return formalParameters;
    }
}
