package cf.avicia.avomod2.client.hud;

import static org.junit.jupiter.api.Assertions.*;

import java.util.List;
import org.junit.jupiter.api.Test;

class HudSnapTest {
    private static HudSnap find(float position, HudSnap.Span... others) {
        return HudSnap.find(position, 100, 640, List.of(others));
    }

    @Test
    void snapsToTheScreen() {
        assertEquals(new HudSnap(270, 320), find(273));
        assertEquals(new HudSnap(0, 0), find(2));
        assertEquals(new HudSnap(540, 640), find(537));
        assertNull(find(200));
    }

    @Test
    void snapsToOtherElements() {
        var other = new HudSnap.Span(150, 190);
        assertEquals(new HudSnap(150, 150), find(152, other)); // starts lined up
        assertEquals(new HudSnap(190, 190), find(191, other)); // right after it
        assertEquals(new HudSnap(50, 150), find(48, other)); // right before it
        assertEquals(new HudSnap(120, 170), find(121, other)); // centred on it
    }

    @Test
    void theNearestWins() {
        assertEquals(new HudSnap(203, 203), find(202, new HudSnap.Span(199, 400), new HudSnap.Span(203, 410)));
    }
}
