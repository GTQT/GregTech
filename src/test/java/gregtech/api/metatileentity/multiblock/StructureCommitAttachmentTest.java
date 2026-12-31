package gregtech.api.metatileentity.multiblock;

import gregtech.api.capability.impl.NotifiableItemStackHandler;
import gregtech.api.metatileentity.MetaTileEntity;
import gregtech.api.metatileentity.interfaces.IGregTechTileEntity;
import gregtech.api.pattern.FormedStructureView;
import gregtech.api.pattern.casing.DeclarativePatternBuilder;
import gregtech.api.pattern.element.Elements;
import gregtech.api.pattern.element.StructureDefinition;
import gregtech.api.util.TaskScheduler;
import gregtech.common.metatileentities.multi.multiblockpart.MetaTileEntityMultiblockNotifiablePart;
import gregtech.testutil.HeadlessMteTestExtension;
import gregtech.testutil.QueuedUnloadTestWorld;

import net.minecraft.network.PacketBuffer;
import net.minecraft.util.EnumFacing;
import net.minecraft.util.ResourceLocation;
import net.minecraft.util.math.BlockPos;
import net.minecraftforge.event.world.WorldEvent;
import net.minecraftforge.items.IItemHandlerModifiable;

import io.netty.buffer.Unpooled;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.function.Function;

import static gregtech.api.metatileentity.multiblock.MultiblockAbility.IMPORT_ITEMS;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

@ExtendWith(HeadlessMteTestExtension.class)
class StructureCommitAttachmentTest {
    private static final BlockPos ORIGIN = new BlockPos(8, 64, 8);
    private final QueuedUnloadTestWorld world = new QueuedUnloadTestWorld();
    private final Controller controller = new Controller();
    private final Port first = port(1);
    private final Port middle = port(2);
    private final Port last = port(3);

    @BeforeEach
    void place() {
        controller.setFrontFacing(EnumFacing.EAST);
        world.placeMte(ORIGIN, controller);
    }

    private Port port(int offset) {
        Port part = new Port(offset);
        world.placeMte(ORIGIN.east(offset), part);
        return part;
    }

    @AfterEach
    void release() {
        MultiblockWorldData.remove(world);
        TaskScheduler.onWorldUnload(new WorldEvent.Unload(world));
    }

    @Test
    void notifierRegistrationSeesThePublishedControllerAndAbilityOwner() {
        controller.checkStructurePattern();
        assertTrue(controller.isStructureFormed());
        assertEquals(3, controller.attachedAtForm);
        for (Port part : Arrays.asList(first, middle, last)) {
            assertSame(controller, part.duringRegistration);
            assertSame(controller, part.duringAttachment);
            assertSame(controller, part.getController());
            assertTrue(part.published);
            part.input.onContentsChanged(0);
            assertTrue(controller.getNotifiedItemInputList().contains(part.input));
        }
    }

    @Test
    void initialSyncIncludesTheControllerFlagAndPosition() {
        controller.checkStructurePattern();
        PacketBuffer sync = new PacketBuffer(Unpooled.buffer());
        try {
            first.writeInitialSyncData(sync);
            sync.readerIndex(sync.writerIndex() - 1 - Long.BYTES);
            assertTrue(sync.readBoolean());
            assertEquals(ORIGIN, sync.readBlockPos());
        } finally {
            sync.release();
        }
    }

    @Test
    void removingOnePartInvalidatesTheControllerAndUnsubscribesItsPeers() {
        controller.checkStructurePattern();
        assertTrue(controller.isStructureFormed());
        middle.onRemoval();
        assertFalse(controller.isStructureFormed());
        assertTrue(controller.getMultiblockParts().isEmpty());
        assertNull(last.getController());
        assertNull(controller.getAbilityOwner(first.input));
        first.input.onContentsChanged(0);
        assertFalse(controller.getNotifiedItemInputList().contains(first.input));
    }

