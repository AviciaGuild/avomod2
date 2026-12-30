package cf.avicia.avomod2.client.eventhandlers.hudevents.resourcetick;

import cf.avicia.avomod2.client.hud.HudBox;
import cf.avicia.avomod2.client.hud.HudElement;
import cf.avicia.avomod2.client.hud.HudOption;
import cf.avicia.avomod2.utils.Utils;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.time.Duration;
import java.util.List;
import java.util.Optional;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.network.chat.Component;

/** Counts down to the next resource tick. "~": the estimate is settling. "?": it's old. */
public class ResourceTickHud {
    public static final HudElement HUD = new HudElement("resourceTickHud", "Resource tick", "resourceTickHud", "1,0.05,false",
            1F, 0x64646464, () -> box("23s", "text"),
            HudOption.part("label", "\"Res\"", 0xAAAAAA, ""),
            HudOption.color("text", "Countdown", 0xFFFFFF, "Seconds until your guild's territories get their resources."),
            HudOption.color("soon", "Last 5 seconds", 0x55FF55),
            HudOption.color("settling", "Settling (~)", 0xFFFF55,
                    "The time of the tick has just changed and may be a little off."),
            HudOption.color("old", "Old (?)", 0x555555, "No new data from avicia.info for a while."));
    /** The server updates its estimate once a minute. */
    private static final long REFRESH_MS = 60_000, RETRY_MS = 30_000;
    private static final long OLD_AFTER_MS = 10 * 60_000;
    private static final Duration TIMEOUT = Duration.ofSeconds(10);

    private static volatile ResourceTickClock.Estimate estimate = null;
    private static volatile long fetchedAtMs = 0;
    private static final ResourceTickClock.OffsetFilter clockOffset = new ResourceTickClock.OffsetFilter();
    /** Reused, so later fetches skip connection setup and measure the clock offset more tightly. */
    private static final HttpClient CLIENT = HttpClient.newBuilder().connectTimeout(TIMEOUT).build();
    private static volatile boolean fetching = false;
    private static volatile long nextFetchMs = 0;

    public static void onTick() {
        if (!HUD.enabled() || Minecraft.getInstance().player == null) return;
        if (fetching || System.currentTimeMillis() < nextFetchMs) return;
        fetching = true;
        Thread thread = new Thread(ResourceTickHud::fetch, "AvoMod resource tick");
        thread.setDaemon(true);
        thread.start();
    }

    private static void fetch() {
        long retryAt = System.currentTimeMillis() + RETRY_MS;
        try {
            String apiUrl = Utils.getApiUrl();
            if (apiUrl.isEmpty()) return;
            HttpRequest request = HttpRequest.newBuilder(URI.create(apiUrl + "/restick")).timeout(TIMEOUT).build();
            long sent = System.currentTimeMillis();
            HttpResponse<String> response = CLIENT.send(request, HttpResponse.BodyHandlers.ofString());
            long received = System.currentTimeMillis();
            retryAt = received + RETRY_MS;
            if (response.statusCode() != 200) return;
            Optional<ResourceTickClock.Estimate> parsed = ResourceTickClock.parse(response.body());
            if (parsed.isEmpty()) return;
            clockOffset.add(parsed.get().serverTime(), sent, received);
            estimate = parsed.get();
            fetchedAtMs = received;
            retryAt = received + REFRESH_MS;
        } catch (Exception e) {
            // Offline or avicia.info down: keep counting with the last estimate, retry soon.
        } finally {
            nextFetchMs = retryAt;
            fetching = false;
        }
    }

    public static void render(GuiGraphicsExtractor drawContext) {
        if (!HUD.enabled() || Minecraft.getInstance().player == null) return;
        currentBox().draw(drawContext);
    }

    private static HudBox currentBox() {
        ResourceTickClock.Estimate e = estimate;
        if (e == null) return box("--", "old");
        long now = System.currentTimeMillis();
        int left = (int) Math.ceil(ResourceTickClock.secondsUntilTick(now + clockOffset.offsetMs(), e.tickSecond()));
        boolean old = now - fetchedAtMs > OLD_AFTER_MS || e.quality().equals("stale");
        if (old) return box(left + "s?", "old");
        if (e.quality().equals("settling")) return box("~" + left + "s", "settling");
        return box(left + "s", left <= 5 ? "soon" : "text");
    }

    private static HudBox box(String countdown, String color) {
        String label = HUD.on("label") ? "Res " : "";
        // Sized for the widest text, so the box doesn't change width as the seconds count down.
        int width = HudBox.textWidth(Component.literal(label + "~60s?"));
        return HudBox.rows(HUD, List.of(HUD.part("label", label).append(HUD.text(countdown, color))), width);
    }
}
