package cf.avicia.avomod2.client.eventhandlers.hudevents;

import com.mojang.blaze3d.platform.InputConstants;
import cf.avicia.avomod2.client.configs.ConfigsHandler;
import cf.avicia.avomod2.inventoryoverlay.gui.RegularButtonWidget;
import cf.avicia.avomod2.inventoryoverlay.util.InventoryOverlayUtils;
import net.fabricmc.fabric.api.client.screen.v1.ScreenMouseEvents;
import net.fabricmc.fabric.api.client.screen.v1.Screens;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.components.AbstractWidget;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.components.Tooltip;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.gui.screens.inventory.ContainerScreen;
import net.minecraft.network.chat.Component;
import net.minecraft.world.inventory.Slot;
import net.minecraft.world.item.ItemStack;
import java.util.List;

/**
 * A button next to container titles that cycles through the crafting professions and highlights the ingredients usable
 * for the selected one. Left click goes forward, right click back.
 */
public class ProfessionHighlighter {
    /** @param craftedTypes what materials for this profession say they craft (lowercase) */
    private record Profession(String label, String name, List<String> craftedTypes) {}

    // Labels are the circled letters Wynncraft's resource pack draws as profession icons.
    // Tooltips (December 2026), each name preceded by an icon glyph, lists possibly wrapped over several lines:
    // - ingredients: "Can be used in recipes for" + the profession names, e.g. "Alchemism  Jeweling"
    // - materials: "Can be used to purchase blocks in Housing, or to craft" + item types, e.g. "Spears, Daggers, Boots"
    private static final List<Profession> PROFESSIONS = List.of(
            new Profession("-", null, List.of()),
            new Profession("Ⓐ", "Cooking", List.of("food")),
            new Profession("Ⓓ", "Jeweling", List.of("rings", "bracelets", "necklaces")),
            new Profession("Ⓔ", "Scribing", List.of("scrolls")),
            new Profession("Ⓕ", "Tailoring", List.of("boots", "leggings")),
            new Profession("Ⓖ", "Weaponsmithing", List.of("spears", "daggers")),
            new Profession("Ⓗ", "Armouring", List.of("helmets", "chestplates")),
            new Profession("Ⓘ", "Woodworking", List.of("bows", "wands", "reliks")),
            new Profession("Ⓛ", "Alchemism", List.of("potions")));
    private static final int HIGHLIGHT_COLOR = 0x640000FF;

    private static Button buttonWidget;
    private static int selectedProfIndex = 0;

    public static void addProfessionButton(Screen screen, int scaledWidth, int scaledHeight) {
        if (ConfigsHandler.getConfigBoolean("disableAll") || !ConfigsHandler.getConfigBoolean("profHighlighter")) return;
        init(scaledWidth, scaledHeight);
        Screens.getWidgets(screen).add(buttonWidget);
        ScreenMouseEvents.afterMouseClick(screen).register((screen1, click, doubled) -> {
            if (buttonWidget != null) {
                buttonWidget.setFocused(false);
                if (buttonWidget.isMouseOver(click.x(), click.y()) && click.button() == InputConstants.MOUSE_BUTTON_RIGHT) {
                    select(selectedProfIndex + PROFESSIONS.size() - 1);
                    AbstractWidget.playButtonClickSound(Minecraft.getInstance().getSoundManager());
                }
            }
            return true;
        });
    }

    private static void select(int index) {
        selectedProfIndex = index % PROFESSIONS.size();
        Profession profession = PROFESSIONS.get(selectedProfIndex);
        buttonWidget.setMessage(Component.nullToEmpty(profession.label()));
        buttonWidget.setTooltip(Tooltip.create(Component.nullToEmpty(profession.name() == null ? "Highlight ingredients for a profession" : profession.name())));
    }

    /** Called from HandledScreen.render (see InventoryOverlayRenderMixin) so the highlights stay under tooltips. */
    public static void render(Screen screen, Minecraft client, GuiGraphicsExtractor drawContext) {
        if (!(screen instanceof ContainerScreen containerScreen) || client.player == null || selectedProfIndex == 0
                || ConfigsHandler.getConfigBoolean("disableAll") || !ConfigsHandler.getConfigBoolean("profHighlighter")) {
            return;
        }
        Profession profession = PROFESSIONS.get(selectedProfIndex);
        for (Slot slot : client.player.containerMenu.slots) {
            ItemStack stack = slot.getItem();
            if (stack.isEmpty() || !isUsedBy(InventoryOverlayUtils.loreText(stack), profession)) continue;
            int x = containerScreen.leftPos + slot.x;
            int y = containerScreen.topPos + slot.y;
            drawContext.fill(x, y, x + 16, y + 16, HIGHLIGHT_COLOR);
        }
    }

    /** @param lore the item's tooltip as lowercase text, one tooltip line per text line */
    static boolean isUsedBy(String lore, Profession profession) {
        String professions = listAfter(lore, "can be used in recipes for");
        if (professions.contains(profession.name().toLowerCase())) return true;
        String craftedTypes = listAfter(lore, "or to craft");
        return profession.craftedTypes().stream().anyMatch(craftedTypes::contains);
    }

    static boolean isUsedBy(String lore, String professionName) {
        return PROFESSIONS.stream().filter(p -> professionName.equals(p.name())).findFirst()
                .map(p -> isUsedBy(lore, p)).orElseThrow();
    }

    /** The text after {@code marker} up to the first following line without any letters (the list's end), or "". */
    private static String listAfter(String lore, String marker) {
        int start = lore.indexOf(marker);
        if (start < 0) return "";
        StringBuilder list = new StringBuilder();
        String[] lines = lore.substring(start + marker.length()).split("\n", -1);
        for (int i = 0; i < lines.length; i++) {
            if (i > 0 && lines[i].chars().noneMatch(c -> c >= 'a' && c <= 'z')) break;
            list.append(lines[i]).append('\n');
        }
        return list.toString();
    }

    private static void init(int scaledWidth, int scaledHeight) {
        final int slots = Minecraft.getInstance().player != null ? Minecraft.getInstance().player.containerMenu.slots.size() : 0;
        final int rows = slots / 9;
        final int rowHeight = 18;
        final double rowHeightAdjustment = Math.floor(((rows - 3) * -0.5) * rowHeight);
        int topLeftY = (int) ((scaledHeight / 2) - rowHeightAdjustment - (rows - 1) * rowHeight - 12);
        buttonWidget = new RegularButtonWidget((scaledWidth / 2) + 90, topLeftY, 20, 20, Component.empty(), button -> select(selectedProfIndex + 1));
        select(selectedProfIndex);
    }
}
