package io.smallrye.simple_ir;

import io.smallrye.common.constraint.Assert;

/// A stable identity token representing a basic block within its owning [MethodBody] across immutable revisions.
public final class BlockRef {

    /// The owning method body of this block reference.
    private final MethodBody body;

    /// Constructs a new block reference strongly tied to its owning method body.
    ///
    /// @param body the owning method body (must not be {@code null})
    BlockRef(final MethodBody body) {
        this.body = Assert.checkNotNullParam("body", body);
    }

    /// {@return the owning method body}
    public MethodBody body() {
        return body;
    }
}
