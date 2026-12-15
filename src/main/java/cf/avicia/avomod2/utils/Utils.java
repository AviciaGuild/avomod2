package cf.avicia.avomod2.utils;

import cf.avicia.avomod2.client.configs.ConfigsHandler;
import it.unimi.dsi.fastutil.ints.Int2ObjectMaps;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.components.ChatComponent;
import net.minecraft.network.HashedStack;
import net.minecraft.network.chat.ClickEvent;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.HoverEvent;
import net.minecraft.network.chat.MutableComponent;
import net.minecraft.network.chat.Style;
import net.minecraft.network.protocol.game.ServerboundContainerClickPacket;
import net.minecraft.util.Mth;
import net.minecraft.world.inventory.AbstractContainerMenu;
import net.minecraft.world.inventory.ContainerInput;
import net.minecraft.world.item.ItemStack;
import com.mojang.blaze3d.platform.InputConstants;
import org.lwjgl.sdl.SDLMouse;

import java.nio.FloatBuffer;

import java.time.Instant;
import java.util.*;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

public class Utils {
    public static String firstLetterCapital(String input) {
        return input.substring(0, 1).toUpperCase() + input.substring(1).toLowerCase();
    }

    public static String getReadableTime(int minutes) {
        return (minutes >= 1440.0 ? (int) Math.floor((minutes / 1440.0)) + "d " : "") + (int) (Math.floor((minutes % 1440) / 60.0)) + "h " + minutes % 60 + "m";
    }

    public static String getReadableTimeFromMillis(long millis) {
        long totalSeconds = millis / 1000;
        long minutes = totalSeconds / 60;
        long seconds = totalSeconds % 60;
        return (minutes >= 1 ? minutes + "m " : "") + seconds + "s";
    }

    /** Splits a component into styled literal pieces (replacement for Component.toFlatList, removed in 26.x). */
    public static List<Component> toFlatList(Component component, Style parentStyle) {
        List<Component> pieces = new ArrayList<>();
        component.visitUnbounded((style, string) -> {
            if (!string.isEmpty()) pieces.add(Component.literal(string).withStyle(style));
            return Optional.empty();
        }, parentStyle);
        return pieces;
    }

    public static boolean isMouseDown(int button) {
        // SDL button numbers start at 1; the state is a bit mask with bit (button - 1) set while held.
        return (SDLMouse.SDL_GetMouseState((FloatBuffer) null, (FloatBuffer) null) & (1 << (button - 1))) != 0;
    }

    public static boolean isKeyDown(int keyCode) {
        return InputConstants.isKeyDown(keyCode);
    }

    public static boolean isShiftDown() {
        return isKeyDown(InputConstants.KEY_LSHIFT) || isKeyDown(InputConstants.KEY_RSHIFT);
    }

    public static boolean isCtrlDown() {
        return isKeyDown(InputConstants.KEY_LCONTROL) || isKeyDown(InputConstants.KEY_RCONTROL);
    }

    public static String getFormattedWorld(String world) {
        String formattedWorld = world;
        if (world.matches("^\\d+")) {
            formattedWorld = "WC" + world;
        }
        return formattedWorld.toUpperCase(Locale.ROOT);
    }

    public static String getUnformattedString(String string) {
        if (string == null) {
            return null;
        }
        return string.replaceAll("§.", "");
    }

    public static String getCurrentWorld() {
        try {
            String name = Objects.requireNonNull(Objects.requireNonNull(Objects.requireNonNull(Minecraft.getInstance().getConnection()).getPlayerInfo(UUID.fromString("16ff7452-714f-2752-b3cd-c3cb2068f6af"))).getTabListDisplayName()).getString();
            return name.substring(name.indexOf("[") + 1, name.indexOf("]"));
        } catch (NullPointerException | IndexOutOfBoundsException ignored) {
            return null;
        }
    }

    public static MutableComponent makeMessageThatRunsCommand(String message, String command) {
        MutableComponent messageRes = Component.literal(message);
        messageRes.withStyle(messageRes.getStyle().withClickEvent(new ClickEvent.RunCommand(command)));
        messageRes.withStyle(messageRes.getStyle().withHoverEvent(new HoverEvent.ShowText(Component.nullToEmpty("§7Click to run §f" + command))));
        return messageRes;
    }

    public static boolean inHuntedMode() {
        if (Minecraft.getInstance().player != null) {
            String itemName = Minecraft.getInstance().player.getInventory().getItem(8).toString();
            return itemName.contains("snow");
        }
        return false;
    }

