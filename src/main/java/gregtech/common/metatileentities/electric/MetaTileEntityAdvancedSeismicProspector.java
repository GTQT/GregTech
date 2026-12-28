package gregtech.common.metatileentities.electric;

import gregtech.api.capability.IDataStickIntractable;
import gregtech.api.metatileentity.MetaTileEntity;
import gregtech.api.metatileentity.TieredMetaTileEntity;
import gregtech.api.metatileentity.interfaces.IGregTechTileEntity;
import gregtech.api.unification.OreDictUnifier;
import gregtech.api.unification.material.Materials;
import gregtech.api.unification.stack.MaterialStack;
import gregtech.api.util.AdvancedProspectionData;
import gregtech.api.util.GTUtility;
import gregtech.api.worldgen.bedrockFluids.BedrockFluidVeinHandler;
import gregtech.api.worldgen.generator.WorldHeightCompat;
import gregtech.client.renderer.texture.Textures;
import gregtech.common.blocks.MetaBlocks;
import gregtech.common.items.MetaItems;

import net.minecraft.block.Block;
import net.minecraft.block.state.IBlockState;
import net.minecraft.client.resources.I18n;
import net.minecraft.entity.player.EntityPlayer;
import net.minecraft.init.Blocks;
import net.minecraft.item.ItemStack;
import net.minecraft.util.EnumFacing;
import net.minecraft.util.EnumHand;
import net.minecraft.util.ResourceLocation;
import net.minecraft.util.math.BlockPos;
import net.minecraft.util.math.BlockPos.MutableBlockPos;
import net.minecraft.util.text.TextComponentTranslation;
import net.minecraft.world.World;
import net.minecraftforge.fluids.Fluid;
import net.minecraftforge.fluids.FluidStack;
import net.minecraftforge.fluids.capability.CapabilityFluidHandler;
import net.minecraftforge.fluids.capability.IFluidHandlerItem;
import net.minecraftforge.fluids.capability.IFluidTankProperties;
import net.minecraftforge.fml.relauncher.Side;
import net.minecraftforge.fml.relauncher.SideOnly;

import codechicken.lib.raytracer.CuboidRayTraceResult;
import codechicken.lib.render.CCRenderState;
import codechicken.lib.render.pipeline.IVertexOperation;
import codechicken.lib.vec.Matrix4;
import org.jetbrains.annotations.NotNull;
import org.jetbrains.annotations.Nullable;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

/**
 * GT5U Advanced Seismic Prospector.
 */
public class MetaTileEntityAdvancedSeismicProspector extends TieredMetaTileEntity implements IDataStickIntractable {

    private static final int NORMAL_WORK_TICKS = 800;
    private static final int CREATIVE_WORK_TICKS = 20;

    private final int radius;
    private final int step;
    private boolean ready;
    private int progressTicks;

    public MetaTileEntityAdvancedSeismicProspector(ResourceLocation metaTileEntityId, int tier, int radius, int step) {
        super(metaTileEntityId, tier);
        this.radius = radius;
        this.step = step;
    }

    @Override
    public MetaTileEntity createMetaTileEntity(IGregTechTileEntity tileEntity) {
        return new MetaTileEntityAdvancedSeismicProspector(metaTileEntityId, getTier(), radius, step);
    }

    @Override
    protected boolean openGUIOnRightClick() {
        return false;
    }

    @Override
    public boolean isActive() {
        return progressTicks > 0;
    }

    @Override
    public void update() {
        super.update();
        if (getWorld().isRemote) return;
        if (progressTicks > 0) {
            progressTicks--;
            if (progressTicks == 0) {
                markDirty();
            }
        }
    }