    @Test
    void reassemblyAttachesOnlyNewPartsInControllerOrder() {
        controller.checkStructurePattern();
        assertEquals(Arrays.asList(last, middle, first), controller.attached);
        controller.attached.clear();
        Port left = port(1);
        Port right = port(3);
        controller.reinitializeStructurePattern();
        controller.checkStructurePattern();
        assertEquals(Arrays.asList(right, left), controller.attached);
        assertEquals(2, controller.attachedAtForm);
        assertTrue(left.published && right.published);
        assertSame(controller, middle.getController());
        assertNull(first.getController());
        assertNull(controller.getAbilityOwner(last.input));
    }

    @Test
    void failedAttachmentInvalidatesPublishedStateAndAllowsAFreshFormation() {
        IllegalStateException failure = new IllegalStateException("attachment failed");
        middle.failure = failure;
        assertSame(failure, assertThrows(IllegalStateException.class, controller::checkStructurePattern));
        assertFalse(controller.isStructureFormed());
        assertEquals(0, controller.attachedAtForm);
        assertTrue(controller.getMultiblockParts().isEmpty());
        assertTrue(controller.getAbilities(IMPORT_ITEMS).isEmpty());
        assertNull(controller.getAbilityOwner(last.input));
        assertNull(middle.getController());
        assertNull(last.getController());
        middle.failure = null;
        controller.attached.clear();
        controller.checkStructurePattern();
        assertEquals(Arrays.asList(last, middle, first), controller.attached);
        assertSame(controller, last.getController());
    }

    private static final class Controller extends MultiblockControllerBase {
        private final List<Port> attached = new ArrayList<>();
        private int attachedAtForm;

        Controller() { super(new ResourceLocation("gregtech", "test_attach_controller")); }
        @Override public MetaTileEntity createMetaTileEntity(IGregTechTileEntity holder) { return new Controller(); }
        @Override protected void updateFormedValid() {}
        @Override protected void formStructure(FormedStructureView formed) { attachedAtForm = attached.size(); }
        @Override protected Function<BlockPos, Integer> multiblockPartSorter() { return pos -> -pos.getX(); }

        @Override
        protected StructureDefinition<?> createStructureDefinition() {
            return DeclarativePatternBuilder.start().aisle("S").aisle("P").aisle("P").aisle("P")
                    .self('S', Controller.class).where('P', Elements.metaTileEntities(new Port(0)))
                    .buildStructureDefinition();
        }
    }

    private static final class Port extends MetaTileEntityMultiblockNotifiablePart
            implements IMultiblockAbilityPart<IItemHandlerModifiable> {
        private final NotifiableItemStackHandler input = new NotifiableItemStackHandler(this, 1, null, false);
        private final int bucket;
        private MultiblockControllerBase duringRegistration;
        private MultiblockControllerBase duringAttachment;
        private boolean published;
        private IllegalStateException failure;

        Port(int bucket) {
            super(new ResourceLocation("gregtech", "test_attach_input"), 1, false);
            this.bucket = bucket;
        }

        // Deliberately put the input ports in the opposite hash order to the controller's sort order.
        @Override public int hashCode() { return bucket; }
        @Override public MetaTileEntity createMetaTileEntity(IGregTechTileEntity holder) { return new Port(bucket); }
        @Override public MultiblockAbility<IItemHandlerModifiable> getAbility() { return IMPORT_ITEMS; }

        @Override
        public void registerAbilities(AbilityInstances abilities) {
            duringRegistration = getController();
            abilities.add(input);
        }

        @Override
        public void addToMultiBlock(MultiblockControllerBase owner) {
            super.addToMultiBlock(owner);
            duringAttachment = getController();
            published = owner.isStructureFormed() && owner.getMultiblockParts().contains(this) &&
                    owner.getAbilities(IMPORT_ITEMS).contains(input) && owner.getAbilityOwner(input) == this;
            ((Controller) owner).attached.add(this);
            if (failure != null) throw failure;
        }
    }
}