    public static String getReadableNumber(double number, int decimals) {
        if (number >= 1000000000) {
            return String.format("%sB", Math.round(number / (1000000000 / Math.pow(10, decimals))) / Math.pow(10, decimals));
        } else if (number >= 1000000) {
            return String.format("%sM", Math.round(number / (1000000 / Math.pow(10, decimals))) / Math.pow(10, decimals));
        } else if (number >= 1000) {
            return String.format("%sK", Math.round(number / (1000 / Math.pow(10, decimals))) / Math.pow(10, decimals));
        }

        return String.valueOf((int) number);
    }

    public static Component textWithoutTimeStamp(Component text) {
        return Component.literal(removeTimeStamp(text.getString())).setStyle(text.getStyle());
    }

    public static Component textWithoutDuplicate(Component text) {
        return Component.literal(removeDuplicateCounter(text.getString())).setStyle(text.getStyle());
    }

    /** Removes a legacy-formatted Wynntils timestamp ("§8[§7hh:mm§8]§r ") if there is one. */
    public static String removeTimeStamp(String s) {
        return s.replaceAll("§8\\[§7.+?§8\\]§[rf] *", "");
    }

    /** Removes the " §7(n)" counter that StackDuplicateMessages appends. */
    public static String removeDuplicateCounter(String s) {
        return s.replaceAll(" §7\\(\\d+\\)", "");
    }

    public static String removePrivateUseChars(String inputStr) {
        StringBuilder result = new StringBuilder();

        // Iterate through the string, checking each character and removing PUAs
        for (int i = 0; i < inputStr.length(); i++) {
            char c = inputStr.charAt(i);

            // Check if it's a high surrogate (I.e the start of a UTF-16 character, 2 UTF-8 characters make 1 character)
            if (Character.isHighSurrogate(c) && i + 1 < inputStr.length()) {
                char low = inputStr.charAt(i + 1);
                int codePoint = Character.toCodePoint(c, low);

                // Check if the code point is within the PUA range or supplementary PUA range item shares should be above 0xF0000 and will be kept
                if (codePoint >= 0xFFFF && codePoint <= 0xF0000) {
                    // Skip the surrogate pair
                    i++; // Skip the next low surrogate as it's part of the pair
                    continue;
                }
                // Append the valid supplementary character (surrogate pair)
                result.append(c).append(low);
            }
            else if (c >= 0xE000 && c <= 0xF8FF) {
                // Check for BMP PUA characters and skip them
                continue;
            }
            // For normal characters, just append them
            result.append(c);
        }
        // Regex to match invisible characters (whitespace, format control, invisible punctuation, etc.)
        String invisibleCharactersRegex = "[\\u0000-\\u001F\\u007F\\u200B\\u200C\\u200D\\u2060\\u2061\\u2062\\u2063\\u2064\\u2028\\u2029\\uFEFF]";

        // Normalize spaces and trim the result
        return result.toString().replaceAll(invisibleCharactersRegex, "").replaceAll("\\s+", " ").trim();
    }

    /** The readable message without Wynncraft's decorations. See {@link WynnChat#clean(Component)}. */
    public static String getChatMessageWithOnlyMessage(Component message) {
        return WynnChat.clean(message);
    }

    public static List<String> getAllColors(Component text) {
        List<String> colors = new ArrayList<>();
        if (text.getStyle().getColor() != null) {
            colors.add(text.getStyle().getColor().formatValue());
        }
        for (Component sibling : text.getSiblings()) {
            colors.addAll(getAllColors(sibling));
        }
        return colors;
    }

    private static final Pattern LOCAL_PATTERN = Pattern.compile("^[\uE040-\uE059]{2}[\uE060-\uE069]{1,3}? .+", Pattern.DOTALL);
    private static final Pattern GAME_MESSAGE_PATTERN = Pattern.compile("^[A-Z0-9].*$", Pattern.DOTALL);