    @Override
    public boolean onRightClick(EntityPlayer playerIn, EnumHand hand, EnumFacing facing,
                                CuboidRayTraceResult hitResult) {
        if (!getWorld().isRemote && !ready) {
            ItemStack held = playerIn.getHeldItem(hand);
            if (tryConsumeExplosive(playerIn, held)) {
                ready = true;
                progressTicks = playerIn.capabilities.isCreativeMode ? CREATIVE_WORK_TICKS : NORMAL_WORK_TICKS;
                markDirty();
                playerIn.sendStatusMessage(
                        new TextComponentTranslation("gregtech.machine.seismic_prospector.activated"), true);
                return true;
            }
        }
        return super.onRightClick(playerIn, hand, facing, hitResult);
    }

    private boolean tryConsumeExplosive(EntityPlayer player, ItemStack held) {
        if (consumeHeld(player, held, Blocks.TNT, 16)) return true;
        if (consumeHeld(player, held, MetaBlocks.ITNT, 8)) return true;
        if (consumeGlycerylTrinitrate(player, held, 4)) return true;
        return consumeHeld(player, held, MetaBlocks.POWDERBARREL, 2);
    }

    private static boolean consumeHeld(EntityPlayer player, ItemStack held, Block block, int count) {
        if (held.getItem() != net.minecraft.item.Item.getItemFromBlock(block) || held.getCount() < count) {
            return false;
        }
        if (!player.capabilities.isCreativeMode) {
            held.shrink(count);
        }
        return true;
    }

    private static boolean consumeGlycerylTrinitrate(EntityPlayer player, ItemStack held, int count) {
        if (!MetaItems.FLUID_CELL.isItemEqual(held) || held.getCount() < count) return false;
        IFluidHandlerItem handler = held.getCapability(CapabilityFluidHandler.FLUID_HANDLER_ITEM_CAPABILITY, null);
        if (handler == null) return false;
        IFluidTankProperties[] properties = handler.getTankProperties();
        if (properties.length == 0 || properties[0] == null) return false;
        FluidStack content = properties[0].getContents();
        if (content == null || content.getFluid() != Materials.GlycerylTrinitrate.getFluid() ||
                content.amount != 1000) {
            return false;
        }
        if (!player.capabilities.isCreativeMode) {
            held.shrink(count);
        }
        return true;
    }

    @Override
    public void onDataStickLeftClick(EntityPlayer player, ItemStack dataStick) {}

    @Override
    public boolean onDataStickRightClick(EntityPlayer player, ItemStack dataStick) {
        if (getWorld().isRemote || !ready || progressTicks > 0) return false;
        if (!MetaItems.TOOL_DATA_STICK.isItemEqual(dataStick) || dataStick.getCount() != 1) return false;

        ready = false;
        markDirty();

        HashMap<String, Integer> ores = new HashMap<>(36);
        prospectOres(ores);
        ArrayList<String> oils = new ArrayList<>(9);
        prospectOils(oils);

        AdvancedProspectionData.writeRaw(dataStick, getTier(), getPos().getX(), getPos().getY(), getPos().getZ(),
                getWorld().provider.getDimension(), oils, sortByValueToList(ores), radius);
        player.sendStatusMessage(
                new TextComponentTranslation("gregtech.machine.seismic_prospector.data_written"), true);
        return true;
    }

    private void prospectOres(Map<String, Integer> ores) {
        World world = getWorld();
        BlockPos machinePos = getPos();
        int leftX = machinePos.getX() - radius;
        int rightX = leftX + 2 * radius;
        int leftZ = machinePos.getZ() - radius;
        int rightZ = leftZ + 2 * radius;
        int minY = WorldHeightCompat.minY(world);
        MutableBlockPos pos = new MutableBlockPos();

        for (int x = leftX; x <= rightX; x += step) {
            if (Math.abs(x >> 4) % 3 != 1) continue;
            for (int z = leftZ; z <= rightZ; z += step) {
                if (Math.abs(z >> 4) % 3 != 1) continue;

                int chunkX = (x >> 4) << 4;
                int chunkZ = (z >> 4) << 4;
                ores.put((chunkX + 8) + "," + (chunkZ + 8) + " --------", 1);
                for (int y = machinePos.getY(); y >= minY; y--) {
                    pos.setPos(x, y, z);
                    String ore = getOreName(world.getBlockState(pos));
                    if (ore != null) {
                        String key = (chunkX + 8) + "," + (chunkZ + 8) + " has " + ore;
                        ores.merge(key, 1, Integer::sum);
                    }
                }
            }
        }
    }

