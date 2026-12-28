package gregtech.api.util;

import net.minecraft.init.Bootstrap;
import net.minecraft.init.Items;
import net.minecraft.item.ItemStack;

import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;

import java.util.Arrays;
import java.util.Collections;

import static org.junit.jupiter.api.Assertions.*;

class AdvancedProspectionDataTest {

    @BeforeAll
    static void bootstrap() {
        Bootstrap.register();
    }

    @Test
    void rawProspectionDataConvertsIntoBookPages() {
        ItemStack stick = new ItemStack(Items.STICK);
        AdvancedProspectionData.writeRaw(stick, 2, 128, 64, -256, 0,
                Collections.singletonList("1,100-200,Oil"), Arrays.asList("128,-256 has Iron"), 56);

        assertTrue(AdvancedProspectionData.isRaw(stick));
        assertEquals(AdvancedProspectionData.RAW_TITLE, AdvancedProspectionData.getTitle(stick));
        assertFalse(AdvancedProspectionData.hasPages(stick));

        AdvancedProspectionData.convertToAnalyzed(stick);

        assertEquals(AdvancedProspectionData.ANALYZED_TITLE, AdvancedProspectionData.getTitle(stick));
        assertTrue(AdvancedProspectionData.hasPages(stick));
        assertTrue(AdvancedProspectionData.getPages(stick).tagCount() >= 4);
        assertFalse(AdvancedProspectionData.isRaw(stick));
    }
}
