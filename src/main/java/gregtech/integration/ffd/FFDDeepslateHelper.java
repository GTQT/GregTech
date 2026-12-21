package gregtech.integration.ffd;

import net.minecraft.block.Block;
import net.minecraft.block.state.IBlockState;

import org.jetbrains.annotations.NotNull;
import org.jetbrains.annotations.Nullable;

final class FFDDeepslateHelper {

    private FFDDeepslateHelper() {}

    @Nullable
    static Block resolveBlock(@Nullable IBlockState providerState, boolean fallbackRegistered,
                              @Nullable Block fallbackBlock) {
        if (providerState != null) {
            return providerState.getBlock();
        }
        return fallbackRegistered ? fallbackBlock : null;
    }

    @Nullable
    static IBlockState resolveState(@Nullable IBlockState providerState, boolean fallbackRegistered,
                                    @Nullable IBlockState fallbackState) {
        if (providerState != null) {
            return providerState;
        }
        return fallbackRegistered ? fallbackState : null;
    }

    @NotNull
    static IBlockState resolveDeepslateState(@Nullable Block deepslateBlock, @NotNull IBlockState fallbackStone) {
        return deepslateBlock == null ? fallbackStone : deepslateBlock.getDefaultState();
    }

    static boolean matchesBlock(@Nullable IBlockState candidate, @Nullable Block targetBlock) {
        return targetBlock != null && candidate != null && candidate.getBlock() == targetBlock;
    }

    static boolean matchesStateBlock(@Nullable IBlockState candidate, @Nullable IBlockState targetState) {
        return targetState != null && candidate != null && candidate.getBlock() == targetState.getBlock();
    }
}
