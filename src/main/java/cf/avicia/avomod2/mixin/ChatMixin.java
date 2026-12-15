package cf.avicia.avomod2.mixin;

import cf.avicia.avomod2.client.customevents.ChatMessageCallback;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import net.minecraft.client.multiplayer.chat.GuiMessageSource;
import net.minecraft.client.multiplayer.chat.GuiMessageTag;
import net.minecraft.client.gui.components.ChatComponent;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.MessageSignature;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

@Mixin(ChatComponent.class)
public class ChatMixin {
    /**
     * Runs chat features on every message added through addClientSystemMessage and addServerSystemMessage (all Wynncraft system chat goes through it).
     * A feature returning null drops the message entirely; previously it was replaced by a "Message filtered" line.
     */
    @WrapOperation(method = {"addClientSystemMessage(Lnet/minecraft/network/chat/Component;)V", "addServerSystemMessage(Lnet/minecraft/network/chat/Component;)V"},
            at = @At(value = "INVOKE", target = "Lnet/minecraft/client/gui/components/ChatComponent;addMessage(Lnet/minecraft/network/chat/Component;Lnet/minecraft/network/chat/MessageSignature;Lnet/minecraft/client/multiplayer/chat/GuiMessageSource;Lnet/minecraft/client/multiplayer/chat/GuiMessageTag;)V"))
    private void onMessage(ChatComponent chatHud, Component message, MessageSignature signature, GuiMessageSource source, GuiMessageTag indicator, Operation<Void> original) {
        Component result = message;
        try {
            result = ChatMessageCallback.EVENT.invoker().onMessage(message);
        } catch (Exception e) {
            e.printStackTrace();
        }
        if (result != null) {
            original.call(chatHud, result, signature, source, indicator);
        }
    }
}
