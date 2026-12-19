package gregtech.common.items.behaviors;

import gregtech.testutil.FluidSyncTestFixtures;
import gregtech.testutil.StructureGuardTestSupport;

import net.minecraft.entity.player.EntityPlayer;
import net.minecraft.init.Bootstrap;
import net.minecraft.init.Blocks;
import net.minecraft.init.Items;
import net.minecraft.item.Item;
import net.minecraft.item.ItemStack;
import net.minecraft.nbt.NBTTagCompound;
import net.minecraft.util.ActionResult;
import net.minecraft.util.EnumActionResult;
import net.minecraft.util.EnumFacing;
import net.minecraft.util.EnumHand;
import net.minecraft.util.math.BlockPos;
import net.minecraft.world.World;

import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotSame;
import static org.junit.jupiter.api.Assertions.assertTrue;

class FacadeAndToolkitBehaviorTest {

    @BeforeAll
    static void bootstrap() {
        Bootstrap.register();
    }

    @Test
    void facadeItem_defaultsToStoneForMissingOrCorruptNbt() {
        FacadeItem facade = new FacadeItem();
        ItemStack carrier = new ItemStack(Items.PAPER);
        assertEquals(Item.getItemFromBlock(Blocks.STONE), FacadeItem.getFacadeStack(carrier).getItem());

        NBTTagCompound root = new NBTTagCompound();
        root.setString("Facade", "not-a-compound");
        carrier.setTagCompound(root);
        assertEquals(Item.getItemFromBlock(Blocks.STONE), FacadeItem.getFacadeStack(carrier).getItem());

        root.setTag("Facade", new NBTTagCompound());
        assertEquals(Item.getItemFromBlock(Blocks.STONE), FacadeItem.getFacadeStack(carrier).getItem());
        root.setTag("Facade", new ItemStack(Items.APPLE).writeToNBT(new NBTTagCompound()));
        assertEquals(Item.getItemFromBlock(Blocks.STONE), FacadeItem.getFacadeStack(carrier).getItem());
        assertTrue(facade.getItemSubType(carrier).startsWith("minecraft:stone@"));
    }

    @Test
    void facadeItem_storesValidFacadeAsSingleCopyAndRejectsInvalidFacade() {
        ItemStack carrier = new ItemStack(Items.PAPER);
        ItemStack source = new ItemStack(Blocks.STONE, 16);
        FacadeItem.setFacadeStack(carrier, source);
        assertEquals(16, source.getCount());
        ItemStack stored = FacadeItem.getFacadeStack(carrier);
        assertEquals(Item.getItemFromBlock(Blocks.STONE), stored.getItem());
        assertEquals(1, stored.getCount());

        FacadeItem.setFacadeStack(carrier, new ItemStack(Items.APPLE, 4));
        assertEquals(Item.getItemFromBlock(Blocks.STONE), FacadeItem.getFacadeStack(carrier).getItem());
    }

    @Test
    void programmingToolkit_getContainerItemReturnsSingleCopy() {
        ProgrammingToolkit toolkit = new ProgrammingToolkit();
        ItemStack stack = new ItemStack(Items.STICK, 8);
        ItemStack container = toolkit.getContainerItem(stack);
        assertNotSame(stack, container);
        assertEquals(1, container.getCount());
        assertEquals(8, stack.getCount());
    }

    @Test
    void offhandPlacer_passesWhenOffhandEmptyAndReturnsSuccessOnClient() {
        OffhandPlacerBehavior placer = new OffhandPlacerBehavior();
        EntityPlayer server = FluidSyncTestFixtures.newPlayer(false);
        server.setHeldItem(EnumHand.MAIN_HAND, new ItemStack(Items.STICK));
        server.setHeldItem(EnumHand.OFF_HAND, ItemStack.EMPTY);
        assertEquals(EnumActionResult.PASS,
                placer.onItemRightClick(server.world, server, EnumHand.MAIN_HAND).getType());

        EntityPlayer client = FluidSyncTestFixtures.newPlayer(true);
        client.setHeldItem(EnumHand.MAIN_HAND, new ItemStack(Items.STICK));
        client.setHeldItem(EnumHand.OFF_HAND, new ItemStack(Items.IRON_INGOT, 3));
        ActionResult<ItemStack> res = placer.onItemRightClick(client.world, client, EnumHand.MAIN_HAND);
        assertEquals(EnumActionResult.SUCCESS, res.getType());
        assertEquals(3, client.getHeldItemOffhand().getCount());
    }

    @Test
    void offhandPlacer_doesNotDoubleShrinkAfterItemUseSuccess() {
        OffhandPlacerBehavior placer = new OffhandPlacerBehavior();
        StructureGuardTestSupport.TestWorld world = StructureGuardTestSupport.createWorld();
        EntityPlayer player = StructureGuardTestSupport.createPlayer(world, false, false, true);
        Item selfConsuming = new Item() {
            @Override
            public EnumActionResult onItemUse(EntityPlayer p, World w, BlockPos pos, EnumHand hand,
                                              EnumFacing facing, float hx, float hy, float hz) {
                p.getHeldItem(hand).shrink(1);
                return EnumActionResult.SUCCESS;
            }
        };
        player.setHeldItem(EnumHand.MAIN_HAND, new ItemStack(Items.STICK));
        player.setHeldItem(EnumHand.OFF_HAND, new ItemStack(selfConsuming, 4));

        ActionResult<ItemStack> res = placer.onItemRightClick(world, player, EnumHand.MAIN_HAND);
        assertEquals(EnumActionResult.SUCCESS, res.getType());
        assertEquals(3, player.getHeldItemOffhand().getCount());
    }
}
