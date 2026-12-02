package cf.avicia.avomod2.mixin;

import cf.avicia.avomod2.client.customevents.ChatMessageCallback;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import net.minecraft.client.gui.hud.ChatHud;
import net.minecraft.client.gui.hud.MessageIndicator;
import net.minecraft.network.message.MessageSignatureData;
import net.minecraft.text.Text;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

@Mixin(ChatHud.class)
public class ChatMixin {
    /**
     * Runs chat features on every message added through addMessage(Text) (all Wynncraft system chat goes through it).
     * A feature returning null drops the message entirely; previously it was replaced by a "Message filtered" line.
     */
    @WrapOperation(method = "addMessage(Lnet/minecraft/text/Text;)V",
            at = @At(value = "INVOKE", target = "Lnet/minecraft/client/gui/hud/ChatHud;addMessage(Lnet/minecraft/text/Text;Lnet/minecraft/network/message/MessageSignatureData;Lnet/minecraft/client/gui/hud/MessageIndicator;)V"))
    private void onMessage(ChatHud chatHud, Text message, MessageSignatureData signature, MessageIndicator indicator, Operation<Void> original) {
        Text result = message;
        try {
            result = ChatMessageCallback.EVENT.invoker().onMessage(message);
        } catch (Exception e) {
            e.printStackTrace();
        }
        if (result != null) {
            original.call(chatHud, result, signature, indicator);
        }
    }
}
