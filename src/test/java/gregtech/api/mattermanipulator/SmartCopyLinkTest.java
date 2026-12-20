package gregtech.api.mattermanipulator;

import net.minecraft.util.math.BlockPos;

import net.jqwik.api.ForAll;
import net.jqwik.api.Property;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

class SmartCopyLinkTest {

    @Test
    void smartCopyLinkSnapshotsMutablePosAndRejectsNull() {
        assertThrows(NullPointerException.class, () -> new SmartCopyLink(0, null));
        BlockPos.MutableBlockPos mutable = new BlockPos.MutableBlockPos(1, 2, 3);
        SmartCopyLink link = new SmartCopyLink(-1, mutable);
        mutable.setPos(9, 9, 9);
        assertEquals(-1, link.sourceDimension());
        assertEquals(new BlockPos(1, 2, 3), link.sourcePosition());
        assertTrue(link.toString().contains("-1:"));
        assertEquals(link, link);
        assertNotEquals(link, null);
        assertNotEquals(link, "other");
        assertNotEquals(link, new SmartCopyLink(0, new BlockPos(1, 2, 3)));
        assertNotEquals(link, new SmartCopyLink(-1, new BlockPos(1, 2, 4)));
    }

    @Property
    void smartCopyLinkEqualsAndHashCodeAreConsistent(@ForAll int dim, @ForAll int x, @ForAll int y, @ForAll int z) {
        SmartCopyLink a = new SmartCopyLink(dim, new BlockPos(x, y, z));
        SmartCopyLink b = new SmartCopyLink(dim, new BlockPos(x, y, z));
        assertEquals(a, b);
        assertEquals(b, a);
        assertEquals(a.hashCode(), b.hashCode());
    }
}
