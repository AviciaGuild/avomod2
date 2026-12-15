package cf.avicia.avomod2.test.mixin;

import cf.avicia.avomod2.test.FrameTimer;
import net.minecraft.client.DeltaTracker;
import net.minecraft.client.renderer.GameRenderer;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/**
 * Test-only: measures CPU time spent in GameRenderer#render (world + GUI) per frame.
 * Client gametests run in lockstep (one tick + one frame per waitTick), so FPS is meaningless,
 * but per-frame render time is a good proxy for "does this UI cause lag".
 */
@Mixin(GameRenderer.class)
public class GameRendererMixin {
    @Inject(method = "render", at = @At("HEAD"))
    private void avomodtest$frameStart(DeltaTracker tickCounter, boolean tick, CallbackInfo ci) {
        FrameTimer.frameStart();
    }

    @Inject(method = "render", at = @At("RETURN"))
    private void avomodtest$frameEnd(DeltaTracker tickCounter, boolean tick, CallbackInfo ci) {
        FrameTimer.frameEnd();
    }
}
