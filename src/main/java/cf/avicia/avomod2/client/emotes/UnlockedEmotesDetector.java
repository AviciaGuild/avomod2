package cf.avicia.avomod2.client.emotes;

import cf.avicia.avomod2.client.configs.ConfigsHandler;
import cf.avicia.avomod2.core.CustomFile;
import cf.avicia.avomod2.utils.Utils;
import com.google.gson.JsonArray;
import com.google.gson.JsonObject;
import java.util.HashSet;
import java.util.Set;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.gui.screens.inventory.ContainerScreen;
import net.minecraft.network.chat.Component;
import net.minecraft.world.inventory.AbstractContainerMenu;
import net.minecraft.world.inventory.Slot;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.TooltipFlag;

public class UnlockedEmotesDetector {

    private static final Set<String> detectedEmotes = new HashSet<>();
    private static Set<String> lastSavedEmotes = new HashSet<>();

    public static String extractEmoteName(String input) {
        Pattern pattern = Pattern.compile(".*Command: /emote ([A-Za-z0-9_]+).*");
        Matcher matcher = pattern.matcher(input);

        if (matcher.matches()) {
            return matcher.group(1).toLowerCase();
        } else {
            return null;
        }
    }
    public static void afterRender(Minecraft client, Screen screen, Screen screen1) {
        if (ConfigsHandler.getConfigBoolean("disableAll") || client.player == null || screen == null) return;
        if (!(screen1 instanceof ContainerScreen) || !screen1.getTitle().getString().equals("\uDAFF\uDFF8\uE033\uDAFF\uDF80\uF016")) // Emotes in silly wynncraft text
            return;
        AbstractContainerMenu screenHandler = client.player.containerMenu;
        for (Slot slot : screenHandler.slots) {
            if (slot.getItem().is(Items.AIR) || slot.container.equals(client.player.getInventory())) {
                continue;
            }
            String lore = Utils.getUnformattedString(String.join(" ", slot.getItem().getTooltipLines(Item.TooltipContext.EMPTY, Minecraft.getInstance().player, TooltipFlag.ADVANCED).stream().map(Component::getString).toList()));
            String emoteName = extractEmoteName(lore);
            if (emoteName != null) {
                detectedEmotes.add(emoteName);
            }
        }
        if (!lastSavedEmotes.equals(detectedEmotes)) {
            lastSavedEmotes = new HashSet<>(detectedEmotes);
            saveSettings();
        }
    }

    private static void saveSettings() {
        CustomFile customFile = new CustomFile(ConfigsHandler.getConfigPath("emotes"));
        JsonObject savedEmotes = customFile.readJson();

        if (!savedEmotes.has("unlocked")) {
            savedEmotes.add("unlocked", new JsonArray());
        }

        JsonArray newUnlocked = new JsonArray();

        for (String emote : detectedEmotes) {
            newUnlocked.add(emote);
        }

        savedEmotes.add("unlocked", newUnlocked);

        customFile.writeJson(savedEmotes);
    }
}
