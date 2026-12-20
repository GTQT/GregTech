package gregtech.api.recipes.ui;

import gregtech.common.mui.widget.GTFluidSlot;
import gregtech.testutil.HeadlessMteTestExtension;

import com.cleanroommc.modularui.widgets.slot.ItemSlot;
import org.junit.jupiter.api.extension.ExtendWith;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyInt;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

@ExtendWith(HeadlessMteTestExtension.class)
class RecipeMapGridIndexTest {

    @ParameterizedTest
    @ValueSource(ints = { 5, 6 })
    void rectangularItemGroupsVisitEverySlotOnceInRowOrder(int count) {
        for (int width : new int[] { 3, 2 }) {
            RecipeMapUI.CalculatedGrid grid = mock(RecipeMapUI.CalculatedGrid.class);
            when(grid.getItemGridWidth()).thenReturn(width);
            when(grid.getItemGridHeight()).thenReturn(6 / width);
            when(grid.getItemCount()).thenReturn(count);
            for (boolean output : new boolean[] { false, true }) {
                RecipeMapUI<?>.PanelBuilder builder = mock(RecipeMapUI.PanelBuilder.class);
                when(builder.makeItemGroup(grid, output)).thenCallRealMethod();
                List<Integer> slots = new ArrayList<>();
                when(builder.makeItemSlot(any(), anyInt(), any(), eq(output))).thenAnswer(call -> {
                    slots.add(call.getArgument(1));
                    return new ItemSlot();
                });

                builder.makeItemGroup(grid, output);
                assertEquals(Arrays.asList(0, 1, 2, 3, 4, 5).subList(0, count), slots);
            }
        }
    }

    @ParameterizedTest
    @ValueSource(ints = { 5, 6 })
    void rectangularFluidGroupsVisitEveryTankOnceInRowOrder(int count) {
        for (int width : new int[] { 3, 2 }) {
            RecipeMapUI.CalculatedGrid grid = mock(RecipeMapUI.CalculatedGrid.class);
            when(grid.getFluidGridWidth()).thenReturn(width);
            when(grid.getFluidGridHeight()).thenReturn(6 / width);
            when(grid.getFluidCount()).thenReturn(count);
            for (boolean output : new boolean[] { false, true }) {
                RecipeMapUI<?>.PanelBuilder builder = mock(RecipeMapUI.PanelBuilder.class);
                when(builder.makeFluidGroup(grid, output)).thenCallRealMethod();
                List<Integer> tanks = new ArrayList<>();
                when(builder.makeFluidSlot(anyInt(), any(), eq(output))).thenAnswer(call -> {
                    tanks.add(call.getArgument(0));
                    return new GTFluidSlot();
                });

                builder.makeFluidGroup(grid, output);
                assertEquals(Arrays.asList(0, 1, 2, 3, 4, 5).subList(0, count), tanks);
            }
        }
    }
}
