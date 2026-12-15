package gregtech.gametest;

import gregtech.api.GTValues;
import gregtech.api.metatileentity.multiblock.MultiblockControllerBase;
import gregtech.api.pattern.StructureBuildPlanner;
import gregtech.api.pattern.StructureBuildResult;
import gregtech.api.pattern.StructureOrientation;
import gregtech.api.pattern.casing.GTStructureChannels;
import gregtech.api.unification.material.Materials;
import gregtech.common.blocks.BlockMetalCasing;
import gregtech.common.blocks.MetaBlocks;
import gregtech.common.blocks.wood.BlockGregPlanks;
import gregtech.common.items.MetaItems;
import gregtech.common.metatileentities.MetaTileEntities;
import gregtech.common.metatileentities.multi.MetaTileEntitySawMill;
import gregtech.common.metatileentities.multi.electric.MetaTileEntityDistillationTower;
import gregtech.core.network.packets.PacketStructureBuildRequest;

import net.minecraft.block.state.IBlockState;
import net.minecraft.entity.player.EntityPlayerMP;
import net.minecraft.init.Blocks;
import net.minecraft.item.ItemStack;
import net.minecraft.network.EnumConnectionState;
import net.minecraft.network.EnumPacketDirection;
import net.minecraft.network.NetHandlerPlayServer;
import net.minecraft.network.NetworkManager;
import net.minecraft.network.PacketBuffer;
import net.minecraft.network.play.server.SPacketChat;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.management.PlayerInteractionManager;
import net.minecraft.util.EnumFacing;
import net.minecraft.util.EnumHand;
import net.minecraft.util.math.BlockPos;
import net.minecraft.util.text.ChatType;
import net.minecraft.util.text.ITextComponent;
import net.minecraft.util.text.TextComponentTranslation;
import net.minecraft.world.GameType;
import net.minecraft.world.border.WorldBorder;
import net.minecraftforge.fml.common.network.handshake.NetworkDispatcher;
import net.minecraftforge.fml.common.network.internal.FMLProxyPacket;

import com.mojang.authlib.GameProfile;
import io.netty.buffer.Unpooled;
import io.netty.channel.embedded.EmbeddedChannel;
import io.netty.util.ReferenceCountUtil;

import java.io.IOException;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.UUID;

public final class StructureBuildAndDismantleGameTests {

    @GTGameTest(batch = "world")
    public static void dismantleGuardsSpectatorAdventureAndProtectedPartBeforeInvalidating(GTGameTestHelper test)
            throws IOException {
        BlockPos base = new BlockPos(8, 2, 6);
        MetaTileEntitySawMill mill = formSawMill(test, base);
        BlockPos ctrlPos = test.absolute(base);
        BlockPos eastPart = ctrlPos.east();

        withPlayer(test, ctrlPos, (player, channel) -> {
            player.setHeldItem(EnumHand.MAIN_HAND, MetaItems.MULTIBLOCK_BUILDER.getStackForm());

            player.setGameType(GameType.SPECTATOR);
            PacketStructureBuildRequest.dismantle(ctrlPos).executeServer(player.connection);
            assertIntactFormed(test, mill, ctrlPos, eastPart, "Spectator dismantled formed multiblock");

            player.setGameType(GameType.ADVENTURE);
            PacketStructureBuildRequest.dismantle(ctrlPos).executeServer(player.connection);
            assertIntactFormed(test, mill, ctrlPos, eastPart, "Adventure player dismantled formed multiblock");

            player.setGameType(GameType.SURVIVAL);
            WorldBorder border = test.world().getWorldBorder();
            double origX = border.getCenterX();
            double origZ = border.getCenterZ();
            double origDiameter = border.getDiameter();
            try {
                border.setCenter(ctrlPos.getX() - 1.0, ctrlPos.getZ() + 0.5);
                border.setTransition(4.0);
                test.assertTrue(test.world().isBlockModifiable(player, ctrlPos), "Controller must be modifiable");
                test.assertTrue(!test.world().isBlockModifiable(player, eastPart), "East part must be outside border");

                PacketStructureBuildRequest.dismantle(ctrlPos).executeServer(player.connection);
                assertIntactFormed(test, mill, ctrlPos, eastPart, "Protected part dismantle invalidated structure");
            } finally {
                border.setCenter(origX, origZ);
                border.setTransition(origDiameter);
            }

            PacketStructureBuildRequest.dismantle(ctrlPos).executeServer(player.connection);
            test.assertTrue(!mill.isStructureFormed(), "Legitimate survival dismantle left structure formed");
            test.assertEquals(Blocks.AIR, test.world().getBlockState(ctrlPos).getBlock(), "Controller remained");
            test.assertEquals(Blocks.AIR, test.world().getBlockState(eastPart).getBlock(), "East part remained");
        });
        test.succeedWhen(() -> true);
    }

