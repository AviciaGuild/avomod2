package cf.avicia.avomod2.test;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;

/** Collects per-frame render durations recorded by GameRendererMixin. */
public final class FrameTimer {
    private static final Object LOCK = new Object();
    private static final List<Long> samplesNanos = new ArrayList<>();
    private static long start = -1;

    private FrameTimer() {}

    public static void frameStart() {
        start = System.nanoTime();
    }

    public static void frameEnd() {
        if (start < 0) return;
        long d = System.nanoTime() - start;
        start = -1;
        synchronized (LOCK) {
            samplesNanos.add(d);
        }
    }

    public static void reset() {
        synchronized (LOCK) {
            samplesNanos.clear();
        }
    }

    public record Stats(int frames, double avgMs, double p50Ms, double p95Ms, double maxMs) {
        @Override
        public String toString() {
            return String.format("frames=%d avg=%.2fms p50=%.2fms p95=%.2fms max=%.2fms", frames, avgMs, p50Ms, p95Ms, maxMs);
        }
    }

    public static Stats stats() {
        List<Long> copy;
        synchronized (LOCK) {
            copy = new ArrayList<>(samplesNanos);
        }
        if (copy.isEmpty()) return new Stats(0, 0, 0, 0, 0);
        Collections.sort(copy);
        double sum = 0;
        for (long v : copy) sum += v;
        return new Stats(copy.size(),
                sum / copy.size() / 1e6,
                copy.get(copy.size() / 2) / 1e6,
                copy.get((int) Math.min(copy.size() - 1, Math.ceil(copy.size() * 0.95) - 1)) / 1e6,
                copy.get(copy.size() - 1) / 1e6);
    }
}
