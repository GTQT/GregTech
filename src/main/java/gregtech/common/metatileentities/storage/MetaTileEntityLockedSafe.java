package gregtech.common.metatileentities.storage;

import gregtech.api.GTValues;
import gregtech.api.items.itemhandlers.GTItemStackHandler;
import gregtech.api.metatileentity.IFastRenderMetaTileEntity;
import gregtech.api.metatileentity.MetaTileEntity;
import gregtech.api.metatileentity.interfaces.IGregTechTileEntity;
import gregtech.api.mui.GTGuiTextures;
import gregtech.api.mui.GTGuis;
import gregtech.api.recipes.crafting.Component;
import gregtech.api.recipes.ingredients.GTRecipeInput;
import gregtech.api.recipes.ingredients.GTRecipeItemInput;
import gregtech.api.recipes.ingredients.GTRecipeOreInput;
import gregtech.api.util.GTUtility;
import gregtech.client.renderer.texture.Textures;
import gregtech.common.worldgen.LootTableHelper;
import gregtech.loaders.recipe.CraftingComponent;

import net.minecraft.client.renderer.texture.TextureAtlasSprite;
import net.minecraft.entity.player.EntityPlayer;
import net.minecraft.item.ItemStack;
import net.minecraft.nbt.NBTTagCompound;
import net.minecraft.network.PacketBuffer;
import net.minecraft.util.EnumFacing;
import net.minecraft.util.EnumHand;
import net.minecraft.util.ResourceLocation;
import net.minecraft.util.math.AxisAlignedBB;
import net.minecraft.world.WorldServer;
import net.minecraft.world.storage.loot.LootContext;
import net.minecraft.world.storage.loot.LootTable;
import net.minecraftforge.common.util.Constants.NBT;
import net.minecraftforge.fml.relauncher.Side;
import net.minecraftforge.fml.relauncher.SideOnly;
import net.minecraftforge.items.ItemStackHandler;
import net.minecraftforge.oredict.OreDictionary;

import codechicken.lib.raytracer.CuboidRayTraceResult;
import codechicken.lib.raytracer.IndexedCuboid6;
import codechicken.lib.render.CCRenderState;
import codechicken.lib.render.pipeline.ColourMultiplier;
import codechicken.lib.render.pipeline.IVertexOperation;
import codechicken.lib.vec.Cuboid6;
import codechicken.lib.vec.Matrix4;
import com.cleanroommc.modularui.api.drawable.IDrawable;
import com.cleanroommc.modularui.api.drawable.IKey;
import com.cleanroommc.modularui.drawable.DynamicDrawable;
import com.cleanroommc.modularui.drawable.Icon;
import com.cleanroommc.modularui.drawable.ItemDrawable;
import com.cleanroommc.modularui.factory.PosGuiData;
import com.cleanroommc.modularui.screen.ModularPanel;
import com.cleanroommc.modularui.screen.UISettings;
import com.cleanroommc.modularui.screen.viewport.ModularGuiContext;
import com.cleanroommc.modularui.theme.WidgetTheme;
import com.cleanroommc.modularui.theme.WidgetThemeEntry;
import com.cleanroommc.modularui.utils.Alignment;
import com.cleanroommc.modularui.value.DoubleValue;
import com.cleanroommc.modularui.value.sync.BooleanSyncValue;
import com.cleanroommc.modularui.value.sync.GenericSyncValue;
import com.cleanroommc.modularui.value.sync.IntSyncValue;
import com.cleanroommc.modularui.value.sync.PanelSyncManager;
import com.cleanroommc.modularui.value.sync.SyncHandlers;
import com.cleanroommc.modularui.widget.ParentWidget;
import com.cleanroommc.modularui.widgets.ProgressWidget;
import com.cleanroommc.modularui.widgets.slot.IOnSlotChanged;
import com.cleanroommc.modularui.widgets.slot.ItemSlot;
import com.cleanroommc.modularui.widgets.slot.ModularSlot;
import org.apache.commons.lang3.tuple.Pair;
import org.jetbrains.annotations.NotNull;

import java.util.List;
import java.util.Random;

import static gregtech.api.capability.GregtechDataCodes.UPDATE_CONTENTS_SEED;
import static gregtech.api.capability.GregtechDataCodes.UPDATE_LOCKED_STATE;

public class MetaTileEntityLockedSafe extends MetaTileEntity implements IFastRenderMetaTileEntity {

