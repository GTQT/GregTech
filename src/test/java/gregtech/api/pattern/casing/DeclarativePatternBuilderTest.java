package gregtech.api.pattern.casing;

import gregtech.api.metatileentity.multiblock.MultiblockAbility;
import gregtech.api.pattern.element.CompiledStructureElement;
import gregtech.api.pattern.element.IStructureElement;
import gregtech.api.pattern.element.StructureDefinition;

import net.minecraft.init.Blocks;
import net.minecraft.util.math.Vec3i;

import org.junit.jupiter.api.Test;
import org.mockito.Mockito;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.Mockito.when;

class DeclarativePatternBuilderTest {

    @Test
    void sharedBuilderStepForwardsAcrossAllFourSubBuilders() {
        DeclarativePatternBuilder root = DeclarativePatternBuilder.start();
        IStructureElement<?> stubElement = Mockito.mock(IStructureElement.class);
        ICasing stubCasing = Mockito.mock(ICasing.class);
        ICasingGroup stubGroup = Mockito.mock(ICasingGroup.class);

        DeclarativePatternBuilder afterPiece = root.piece("base")
                .aisle("S")
                .where('S', stubElement);
        assertSame(root, afterPiece);

        DeclarativePatternBuilder afterMultiAxis = root
                .repeatablePiece("ring", new String[][] { { "X" } }, Vec3i.NULL_VECTOR)
                .repeatAxes(2)
                .repeatRange(1, 3)
                .globalAbilityLimit(MultiblockAbility.IMPORT_ITEMS, 1, 2);
        assertSame(root, afterMultiAxis);

        DeclarativePatternBuilder afterCasing = root.casing('X', stubCasing)
                .maintenance()
                .done();
        assertSame(root, afterCasing);

        DeclarativePatternBuilder afterTiered = root.tieredCasing('T', stubGroup)
                .withChannel(Mockito.mock(StructureChannel.class))
                .done();
        assertSame(root, afterTiered);

        DeclarativePatternBuilder.PieceBuilder chainedPiece = root.casing('C', stubCasing).piece("cap");
        assertNotNull(chainedPiece);
    }

    @Test
    void invalidRepeatCountAndMisplacedChannelFailFast() {
        DeclarativePatternBuilder builder = DeclarativePatternBuilder.start();

        assertThrows(IllegalArgumentException.class, () -> builder.aisleRepeated(0, "X"));
        assertThrows(IllegalStateException.class, () -> builder.withAisleChannel("height"));
        assertThrows(IllegalArgumentException.class,
                () -> builder.piece("body").aisleRepeated(-1, "X"));
    }

    @Test
    void emptyBuilderRejectsBuildStructureDefinition() {
        DeclarativePatternBuilder builder = DeclarativePatternBuilder.start();

        assertThrows(IllegalStateException.class, builder::buildStructureDefinition);
    }

    @Test
    void pieceBuilderWithAisleChannelRejectsMissingOrBlankName() {
        DeclarativePatternBuilder builder = DeclarativePatternBuilder.start();
        assertThrows(IllegalStateException.class,
                () -> builder.piece("empty").withAisleChannel("height"));
        assertThrows(IllegalArgumentException.class,
                () -> builder.piece("bad").aisle("S").withAisleChannel("  "));
    }

    @Test
    void reentrantBuildStructureDefinitionProducesConsistentCounts() {
        IStructureElement<?> center = Mockito.mock(IStructureElement.class);
        when(center.isCenter()).thenReturn(true);
        when(center.compile()).thenAnswer(inv -> CompiledStructureElement.compile(center));
        DeclarativePatternBuilder builder = DeclarativePatternBuilder.start()
                .aisleRepeated(2, "S")
                .where('S', center);
        StructureDefinition<?> first = builder.buildStructureDefinition();
        StructureDefinition<?> second = builder.buildStructureDefinition();
        assertEquals(first.getCompiledPattern().getPieceCount(), second.getCompiledPattern().getPieceCount());
    }

    @Test
    void unboundedEnergyIoDoesNotThrowOrOverflow() {
        IStructureElement<?> center = Mockito.mock(IStructureElement.class);
        when(center.isCenter()).thenReturn(true);
        when(center.compile()).thenAnswer(inv -> CompiledStructureElement.compile(center));
        ICasing casing = Mockito.mock(ICasing.class);
        when(casing.getBlockState()).thenReturn(Blocks.IRON_BLOCK.getDefaultState());
        DeclarativePatternBuilder builder = DeclarativePatternBuilder.start()
                .aisle("SCS")
                .where('S', center)
                .casing('C', casing).energyIO(1, -1).done();
        assertNotNull(builder.buildStructureDefinition());
    }
}
