package cf.avicia.avomod2.client.customevents;

import net.fabricmc.fabric.api.event.Event;
import net.fabricmc.fabric.api.event.EventFactory;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.world.BossEvent;
import net.minecraft.world.InteractionResult;

/**
 * Runs when a boss bar is being rendered
 * Cancellable by returning ActionResult.FAIL (hides the boss bar)
 */
public interface RenderBossBarCallback {
    Event<RenderBossBarCallback> EVENT = EventFactory.createArrayBacked(RenderBossBarCallback.class,
            (listeners) -> (matrices, x, y, bossBar) -> {
                for (RenderBossBarCallback listener : listeners) {
                    InteractionResult result = listener.onRender(matrices, x, y, bossBar);

                    if (result != InteractionResult.PASS) {
                        return result;
                    }
                }

                return InteractionResult.PASS;
            });

    InteractionResult onRender(GuiGraphicsExtractor drawContext, int x, int y, BossEvent bossBar);
}
