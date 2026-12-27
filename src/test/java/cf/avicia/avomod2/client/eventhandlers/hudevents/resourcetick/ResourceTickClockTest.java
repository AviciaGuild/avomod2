package cf.avicia.avomod2.client.eventhandlers.hudevents.resourcetick;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.time.Instant;
import org.junit.jupiter.api.Test;

class ResourceTickClockTest {
    private static long utc(String iso) {
        return Instant.parse(iso).toEpochMilli();
    }

    @Test
    void countsDownToTheTickSecond() {
        assertEquals(20.74, ResourceTickClock.secondsUntilTick(utc("2026-12-26T09:30:30Z"), 50.74), 1e-9);
        // Past the tick second: the next tick is in the next minute.
        assertEquals(59.0, ResourceTickClock.secondsUntilTick(utc("2026-12-26T09:30:51.740Z"), 50.74), 1e-9);
        // At the tick itself it starts over at 60, like the territory menu (which shows 60…1, never 0).
        assertEquals(60.0, ResourceTickClock.secondsUntilTick(utc("2026-12-26T09:30:50.740Z"), 50.74), 1e-9);
        assertEquals(0.5, ResourceTickClock.secondsUntilTick(utc("2026-12-26T09:30:59.500Z"), 0), 1e-9);
    }

    @Test
    void measuresClockOffsetFromTheMiddleOfTheRoundTrip() {
        // PC clock 3 s behind: sent at 10.000 and received at 10.400 on the PC, the server stamped 13.200.
        long sent = utc("2026-12-26T09:30:10Z"), received = sent + 400;
        Instant server = Instant.parse("2026-12-26T09:30:13.200Z");
        assertEquals(3_000L, ResourceTickClock.clockOffsetMs(server, sent, received).orElseThrow());
    }

    @Test
    void ignoresSlowRepliesForTheOffset() {
        long sent = utc("2026-12-26T09:30:10Z");
        Instant server = Instant.parse("2026-12-26T09:30:12Z");
        assertTrue(ResourceTickClock.clockOffsetMs(server, sent, sent + 5_000).isEmpty());
        assertTrue(ResourceTickClock.clockOffsetMs(null, sent, sent + 100).isEmpty());
    }

    @Test
    void trustsTheFastestRecentReply() {
        ResourceTickClock.OffsetFilter filter = new ResourceTickClock.OffsetFilter();
        long t = utc("2026-12-26T21:00:00Z");
        assertEquals(0L, filter.offsetMs());
        // First reply on a new connection: 1.1 s round trip, server stamped late, offset +480 ms.
        filter.add(Instant.ofEpochMilli(t + 550 + 480), t, t + 1_100);
        assertEquals(480L, filter.offsetMs());
        // A reused connection a minute later: 280 ms, offset +70 ms wins.
        t += 60_000;
        filter.add(Instant.ofEpochMilli(t + 140 + 70), t, t + 280);
        t += 60_000;
        filter.add(Instant.ofEpochMilli(t + 300 + 250), t, t + 600);
        assertEquals(70L, filter.offsetMs());
        // Ten minutes later the fast sample has aged out.
        t += ResourceTickClock.OffsetFilter.KEEP_MS;
        filter.add(Instant.ofEpochMilli(t + 200 + 120), t, t + 400);
        assertEquals(120L, filter.offsetMs());
    }

    @Test
    void parsesTheRestickReply() {
        // A real reply from www.avicia.info/api/restick on 2026-12-26.
        String body = "{\"tickSecond\":50.74,\"quality\":\"good\",\"samples\":18,\"lastChange\":{\"at\":"
                + "\"2026-12-26T08:53:22.670Z\",\"alignment\":1.02},\"updated\":\"2026-12-26T09:29:55.443Z\","
                + "\"serverTime\":\"2026-12-26T09:30:42.366Z\"}";
        ResourceTickClock.Estimate e = ResourceTickClock.parse(body).orElseThrow();
        assertEquals(50.74, e.tickSecond(), 1e-9);
        assertEquals("good", e.quality());
        assertEquals(Instant.parse("2026-12-26T09:30:42.366Z"), e.serverTime());

        assertTrue(ResourceTickClock.parse("{\"error\":\"No estimate yet\"}").isEmpty());
        assertTrue(ResourceTickClock.parse("<html>502</html>").isEmpty());
    }
}
