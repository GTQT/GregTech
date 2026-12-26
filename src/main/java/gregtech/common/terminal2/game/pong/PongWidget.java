package gregtech.common.terminal2.game.pong;

import gregtech.api.GTValues;
import gregtech.api.terminal2.Terminal2Theme;
import gregtech.api.util.GTUtility;
import gregtech.client.utils.ClientKeyCodes;

import net.minecraftforge.fml.relauncher.Side;
import net.minecraftforge.fml.relauncher.SideOnly;

import com.cleanroommc.modularui.api.drawable.IKey;
import com.cleanroommc.modularui.api.widget.Interactable;
import com.cleanroommc.modularui.drawable.GuiDraw;
import com.cleanroommc.modularui.drawable.UITexture;
import com.cleanroommc.modularui.screen.viewport.ModularGuiContext;
import com.cleanroommc.modularui.theme.WidgetTheme;
import com.cleanroommc.modularui.theme.WidgetThemeEntry;
import com.cleanroommc.modularui.widget.Widget;

public class PongWidget extends Widget<PongWidget> {

    private static final UITexture BALL = UITexture
            .fullImage(GTUtility.gregtechId("textures/gui/widget/pong_ball.png"));

    private final PongGame game;

    public PongWidget(PongGame game) {
        this.game = game;
    }

    @Override
    public void onUpdate() {
        super.onUpdate();
        if (!GTValues.isClientSide() || !areAncestorsEnabled()) {
            return;
        }
        boolean up = Interactable.isKeyPressed(ClientKeyCodes.UP);
        boolean down = Interactable.isKeyPressed(ClientKeyCodes.DOWN);
        int input = up != down ? (up ? 1 : 0) : -1;
        game.tick(input);
    }

    @Override
    @SideOnly(Side.CLIENT)
    public void draw(ModularGuiContext context, WidgetThemeEntry<?> widgetTheme) {
        int width = getArea().width;
        int height = getArea().height;
        GuiDraw.drawRect(0, 0, width, height, Terminal2Theme.COLOR_BACKGROUND_2.getColor());
        GuiDraw.drawRect(width / 2f - 2f, 0, 4f, height, 0xAAAAAAAA);
        GuiDraw.drawRect(PongGame.LEFT_PADDLE_X, game.getLeftPaddleY(), PongGame.PADDLE_WIDTH,
                PongGame.PADDLE_HEIGHT, 0xFFFFFFFF);
        GuiDraw.drawRect(PongGame.RIGHT_PADDLE_X, game.getRightPaddleY(), PongGame.PADDLE_WIDTH,
                PongGame.PADDLE_HEIGHT, 0xFFFFFFFF);
        BALL.draw(game.getBallX(), game.getBallY(), PongGame.BALL_SIZE, PongGame.BALL_SIZE);
        WidgetTheme theme = widgetTheme.getTheme();
        IKey.str(String.valueOf(game.getLeftScore())).draw(context, 30, 14, 80, 10, theme);
        IKey.str(String.valueOf(game.getRightScore())).draw(context, width - 110, 14, 80, 10, theme);
    }
}
