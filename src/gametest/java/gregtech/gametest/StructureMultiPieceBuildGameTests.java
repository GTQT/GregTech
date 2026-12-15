package gregtech.gametest;

import gregtech.api.GTValues;
import gregtech.api.metatileentity.MetaTileEntity;
import gregtech.api.metatileentity.interfaces.IGregTechTileEntity;
import gregtech.api.metatileentity.multiblock.IMultiblockAbilityPart;
import gregtech.api.metatileentity.multiblock.MultiblockAbility;
import gregtech.api.pattern.StructureItemSource;
import gregtech.api.pattern.StructureItemSourceRegistry;
import gregtech.api.pattern.casing.GTStructureChannels;
import gregtech.common.blocks.BlockComputerCasing;
import gregtech.common.blocks.MetaBlocks;
import gregtech.common.items.MetaItems;
import gregtech.common.metatileentities.MetaTileEntities;
import gregtech.common.metatileentities.multi.electric.MetaTileEntityDataBank;
import gregtech.core.network.packets.PacketStructureBuildRequest;

import net.minecraft.block.state.IBlockState;
import net.minecraft.entity.player.EntityPlayer;
import net.minecraft.entity.player.EntityPlayerMP;
import net.minecraft.init.Blocks;
import net.minecraft.item.ItemStack;
import net.minecraft.network.EnumConnectionState;
import net.minecraft.network.EnumPacketDirection;
import net.minecraft.network.NetHandlerPlayServer;
import net.minecraft.network.NetworkManager;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.management.PlayerInteractionManager;
import net.minecraft.tileentity.TileEntity;
import net.minecraft.util.EnumFacing;
import net.minecraft.util.EnumHand;
import net.minecraft.util.math.BlockPos;
import net.minecraft.world.GameType;
import net.minecraftforge.fml.common.network.handshake.NetworkDispatcher;

import com.mojang.authlib.GameProfile;
import io.netty.channel.embedded.EmbeddedChannel;
import org.jetbrains.annotations.NotNull;

import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.atomic.AtomicInteger;

public final class StructureMultiPieceBuildGameTests {

    private static final BlockPos BODY2_ENERGY_REL = new BlockPos(1, 0, 0);
    private static final BlockPos[] ALL_C_CELLS = {
            new BlockPos(-1, -1, 0), new BlockPos(-1, 0, 0), new BlockPos(-1, 1, 0),
            new BlockPos(0, -1, 0), new BlockPos(0, 1, 0),
            new BlockPos(1, -1, 0), new BlockPos(1, 0, 0), new BlockPos(1, 1, 0)
    };

    @GTGameTest(batch = "world")
    public static void multiPieceCellOverridePreservedInSurvivalAndCreative(GTGameTestHelper test) {
        Map<String, Integer> channels = Collections.singletonMap(GTStructureChannels.STRUCTURE_LENGTH.getName(), 1);
        ItemStack evHatch = MetaTileEntities.ENERGY_INPUT_HATCH[GTValues.EV].getStackForm();
        Map<BlockPos, ItemStack> overrides = Collections.singletonMap(BODY2_ENERGY_REL, evHatch);

        BlockPos survivalBase = new BlockPos(6, 4, 6);
        MetaTileEntityDataBank survivalBank = placeDataBankWithMiddleCasings(test, survivalBase);
        BlockPos survivalCtrl = test.absolute(survivalBase);

        withPlayer(test, survivalCtrl, "6c4e2d31-6d5d-4b22-9f48-41a61d9a7b01", "GT7BOverrideTest", player -> {
            player.setGameType(GameType.SURVIVAL);
            player.setHeldItem(EnumHand.MAIN_HAND, MetaItems.MULTIBLOCK_BUILDER.getStackForm());
            populateDataBankInventory(player);

            PacketStructureBuildRequest.execute(survivalCtrl, channels, overrides, false)
                    .executeServer(player.connection);

            assertMteAt(test, survivalCtrl.add(BODY2_ENERGY_REL),
                    MetaTileEntities.ENERGY_INPUT_HATCH[GTValues.EV],
                    "7B-1 survival multi-piece build dropped body2 cellOverride");
            test.assertEquals(1, player.inventory.mainInventory.get(7).getCount(),
                    "7B-1 survival build did not consume overridden EV energy hatch");
            test.assertEquals(1, player.inventory.mainInventory.get(6).getCount(),
                    "7B-1 survival build consumed extra default ULV energy hatch");
            test.formMultiblock(survivalBank);

            PacketStructureBuildRequest.clearCooldown(player.getUniqueID());
            BlockPos creativeBase = new BlockPos(20, 4, 6);
            MetaTileEntityDataBank creativeBank = placeDataBankWithMiddleCasings(test, creativeBase);
            BlockPos creativeCtrl = test.absolute(creativeBase);
            player.setGameType(GameType.CREATIVE);
            player.setPosition(creativeCtrl.getX() + 0.5, creativeCtrl.getY(), creativeCtrl.getZ() + 0.5);

            PacketStructureBuildRequest.execute(creativeCtrl, channels, overrides, false)
                    .executeServer(player.connection);

            assertMteAt(test, creativeCtrl.add(BODY2_ENERGY_REL),
                    MetaTileEntities.ENERGY_INPUT_HATCH[GTValues.EV],
                    "7B-2 creative multi-piece build dropped body2 cellOverride");
            assertMteAt(test, creativeCtrl.down(),
                    MetaTileEntities.ENERGY_INPUT_HATCH[GTValues.ULV],
                    "7B-2 creative non-overridden middle energy cell should keep default ULV hatch");
            test.assertEquals(MetaTileEntityDataBank.getCasingState(), test.world().getBlockState(creativeCtrl.west()),
                    "7B-2 shared AbilityPlacementTracker should cap body1 at casing after 2 energy hatches");
            test.formMultiblock(creativeBank);
        });
        test.succeedWhen(() -> true);
    }

