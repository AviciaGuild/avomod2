package cf.avicia.avomod2.client.eventhandlers.hudevents.resourcetick;

import cf.avicia.avomod2.client.configs.ConfigsHandler;
import cf.avicia.avomod2.client.configs.locations.LocationsHandler;
import cf.avicia.avomod2.client.locationselements.ElementGroup;
import cf.avicia.avomod2.client.locationselements.RectangleElement;
import cf.avicia.avomod2.client.locationselements.TextElement;
import cf.avicia.avomod2.utils.Utils;
import java.awt.Color;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.time.Duration;
import java.util.Arrays;
import java.util.Optional;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphicsExtractor;

/** Counts down to the next resource tick. "~": the estimate is settling. "?": it's old. */
public class ResourceTickHud {
    public static final String LOCATION_KEY = "resourceTickHud";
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
        if (!ConfigsHandler.getConfigBoolean(LOCATION_KEY) || Minecraft.getInstance().player == null) return;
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
        if (!ConfigsHandler.getConfigBoolean(LOCATION_KEY) || Minecraft.getInstance().player == null) return;
        getElementsToDraw(currentText()).draw(drawContext);
    }

    private static String currentText() {
        ResourceTickClock.Estimate e = estimate;
        if (e == null) return "§7Res §8--";
        long now = System.currentTimeMillis();
        int left = (int) Math.ceil(ResourceTickClock.secondsUntilTick(now + clockOffset.offsetMs(), e.tickSecond()));
        boolean old = now - fetchedAtMs > OLD_AFTER_MS || e.quality().equals("stale");
        if (old) return "§7Res §8" + left + "s?";
        if (e.quality().equals("settling")) return "§7Res §e~" + left + "s";
        return "§7Res " + (left <= 5 ? "§a" : "§f") + left + "s";
    }

    /** What the Locations screen shows. */
    public static String sampleText() {
        return "§7Res §f23s";
    }

    public static ElementGroup getElementsToDraw(String text) {
        float scale = 1F;
        // Sized for the widest text, so the box doesn't change width as the seconds count down.
        int width = Minecraft.getInstance().font.width("Res ~60s?") + 4;
        int height = 12;
        float x = LocationsHandler.getStartX(LOCATION_KEY, width, scale);
        float y = LocationsHandler.getStartY(LOCATION_KEY, scale);
        return new ElementGroup(LOCATION_KEY, scale, Arrays.asList(
                new RectangleElement(x, y, width, height, scale, new Color(100, 100, 100, 100)),
                new TextElement(text, x + 2, y + 2, scale, Color.WHITE)));
    }
}
