package cf.avicia.avomod2.mixin;

import cf.avicia.avomod2.client.customevents.ChatMessageClickedCallback;
import cf.avicia.avomod2.client.customevents.ChatMouseClickedCallback;
import cf.avicia.avomod2.utils.Utils;
import org.lwjgl.glfw.GLFW;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

import java.util.ArrayList;
import java.util.List;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.ChatComponent;
import net.minecraft.network.chat.Component;
import net.minecraft.world.InteractionResult;

@Mixin(ChatComponent.class)
public abstract class ChatMouseClickedMixin {
    @Inject(method = "render(Lnet/minecraft/client/gui/GuiGraphics;Lnet/minecraft/client/gui/Font;IIIZZ)V",
            at = @At("HEAD"))
    private void mouseClicked(GuiGraphics context, Font textRenderer, int currentTick, int mouseX, int mouseY, boolean interactable, boolean bl, CallbackInfo ci) {
        try {
            if (interactable && Utils.isMouseDown(GLFW.GLFW_MOUSE_BUTTON_LEFT)) {
                List<InteractionResult> results = new ArrayList<>();
                Component clickedMessage = Utils.getChatMessageAt(mouseX, mouseY);
                if (clickedMessage != null) {
                    results.add(ChatMessageClickedCallback.EVENT.invoker().messageClicked(clickedMessage));
                }
                results.add(ChatMouseClickedCallback.EVENT.invoker().mouseClicked(mouseX, mouseY));
            }

        } catch (Exception e) {
            e.printStackTrace();
        }
    }

}