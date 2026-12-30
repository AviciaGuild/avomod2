package cf.avicia.avomod2.mixin;

import cf.avicia.avomod2.client.eventhandlers.hudevents.ProfessionHighlighter;
import cf.avicia.avomod2.inventoryoverlay.gui.InventoryRenderer;
import cf.avicia.avomod2.itemtally.ItemFinder;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.screens.inventory.AbstractContainerScreen;
import net.minecraft.client.gui.screens.inventory.AbstractRecipeBookScreen;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/**
 * Same as {@link InventoryOverlayRenderMixin}, for screens with a recipe book (the player inventory, crafting table,
 * furnaces). Their render method doesn't call HandledScreen.render, so the overlay and the search highlight were
 * missing there.
 */
@Mixin(AbstractRecipeBookScreen.class)
public abstract class RecipeBookScreenOverlayRenderMixin {
    @Inject(method = "extractRenderState(Lnet/minecraft/client/gui/GuiGraphicsExtractor;)V",
            at = @At(value = "INVOKE", target = "Lnet/minecraft/client/gui/screens/inventory/AbstractRecipeBookScreen;extractCarriedItem(Lnet/minecraft/client/gui/GuiGraphicsExtractor;)V"))
    private void avomod$renderInventoryOverlay(GuiGraphicsExtractor context, CallbackInfo ci) {
        Minecraft client = Minecraft.getInstance();
        ProfessionHighlighter.render((AbstractContainerScreen<?>) (Object) this, client, context);
        InventoryRenderer.render((AbstractContainerScreen<?>) (Object) this, client, context,
                client.getWindow().getGuiScaledWidth(), client.getWindow().getGuiScaledHeight());
        ItemFinder.render((AbstractContainerScreen<?>) (Object) this, context);
    }
}