    private static final int MAX_UNLOCK_PROGRESS = 100;
    private static final IndexedCuboid6 COLLISION_BOX = new IndexedCuboid6(null,
            new Cuboid6(3 / 16.0, 0 / 16.0, 3 / 16.0, 13 / 16.0, 14 / 16.0, 13 / 16.0));
    private static Component[] ALLOWED_COMPONENTS;
    private final ItemStackHandler unlockComponents = new GTItemStackHandler(this, 2);
    private final GTItemStackHandler safeLootInventory = new GTItemStackHandler(this, 27);
    private int unlockProgress = -1;
    private int unlockComponentTier = 1;
    private boolean isSafeUnlocked = false;
    private long unlockComponentsSeed = 0L;
    private final GTItemStackHandler unlockInventory = new GTItemStackHandler(this, 2) {

        @NotNull
        @Override
        public ItemStack insertItem(int slot, @NotNull ItemStack stack, boolean simulate) {
            int maxStackSize = LockedSafeUnlock.insertionAllowance(getUnlockComponents(), unlockInventory, stack);
            if (maxStackSize == 0) return stack;
            int maxAmount = Math.min(maxStackSize, stack.getCount());
            int remainder = stack.getCount() - maxAmount;
            stack = stack.copy();
            stack.setCount(maxAmount);
            int addAmount = super.insertItem(slot, stack, simulate).getCount();
            int totalAmount = remainder + addAmount;
            return totalAmount == 0 ? ItemStack.EMPTY : GTUtility.copy(totalAmount, stack);
        }

        @Override
        public void onContentsChanged(int slot) {
            super.onContentsChanged(slot);
            recheckUnlockItemsAndUnlock();
        }
    };
    private float doorAngle = 0.0f;
    private float prevDoorAngle = 0.0f;
    public MetaTileEntityLockedSafe(ResourceLocation metaTileEntityId) {
        super(metaTileEntityId);
    }

    @Override
    public void clearMachineInventory(List<ItemStack> itemBuffer) {
        if (isSafeUnlocked()) {
            clearInventory(itemBuffer, safeLootInventory);
        }
    }

    @Override
    public MetaTileEntity createMetaTileEntity(IGregTechTileEntity tileEntity) {
        return new MetaTileEntityLockedSafe(metaTileEntityId);
    }

    @Override
    public void update() {
        super.update();
        updateOpenVisualAnimation();
        updateOpenProgress();
    }

    @Override
    public boolean onRightClick(EntityPlayer playerIn, EnumHand hand, EnumFacing facing,
                                CuboidRayTraceResult hitResult) {
        generateUnlockComponents();
        return super.onRightClick(playerIn, hand, facing, hitResult);
    }

    @Override
    public void addCollisionBoundingBox(List<IndexedCuboid6> collisionList) {
        collisionList.add(COLLISION_BOX);
    }

    @Override
    public boolean shouldDropWhenDestroyed() {
        return false;
    }

    @Override
    public float getBlockHardness() {
        return isSafeUnlocked() ? 6.0f : -1.0f;
    }

    @Override
    public float getBlockResistance() {
        return 6000000.0F;
    }

    private void generateUnlockComponents() {
        if (getWorld() != null && !getWorld().isRemote && unlockComponentsSeed == 0L) {
            setUnlockComponentsSeed(new Random().nextLong());
        }
    }

    private void updateDisplayUnlockComponents() {
        GTRecipeInput[] unlockComponents = getUnlockComponents();
        for (int i = 0; i < Math.min(this.unlockComponents.getSlots(), unlockComponents.length); i++) {
            if (unlockComponents[i].isOreDict()) {
                List<ItemStack> ores = OreDictionary
                        .getOres(OreDictionary.getOreName(unlockComponents[i].getOreDict()));
                this.unlockComponents.setStackInSlot(i, ores.isEmpty() ? ItemStack.EMPTY : ores.get(0));
            } else {
                ItemStack[] stacks = unlockComponents[i].getInputStacks();
                this.unlockComponents.setStackInSlot(i,
                        stacks != null && stacks.length > 0 ? stacks[0] : ItemStack.EMPTY);
            }
        }
    }

