package io.smallrye.simple_ir;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotEquals;
import static org.junit.jupiter.api.Assertions.assertNotSame;
import static org.junit.jupiter.api.Assertions.assertSame;

import java.lang.classfile.TypeKind;

import org.junit.jupiter.api.Test;

import io.smallrye.simple_ir.type.JavaTypes;

/// Unit tests verifying the behavior of [Slot], [StackSlot], [PinnedLocalSlot], and [DynamicLocalSlot].
public final class SlotTest {

    /// Tests flyweight caching on [StackSlot].
    @Test
    public void testStackSlotFlyweightCaching() {
        final StackSlot s0 = StackSlot.of(0);
        final StackSlot s0b = StackSlot.of(0);
        final StackSlot s1 = StackSlot.of(1);
        final StackSlot s200 = StackSlot.of(200);
        final StackSlot s200b = StackSlot.of(200);

        assertSame(s0, s0b);
        assertNotSame(s0, s1);
        assertEquals(s200, s200b);
        assertNotSame(s200, s200b);

        assertEquals(0, s0.index());
        assertEquals("s0", s0.toString());
    }

    /// Tests properties and value equality of [PinnedLocalSlot].
    @Test
    public void testPinnedLocalSlotEqualityAndProperties() {
        final PinnedLocalSlot p0 = LocalSlot.pinned(0, TypeKind.INT, "count");
        final PinnedLocalSlot p0b = new PinnedLocalSlot(0, JavaTypes.JT_INT, "count");
        final PinnedLocalSlot p1 = LocalSlot.pinned(1, TypeKind.INT, "count");
        final PinnedLocalSlot p0Long = LocalSlot.pinned(0, TypeKind.LONG, "count");

        assertEquals(p0, p0b);
        assertNotEquals(p0, p1);
        assertNotEquals(p0, p0Long);
        assertEquals(0, p0.physicalIndex());
        assertEquals(1, p0.slotSize());
        assertEquals(2, p0Long.slotSize());
        assertEquals(JavaTypes.JT_INT, p0.type());
        assertEquals("count", p0.name());
        assertEquals("count@p0", p0.toString());
    }

    /// Tests unique identity allocation of [DynamicLocalSlot].
    @Test
    public void testDynamicLocalSlotIdentity() {
        final DynamicLocalSlot d1 = LocalSlot.dynamic(TypeKind.LONG, "myLong");
        final DynamicLocalSlot d2 = LocalSlot.dynamic(TypeKind.LONG, "myLong");

        assertNotEquals(d1, d2);
        assertNotSame(d1, d2);
        assertEquals("myLong", d1.name());
        assertEquals(TypeKind.LONG, d1.typeKind());
        assertEquals(2, d1.slotSize());
    }
}
