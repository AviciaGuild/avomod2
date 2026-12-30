package cf.avicia.avomod2.client.hud;

/**
 * Where a HUD element is, as fractions of the screen so it survives other window sizes and GUI scales. x is the side the
 * element is aligned to: its left edge on the left half of the screen, its right edge on the right half.
 * Saved as "x,y,true" (left), "x,y,false" (right) or "0.5,y,center".
 */
public record HudPlacement(float x, float y, Align align) {
    public enum Align {
        LEFT, CENTER, RIGHT;

        /** Where something this wide starts within a wider space. */
        public int offset(int width, int space) {
            return switch (this) {
                case LEFT -> 0;
                case CENTER -> (space - width) / 2;
                case RIGHT -> space - width;
            };
        }
    }

    /** Null when the text isn't a placement. */
    public static HudPlacement parse(String text) {
        String[] parts = text == null ? new String[0] : text.split(",");
        if (parts.length != 3) return null;
        try {
            float x = Float.parseFloat(parts[0]), y = Float.parseFloat(parts[1]);
            if (!Float.isFinite(x) || !Float.isFinite(y)) return null;
            return new HudPlacement(x, y, switch (parts[2]) {
                case "center" -> Align.CENTER;
                case "true" -> Align.LEFT;
                default -> Align.RIGHT;
            });
        } catch (NumberFormatException e) {
            return null;
        }
    }

    /** The placement of a box whose top left corner is at this position, moved onto the screen if it's outside. */
    public static HudPlacement at(float left, float top, float width, float height, int screenWidth, int screenHeight) {
        left = Math.clamp(left, 0, Math.max(0, screenWidth - width));
        top = Math.clamp(top, 0, Math.max(0, screenHeight - height));
        float y = top / screenHeight;
        float offCenter = left + width / 2 - screenWidth / 2F;
        // Half a pixel off is as centred as a box with an odd width gets.
        if (Math.abs(offCenter) <= 0.5F) return new HudPlacement(0.5F, y, Align.CENTER);
        return offCenter < 0 ? new HudPlacement(left / screenWidth, y, Align.LEFT)
                : new HudPlacement((left + width) / screenWidth, y, Align.RIGHT);
    }

    /** Left edge in GUI pixels. Not kept on the screen: saved places are honoured exactly. */
    public int left(float width, int screenWidth) {
        float left = switch (align) {
            case LEFT -> x * screenWidth;
            case CENTER -> (screenWidth - width) / 2;
            case RIGHT -> x * screenWidth - width;
        };
        return Math.round(left);
    }

    /** Top edge in GUI pixels. */
    public int top(int screenHeight) {
        return Math.round(y * screenHeight);
    }

    @Override
    public String toString() {
        return x + "," + y + "," + switch (align) {
            case LEFT -> "true";
            case CENTER -> "center";
            case RIGHT -> "false";
        };
    }
}