    private GTRecipeInput[] getUnlockComponents() {
        if (ALLOWED_COMPONENTS == null)
            ALLOWED_COMPONENTS = new Component[] { CraftingComponent.PUMP, CraftingComponent.CONVEYOR,
                    CraftingComponent.EMITTER, CraftingComponent.SENSOR };

        Random random = new Random(unlockComponentsSeed);
        return new GTRecipeInput[] {
                new GTRecipeOreInput(CraftingComponent.CIRCUIT.getIngredient(unlockComponentTier).toString()),
                new GTRecipeItemInput((ItemStack) ALLOWED_COMPONENTS[random.nextInt(ALLOWED_COMPONENTS.length)]
                        .getIngredient(unlockComponentTier)),
        };
    }

    private void recheckUnlockItemsAndUnlock() {
        if (getWorld() != null && !getWorld().isRemote && !isSafeUnlocked() &&
                unlockProgress == -1 && LockedSafeUnlock.hasRequiredItems(getUnlockComponents(), unlockInventory)) {
            this.unlockProgress++;
            markDirty();
        }
    }

    private void updateOpenProgress() {
        if (getWorld() != null && !getWorld().isRemote && unlockProgress >= 0 && unlockProgress < MAX_UNLOCK_PROGRESS) {
            ++this.unlockProgress;
            markDirty();
            if (unlockProgress >= MAX_UNLOCK_PROGRESS) {
                generateChestContents();
                setSafeUnlocked(true);
            }
        }
    }

    private void generateChestContents() {
        ResourceLocation lootTableLocation = GTUtility.gregtechId("chests/abandoned_safe_" + unlockComponentTier);
        WorldServer worldServer = (WorldServer) getWorld();
        LootTable lootTable = worldServer.getLootTableManager().getLootTableFromLocation(lootTableLocation);
        LootContext lootContext = new LootContext.Builder(worldServer).build();
        Random random = new Random();
        List<ItemStack> loots = lootTable.generateLootForPools(random, lootContext);
        LootTableHelper.fillInventory(safeLootInventory, random, loots);
    }

    private void updateOpenVisualAnimation() {
        this.prevDoorAngle = doorAngle;
        if ((!isSafeUnlocked && this.doorAngle > 0.0F) ||
                (isSafeUnlocked && this.doorAngle < 1.0F)) {
            if (isSafeUnlocked) {
                this.doorAngle += 0.1F;
            } else {
                this.doorAngle -= 0.1F;
            }
            if (this.doorAngle > 1.0F) {
                this.doorAngle = 1.0F;
            } else if (this.doorAngle < 0.0F) {
                this.doorAngle = 0.0F;
            }
        }
    }

    public boolean isSafeUnlocked() {
        return isSafeUnlocked;
    }

    public void setSafeUnlocked(boolean safeUnlocked) {
        this.isSafeUnlocked = safeUnlocked;
        if (getWorld() != null && !getWorld().isRemote) {
            writeCustomData(UPDATE_LOCKED_STATE, buf -> buf.writeBoolean(safeUnlocked));
            notifyBlockUpdate();
            markDirty();
        }
    }

    protected void setUnlockComponentsSeed(long unlockComponentsSeed) {
        this.unlockComponentsSeed = unlockComponentsSeed;
        if (getWorld() != null && !getWorld().isRemote) {
            updateDisplayUnlockComponents();
            writeCustomData(UPDATE_CONTENTS_SEED, buf -> buf.writeVarLong(unlockComponentsSeed));
            markDirty();
        }
    }

    @Override
    public void writeInitialSyncData(PacketBuffer buf) {
        super.writeInitialSyncData(buf);
        buf.writeVarInt(unlockComponentTier);
        buf.writeBoolean(isSafeUnlocked);
        buf.writeFloat(doorAngle);
        buf.writeVarLong(unlockComponentsSeed);
    }

    @Override
    public void receiveInitialSyncData(PacketBuffer buf) {
        super.receiveInitialSyncData(buf);
        this.unlockComponentTier = buf.readVarInt();
        this.isSafeUnlocked = buf.readBoolean();
        this.doorAngle = buf.readFloat();
        this.prevDoorAngle = doorAngle;
        this.unlockComponentsSeed = buf.readVarLong();
    }

    @Override
    public void receiveCustomData(int dataId, PacketBuffer buf) {
        super.receiveCustomData(dataId, buf);
        if (dataId == UPDATE_LOCKED_STATE) {
            this.isSafeUnlocked = buf.readBoolean();
        } else if (dataId == UPDATE_CONTENTS_SEED) {
            this.unlockComponentsSeed = buf.readVarLong();
        }
    }

