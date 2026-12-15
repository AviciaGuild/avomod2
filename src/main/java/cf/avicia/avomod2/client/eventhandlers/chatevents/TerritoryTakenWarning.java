package cf.avicia.avomod2.client.eventhandlers.chatevents;

import cf.avicia.avomod2.client.configs.ConfigsHandler;
import cf.avicia.avomod2.utils.Utils;
import java.util.regex.Pattern;
import net.minecraft.client.Minecraft;
import net.minecraft.network.chat.Component;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;

public class TerritoryTakenWarning {
    private static final String newWarMessagePrefix = "󏿼󏿿󏿾";
    private static final String repeatedWarMessagePrefix = "󏿼󐀆";
    private static final Pattern territoryTakenPattern = Pattern.compile("^\\[(.+)] has taken control of (.+)!");

    public static Component onMessage(Component message) {
        if (!ConfigsHandler.getConfigBoolean("territoryTakenSound")) {
            return message;
        }
        String unformattedMessage = Utils.getUnformattedString(Utils.textWithoutTimeStamp(message).getString()).replaceAll("&.", "");
        unformattedMessage = unformattedMessage.replaceAll(newWarMessagePrefix, "").replaceAll(repeatedWarMessagePrefix, "").replaceAll("\\s+", " ").trim();
        if (territoryTakenPattern.matcher(unformattedMessage).find()) {
            if (Minecraft.getInstance().level != null && Minecraft.getInstance().player != null) {
                Minecraft.getInstance().level.playSound(Minecraft.getInstance().player, Minecraft.getInstance().player.blockPosition(), SoundEvents.GOAT_HORN_SOUND_VARIANTS.get(1).value(), SoundSource.MASTER, 1f, 10f);
                Minecraft.getInstance().level.playSound(Minecraft.getInstance().player, Minecraft.getInstance().player.blockPosition(), SoundEvents.END_PORTAL_SPAWN, SoundSource.MASTER, 1f, 10f);
            }
        }
        return message;
    }
}
