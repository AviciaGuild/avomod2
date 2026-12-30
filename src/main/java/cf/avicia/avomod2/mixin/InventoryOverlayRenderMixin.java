package cf.avicia.avomod2.mixin;

import cf.avicia.avomod2.client.eventhandlers.hudevents.ProfessionHighlighter;
import cf.avicia.avomod2.inventoryoverlay.gui.InventoryRenderer;
import cf.avicia.avomod2.itemtally.ItemFinder;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.screens.inventory.AbstractContainerScreen;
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
@Mixin(AbstractContainerScreen.class)
public abstract class InventoryOverlayRenderMixin {
    @Inject(method = "extractRenderState(Lnet/minecraft/client/gui/GuiGraphicsExtractor;)V",
            at = @At(value = "INVOKE", target = "Lnet/minecraft/client/gui/screens/inventory/AbstractContainerScreen;extractCarriedItem(Lnet/minecraft/client/gui/GuiGraphicsExtractor;)V"))
    private void avomod$renderInventoryOverlay(GuiGraphicsExtractor context, CallbackInfo ci) {
        Minecraft client = Minecraft.getInstance();
        ProfessionHighlighter.render((AbstractContainerScreen<?>) (Object) this, client, context);
        InventoryRenderer.render((AbstractContainerScreen<?>) (Object) this, client, context,
                client.getWindow().getGuiScaledWidth(), client.getWindow().getGuiScaledHeight());
        ItemFinder.render((AbstractContainerScreen<?>) (Object) this, context);
    }
}
