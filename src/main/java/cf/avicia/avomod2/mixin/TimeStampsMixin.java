package cf.avicia.avomod2.mixin;

import cf.avicia.avomod2.client.configs.ConfigsHandler;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.ModifyArg;

import java.text.SimpleDateFormat;
import java.util.Date;
import net.minecraft.client.gui.components.ChatComponent;
import net.minecraft.network.chat.Component;

@Mixin(ChatComponent.class)
public class TimeStampsMixin {
    @ModifyArg(method = {"addClientSystemMessage(Lnet/minecraft/network/chat/Component;)V", "addServerSystemMessage(Lnet/minecraft/network/chat/Component;)V"},
            at = @At(value = "INVOKE", target = "Lnet/minecraft/client/gui/components/ChatComponent;addMessage(Lnet/minecraft/network/chat/Component;Lnet/minecraft/network/chat/MessageSignature;Lnet/minecraft/client/multiplayer/chat/GuiMessageSource;Lnet/minecraft/client/multiplayer/chat/GuiMessageTag;)V"),
            index = 0
    )
    private Component init(Component message) {
        if (ConfigsHandler.getConfigBoolean("chatTimestamps") && !ConfigsHandler.getConfigBoolean("disableAll")) {
            if (!message.getString().matches("§8\\[§7.+§8\\]§.*")) {  // If there is already a timestamp don't add a timestamp
                String timeStamp = new SimpleDateFormat("HH:mm:ss").format(new Date());
                Component res = Component.nullToEmpty("§8[§7" + timeStamp + "§8]§f ");
                res.getSiblings().add(message);
                return res;
            }
        }
        return message;
    }
}
