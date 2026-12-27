package cf.avicia.avomod2.client.eventhandlers.hudevents.resourcetick;

import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import java.time.Instant;
import java.util.Optional;

/**
 * The resource tick happens once a minute for all territories, when UTC reads {@code tickSecond} past the minute
 * (estimated by avicia.info's /api/restick).
 */
public final class ResourceTickClock {
    private ResourceTickClock() {}

    /** The offset's error is up to half the round trip. */
    static final long MAX_TRUSTED_ROUND_TRIP_MS = 2_000;

    public record Estimate(double tickSecond, String quality, Instant serverTime) {}

    /** Empty if the reply has no estimate. */
    public static Optional<Estimate> parse(String body) {
        try {
            JsonObject json = JsonParser.parseString(body).getAsJsonObject();
            if (!json.has("tickSecond") || json.get("tickSecond").isJsonNull()) return Optional.empty();
            String quality = json.has("quality") ? json.get("quality").getAsString() : "settling";
            Instant serverTime = json.has("serverTime") ? Instant.parse(json.get("serverTime").getAsString()) : null;
            return Optional.of(new Estimate(json.get("tickSecond").getAsDouble(), quality, serverTime));
        } catch (RuntimeException e) {
            return Optional.empty();
        }
    }

    /** Server clock minus PC clock, assuming the server stamped serverTime halfway through the round trip. */
    public static Optional<Long> clockOffsetMs(Instant serverTime, long sentMs, long receivedMs) {
        long roundTrip = receivedMs - sentMs;
        if (serverTime == null || roundTrip < 0 || roundTrip > MAX_TRUSTED_ROUND_TRIP_MS) return Optional.empty();
        return Optional.of(serverTime.toEpochMilli() - (sentMs + receivedMs) / 2);
    }

    /**
     * Keeps the offset measured with the shortest round trip over the last 10 minutes: a slow reply (a new
     * connection, a busy game) can hide up to half its round trip of error, a fast one can't.
     */
    public static final class OffsetFilter {
        static final long KEEP_MS = 10 * 60_000;
        private record Sample(long atMs, long roundTripMs, long offsetMs) {}
        private final java.util.ArrayDeque<Sample> samples = new java.util.ArrayDeque<>();

        public synchronized void add(Instant serverTime, long sentMs, long receivedMs) {
            clockOffsetMs(serverTime, sentMs, receivedMs)
                    .ifPresent(offset -> samples.addLast(new Sample(receivedMs, receivedMs - sentMs, offset)));
            while (!samples.isEmpty() && receivedMs - samples.peekFirst().atMs() > KEEP_MS) samples.removeFirst();
        }

        /** 0 until a reply was fast enough to trust. */
        public synchronized long offsetMs() {
            return samples.stream().min(java.util.Comparator.comparingLong(Sample::roundTripMs))
                    .map(Sample::offsetMs).orElse(0L);
        }
    }

    /** In (0, 60]: the territory menu counts 60…1. */
    public static double secondsUntilTick(long utcMs, double tickSecond) {
        double secondOfMinute = Math.floorMod(utcMs, 60_000L) / 1000.0;
        double left = (tickSecond - secondOfMinute) % 60;
        if (left <= 0) left += 60;
        return left;
    }
}
