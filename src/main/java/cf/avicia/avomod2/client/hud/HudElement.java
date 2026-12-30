package cf.avicia.avomod2.client.hud;

import cf.avicia.avomod2.client.configs.ConfigsHandler;
import java.util.ArrayList;
import java.util.List;
import java.util.function.Supplier;
import net.minecraft.client.Minecraft;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.MutableComponent;

/**
 * Something the mod draws on the screen that can be moved and restyled in the {@link HudEditor}. Each HUD class declares
 * its own element with its options and reads its style from it; {@link HudElements} lists them all.
 */
public final class HudElement {
    public final String key, title;
    final List<HudOption> options;
    /** The setting that turns it on, or null when it has none; then the choice is saved with its style. */
    private final String configKey;
    private final Supplier<String> defaultPlacement;
    private final Supplier<HudBox> sample;
    private int savedAbove = 0;

    /**
     * @param sample what the editor shows; has to work outside Wynncraft and use the current style
     */
    public HudElement(String key, String title, String configKey, String defaultPlacement, float size, int background,
                      Supplier<HudBox> sample, HudOption... options) {
        this(key, title, configKey, () -> defaultPlacement, size, background, sample, options);
    }

    public HudElement(String key, String title, String configKey, Supplier<String> defaultPlacement, float size,
                      int background, Supplier<HudBox> sample, HudOption... options) {
        this.key = key;
        this.title = title;
        this.configKey = configKey;
        this.defaultPlacement = defaultPlacement;
        this.sample = sample;
        this.options = new ArrayList<>();
        this.options.add(new HudOption.Slider("size", "Size", size, 0.5F, Math.max(4, size * 2), 0.05F,
                "You can also scroll over the element."));
        this.options.add(HudOption.transparentColor("background", "Background", background));
        this.options.add(HudOption.toggle("shadow", "Text shadow", true));
        this.options.addAll(List.of(options));
    }

    /** For an element that has always been drawn this many pixels under its saved place, so nobody's layout shifts. */
    public HudElement savedAbove(int pixels) {
        savedAbove = pixels;
        return this;
    }

    public boolean enabled() {
        return configKey != null ? ConfigsHandler.getConfigBoolean(configKey)
                : !"false".equals(HudStore.style(key, "enabled"));
    }

    void setEnabled(boolean enabled) {
        if (configKey != null) ConfigsHandler.updateConfigs(configKey, enabled ? "Enabled" : "Disabled");
        else HudStore.setStyle(key, "enabled", Boolean.toString(enabled));
    }

    HudBox sample() {
        return sample.get();
    }

    public HudPlacement placement() {
        HudPlacement saved = HudPlacement.parse(HudStore.location(key));
        return moved(saved != null ? saved : HudPlacement.parse(defaultPlacement.get()), savedAbove);
    }

    void setPlacement(HudPlacement placement) {
        HudStore.setLocation(key, moved(placement, -savedAbove).toString());
    }

    private static HudPlacement moved(HudPlacement placement, int down) {
        return down == 0 ? placement
                : new HudPlacement(placement.x(), placement.y() + (float) down / screenHeight(), placement.align());
    }

    /** Whether a toggle is on or a part is shown. */
    public boolean on(String id) {
        HudOption.Toggle toggle = option(id) instanceof HudOption.Part part ? part.shown() : (HudOption.Toggle) option(id);
        return toggle.read(HudStore.style(key, toggle.id()));
    }

    public float number(String id) {
        return ((HudOption.Slider) option(id)).read(HudStore.style(key, id));
    }

    public String choice(String id) {
        return ((HudOption.Choice) option(id)).read(HudStore.style(key, id));
    }

    /** 0xAARRGGBB */
    public int color(String id) {
        HudOption.Paint paint = option(id) instanceof HudOption.Part part ? part.color() : (HudOption.Paint) option(id);
        return paint.read(HudStore.style(key, id));
    }

    /** Text in one of this element's colours. */
    public MutableComponent text(String text, String colorId) {
        return tagged(Component.literal(text).withColor(color(colorId) & 0xFFFFFF), colorId);
    }

    /** Text of one of this element's parts in the part's colour, or nothing when the part is turned off. */
    public MutableComponent part(String id, String text) {
        return on(id) ? text(text, id) : Component.empty();
    }

    /** Text of a part in the colour of another option. */
    public MutableComponent part(String id, String text, String colorId) {
        return on(id) ? tagged(text(text, colorId), id) : Component.empty();
    }

    /** Marks text as belonging to an option, for {@link HudBox#regions}. Insertions don't change how text is drawn. */
    public static MutableComponent tagged(MutableComponent text, String optionId) {
        return text.withStyle(style -> style.withInsertion(optionId));
    }

    void set(HudOption option, String value) {
        HudStore.setStyle(key, option.id(), value);
    }

    HudOption option(String id) {
        for (HudOption option : options) if (option.id().equals(id)) return option;
        throw new IllegalArgumentException(key + " has no option " + id);
    }

    static int screenWidth() {
        return Minecraft.getInstance().getWindow().getGuiScaledWidth();
    }

    static int screenHeight() {
        return Minecraft.getInstance().getWindow().getGuiScaledHeight();
    }
}
