package gregtech.api.recipes.chance.output.impl;

import gregtech.api.modules.IModuleManager;
import gregtech.testutil.RecipeUnitTestFixtures;

import net.minecraft.init.Items;
import net.minecraft.item.ItemStack;
import net.minecraft.nbt.NBTTagCompound;
import net.minecraft.network.PacketBuffer;
import net.minecraftforge.fluids.Fluid;
import net.minecraftforge.fluids.FluidStack;

import io.netty.buffer.Unpooled;
import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;

import java.io.IOException;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotSame;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

class ChancedOutputImplTest {

    private static IModuleManager previousModuleManager;
    private static Fluid fluid;

    @BeforeAll
    static void init() {
        previousModuleManager = RecipeUnitTestFixtures.initHeadless();
        fluid = RecipeUnitTestFixtures.testFluid("s2_chanced_fluid");
    }

    @AfterAll
    static void restore() {
        RecipeUnitTestFixtures.restoreModuleManager(previousModuleManager);
    }

    @Test
    void chancedItemOutputCopyToStringAndBufferRoundTrip() {
        ItemStack stack = new ItemStack(Items.IRON_INGOT, 3);
        ChancedItemOutput original = new ChancedItemOutput(stack, 4500, 750);
        ChancedItemOutput copied = original.copy();
        assertNotSame(original, copied);
        copied.getIngredient().setCount(1);
        assertEquals(3, original.getIngredient().getCount());
        assertEquals(4500, copied.getChance());
        assertEquals(750, copied.getChanceBoost());
        assertTrue(original.toString().contains("ChancedItemOutput{"));
        assertTrue(original.toString().contains("chance=4500"));

        PacketBuffer buf = new PacketBuffer(Unpooled.buffer());
        ChancedItemOutput.toBuffer(buf, original);
        ChancedItemOutput restored = ChancedItemOutput.fromBuffer(buf);
        assertTrue(ItemStack.areItemStacksEqual(original.getIngredient(), restored.getIngredient()));
        assertEquals(4500, restored.getChance());
        assertEquals(750, restored.getChanceBoost());
    }

    @Test
    void chancedFluidOutputCopyToStringAndBufferRoundTrip() {
        FluidStack stack = new FluidStack(fluid, 250);
        ChancedFluidOutput original = new ChancedFluidOutput(stack, 6000, 500);
        ChancedFluidOutput copied = original.copy();
        assertNotSame(original, copied);
        copied.getIngredient().amount = 10;
        assertEquals(250, original.getIngredient().amount);
        assertTrue(original.toString().contains("ChancedFluidOutput{"));
        assertTrue(original.toString().contains("amount=250"));

        PacketBuffer buf = new PacketBuffer(Unpooled.buffer());
        ChancedFluidOutput.toBuffer(buf, original);
        ChancedFluidOutput restored = ChancedFluidOutput.fromBuffer(buf);
        assertTrue(original.getIngredient().isFluidStackIdentical(restored.getIngredient()));
        assertEquals(6000, restored.getChance());
        assertEquals(500, restored.getChanceBoost());
    }

    @Test
    void chancedFluidOutputMatchesModularUiNullFlagAndHandlesIoException() {
        PacketBuffer nullBuf = new PacketBuffer(Unpooled.buffer());
        ChancedFluidOutput.writeFluidStack(nullBuf, null);
        assertEquals(1, nullBuf.readableBytes());
        assertTrue(nullBuf.getBoolean(0));
        assertNull(ChancedFluidOutput.readFluidStack(nullBuf));

        PacketBuffer npeBuf = new PacketBuffer(Unpooled.buffer());
        ChancedFluidOutput.writeFluidStack(npeBuf, null);
        npeBuf.writeVarInt(1000);
        npeBuf.writeVarInt(100);
        assertThrows(NullPointerException.class, () -> ChancedFluidOutput.fromBuffer(npeBuf));

        PacketBuffer throwing = new PacketBuffer(Unpooled.buffer()) {
            @Override
            public NBTTagCompound readCompoundTag() throws IOException {
                throw new IOException("corrupt fluid tag");
            }
        };
        throwing.writeBoolean(false);
        assertNull(ChancedFluidOutput.readFluidStack(throwing));
    }
}
