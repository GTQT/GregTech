package gregtech.api.metatileentity.registry;

import gregtech.api.GTValues;
import gregtech.api.block.machines.BlockMachine;
import gregtech.api.metatileentity.MetaTileEntity;
import gregtech.api.metatileentity.interfaces.IGregTechTileEntity;
import gregtech.testutil.HeadlessMteTestExtension;

import net.minecraft.util.ResourceLocation;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.Mockito.mock;

@ExtendWith(HeadlessMteTestExtension.class)
class MTERegistryAndManagerTest {

    @Test
    void registryExposesMetadataBlockAndRejectsForeignNamespace() {
        MTERegistry registry = new MTERegistry("testmod", 42);
        assertEquals("testmod", registry.getModid());
        assertEquals(42, registry.getNetworkId());

        BlockMachine block = mock(BlockMachine.class);
        registry.setBlock(block);
        assertSame(block, registry.getBlock());
        String text = registry.toString();
        assertTrue(text.contains("modid='testmod'"));
        assertTrue(text.contains("networkId=42"));

        MetaTileEntity foreign = new MetaTileEntity(new ResourceLocation("other", "bad")) {
            @Override public MetaTileEntity createMetaTileEntity(IGregTechTileEntity tileEntity) { return this; }
        };
        assertThrows(IllegalArgumentException.class,
                () -> registry.register(1, new ResourceLocation("other", "bad"), foreign));

        ResourceLocation validKey = new ResourceLocation("testmod", "ok");
        MetaTileEntity valid = new MetaTileEntity(validKey) {
            @Override public MetaTileEntity createMetaTileEntity(IGregTechTileEntity tileEntity) { return this; }
        };
        registry.register(7, validKey, valid);
        assertSame(valid, registry.getObjectById(7));
        assertSame(valid, registry.getObject(validKey));
        assertEquals(7, registry.getIdByObjectName(validKey));
    }

    @Test
    void managerQueriesDefaultRegistryAndFallsBackWithoutMutatingSingleton() {
        MTEManager manager = MTEManager.getInstance();
        assertNotNull(manager);
        assertTrue(manager.containsKey(GTValues.MODID));
        assertFalse(manager.containsKey("nonexistent_test_modid_p2"));

        MTERegistry gtRegistry = manager.getRegistry(GTValues.MODID);
        assertNotNull(gtRegistry);
        assertEquals(GTValues.MODID, gtRegistry.getModid());
        assertSame(gtRegistry, manager.getRegistry("nonexistent_test_modid_p2"));
        assertSame(gtRegistry, manager.getRegistry(-999));
        assertSame(gtRegistry, manager.getRegistry(gtRegistry.getNetworkId()));
        assertTrue(manager.getRegistries().contains(gtRegistry));
    }
}
