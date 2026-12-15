package cf.avicia.avomod2.mixin;

import cf.avicia.avomod2.client.customevents.ChatMessageClickedCallback;
import cf.avicia.avomod2.client.customevents.ChatMouseClickedCallback;
import cf.avicia.avomod2.utils.Utils;
import com.mojang.blaze3d.platform.InputConstants;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

import java.util.ArrayList;
import java.util.List;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.components.ChatComponent;
import net.minecraft.network.chat.Component;
import net.minecraft.world.InteractionResult;

@Mixin(ChatComponent.class)
public abstract class ChatMouseClickedMixin {
    @Inject(method = "extractRenderState(Lnet/minecraft/client/gui/GuiGraphicsExtractor;Lnet/minecraft/client/gui/Font;ILnet/minecraft/client/gui/components/ChatComponent$DisplayMode;Z)V",
            at = @At("HEAD"))
    private void mouseClicked(GuiGraphicsExtractor context, Font textRenderer, int currentTick, ChatComponent.DisplayMode displayMode, boolean changeCursorOnInsertions, CallbackInfo ci) {
        int mouseX = context.mouseX();
        int mouseY = context.mouseY();
        boolean interactable = displayMode.foreground;
        try {
            if (interactable && Utils.isMouseDown(InputConstants.MOUSE_BUTTON_LEFT)) {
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