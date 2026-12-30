package cf.avicia.avomod2.client.hud;

import java.util.List;
import java.util.Locale;

/** One thing about a HUD element that can be changed in the {@link HudEditor}. Values are saved as text. */
public sealed interface HudOption {
    String id();

    String label();

    /** A sentence shown as a tooltip, or "" when the label says it all. */
    String help();

    static HudOption toggle(String id, String label, boolean def) {
        return toggle(id, label, def, "");
    }

    static HudOption toggle(String id, String label, boolean def, String help) {
        return new Toggle(id, label, def, help);
    }

    /** The first choice is the default. */
    static HudOption choice(String id, String label, String... choices) {
        return new Choice(id, label, List.of(choices), "");
    }

    static HudOption slider(String id, String label, float def, float min, float max, float step) {
        return new Slider(id, label, def, min, max, step, "");
    }

    /** @param rgb 0xRRGGBB, always opaque */
    static HudOption color(String id, String label, int rgb) {
        return color(id, label, rgb, "");
    }

    static HudOption color(String id, String label, int rgb, String help) {
        return new Paint(id, label, 0xFF000000 | rgb, false, help);
    }

    /** @param argb 0xAARRGGBB; the opacity can be changed too */
    static HudOption transparentColor(String id, String label, int argb) {
        return new Paint(id, label, argb, true, "");
    }

    /** A piece of the element that can be turned off and has its own colour. Clicking it in the editor finds this option. */
    static HudOption part(String id, String label, int rgb, String help) {
        return part(id, label, true, rgb, help);
    }

    static HudOption part(String id, String label, boolean def, int rgb, String help) {
        return new Part(id, label, new Toggle(id + ".shown", label, def, help),
                new Paint(id, label, 0xFF000000 | rgb, false, help), help);
    }

    /** A piece of the element without a single colour of its own. */
    static HudOption plainPart(String id, String label, String help) {
        return new Part(id, label, new Toggle(id + ".shown", label, true, help), null, help);
    }

    /** @param color null when it has none */
    record Part(String id, String label, Toggle shown, Paint color, String help) implements HudOption {}

    record Toggle(String id, String label, boolean def, String help) implements HudOption {
        boolean read(String saved) {
            return saved == null ? def : Boolean.parseBoolean(saved);
        }
    }

    record Choice(String id, String label, List<String> choices, String help) implements HudOption {
        /** A saved choice that no longer exists falls back to the default. */
        String read(String saved) {
            return saved != null && choices.contains(saved) ? saved : choices.getFirst();
        }

        String next(String current) {
            return choices.get((choices.indexOf(current) + 1) % choices.size());
        }
    }

    record Slider(String id, String label, float def, float min, float max, float step, String help) implements HudOption {
        float read(String saved) {
            if (saved == null) return def;
            try {
                float value = Float.parseFloat(saved);
                return Float.isFinite(value) ? Math.clamp(value, min, max) : def;
            } catch (NumberFormatException e) {
                return def;
            }
        }

        /** The nearest allowed value. */
        float snap(float value) {
            return Math.clamp(min + Math.round((value - min) / step) * step, min, max);
        }

        String write(float value) {
            return step >= 1 ? Integer.toString(Math.round(value)) : String.format(Locale.ROOT, "%.2f", value);
        }
    }

    record Paint(String id, String label, int def, boolean transparency, String help) implements HudOption {
        int read(String saved) {
            Integer color = saved == null ? null : parse(saved);
            return color == null ? def : color;
        }

        /** "#RRGGBB", or "#AARRGGBB" when the opacity can be changed. */
        String write(int argb) {
            return transparency ? String.format("#%08X", argb) : String.format("#%06X", argb & 0xFFFFFF);
        }

        /** Null when the text isn't a colour. Six digits mean fully opaque. */
        Integer parse(String text) {
            String hex = text.startsWith("#") ? text.substring(1) : text;
            if (!hex.matches("[0-9a-fA-F]{6}|[0-9a-fA-F]{8}")) return null;
            int color = Integer.parseUnsignedInt(hex, 16);
            return hex.length() == 6 || !transparency ? 0xFF000000 | color : color;
        }
    }
}
