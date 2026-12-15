package cf.avicia.avomod2.client.eventhandlers.chatevents;

import cf.avicia.avomod2.client.configs.ConfigsHandler;
import cf.avicia.avomod2.utils.MessageType;
import cf.avicia.avomod2.utils.Utils;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import net.minecraft.network.chat.ClickEvent;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.MutableComponent;

public class MakeShoutsClickable {

    public static Component onMessage(Component message) {
        if (!ConfigsHandler.getConfigBoolean("clickableShouts")) return message;
        try {
            makeShoutClickable((MutableComponent) message);
        } catch (Exception ignored) {}
        return message;
    }

    private static void makeShoutClickable(MutableComponent message) {
        if (Utils.getMessageType(message) == MessageType.SHOUT) {
            try {
                String username = "";
                if (ShowRealName.messageHasNickHoverDeep(message)) {
                    username = ShowRealName.getRealName(message);
                } else {
                    String regex = "(?<username>[^ ]+) shouts: .*";
                    Pattern pattern = Pattern.compile(regex);
                    Matcher matcher = pattern.matcher(Utils.getChatMessageWithOnlyMessage(message));
                    if (matcher.find()) {
                        username = matcher.group("username");
                    }
                }
                String command = "/msg " + username + " ";
                message.withStyle(message.getStyle().withClickEvent(new ClickEvent.SuggestCommand(command)));
            } catch (Exception e) {
                e.printStackTrace();
            }
        }
    }
}
