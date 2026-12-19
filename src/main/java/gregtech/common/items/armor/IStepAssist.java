package gregtech.common.items.armor;

import gregtech.api.items.armor.ArmorLogicMath;

import net.minecraft.entity.player.EntityPlayer;

import org.jetbrains.annotations.NotNull;

/**
 * Logic from EnderIO:
 * https://github.com/SleepyTrousers/EnderIO/blob/d6dfb9d3964946ceb9fd72a66a3cff197a51a1fe/enderio-base/src/main/java/crazypants/enderio/base/handler/darksteel/DarkSteelController.java
 */
public interface IStepAssist {

    float MAGIC_STEP_HEIGHT = ArmorLogicMath.MAGIC_STEP_HEIGHT;

    default void updateStepHeight(@NotNull EntityPlayer player) {
        player.stepHeight = ArmorLogicMath.stepAssistHeight(player.isSneaking(), player.stepHeight);
    }
}