    @GTGameTest(batch = "world")
    public static void buildWizardGuardsRealBuildsPreservesDryRunAndMatchesEvaluateToBuild(GTGameTestHelper test)
            throws IOException {
        BlockPos base = new BlockPos(10, 2, 10);
        MetaTileEntityDistillationTower tower = test.placeMTE(base, MetaTileEntities.DISTILLATION_TOWER, EnumFacing.NORTH);
        BlockPos ctrlPos = test.absolute(base);
        BlockPos eastPos = ctrlPos.east();

        withPlayer(test, ctrlPos, (player, channel) -> {
            ItemStack casings = MetaBlocks.METAL_CASING.getItemVariant(
                    BlockMetalCasing.MetalCasingType.STAINLESS_CLEAN, 64);
            player.inventory.mainInventory.set(1, casings.copy());
            player.setHeldItem(EnumHand.MAIN_HAND, MetaItems.MULTIBLOCK_BUILDER.getStackForm());

            Map<String, Integer> rawChannels = new LinkedHashMap<>();
            rawChannels.put(GTStructureChannels.STRUCTURE_HEIGHT.getName(), 99);
            rawChannels.put("unknown_channel", 5);

            drainOutbound(channel);
            player.setGameType(GameType.SPECTATOR);
            PacketStructureBuildRequest.execute(ctrlPos, rawChannels, null, false).executeServer(player.connection);
            OutboundCapture spectatorDenied = captureOutbound(channel, (byte) 1);
            test.assertEquals(0, spectatorDenied.placedCells, "Denied spectator build must send empty result response");
            test.assertEquals("gregtech.multiblock.build_wizard.build_denied", spectatorDenied.statusKey,
                    "Denied spectator build must notify player");
            test.assertEquals(ChatType.GAME_INFO, spectatorDenied.statusType, "Denied build notice must use actionbar");
            test.assertEquals(64, player.inventory.mainInventory.get(1).getCount(), "Spectator build consumed items");
            test.assertEquals(Blocks.AIR, test.world().getBlockState(eastPos).getBlock(), "Spectator placed block");

            drainOutbound(channel);
            player.setGameType(GameType.ADVENTURE);
            PacketStructureBuildRequest.execute(ctrlPos, rawChannels, null, false).executeServer(player.connection);
            OutboundCapture adventureDenied = captureOutbound(channel, (byte) 1);
            test.assertEquals(0, adventureDenied.placedCells, "Denied adventure build must send empty result response");
            test.assertEquals("gregtech.multiblock.build_wizard.build_denied", adventureDenied.statusKey,
                    "Denied adventure build must notify player");
            test.assertEquals(64, player.inventory.mainInventory.get(1).getCount(), "Adventure build consumed items");
            test.assertEquals(Blocks.AIR, test.world().getBlockState(eastPos).getBlock(), "Adventure placed block");

            drainOutbound(channel);
            player.setHeldItem(EnumHand.MAIN_HAND, ItemStack.EMPTY);
            player.setGameType(GameType.SPECTATOR);
            PacketStructureBuildRequest.evaluate(ctrlPos, 7, rawChannels, null, false).executeServer(player.connection);
            int evaluatedCells = captureOutbound(channel, (byte) 0).placedCells;
            test.assertTrue(evaluatedCells > 0, "Spectator EVALUATE without tool must still return positive bill");
            test.assertEquals(64, player.inventory.mainInventory.get(1).getCount(), "EVALUATE mutated inventory");
            test.assertEquals(Blocks.AIR, test.world().getBlockState(eastPos).getBlock(), "EVALUATE mutated world");

            drainOutbound(channel);
            PacketStructureBuildRequest.evaluate(ctrlPos, 8,
                    Collections.singletonMap(GTStructureChannels.STRUCTURE_HEIGHT.getName(), 0), null, false)
                    .executeServer(player.connection);
            int autoZeroCells = captureOutbound(channel, (byte) 0).placedCells;
            StructureBuildResult directBill = StructureBuildPlanner.evaluate(
                    player, tower, StructureOrientation.fromController(tower),
                    Collections.singletonMap(GTStructureChannels.STRUCTURE_HEIGHT.getName(), 11),
                    Collections.emptyMap(), false);
            test.assertEquals(directBill.getPlacedCells(), evaluatedCells,
                    "EVALUATE must clamp channels identically to sanitized build bill");
            test.assertEquals(directBill.getPlacedCells(), autoZeroCells,
                    "EVALUATE explicit 0 must preserve default max repeat count");

            player.setHeldItem(EnumHand.MAIN_HAND, MetaItems.MULTIBLOCK_BUILDER.getStackForm());
            player.setGameType(GameType.CREATIVE);
            WorldBorder border = test.world().getWorldBorder();
            double origX = border.getCenterX();
            double origZ = border.getCenterZ();
            double origDiameter = border.getDiameter();
            try {
                border.setCenter(ctrlPos.getX() - 1.0, ctrlPos.getZ() + 0.5);
                border.setTransition(4.0);
                test.assertTrue(test.world().isBlockModifiable(player, ctrlPos), "Controller must be modifiable");
                test.assertTrue(!test.world().isBlockModifiable(player, eastPos), "East cell must be outside border");

                PacketStructureBuildRequest.execute(ctrlPos, rawChannels, null, false)
                        .executeServer(player.connection);
                test.assertEquals(Blocks.AIR, test.world().getBlockState(eastPos).getBlock(),
                        "Creative build placed block outside world border");
            } finally {
                border.setCenter(origX, origZ);
                border.setTransition(origDiameter);
            }

            PacketStructureBuildRequest.clearCooldown(player.getUniqueID());
            BlockPos freshBase = new BlockPos(18, 2, 10);
            MetaTileEntityDistillationTower freshTower = test.placeMTE(
                    freshBase, MetaTileEntities.DISTILLATION_TOWER, EnumFacing.NORTH);
            BlockPos freshCtrlPos = test.absolute(freshBase);
            drainOutbound(channel);
            PacketStructureBuildRequest.execute(freshCtrlPos, rawChannels, null, false).executeServer(player.connection);
            int builtCells = captureOutbound(channel, (byte) 1).placedCells;
            test.assertTrue(builtCells > 0, "Legitimate creative build placed zero blocks");
            freshTower.checkStructurePattern();
            test.assertTrue(freshTower.isStructureFormed(), "Creative built Distillation Tower did not form");
        });
        test.succeedWhen(() -> true);
    }