    @GTGameTest(batch = "world")
    public static void multiPieceNetworkStockFlagControlsExternalItemSource(GTGameTestHelper test) {
        test.assertTrue(!StructureItemSourceRegistry.hasSources(),
                "StructureItemSourceRegistry should start empty before 7B-3/7B-4");
        Map<String, Integer> channels = Collections.singletonMap(GTStructureChannels.STRUCTURE_LENGTH.getName(), 1);
        BlockPos base = new BlockPos(10, 4, 10);
        MetaTileEntityDataBank bank = test.placeMTE(base, MetaTileEntities.DATA_BANK, EnumFacing.NORTH);
        BlockPos ctrlPos = test.absolute(base);

        withPlayer(test, ctrlPos, "6c4e2d31-6d5d-4b22-9f48-41a61d9a7b02", "GT7BStockTest", player -> {
            player.setGameType(GameType.SURVIVAL);
            player.setHeldItem(EnumHand.MAIN_HAND, MetaItems.MULTIBLOCK_BUILDER.getStackForm());
            ScopedStock stock = new ScopedStock(player.getUniqueID());
            StructureItemSourceRegistry.register(stock);
            try {
                PacketStructureBuildRequest.execute(ctrlPos, channels, null, false)
                        .executeServer(player.connection);
                test.assertEquals(0, stock.withdrawals.get(),
                        "7B-3 useNetworkStock=false withdrew from external StructureItemSource");
                test.assertEquals(0, stock.probes.get(),
                        "7B-3 useNetworkStock=false queried external StructureItemSource");
                test.assertEquals(Blocks.AIR, test.world().getBlockState(ctrlPos.west()).getBlock(),
                        "7B-3 placed block despite empty inventory and useNetworkStock=false");
                test.assertEquals(Blocks.AIR, test.world().getBlockState(ctrlPos.east()).getBlock(),
                        "7B-3 placed body2 block despite empty inventory and useNetworkStock=false");

                PacketStructureBuildRequest.clearCooldown(player.getUniqueID());
                PacketStructureBuildRequest.execute(ctrlPos, channels, null, true)
                        .executeServer(player.connection);
                test.assertTrue(stock.withdrawals.get() > 0,
                        "7B-4 useNetworkStock=true did not withdraw from external StructureItemSource");
                test.formMultiblock(bank);
            } finally {
                test.assertTrue(StructureItemSourceRegistry.unregister(stock),
                        "Failed to unregister test StructureItemSource");
                test.assertTrue(!StructureItemSourceRegistry.hasSources(),
                        "StructureItemSourceRegistry retained stale source after unregister");
            }
        });
        test.succeedWhen(() -> true);
    }

