package cf.avicia.avomod2.mixin;

import cf.avicia.avomod2.client.eventhandlers.hudevents.ProfessionHighlighter;
import cf.avicia.avomod2.inventoryoverlay.gui.InventoryRenderer;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.gui.DrawContext;
import net.minecraft.client.gui.screen.ingame.HandledScreen;
import net.minecraft.client.gui.screen.ingame.RecipeBookScreen;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/**
 * Same as {@link InventoryOverlayRenderMixin}, for screens with a recipe book (the player inventory, crafting table,
 * furnaces). Their render method doesn't call HandledScreen.render, so the overlay and the search highlight were
 * missing there.
 */
@Mixin(RecipeBookScreen.class)
public abstract class RecipeBookScreenOverlayRenderMixin {
    @Inject(method = "render(Lnet/minecraft/client/gui/DrawContext;IIF)V",
            at = @At(value = "INVOKE", target = "Lnet/minecraft/client/gui/screen/ingame/RecipeBookScreen;renderCursorStack(Lnet/minecraft/client/gui/DrawContext;II)V"))
    private void avomod$renderInventoryOverlay(DrawContext context, int mouseX, int mouseY, float deltaTicks, CallbackInfo ci) {
        MinecraftClient client = MinecraftClient.getInstance();
        ProfessionHighlighter.render((HandledScreen<?>) (Object) this, client, context);
        InventoryRenderer.render((HandledScreen<?>) (Object) this, client, context,
                client.getWindow().getScaledWidth(), client.getWindow().getScaledHeight());
    }
}
