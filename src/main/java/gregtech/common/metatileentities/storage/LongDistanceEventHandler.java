package gregtech.common.metatileentities.storage;

import gregtech.api.GTValues;
import gregtech.api.metatileentity.interfaces.IGregTechTileEntity;

import net.minecraft.tileentity.TileEntity;
import net.minecraft.world.World;
import net.minecraftforge.event.world.ChunkEvent;
import net.minecraftforge.fml.common.Mod;
import net.minecraftforge.fml.common.eventhandler.EventPriority;
import net.minecraftforge.fml.common.eventhandler.SubscribeEvent;

@Mod.EventBusSubscriber(modid = GTValues.MODID)
public final class LongDistanceEventHandler {

    private LongDistanceEventHandler() {}

    @SubscribeEvent(priority = EventPriority.HIGHEST)
    public static void onChunkUnload(ChunkEvent.Unload event) {
        World world = event.getWorld();
        if (world == null || world.isRemote || event.getChunk() == null) {
            return;
        }
        for (TileEntity tileEntity : event.getChunk().getTileEntityMap().values()) {
            if (tileEntity instanceof IGregTechTileEntity holder &&
                    holder.getMetaTileEntity() instanceof MetaTileEntityLongDistanceEndpoint endpoint) {
                endpoint.onChunkUnloading();
            }
        }
    }
}
