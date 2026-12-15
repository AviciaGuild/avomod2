package cf.avicia.avomod2.mixin;

import cf.avicia.avomod2.client.customevents.ChatMessageCallback;
import cf.avicia.avomod2.client.eventhandlers.chatevents.StackDuplicateMessages;
import cf.avicia.avomod2.utils.Utils;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import net.minecraft.client.multiplayer.chat.GuiMessageSource;
import net.minecraft.client.multiplayer.chat.GuiMessageTag;
import net.minecraft.client.gui.components.ChatComponent;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.MessageSignature;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(ChatComponent.class)
public class ChatMixin {
    /**
     * Runs chat features on every message added through addClientSystemMessage and addServerSystemMessage (all Wynncraft system chat goes through it).
     * A feature returning null drops the message entirely; previously it was replaced by a "Message filtered" line.
     * Only for the main chat box: Wynntils chat tabs copy the already processed message into each tab's own chat box
     * through addClientSystemMessage, and running the features again there doubled their edits and side effects.
     */
    @WrapOperation(method = {"addClientSystemMessage(Lnet/minecraft/network/chat/Component;)V", "addServerSystemMessage(Lnet/minecraft/network/chat/Component;)V"},
            at = @At(value = "INVOKE", target = "Lnet/minecraft/client/gui/components/ChatComponent;addMessage(Lnet/minecraft/network/chat/Component;Lnet/minecraft/network/chat/MessageSignature;Lnet/minecraft/client/multiplayer/chat/GuiMessageSource;Lnet/minecraft/client/multiplayer/chat/GuiMessageTag;)V"))
    private void onMessage(ChatComponent chatHud, Component message, MessageSignature signature, GuiMessageSource source, GuiMessageTag indicator, Operation<Void> original) {
        Component result = message;
        if (Utils.isMainChat((ChatComponent) (Object) this)) {
            try {
                result = ChatMessageCallback.EVENT.invoker().onMessage(message);
            } catch (Exception e) {
                e.printStackTrace();
            }
        }
        if (result != null) {
            original.call(chatHud, result, signature, source, indicator);
        }
    }

    /** Every chat box that stores a message gets here (each Wynntils tab too), so each removes its own stacked copy. */
    @Inject(method = "addMessage(Lnet/minecraft/network/chat/Component;Lnet/minecraft/network/chat/MessageSignature;Lnet/minecraft/client/multiplayer/chat/GuiMessageSource;Lnet/minecraft/client/multiplayer/chat/GuiMessageTag;)V", at = @At("HEAD"))
    private void removeStackedDuplicate(Component message, MessageSignature signature, GuiMessageSource source, GuiMessageTag tag, CallbackInfo ci) {
        try {
            StackDuplicateMessages.removePreviousCopy((ChatComponent) (Object) this, message);
        } catch (Exception e) {
            e.printStackTrace();
        }
    }
}