    @FunctionalInterface
    private interface PlayerAction {
        void run(EntityPlayerMP player, EmbeddedChannel channel) throws IOException;
    }

    private static final class OutboundCapture {
        int placedCells = -1;
        String statusKey;
        ChatType statusType;
    }

    private static void withPlayer(GTGameTestHelper test, BlockPos pos, PlayerAction action) throws IOException {
        MinecraftServer server = test.world().getMinecraftServer();
        EntityPlayerMP player = new EntityPlayerMP(server, test.world(),
                new GameProfile(UUID.fromString("3b9f5194-41aa-4557-885d-c5d63e75f9f2"), "GTStructureGuardTest"),
                new PlayerInteractionManager(test.world()));
        player.setPosition(pos.getX() + 0.5, pos.getY(), pos.getZ() + 0.5);
        NetworkManager network = new NetworkManager(EnumPacketDirection.SERVERBOUND);
        EmbeddedChannel channel = new EmbeddedChannel(network);
        try {
            network.setConnectionState(EnumConnectionState.PLAY);
            NetworkDispatcher.allocAndSet(network, server.getPlayerList());
            new NetHandlerPlayServer(server, network, player);
            PacketStructureBuildRequest.clearCooldown(player.getUniqueID());
            action.run(player, channel);
        } finally {
            PacketStructureBuildRequest.clearCooldown(player.getUniqueID());
            channel.finishAndReleaseAll();
        }
    }