    @GTGameTest(batch = "world")
    public static void creativeNoHatchSkipsSecondaryUpgradeWhileZeroUpgrades(GTGameTestHelper test) {
        BlockPos noHatchBase = new BlockPos(6, 4, 16);
        test.placeMTE(noHatchBase, MetaTileEntities.DATA_BANK, EnumFacing.NORTH);
        placeAllCCasings(test, noHatchBase);
        BlockPos noHatchCtrl = test.absolute(noHatchBase);

        BlockPos upgradeBase = new BlockPos(20, 4, 16);
        MetaTileEntityDataBank upgradeBank = test.placeMTE(upgradeBase, MetaTileEntities.DATA_BANK, EnumFacing.NORTH);
        placeAllCCasings(test, upgradeBase);
        BlockPos upgradeCtrl = test.absolute(upgradeBase);

        withPlayer(test, noHatchCtrl, "6c4e2d31-6d5d-4b22-9f48-41a61d9a7b03", "GT7BNoHatchTest", player -> {
            player.setGameType(GameType.CREATIVE);
            player.setHeldItem(EnumHand.MAIN_HAND, MetaItems.MULTIBLOCK_BUILDER.getStackForm());

            Map<String, Integer> noHatchOn = new LinkedHashMap<>();
            noHatchOn.put(GTStructureChannels.STRUCTURE_LENGTH.getName(), 1);
            noHatchOn.put(GTStructureChannels.NO_HATCH.getName(), 1);
            PacketStructureBuildRequest.execute(noHatchCtrl, noHatchOn, null, false)
                    .executeServer(player.connection);

            IBlockState expectedCasing = MetaTileEntityDataBank.getCasingState();
            for (BlockPos rel : ALL_C_CELLS) {
                BlockPos pos = noHatchCtrl.add(rel);
                test.assertEquals(expectedCasing, test.world().getBlockState(pos),
                        "7B-5 NO_HATCH=1 upgraded casing cell at " + rel);
                test.assertTrue(test.world().getTileEntity(pos) == null,
                        "7B-5 NO_HATCH=1 created hatch tile entity at " + rel);
            }
            IBlockState heatVent = MetaBlocks.COMPUTER_CASING.getState(
                    BlockComputerCasing.CasingType.COMPUTER_HEAT_VENT);
            test.assertEquals(heatVent, test.world().getBlockState(noHatchCtrl.west(2)),
                    "7B-5 NO_HATCH=1 should still build non-hatch casing pieces");

            PacketStructureBuildRequest.clearCooldown(player.getUniqueID());
            player.setPosition(upgradeCtrl.getX() + 0.5, upgradeCtrl.getY(), upgradeCtrl.getZ() + 0.5);
            Map<String, Integer> noHatchOff = new LinkedHashMap<>();
            noHatchOff.put(GTStructureChannels.STRUCTURE_LENGTH.getName(), 1);
            noHatchOff.put(GTStructureChannels.NO_HATCH.getName(), 0);
            PacketStructureBuildRequest.execute(upgradeCtrl, noHatchOff, null, false)
                    .executeServer(player.connection);

            int energyHatches = 0;
            for (BlockPos rel : ALL_C_CELLS) {
                if (hasEnergyInputAbility(test.world().getTileEntity(upgradeCtrl.add(rel)))) {
                    energyHatches++;
                }
            }
            test.assertTrue(energyHatches >= 1,
                    "7B-6 NO_HATCH=0 failed to upgrade casing into energy input hatch");
            test.formMultiblock(upgradeBank);
        });
        test.succeedWhen(() -> true);
    }

    private static MetaTileEntityDataBank placeDataBankWithMiddleCasings(GTGameTestHelper test, BlockPos base) {
        MetaTileEntityDataBank bank = test.placeMTE(base, MetaTileEntities.DATA_BANK, EnumFacing.NORTH);
        IBlockState casing = MetaTileEntityDataBank.getCasingState();
        test.setBlock(base.down(), casing);
        test.setBlock(base.up(), casing);
        return bank;
    }

    private static void placeAllCCasings(GTGameTestHelper test, BlockPos base) {
        IBlockState casing = MetaTileEntityDataBank.getCasingState();
        for (BlockPos rel : ALL_C_CELLS) {
            test.setBlock(base.add(rel), casing);
        }
    }

