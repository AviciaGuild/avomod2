package cf.avicia.avomod2.itemtally;

import java.util.HashSet;
import java.util.Map;
import java.util.Set;
import java.util.WeakHashMap;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.screens.inventory.AbstractContainerScreen;
import net.minecraft.network.chat.Component;
import net.minecraft.world.inventory.AbstractContainerMenu;
import net.minecraft.world.inventory.Slot;
import net.minecraft.world.item.ItemStack;

/**
 * "Show me where": points the way to an item, by highlighting the class to pick, the page to turn to and the item itself.
 */
public final class ItemFinder {
    private static final int COLOR = 0xFFFFD84A, FILL = 0x50FFD84A, BACKDROP = 0xC0100A14;
    private static final long TIMEOUT = 15 * 60_000;

    private record Target(String name, Section section, long since) {}

    private static Target target = null;
    /** The item has been on screen; stop looking once that menu closes. */
    private static boolean found = false;
    private static final Map<ItemStack, String> NAMES = new WeakHashMap<>();

    private ItemFinder() {}

    /** Stands and pedestals are only known by their position, which says little without the island they are on. */
    static boolean canPointTo(Section section) {
        return section.kind() != StorageKind.BUILD_STAND && section.kind() != StorageKind.PEDESTAL;
    }

    static boolean isTarget(String name, String sectionId) {
        return target != null && target.name().equals(name) && target.section().id().equals(sectionId);
    }

    static void start(String name, Section section) {
        target = new Target(name, section, System.currentTimeMillis());
        found = false;
    }

    static void stop() {
        target = null;
    }

    public static void onTick() {
        if (target == null) return;
        boolean closed = !(Minecraft.getInstance().gui.screen() instanceof AbstractContainerScreen<?>);
        if (found && closed || System.currentTimeMillis() - target.since() > TIMEOUT || !ItemTally.enabled()) stop();
    }

    public static void render(AbstractContainerScreen<?> screen, GuiGraphicsExtractor context) {
        if (target == null) return;
        AbstractContainerMenu menu = screen.getMenu();
        TallyView view = ItemTally.view();
        Section section = target.section();
        MenuKind open = ItemTally.openMenuKind();
        Set<Integer> highlighted = new HashSet<>();
        String step;
        boolean rightClass = section.character() == null || section.character().equals(ItemTally.currentCharacter());
        if (open == MenuKind.CLASS_MENU) {
            view.menuSlots.forEach((slot, id) -> {
                if (id.equals(section.character())) highlighted.add(slot);
            });
            boolean unsure = section.character() != null && highlighted.isEmpty();
            CharacterInfo c = view.characterOf(section);
            if (unsure && c != null) view.unknownClasses.stream().filter(e -> e.couldBe(c)).forEach(e -> highlighted.add(e.slot()));
            step = unsure && !highlighted.isEmpty() ? "on one of these classes. AvoMod knows which after you join it from this menu once" : section.character() == null ? view.location(section) + " (any class)" : highlighted.isEmpty() ? view.location(section) : "on this class: " + view.location(section);
        } else if (rightClass && (open != null && open.storage == section.kind() || section.kind() == StorageKind.INVENTORY)) {
            int page = section.kind().hasPages ? page(menu) : 0;
            if (page == section.page()) {
                boolean own = section.kind() == StorageKind.INVENTORY;
                for (Slot slot : menu.slots) {
                    boolean playerSlot = slot.container == Minecraft.getInstance().player.getInventory();
                    if (playerSlot == own && name(slot.getItem()).equals(target.name())) highlighted.add(slot.index);
                }
                if (!highlighted.isEmpty()) found = true;
                step = highlighted.isEmpty() ? "it isn't here any more" : "here";
            } else {
                highlighted.add(section.page() > page ? 52 : 51);
                step = "page " + section.page();
            }
        } else {
            step = directions(view, section, ItemTally.currentCharacter());
        }
        for (Slot slot : menu.slots) {
            if (!highlighted.contains(slot.index)) continue;
            int x = screen.leftPos + slot.x, y = screen.topPos + slot.y;
            context.fill(x - 1, y - 1, x + 17, y + 17, FILL);
            context.outline(x - 2, y - 2, 20, 20, COLOR);
        }
        var font = Minecraft.getInstance().font;
        Component text = Component.literal(target.name()).withColor(COLOR & 0xFFFFFF).append(Component.literal(": " + step).withColor(0xE0E0E0));
        int width = font.width(text), x = (context.guiWidth() - width) / 2;
        context.fill(x - 5, 2, x + width + 5, 16, BACKDROP);
        context.text(font, text, x, 5, 0xFFFFFFFF);
    }

    /** Where it is, and that it takes /class to get there if that is on another class (a deleted one can't be joined). */
    static String directions(TallyView view, Section section, String current) {
        CharacterInfo c = view.characterOf(section);
        boolean otherClass = c != null && current != null && !c.id.equals(current) && c.state == CharacterInfo.State.ACTIVE;
        return (otherClass ? "switch with /class to " : "") + view.location(section);
    }

    private static int page(AbstractContainerMenu menu) {
        if (menu.slots.size() < 53) return 1;
        int next = number(menu, 52), previous = number(menu, 51);
        return next > 0 ? next - 1 : previous > 0 ? previous + 1 : 1;
    }

    private static int number(AbstractContainerMenu menu, int slot) {
        return TallyRecorder.pageNumber(name(menu.slots.get(slot).getItem()));
    }

    private static String name(ItemStack stack) {
        return stack.isEmpty() ? "" : NAMES.computeIfAbsent(stack, ItemTally::itemName);
    }
}