    /**
     * Channel of a chat message. Uses the Wynncraft badge glyph when there is one (see {@link WynnChat}); a
     * continuation message inherits the channel of the previous badged message. Messages without a badge fall back
     * to pattern matching on the raw text.
     */
    public static MessageType getMessageType(Component message) {
        if (message == null) {
            return MessageType.OTHER;
        }
        MessageType channel = WynnChat.channelOf(message);
        if (channel != null && channel != MessageType.AMBIGUOUS) {
            return channel;
        }
        if (channel == MessageType.AMBIGUOUS) {
            // Continuation without a known previous channel (e.g. first message after joining): guess from colors.
            List<String> textColors = getAllColors(message);
            if (textColors.contains("#FFFF55")) return MessageType.PARTY; // Party is yellow
            if (textColors.contains("#55FFFF")) return MessageType.GUILD; // Guild is aqua
            return MessageType.OTHER;
        }
        String raw = removeDuplicateCounter(removeTimeStamp(message.getString()));
        if (LOCAL_PATTERN.matcher(raw).matches()) return MessageType.LOCAL;
        if (GAME_MESSAGE_PATTERN.matcher(raw).matches()) return MessageType.GAME_MESSAGE;
        return MessageType.OTHER;
    }

    /** The chat box the HUD shows (Wynntils' wrapper when its chat tabs are on), as opposed to e.g. a Wynntils tab's own. */
    public static boolean isMainChat(ChatComponent chat) {
        Minecraft mc = Minecraft.getInstance();
        return mc.gui == null || mc.gui.hud == null || chat == mc.gui.hud.getChat();
    }

    public static List<Integer> getVisibleMessagesByMessageIndex(int index) {
        return getVisibleMessagesByMessageIndex(Minecraft.getInstance().gui.hud.getChat(), index);
    }

    public static List<Integer> getVisibleMessagesByMessageIndex(ChatComponent chatHud, int index) {
        List<Integer> result = new ArrayList<>();
        int messageIndex = -1;
        for (int i = 0; i < chatHud.trimmedMessages.size(); i++) {
            if (chatHud.trimmedMessages.get(i).endOfEntry()) {
                ++messageIndex;
            }
            if (messageIndex == index) {
                // Add the indexes in reverse order so if they need to be removed it will not break
                result.addFirst(i);
            }
        }
        return result;
    }

    public static Component getChatMessageAt(double mouseX, double mouseY) {
        Minecraft client = Minecraft.getInstance();
        ChatComponent chatHud = client.gui.hud.getChat();

        int windowHeight = client.getWindow().getGuiScaledHeight();

        // 1. Convert mouse to chat-local coordinates
        double scale = chatHud.getScale();
        double chatX = mouseX / scale - 4.0; // undo translate(4, 0)
        double chatY = mouseY / scale;

        // 2. Chat vertical bounds
        int chatBottomY = Mth.floor((windowHeight - 40) / scale);
        int chatTopY = chatBottomY - chatHud.getHeight();

        if (chatY < chatTopY || chatY > chatBottomY) {
            return null;
        }

        // 3. Determine visible line index
        int lineHeight = chatHud.getLineHeight();
        int relativeY = chatBottomY - (int) chatY;
        int visibleLineIndex = relativeY / lineHeight;

        int index = visibleLineIndex + chatHud.chatScrollbarPos;

        if (index < 0 || index >= chatHud.trimmedMessages.size()) {
            return null;
        }

        // 4. Map visible line → logical message (same as your old logic)
        int messageIndex = -1;
        for (int i = 0; i <= index; i++) {
            if (chatHud.trimmedMessages.get(i).endOfEntry()) {
                ++messageIndex;
            }
        }

        if (messageIndex >= 0 && messageIndex < chatHud.allMessages.size()) {
            return chatHud.allMessages.get(messageIndex).content();
        }

        return null;
    }


    public static void sendClickPacket(AbstractContainerMenu screenHandler, short slot, byte button, ContainerInput slotActionType, ItemStack itemStack) {
        if (Minecraft.getInstance().getConnection() != null) {
            Minecraft.getInstance().getConnection().send(
                    new ServerboundContainerClickPacket(
                            screenHandler.containerId,
                            screenHandler.getStateId(),
                            slot,
                            button,
                            slotActionType,
                            Int2ObjectMaps.emptyMap(),
                            HashedStack.create(itemStack, Objects::hashCode)
                    )
            );
        }
    }

    public static Instant parseTimestamp(String timestamp) {
        if (timestamp.endsWith("000")) {
            return Instant.parse(timestamp.replace("000", "Z"));
        }
        return Instant.parse(timestamp);
    }

    public static String getApiUrl() {
        String configUrl = ConfigsHandler.getConfig("aviciaApiDomain");
        if (!configUrl.isEmpty()) {
            return String.format("https://%s/api", configUrl.replaceAll("https?://", "").replaceAll("/$", ""));
        }
        return "";
    }
}