    private static void assertIntactFormed(GTGameTestHelper test, MultiblockControllerBase controller,
                                           BlockPos ctrlPos, BlockPos partPos, String message) {
        test.assertTrue(controller.isStructureFormed(), message);
        test.assertTrue(test.world().getBlockState(ctrlPos).getBlock() != Blocks.AIR, message);
        test.assertTrue(test.world().getBlockState(partPos).getBlock() != Blocks.AIR, message);
    }

    private static void drainOutbound(EmbeddedChannel channel) {
        Object packet;
        while ((packet = channel.readOutbound()) != null) {
            ReferenceCountUtil.release(packet);
        }
    }

    private static OutboundCapture captureOutbound(EmbeddedChannel channel, byte expectedKind) throws IOException {
        OutboundCapture capture = new OutboundCapture();
        Object outbound;
        while ((outbound = channel.readOutbound()) != null) {
            if (outbound instanceof FMLProxyPacket proxy) {
                PacketBuffer payload = new PacketBuffer(proxy.payload());
                try {
                    if (GTValues.MODID.equals(proxy.channel())) {
                        payload.readVarInt();
                        byte kind = payload.readByte();
                        int placedCells = payload.readVarInt();
                        if (kind == expectedKind) {
                            capture.placedCells = placedCells;
                        }
                    }
                } finally {
                    payload.release();
                }
            } else if (outbound instanceof SPacketChat chat) {
                PacketBuffer chatBuf = new PacketBuffer(Unpooled.buffer());
                try {
                    chat.writePacketData(chatBuf);
                    ITextComponent component = chatBuf.readTextComponent();
                    if (component instanceof TextComponentTranslation translation) {
                        capture.statusKey = translation.getKey();
                        capture.statusType = chat.getType();
                    }
                } finally {
                    chatBuf.release();
                }
            } else {
                ReferenceCountUtil.release(outbound);
            }
        }
        return capture;
    }

    private static MetaTileEntitySawMill formSawMill(GTGameTestHelper test, BlockPos base) {
        IBlockState frame = MetaBlocks.FRAMES.get(Materials.TreatedWood).getBlock(Materials.TreatedWood);
        IBlockState planks = MetaBlocks.PLANKS.getState(BlockGregPlanks.BlockType.TREATED_PLANK);
        for (int z = 0; z < 5; z++) {
            BlockPos row = base.south(z);
            for (int x : new int[] { -1, 1 }) {
                test.setBlock(row.add(x, 0, 0), MetaTileEntitySawMill.getCasingState());
                test.setBlock(row.add(x, 1, 0), frame);
            }
            if (z > 0 && z < 4) test.setBlock(row, planks);
            if (z == 1 || z == 3) {
                for (int x = -1; x <= 1; x++) test.setBlock(row.add(x, 2, 0), frame);
            }
        }
        test.placeMTE(base.west(), MetaTileEntities.ITEM_IMPORT_BUS[1], EnumFacing.NORTH);
        test.placeMTE(base.east(), MetaTileEntities.ITEM_EXPORT_BUS[1], EnumFacing.NORTH);
        test.placeMTE(base.south(4), MetaTileEntities.FLUID_IMPORT_HATCH[1], EnumFacing.SOUTH);
        MetaTileEntitySawMill mill = test.placeMTE(base, MetaTileEntities.SAW_MILL, EnumFacing.NORTH);
        test.formMultiblock(mill);
        return mill;
    }
}
