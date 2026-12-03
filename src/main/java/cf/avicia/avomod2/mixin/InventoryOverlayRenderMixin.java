package cf.avicia.avomod2.mixin;

import cf.avicia.avomod2.client.eventhandlers.hudevents.ProfessionHighlighter;
import cf.avicia.avomod2.inventoryoverlay.gui.InventoryRenderer;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.gui.DrawContext;
import net.minecraft.client.gui.screen.ingame.HandledScreen;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/**
 * Draws the inventory overlay (search dimming over slots and the item panel) and the profession highlights inside
 * HandledScreen.render.
 * Fabric's ScreenEvents.afterRender runs after the deferred tooltip is drawn, and since 1.21.6 anything drawn
 * after a tooltip lands on the tooltip's layer, so the overlay covered tooltips. Drawing here, before the held
 * cursor stack, keeps both the tooltip and a dragged item on top.
 */
@Mixin(HandledScreen.class)
public abstract class InventoryOverlayRenderMixin {
    @Inject(method = "render(Lnet/minecraft/client/gui/DrawContext;IIF)V",
            at = @At(value = "INVOKE", target = "Lnet/minecraft/client/gui/screen/ingame/HandledScreen;renderCursorStack(Lnet/minecraft/client/gui/DrawContext;II)V"))
    private void avomod$renderInventoryOverlay(DrawContext context, int mouseX, int mouseY, float deltaTicks, CallbackInfo ci) {
        MinecraftClient client = MinecraftClient.getInstance();
        ProfessionHighlighter.render((HandledScreen<?>) (Object) this, client, context);
        InventoryRenderer.render((HandledScreen<?>) (Object) this, client, context,
                client.getWindow().getScaledWidth(), client.getWindow().getScaledHeight());
    }
}