    private static void populateDataBankInventory(EntityPlayerMP player) {
        player.inventory.mainInventory.set(1, MetaBlocks.COMPUTER_CASING.getItemVariant(
                BlockComputerCasing.CasingType.COMPUTER_HEAT_VENT, 32));
        player.inventory.mainInventory.set(2, MetaBlocks.COMPUTER_CASING.getItemVariant(
                BlockComputerCasing.CasingType.COMPUTER_CASING, 32));
        player.inventory.mainInventory.set(3, MetaBlocks.COMPUTER_CASING.getItemVariant(
                BlockComputerCasing.CasingType.HIGH_POWER_CASING, 16));
        player.inventory.mainInventory.set(4, MetaTileEntities.OPTICAL_DATA_HATCH_TRANSMITTER.getStackForm(4));
        player.inventory.mainInventory.set(5, MetaTileEntities.DATA_ACCESS_HATCH[0].getStackForm(4));
        player.inventory.mainInventory.set(6, MetaTileEntities.ENERGY_INPUT_HATCH[GTValues.ULV].getStackForm(2));
        player.inventory.mainInventory.set(7, MetaTileEntities.ENERGY_INPUT_HATCH[GTValues.EV].getStackForm(2));
        player.inventory.mainInventory.set(8, MetaTileEntities.OPTICAL_DATA_HATCH_RECEIVER.getStackForm(4));
    }

    private static void assertMteAt(GTGameTestHelper test, BlockPos pos, MetaTileEntity expected, String message) {
        TileEntity tile = test.world().getTileEntity(pos);
        test.assertTrue(tile instanceof IGregTechTileEntity, message + " (missing GT tile at " + pos + ")");
        MetaTileEntity actual = ((IGregTechTileEntity) tile).getMetaTileEntity();
        test.assertTrue(actual != null, message + " (null MTE at " + pos + ")");
        test.assertEquals(expected.metaTileEntityId, actual.metaTileEntityId, message);
    }

    private static boolean hasEnergyInputAbility(TileEntity tile) {
        if (!(tile instanceof IGregTechTileEntity gtte)) return false;
        MetaTileEntity mte = gtte.getMetaTileEntity();
        return mte instanceof IMultiblockAbilityPart<?> part
                && part.getAbilities().contains(MultiblockAbility.INPUT_ENERGY);
    }

    @FunctionalInterface
    private interface PlayerAction { void run(EntityPlayerMP player); }

    private static void withPlayer(GTGameTestHelper test, BlockPos pos, String uuid, String name, PlayerAction action) {
        MinecraftServer server = test.world().getMinecraftServer();
        EntityPlayerMP player = new EntityPlayerMP(server, test.world(),
                new GameProfile(UUID.fromString(uuid), name), new PlayerInteractionManager(test.world()));
        player.setPosition(pos.getX() + 0.5, pos.getY(), pos.getZ() + 0.5);
        NetworkManager network = new NetworkManager(EnumPacketDirection.SERVERBOUND);
        EmbeddedChannel channel = new EmbeddedChannel(network);
        try {
            network.setConnectionState(EnumConnectionState.PLAY);
            NetworkDispatcher.allocAndSet(network, server.getPlayerList());
            new NetHandlerPlayServer(server, network, player);
            PacketStructureBuildRequest.clearCooldown(player.getUniqueID());
            action.run(player);
        } finally {
            PacketStructureBuildRequest.clearCooldown(player.getUniqueID());
            channel.finishAndReleaseAll();
        }
    }

    private static final class ScopedStock implements StructureItemSource {
        private final UUID playerUuid;
        final AtomicInteger probes = new AtomicInteger();
        final AtomicInteger withdrawals = new AtomicInteger();

        private ScopedStock(UUID playerUuid) { this.playerUuid = playerUuid; }

        @Override
        public boolean extract(@NotNull EntityPlayer player, @NotNull ItemStack candidate, boolean simulate) {
            if (!playerUuid.equals(player.getUniqueID()) || candidate.isEmpty()) return false;
            (simulate ? probes : withdrawals).incrementAndGet();
            return true;
        }

        @Override
        public boolean isLinked(@NotNull EntityPlayer player) { return playerUuid.equals(player.getUniqueID()); }
    }
}
