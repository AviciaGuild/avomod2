package cf.avicia.avomod2.mixin;

import cf.avicia.avomod2.client.customevents.ChatRenderCallback;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.components.ChatComponent;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(ChatComponent.class)

public class ChatRenderMixin {
    @Inject(method = "extractRenderState(Lnet/minecraft/client/gui/GuiGraphicsExtractor;Lnet/minecraft/client/gui/Font;ILnet/minecraft/client/gui/components/ChatComponent$DisplayMode;Z)V",
            at = @At("HEAD"))
    public void render(GuiGraphicsExtractor context, Font textRenderer, int currentTick, ChatComponent.DisplayMode displayMode, boolean changeCursorOnInsertions, CallbackInfo ci) {
        int mouseX = context.mouseX();
        int mouseY = context.mouseY();
        boolean interactable = displayMode.foreground;
        ChatRenderCallback.EVENT.invoker().render(context, currentTick, mouseX, mouseY, interactable);
    }

}
