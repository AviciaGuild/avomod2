package cf.avicia.avomod2.client.eventhandlers.screenevents;

import cf.avicia.avomod2.client.configs.ConfigsHandler;
import cf.avicia.avomod2.client.eventhandlers.chatevents.ShowRealName;
import cf.avicia.avomod2.client.eventhandlers.hudevents.attacktimermenu.AttackTimerMenu;
import cf.avicia.avomod2.client.eventhandlers.hudevents.attacktimermenu.ChatDefenseInfo;
import cf.avicia.avomod2.utils.MessageType;
import cf.avicia.avomod2.utils.Utils;
import java.util.List;
import java.util.Objects;
import java.util.Optional;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.gui.screens.inventory.ContainerScreen;
import net.minecraft.core.NonNullList;
import net.minecraft.network.chat.Component;
import net.minecraft.world.inventory.Slot;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.TooltipFlag;

public class AttackedTerritoryDifficulty {

    private static long currentTime = System.currentTimeMillis();
    private static String currentTerritory = null;
    private static String currentDefense = null;

    public static void beforeRender(Minecraft client, Screen screen, int scaledWidth, int scaledHeight, Screen screen1, GuiGraphicsExtractor drawContext, int mouseX, int mouseY) {
        if (ConfigsHandler.getConfigBoolean("disableAll") || client.player == null || screen == null) return;
        if (!(screen1 instanceof ContainerScreen) || !screen1.getTitle().getString().contains("Attacking: "))
            return;
        try {
            String territoryDefense = null;

            NonNullList<Slot> containerSlots = client.player.containerMenu.slots;
            ItemStack attackInfoItem = containerSlots.get(13).getItem();
            List<Component> territoryLore = attackInfoItem.getTooltipLines(Item.TooltipContext.EMPTY, client.player, TooltipFlag.ADVANCED);
            if (territoryLore.size() < 2) {
                return;
            }
            String territoryDefenseMessage = territoryLore.get(1).getString();

            Optional<Component> timerTextOptional = territoryLore.stream().filter(line ->
                    Objects.requireNonNull(Utils.getUnformattedString(line.getString())).startsWith("Time to Start")).findFirst();
            if (timerTextOptional.isEmpty()) return;

            String timerText = timerTextOptional.get().getString();
            String[] timerSplit = timerText.split(": ");

            if (timerSplit.length < 2) return;
            String timer = Utils.getUnformattedString(timerSplit[1].split("m")[0]);
            if (timer == null) return;

            if (territoryDefenseMessage.contains("Territory Defences")) {
                String unformattedTerritoryDefenseMessage = Utils.getUnformattedString(territoryDefenseMessage);

                territoryDefense = unformattedTerritoryDefenseMessage.split(": ")[1];
            }

            if (territoryDefense == null) return;

            currentDefense = territoryDefense;
            currentTerritory = screen1.getTitle().getString().split(": ")[1];
            currentTime = System.currentTimeMillis();
        } catch (Exception e) {
            e.printStackTrace();
        }
    }

    public static Component onMessage(Component message) {
        if (ConfigsHandler.getConfigBoolean("disableAll")) return message;
        String unformattedMessage = Utils.getUnformattedString(message.getString());
        if (unformattedMessage == null) return message;

        if (ConfigsHandler.getConfigBoolean("terrDefenseInChat") && unformattedMessage.contains("The war for") && unformattedMessage.endsWith("minutes.")) {
            String territory = unformattedMessage.split("for ")[1].split(" will")[0];
            if (System.currentTimeMillis() - currentTime > 5000 || !territory.equals(currentTerritory))
                return message;

            if (Minecraft.getInstance().getConnection() != null) {
                Minecraft.getInstance().getConnection().sendCommand(String.format("g %s defense is %s", currentTerritory, currentDefense));
            }
        }
        boolean isGuildMessage = Utils.getMessageType(message) == MessageType.GUILD;
        String regex = "(?<username>[^:]+): (?<territory>.+) defense is (?<defense>Very Low|Low|Medium|High|Very High).*";
        Pattern pattern = Pattern.compile(regex);
        Matcher matcher = pattern.matcher(Utils.getChatMessageWithOnlyMessage(message));

        if (isGuildMessage && matcher.find()) {
            String username = matcher.group("username");
            String territory = matcher.group("territory");
            String defense = matcher.group("defense");
            String realName = ShowRealName.getRealName(message);
            if (realName != null) {
                username = realName;
            }

            AttackTimerMenu.chatDefenses.put(territory, new ChatDefenseInfo(username, territory, defense, System.currentTimeMillis()));
        }

        return message;
    }

}
