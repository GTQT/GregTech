package gregtech.common.metatileentities.multi.multiblockpart;

import gregtech.api.gui.ModularUI;
import gregtech.api.metatileentity.MetaTileEntity;
import gregtech.api.metatileentity.interfaces.IGregTechTileEntity;
import gregtech.api.metatileentity.multiblock.AbilityInstances;
import gregtech.api.metatileentity.multiblock.IFissionReactorHatch;
import gregtech.api.metatileentity.multiblock.IMultiblockAbilityPart;
import gregtech.api.metatileentity.multiblock.MultiblockAbility;
import gregtech.api.metatileentity.multiblock.SCMultiblockAbility;
import gregtech.api.metatileentity.multiblock.nuclear.fission.IModeratorStats;
import gregtech.api.metatileentity.multiblock.nuclear.fission.ModeratorRegistry;
import gregtech.client.renderer.ICubeRenderer;
import gregtech.client.renderer.texture.Textures;
import gregtech.common.blocks.BlockFissionCasing;
import gregtech.common.blocks.MetaBlocks;

import net.minecraft.block.state.IBlockState;
import net.minecraft.client.resources.I18n;
import net.minecraft.entity.player.EntityPlayer;
import net.minecraft.item.ItemStack;
import net.minecraft.util.ResourceLocation;
import net.minecraft.util.math.BlockPos;
import net.minecraft.world.World;

import codechicken.lib.render.CCRenderState;
import codechicken.lib.render.pipeline.IVertexOperation;
import codechicken.lib.vec.Matrix4;
import lombok.Getter;
import org.jetbrains.annotations.NotNull;
import org.jetbrains.annotations.Nullable;

import java.util.List;

public class MetaTileEntityModeratorPort extends MetaTileEntityMultiblockNotifiablePart
        implements IFissionReactorHatch,
        IMultiblockAbilityPart<MetaTileEntityModeratorPort> {

    @Getter
    private IModeratorStats moderator;

    public MetaTileEntityModeratorPort(ResourceLocation metaTileEntityId) {
        super(metaTileEntityId, 4, false);
    }

    @Override
    public MetaTileEntity createMetaTileEntity(IGregTechTileEntity tileEntity) {
        return new MetaTileEntityModeratorPort(metaTileEntityId);
    }

    @Override
    protected ModularUI createUI(EntityPlayer entityPlayer) {
        return null;
    }

    @Override
    protected boolean openGUIOnRightClick() {
        return false;
    }

    @Override
    public boolean checkValidity(int depth) {
        if (getWorld() == null || this.getPos() == null) {
            this.moderator = null;
            return false;
        }
        BlockPos.MutableBlockPos pos = new BlockPos.MutableBlockPos(this.getPos());
        if (!getWorld().isBlockLoaded(pos.move(this.frontFacing.getOpposite()), false)) {
            this.moderator = null;
            return false;
        }
        IBlockState defaultState = getWorld().getBlockState(pos);
        IModeratorStats stats = ModeratorRegistry.getModerator(defaultState);
        this.moderator = stats;
        if (stats == null) {
            return false;
        }
        for (int i = 2; i < depth; i++) {
            if (!getWorld().isBlockLoaded(pos.move(this.frontFacing.getOpposite()), false) ||
                    !getWorld().getBlockState(pos).equals(defaultState)) {
                return false;
            }
        }
        if (!getWorld().isBlockLoaded(pos.move(this.frontFacing.getOpposite()), false)) {
            return false;
        }
        return getWorld().getBlockState(pos) ==
                MetaBlocks.FISSION_CASING.getState(BlockFissionCasing.FissionCasingType.REACTOR_VESSEL);
    }

    @Override
    public MultiblockAbility<MetaTileEntityModeratorPort> getAbility() {
        return SCMultiblockAbility.MODERATOR_PORT;
    }

    @Override
    public void registerAbilities(@NotNull AbilityInstances abilityInstances) {
        abilityInstances.add(this);
    }


    @Override
    public void addInformation(ItemStack stack, @Nullable World world, @NotNull List<String> tooltip,
                               boolean advanced) {
        super.addInformation(stack, world, tooltip, advanced);
        tooltip.add(I18n.format(this.getMetaName() + ".tooltip.1"));
    }

    @Override
    public void renderMetaTileEntity(CCRenderState renderState, Matrix4 translation, IVertexOperation[] pipeline) {
        super.renderMetaTileEntity(renderState, translation, pipeline);
        Textures.MODERATOR_PORT.renderSided(getFrontFacing(), renderState, translation, pipeline);
    }

    @Override
    public ICubeRenderer getBaseTexture() {
        return Textures.FISSION_REACTOR_TEXTURE;
    }
}
