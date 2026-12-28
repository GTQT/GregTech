package gregtech.integration.theoneprobe.element;

import gregtech.integration.theoneprobe.TheOneProbeModule;

import net.minecraft.init.Bootstrap;
import net.minecraft.init.Items;
import net.minecraft.item.ItemStack;
import net.minecraft.nbt.NBTTagCompound;
import net.minecraft.network.PacketBuffer;
import net.minecraftforge.fluids.FluidRegistry;
import net.minecraftforge.fluids.FluidStack;

import io.netty.buffer.ByteBuf;
import io.netty.buffer.Unpooled;
import mcjty.theoneprobe.apiimpl.styles.ItemStyle;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertDoesNotThrow;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

class TopElementsCodecTest {

    @BeforeAll
    static void bootstrap() {
        Bootstrap.register();
    }

    @Test
    void fluidStackElementHandlesNullFluidWithoutNpeOnByteBufRoundTrip() {
        int prevId = TheOneProbeModule.FLUID_STACK_ELEMENT;
        try {
            TheOneProbeModule.FLUID_STACK_ELEMENT = 71;
            FluidStackElement empty = new FluidStackElement(null, 20, 18);
            ByteBuf buf = Unpooled.buffer();
            assertDoesNotThrow(() -> empty.toBytes(buf));
            assertEquals(9, buf.readableBytes());
            assertFalse(buf.getBoolean(0));
            assertEquals(20, buf.getInt(1));
            assertEquals(18, buf.getInt(5));

            FluidStackElement decoded = new FluidStackElement(buf);
            assertEquals(20, decoded.getWidth());
            assertEquals(18, decoded.getHeight());
            assertEquals(71, decoded.getID());
            assertDoesNotThrow(() -> decoded.render(0, 0));
            assertEquals(0, buf.readableBytes());
        } finally {
            TheOneProbeModule.FLUID_STACK_ELEMENT = prevId;
        }
    }

    @Test
    void fluidStackAndChancedFluidStackRoundTripThroughByteBuf() {
        int prevFluid = TheOneProbeModule.FLUID_STACK_ELEMENT;
        int prevChanced = TheOneProbeModule.CHANCED_FLUID_STACK_ELEMENT;
        try {
            TheOneProbeModule.FLUID_STACK_ELEMENT = 72;
            TheOneProbeModule.CHANCED_FLUID_STACK_ELEMENT = 73;
            FluidStack water = new FluidStack(FluidRegistry.WATER, 1500);

            FluidStackElement elem = new FluidStackElement(water);
            ByteBuf buf1 = Unpooled.buffer();
            elem.toBytes(buf1);
            assertTrue(buf1.getBoolean(0));
            FluidStackElement decoded1 = new FluidStackElement(buf1);
            assertEquals(16, decoded1.getWidth());
            assertEquals(16, decoded1.getHeight());
            assertEquals(72, decoded1.getID());
            assertEquals(0, buf1.readableBytes());

            ChancedFluidStackElement chanced = new ChancedFluidStackElement(water, 2500);
            ByteBuf buf2 = Unpooled.buffer();
            chanced.toBytes(buf2);
            ChancedFluidStackElement decoded2 = new ChancedFluidStackElement(buf2);
            assertEquals(73, decoded2.getID());
            assertEquals(0, buf2.readableBytes());
        } finally {
            TheOneProbeModule.FLUID_STACK_ELEMENT = prevFluid;
            TheOneProbeModule.CHANCED_FLUID_STACK_ELEMENT = prevChanced;
        }
    }

    @Test
    void chancedFluidPreservesLegacyPayloadAndDimensionOrder() {
        FluidStack water = new FluidStack(FluidRegistry.WATER, 1500);
        water.tag = new NBTTagCompound();
        water.tag.setString("source", "tank");
        PacketBuffer legacy = new PacketBuffer(Unpooled.buffer());
        legacy.writeBoolean(true);
        legacy.writeCompoundTag(water.writeToNBT(new NBTTagCompound()));
        legacy.writeInt(1500);
        legacy.writeInt(20);
        legacy.writeInt(18);
        legacy.writeInt(2500);
        ByteBuf encoded = Unpooled.buffer();
        try {
            ByteBuf input = legacy.duplicate();
            ChancedFluidStackElement decoded = new ChancedFluidStackElement(input);
            assertEquals(0, input.readableBytes());
            assertEquals(20, decoded.getWidth());
            assertEquals(18, decoded.getHeight());
            decoded.toBytes(encoded);
            assertEquals(legacy, encoded);
        } finally {
            encoded.release();
            legacy.release();
        }
    }

    @Test
    void fluidNameAndChancedNameElementsRoundTripAndFormatChance() {
        int prevName = TheOneProbeModule.FLUID_NAME_ELEMENT;
        int prevChancedName = TheOneProbeModule.CHANCED_FLUID_NAME_ELEMENT;
        try {
            TheOneProbeModule.FLUID_NAME_ELEMENT = 81;
            TheOneProbeModule.CHANCED_FLUID_NAME_ELEMENT = 82;
            FluidStack water = new FluidStack(FluidRegistry.WATER, 1000);
            ByteBuf buf1 = Unpooled.buffer();
            new FluidNameElement(water, false).toBytes(buf1);
            FluidNameElement decodedName = new FluidNameElement(buf1);
            assertEquals(10, decodedName.getHeight());
            assertEquals(81, decodedName.getID());
            assertEquals(FluidNameElement.translateFluid("water", 1000), decodedName.getTranslated());
            assertTrue(new FluidNameElement(water, true).getTranslated().contains("gtqt.top.top_override.fluid"));
            assertEquals(0, buf1.readableBytes());

            ByteBuf buf2 = Unpooled.buffer();
            new ChancedFluidNameElement(water, 3350, false).toBytes(buf2);
            ChancedFluidNameElement decodedChanced = new ChancedFluidNameElement(buf2);
            assertEquals(82, decodedChanced.getID());
            assertTrue(decodedChanced.getTranslated().endsWith(" (33.5%)"));
            assertEquals(0, buf2.readableBytes());
        } finally {
            TheOneProbeModule.FLUID_NAME_ELEMENT = prevName;
            TheOneProbeModule.CHANCED_FLUID_NAME_ELEMENT = prevChancedName;
        }
    }

    @Test
    void translateFluidHandlesEmptyUnknownAndKnownAndChancedItemElementRoundTrips() {
        assertEquals("", FluidNameElement.translateFluid("", 100));
        assertEquals("nonexistent_fluid_xyz", FluidNameElement.translateFluid("nonexistent_fluid_xyz", 100));
        assertTrue(!FluidNameElement.translateFluid("water", 1000).isEmpty());

        int prevItem = TheOneProbeModule.CHANCED_ITEM_STACK_ELEMENT;
        try {
            TheOneProbeModule.CHANCED_ITEM_STACK_ELEMENT = 91;
            ChancedItemStackElement item = new ChancedItemStackElement(
                    new ItemStack(Items.IRON_INGOT, 2), 1450, new ItemStyle().width(16).height(16));
            ByteBuf buf = Unpooled.buffer();
            item.toBytes(buf);
            ChancedItemStackElement decoded = new ChancedItemStackElement(buf);
            assertEquals(91, decoded.getID());
            assertEquals(0, buf.readableBytes());
        } finally {
            TheOneProbeModule.CHANCED_ITEM_STACK_ELEMENT = prevItem;
        }
    }
}
