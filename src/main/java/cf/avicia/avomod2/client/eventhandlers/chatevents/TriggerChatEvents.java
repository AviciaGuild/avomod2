package cf.avicia.avomod2.client.eventhandlers.chatevents;

import cf.avicia.avomod2.client.commands.subcommands.CongratulateCommand;
import cf.avicia.avomod2.client.configs.ConfigsHandler;
import cf.avicia.avomod2.client.eventhandlers.hudevents.AutoStream;
import cf.avicia.avomod2.client.eventhandlers.hudevents.BombBellTracker;
import cf.avicia.avomod2.client.eventhandlers.hudevents.WarDPS;
import cf.avicia.avomod2.client.eventhandlers.hudevents.WarTracker;
import cf.avicia.avomod2.client.eventhandlers.screenevents.AttackedTerritoryDifficulty;
import cf.avicia.avomod2.client.eventhandlers.screenevents.GhostsKeybind;
import cf.avicia.avomod2.utils.WynnChat;
import net.minecraft.network.chat.Component;

public class TriggerChatEvents {
    public static Component onMessage(Component message) {
        // Track the channel even when features are off, so continuation messages resolve correctly when re-enabled.
        WynnChat.onNewMessage(message);
        if (ConfigsHandler.getConfigBoolean("disableAll")) return message;


        cf.avicia.avomod2.itemtally.ItemTally.onChatMessage(message); // before anything can filter or edit it
        message = ShowRealName.onMessage(message);
        if (message == null) {
            return null;
        }
        MakeShoutsClickable.onMessage(message);
        GhostsKeybind.onMessage(message);
        cf.avicia.avomod2.client.renderer.totem.TotemTracker.onMessage(message);
        AutoSkipDialogue.onMessage(message);
        AutoStream.onMessage(message); // before FilterMessages, which can hide the welcome banner it looks for
        message = FilterMessages.onMessage(message);
        if (message == null) {
            return null;
        }
        message = CongratulateCommand.onMessage(message);
        if (message == null) {
            return null;
        }
        message = StackDuplicateMessages.onMessage(message);
        if (message == null) {
            return null;
        }
        AttackedTerritoryDifficulty.onMessage(message);
        BombBellTracker.onMessage(message);
        WarDPS.onMessage(message);
        TerritoryTakenWarning.onMessage(message);
        WarTracker.onMessage(message);
        return message;
    }
}