    @Override
    public void initFromItemStackData(NBTTagCompound itemStack) {
        super.initFromItemStackData(itemStack);
        if (itemStack.hasKey("ComponentTier", NBT.TAG_ANY_NUMERIC)) {
            this.unlockComponentTier = clampComponentTier(itemStack.getInteger("ComponentTier"));
        }
    }

    private static int clampComponentTier(int tier) {
        return Math.max(GTValues.LV, Math.min(GTValues.UHV, tier));
    }

    @Override
    public NBTTagCompound writeToNBT(NBTTagCompound data) {
        data = super.writeToNBT(data);
        data.setInteger("UnlockProgress", unlockProgress);
        data.setInteger("ComponentTier", unlockComponentTier);
        data.setBoolean("Unlocked", isSafeUnlocked);

        data.setLong("UnlockComponentsSeed", unlockComponentsSeed);
        data.setTag("UnlockInventory", unlockInventory.serializeNBT());
        data.setTag("LootInventory", safeLootInventory.serializeNBT());
        return data;
    }

    @Override
    public void readFromNBT(NBTTagCompound data) {
        super.readFromNBT(data);
        this.unlockProgress = data.hasKey("UnlockProgress", NBT.TAG_ANY_NUMERIC) ?
                data.getInteger("UnlockProgress") : -1;
        this.unlockComponentTier = data.hasKey("ComponentTier", NBT.TAG_ANY_NUMERIC) ?
                clampComponentTier(data.getInteger("ComponentTier")) : GTValues.LV;
        this.isSafeUnlocked = data.getBoolean("Unlocked");

        this.unlockComponentsSeed = data.getLong("UnlockComponentsSeed");
        this.unlockInventory.deserializeNBT(data.getCompoundTag("UnlockInventory"));
        this.safeLootInventory.deserializeNBT(data.getCompoundTag("LootInventory"));
        updateDisplayUnlockComponents();
    }

    @SideOnly(Side.CLIENT)
    @Override
    public void renderMetaTileEntity(CCRenderState renderState, Matrix4 translation, IVertexOperation[] pipeline) {}

    @SideOnly(Side.CLIENT)
    @Override
    public void renderMetaTileEntityFast(CCRenderState renderState, Matrix4 translation, float partialTicks) {
        ColourMultiplier colourMultiplier = new ColourMultiplier(
                GTUtility.convertRGBtoOpaqueRGBA_CL(GTValues.VC[unlockComponentTier]));
        float angle = prevDoorAngle + (doorAngle - prevDoorAngle) * partialTicks;
        angle = 1.0f - (1.0f - angle) * (1.0f - angle) * (1.0f - angle);
        float resultDoorAngle = angle * 120.0f;
        Textures.SAFE.render(renderState, translation, new IVertexOperation[] { colourMultiplier }, getFrontFacing(),
                resultDoorAngle);
    }

    @SideOnly(Side.CLIENT)
    @Override
    public Pair<TextureAtlasSprite, Integer> getParticleTexture() {
        return Pair.of(Textures.SAFE.getParticleTexture(), GTValues.VC[unlockComponentTier]);
    }

    @Override
    public boolean isOpaqueCube() {
        return false;
    }

    @Override
    public int getLightOpacity() {
        return 1;
    }

    @Override
    public AxisAlignedBB getRenderBoundingBox() {
        return new AxisAlignedBB(getPos().add(-1, 0, -1), getPos().add(2, 1, 2));
    }

    @Override
    public boolean usesMui2() {
        return true;
    }