    @Nullable
    private static String getOreName(IBlockState state) {
        ItemStack stack = GTUtility.toItem(state);
        if (!GTUtility.isOre(stack)) return null;
        MaterialStack materialStack = OreDictUnifier.getMaterial(stack);
        if (materialStack != null && materialStack.material != null) {
            return materialStack.material.getLocalizedName();
        }
        return stack.getDisplayName();
    }

    private void prospectOils(List<String> oils) {
        World world = getWorld();
        int fieldChunkX = Math.floorDiv(getPos().getX(), 16 * 8) * 8;
        int fieldChunkZ = Math.floorDiv(getPos().getZ(), 16 * 8) * 8;
        int fieldIndex = 0;

        for (int z = -1; z <= 1; z++) {
            for (int x = -1; x <= 1; x++) {
                fieldIndex++;
                int min = Integer.MAX_VALUE;
                int max = Integer.MIN_VALUE;
                Fluid fluid = null;
                for (int i = 0; i < 8; i++) {
                    for (int j = 0; j < 8; j++) {
                        int chunkX = fieldChunkX + x * 8 + i;
                        int chunkZ = fieldChunkZ + z * 8 + j;
                        Fluid found = BedrockFluidVeinHandler.getFluidInChunk(world, chunkX, chunkZ);
                        if (found == null) continue;
                        int yield = BedrockFluidVeinHandler.getFluidYield(world, chunkX, chunkZ);
                        if (fluid == null) fluid = found;
                        if (yield < min) min = yield;
                        if (yield > max) max = yield;
                    }
                }
                if (fluid == null) {
                    oils.add(fieldIndex + ",0-0,None");
                } else {
                    oils.add(fieldIndex + "," + min + "-" + max + ","
                            + fluid.getLocalizedName(new FluidStack(fluid, 1)));
                }
            }
        }
    }

    private static List<String> sortByValueToList(Map<String, Integer> map) {
        List<Map.Entry<String, Integer>> entries = new ArrayList<>(map.entrySet());
        entries.sort((first, second) -> Integer.compare(second.getValue(), first.getValue()));
        List<String> result = new ArrayList<>(entries.size());
        for (Map.Entry<String, Integer> entry : entries) {
            result.add(entry.getKey());
        }
        return result;
    }

    @SideOnly(Side.CLIENT)
    @Override
    public void addInformation(ItemStack stack, @Nullable World world, @NotNull List<String> tooltip,
                               boolean advanced) {
        tooltip.add(I18n.format("gregtech.machine.seismic_prospector.tooltip.1", radius * 2, radius * 2));
        tooltip.add(I18n.format("gregtech.machine.seismic_prospector.tooltip.2"));
        tooltip.add(I18n.format("gregtech.machine.seismic_prospector.tooltip.3"));
    }

    @Override
    public void renderMetaTileEntity(CCRenderState renderState, Matrix4 translation, IVertexOperation[] pipeline) {
        super.renderMetaTileEntity(renderState, translation, pipeline);
        if (isActive()) {
            Textures.SEISMIC_PROSPECTOR_ACTIVE_OVERLAY.renderOrientedState(renderState, translation, pipeline,
                    getFrontFacing(), true, true);
        } else {
            Textures.SEISMIC_PROSPECTOR_OVERLAY.renderOrientedState(renderState, translation, pipeline,
                    getFrontFacing(), false, true);
        }
    }
}
