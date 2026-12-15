package cf.avicia.avomod2.mixin;

import cf.avicia.avomod2.client.customevents.RenderBossBarCallback;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.components.BossHealthOverlay;
import net.minecraft.world.BossEvent;
import net.minecraft.world.InteractionResult;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(BossHealthOverlay.class)
public class BossBarMixin {
    @Inject(method = "extractBar(Lnet/minecraft/client/gui/GuiGraphicsExtractor;IILnet/minecraft/world/BossEvent;)V",
            at = @At("HEAD"), cancellable = true)
    private void onRender(GuiGraphicsExtractor drawContext, int x, int y, BossEvent bossBar, CallbackInfo ci) {
        try {
            InteractionResult result = RenderBossBarCallback.EVENT.invoker().onRender(drawContext, x, y, bossBar);
            if (result == InteractionResult.FAIL) {
                ci.cancel();
            }
        } catch (Exception e) {
            e.printStackTrace();
        }
    }

}