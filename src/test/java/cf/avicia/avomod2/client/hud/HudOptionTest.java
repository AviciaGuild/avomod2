package cf.avicia.avomod2.client.hud;

import static org.junit.jupiter.api.Assertions.*;

import java.util.List;
import org.junit.jupiter.api.Test;

class HudOptionTest {
    @Test
    void missingOrBrokenValuesFallBackToTheDefault() {
        var slider = new HudOption.Slider("size", "Size", 1.5F, 0.5F, 4, 0.05F, "");
        for (String broken : new String[]{null, "", "big", "NaN"}) assertEquals(1.5F, slider.read(broken));
        assertEquals(4, slider.read("99"));
        var choice = new HudOption.Choice("layout", "Layout", List.of("Row", "Column"), "");
        assertEquals("Row", choice.read(null));
        assertEquals("Row", choice.read("Removed layout"));
        var paint = new HudOption.Paint("text", "Text", 0xFF112233, false, "");
        assertEquals(0xFF112233, paint.read(null));
        assertEquals(0xFF112233, paint.read("#12"));
    }

    @Test
    void sliderValuesSurviveSaving() {
        var size = new HudOption.Slider("size", "Size", 1, 0.5F, 4, 0.05F, "");
        assertEquals("1.05", size.write(size.snap(1.06F)));
        assertEquals(1.05F, size.read("1.05"), 1e-6);
        var width = new HudOption.Slider("width", "Width", 182, 20, 400, 2, "");
        assertEquals("184", width.write(width.snap(183.2F)));
    }

    @Test
    void choicesCycle() {
        var choice = new HudOption.Choice("layout", "Layout", List.of("Row", "Column", "Grid"), "");
        assertEquals("Column", choice.next("Row"));
        assertEquals("Row", choice.next("Grid"));
    }

    @Test
    void colors() {
        var opaque = new HudOption.Paint("text", "Text", 0xFFFFFFFF, false, "");
        assertEquals("#00FF7F", opaque.write(0xFF00FF7F));
        assertEquals(0xFF00FF7F, opaque.parse("#00FF7F"));
        assertEquals(0xFF00FF7F, opaque.parse("1200ff7f"), "opacity isn't allowed here");
        var background = new HudOption.Paint("background", "Background", 0x64646464, true, "");
        assertEquals("#00FF0000", background.write(0x00FF0000));
        assertEquals(0x00FF0000, background.parse("#00FF0000"));
        assertEquals(0xFFFF0000, background.parse("FF0000"));
        assertNull(background.parse("#GG0000"));
    }
}
