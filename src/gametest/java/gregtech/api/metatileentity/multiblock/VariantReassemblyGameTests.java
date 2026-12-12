package gregtech.api.metatileentity.multiblock;

import gregtech.api.capability.GregtechDataCodes;
import gregtech.api.pattern.FormedStructureView;
import gregtech.api.pattern.StructureCheckResult;
import gregtech.common.metatileentities.MetaTileEntities;
import gregtech.common.metatileentities.multi.steam.MetaTileEntitySteamOven;
import gregtech.gametest.GTGameTest;
import gregtech.gametest.GTGameTestHelper;

import net.minecraft.nbt.NBTBase;
import net.minecraft.nbt.NBTTagCompound;
import net.minecraft.nbt.NBTTagList;
import net.minecraft.network.PacketBuffer;
import net.minecraft.network.play.server.SPacketUpdateTileEntity;
import net.minecraft.tileentity.TileEntity;
import net.minecraft.util.EnumFacing;
import net.minecraft.util.math.BlockPos;
import net.minecraftforge.common.util.Constants;

import io.netty.buffer.Unpooled;

import java.io.IOException;
import java.util.Collections;

public final class VariantReassemblyGameTests {

    @GTGameTest(batch = "world")
    public static void activeOvenReassemblyMatchesNewTrackerSnapshot(GTGameTestHelper test) throws IOException {
        BlockPos front = new BlockPos(8, 2, 8);
        for (int z = 0; z < 3; z++) {
            for (int x = -1; x <= 1; x++) {
                BlockPos pos = front.add(x, 0, z);
                test.setBlock(pos.down(), MetaTileEntitySteamOven.getFireboxState());
                if (x != 0 || z == 2) test.setBlock(pos, MetaTileEntitySteamOven.getCasingState());
                if (x == 0) test.setBlock(pos.up(), MetaTileEntitySteamOven.getCasingState());
            }
        }
        test.placeMTE(front.south(2).down(), MetaTileEntities.STEAM_HATCH, EnumFacing.SOUTH);
        test.placeMTE(front.west(), MetaTileEntities.STEAM_IMPORT_BUS, EnumFacing.NORTH);
        MetaTileEntitySteamOven oven = test.placeMTE(front, MetaTileEntities.STEAM_OVEN, EnumFacing.NORTH);
        test.formMultiblock(oven);
        TileEntity holder = test.tile(front);
        test.assertTrue(!holder.getUpdateTag().hasKey("VariantRender"), "Idle oven sent a firebox snapshot");
        oven.getRecipeLogic().setActive(true);
        oven.update();
        holder.getUpdatePacket(); // Drain formation and activation before changing a part.

        test.placeMTE(front.east(), MetaTileEntities.STEAM_IMPORT_BUS, EnumFacing.NORTH);
        test.formMultiblock(oven);
        test.assertEquals(2, oven.getAbilities(MultiblockAbility.STEAM_IMPORT_ITEMS).size(), "Reassembled inputs");
        assertTrackersAgree(test, oven, holder, 8);

        // Replacing a firebox with a second steam hatch also changes the rendered positions.
        test.placeMTE(front.west().down(), MetaTileEntities.STEAM_HATCH, EnumFacing.NORTH);
        test.formMultiblock(oven);
        assertTrackersAgree(test, oven, holder, 7);
        assertEmptyReassemblyKeepsWorking(test, oven, holder);
        test.succeedWhen(() -> true);
    }

    private static void assertTrackersAgree(GTGameTestHelper test, MetaTileEntitySteamOven oven,
                                            TileEntity holder, int fireboxes) throws IOException {
        test.assertTrue(oven.isActive(), "Reassembly stopped the oven");
        int dimension = test.world().provider.getDimension();
        VariantRenderUpdate snapshot = VariantRenderUpdate.readTag(holder.getUpdateTag(), dimension);
        test.assertTrue(snapshot != null && snapshot.active(), "New tracker must see a running oven");
        test.assertEquals(fireboxes, snapshot.positions().size(), "Firebox count");

        String key = Integer.toString(GregtechDataCodes.VARIANT_RENDER_UPDATE);
        VariantRenderUpdate last = null;
        for (NBTBase entry : readUpdates(test, holder)) {
            NBTTagCompound tag = (NBTTagCompound) entry;
            if (tag.hasKey(key)) {
                last = VariantRenderUpdate.read(new PacketBuffer(Unpooled.wrappedBuffer(tag.getByteArray(key))),
                        dimension);
            }
        }
        test.assertEquals(snapshot, last, "Existing and new trackers must agree after active reassembly");
    }

    private static void assertEmptyReassemblyKeepsWorking(GTGameTestHelper test, MultiblockWithDisplayBase machine,
                                                          TileEntity holder) throws IOException {
        // The oven has mandatory fireboxes. Supply the display callback with an optional-casing result.
        FormedStructureView empty = FormedStructureView.fromCheckResult(StructureCheckResult.fromActiveGraphDefinition(
                true, null, null, null, Collections.emptyMap(), Collections.emptyMap(), false, null, null, null));
        machine.formStructureWithDisplay(empty);
        NBTTagList updates = readUpdates(test, holder);
        String render = Integer.toString(GregtechDataCodes.VARIANT_RENDER_UPDATE);
        String working = Integer.toString(GregtechDataCodes.IS_WORKING);
        byte[] data = updates.getCompoundTagAt(0).getByteArray(render);
        VariantRenderUpdate off = VariantRenderUpdate.read(new PacketBuffer(Unpooled.wrappedBuffer(data)),
                test.world().provider.getDimension());
        test.assertTrue(off != null && !off.active(), "Old casings were not cleared");
        test.assertEquals(7, off.positions().size(), "Retired fireboxes");
        test.assertEquals(2, updates.tagCount(), "Restore the working state after clearing the casings");
        byte[] restored = updates.getCompoundTagAt(1).getByteArray(working);
        test.assertTrue(restored.length == 1 && restored[0] == 1, "Working state was not restored");
        machine.formStructureWithDisplay(empty);
        test.assertTrue(holder.getUpdatePacket() == null, "Repeated empty reassembly sent another update");
    }

    private static NBTTagList readUpdates(GTGameTestHelper test, TileEntity holder) throws IOException {
        SPacketUpdateTileEntity packet = holder.getUpdatePacket();
        test.assertTrue(packet != null, "Missing reassembly update");
        // The packet's NBT getter is client-only. Decode the actual bytes on a dedicated server.
        PacketBuffer wire = new PacketBuffer(Unpooled.buffer());
        NBTTagCompound data;
        try {
            packet.writePacketData(wire);
            test.assertEquals(holder.getPos(), wire.readBlockPos(), "Update position");
            wire.readUnsignedByte();
            data = wire.readCompoundTag();
        } finally {
            wire.release();
        }
        return data.getTagList("d", Constants.NBT.TAG_COMPOUND);
    }
}