    @Override
    public ModularPanel buildUI(PosGuiData data, PanelSyncManager syncManager, UISettings settings) {
        IntSyncValue progress = new IntSyncValue(() -> unlockProgress);
        BooleanSyncValue unlocked = new BooleanSyncValue(this::isSafeUnlocked);
        syncManager.syncValue("unlock_progress", progress);
        syncManager.syncValue("unlocked", unlocked);

        ParentWidget<?> locked = new ParentWidget<>().name("locked").pos(0, 0).size(176, 79);
        ParentWidget<?> loot = new ParentWidget<>().name("loot").pos(0, 0).size(176, 79);
        Runnable updateVisibility = () -> {
            locked.setEnabled(!unlocked.getBoolValue() && progress.getIntValue() < 0);
            loot.setEnabled(unlocked.getBoolValue());
        };
        progress.setChangeListener(updateVisibility);
        unlocked.setChangeListener(updateVisibility);
        updateVisibility.run();

        locked.child(GTGuiTextures.DISPLAY.asWidget().pos(14, 13).size(148, 58));
        locked.child(IKey.lang("gregtech.machine.locked_safe.malfunctioning")
                .alignment(Alignment.Center).asWidget().pos(20, 17).size(136, 9));
        locked.child(IKey.lang("gregtech.machine.locked_safe.requirements")
                .alignment(Alignment.Center).asWidget().pos(20, 29).size(136, 9));
        for (int i = 0; i < unlockInventory.getSlots(); i++) {
            final int slotIndex = i;
            GenericSyncValue<ItemStack> requirement = GenericSyncValue.forItem(
                    () -> unlockComponents.getStackInSlot(slotIndex), null);
            syncManager.syncValue("unlock_requirement_" + slotIndex, requirement);
            ItemDrawable ghostItem = new ItemDrawable();
            Icon ghostIcon = ghostItem.asIcon().alignment(Alignment.Center);

            ModularSlot input = SyncHandlers.itemSlot(unlockInventory, slotIndex).accessibility(true, false)
                    .filter(stack -> syncManager.isClient() ? locked.isEnabled() :
                            !isSafeUnlocked() && unlockProgress < 0)
                    .singletonSlotGroup().changeListener(trackChanges(unlockInventory, slotIndex));
            locked.child(new ItemSlot().slot(input).pos(70 + 18 * i, 46).background(GTGuiTextures.SLOT)
                    .overlay(new DynamicDrawable(() -> {
                        if (!input.getStack().isEmpty()) return IDrawable.EMPTY;
                        ghostItem.setItem(requirement.getValue());
                        return ghostIcon;
                    })));
        }

        loot.child(GTGuiTextures.DISPLAY.asWidget().pos(5, 5).size(166, 74));
        for (int i = 0; i < safeLootInventory.getSlots(); i++) {
            ModularSlot output = new ModularSlot(safeLootInventory, i) {
                @Override
                public boolean canTakeStack(EntityPlayer player) {
                    return (syncManager.isClient() ? unlocked.getBoolValue() : isSafeUnlocked()) &&
                            super.canTakeStack(player);
                }
            }.accessibility(false, true).canDragInto(false).changeListener(trackChanges(safeLootInventory, i));
            loot.child(new ItemSlot().slot(output).pos(8 + i % 9 * 18, 15 + i / 9 * 18)
                    .disableThemeBackground(true).disableHoverThemeBackground(true));
        }

        return GTGuis.createPanel(this, 176, 176)
                .child(new UnlockProgressBar(progress))
                .bindPlayerInventory()
                .child(loot)
                .child(locked);
    }

    private static final class UnlockProgressBar extends ProgressWidget {

        private UnlockProgressBar(IntSyncValue progress) {
            pos(5, 5).size(166, 74);
            texture(GTGuiTextures.PROGRESS_BAR_UNLOCK, 74);
            direction(ProgressWidget.Direction.UP);
            value(new DoubleValue.Dynamic(() -> 0.2 + (progress.getIntValue() / (MAX_UNLOCK_PROGRESS * 1.0)) * 0.8,
                    null));
        }

        @SideOnly(Side.CLIENT)
        @Override
        public void draw(ModularGuiContext context, WidgetThemeEntry<?> entry) {
            WidgetTheme theme = getActiveWidgetTheme(entry, isHovering());
            getEmptyTexture().draw(context, 0, 0, getArea().width, getArea().height, theme);
            float covered = getProgressUV(1.0f - getCurrentProgress());
            if (covered > 0) {
                getFullTexture()[0].drawSubArea(0, 0, getArea().width, getArea().height * covered,
                        0, 0, 1, covered, theme);
            }
        }
    }

    private static IOnSlotChanged trackChanges(GTItemStackHandler inventory, int index) {
        return (stack, amountOnly, client, init) -> {
            if (!client && !init && (amountOnly || stack.isEmpty())) inventory.onContentsChanged(index);
        };
    }

    @Override
    public boolean canPlaceCoverOnSide(@NotNull EnumFacing side) {
        return false;
    }

    @Override
    public boolean canRenderMachineGrid(@NotNull ItemStack mainHandStack, @NotNull ItemStack offHandStack) {
        return false;
    }

    @Override
    public boolean showToolUsages() {
        return false;
    }


}
