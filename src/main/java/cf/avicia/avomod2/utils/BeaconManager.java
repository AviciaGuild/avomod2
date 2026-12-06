package cf.avicia.avomod2.utils;

import cf.avicia.avomod2.client.configs.ConfigsHandler;
import net.fabricmc.fabric.api.client.rendering.v1.world.WorldRenderContext;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.font.TextRenderer;
import net.minecraft.client.render.*;
import net.minecraft.client.render.block.entity.BeaconBlockEntityRenderer;
import net.minecraft.client.util.math.MatrixStack;
import net.minecraft.text.Text;
import net.minecraft.util.Formatting;

import java.awt.*;

public class BeaconManager {
    public static Coordinates compassLocation = null;
    public static String compassTerritory = null;

    /** Set from the item info panel; separate from the war compass, which the attack menu clears every frame. */
    public static Coordinates itemBeaconLocation = null;
    public static String itemBeaconTitle = null;
    /** Spawn radius of the item beacon's spot; the beacon clears itself once the player is that close (plus a margin). */
    private static int itemBeaconRadius = 0;

    public static void setItemBeacon(Coordinates location, String title, int radius) {
        itemBeaconLocation = location;
        itemBeaconTitle = title;
        itemBeaconRadius = Math.max(0, radius);
    }

    /** Clears the item beacon and a totem recommendation shown with it. */
    public static void clearItemBeacon() {
        itemBeaconLocation = null;
        itemBeaconTitle = null;
        itemBeaconRadius = 0;
        cf.avicia.avomod2.client.renderer.totem.TotemHighlight.clear();
    }

    /** Clears the item beacon when the player arrives at it. Called every client tick. */
    public static void onTick() {
        MinecraftClient client = MinecraftClient.getInstance();
        if (itemBeaconLocation == null || client.player == null) return;
        double dx = itemBeaconLocation.x() - client.player.getX(), dz = itemBeaconLocation.z() - client.player.getZ();
        if (Math.sqrt(dx * dx + dz * dz) <= Math.max(itemBeaconRadius, 4) + 4) {
            client.player.sendMessage(Text.literal("[AvoMod] ").formatted(Formatting.DARK_AQUA)
                    .append(Text.literal("Arrived at " + itemBeaconTitle + ", beacon cleared").formatted(Formatting.GRAY)), false);
            // Only the beam: a totem recommendation stays visible once you're there (cleared with /am beacon clear).
            itemBeaconLocation = null;
            itemBeaconTitle = null;
            itemBeaconRadius = 0;
        }
    }

    /** Horizontal distance from the player, or -1 without a player. */
    public static long distanceTo(Coordinates location) {
        MinecraftClient client = MinecraftClient.getInstance();
        if (client.player == null || location == null) return -1;
        double dx = location.x() - client.player.getX(), dz = location.z() - client.player.getZ();
        return Math.round(Math.sqrt(dx * dx + dz * dz));
    }

    public static Coordinates soonestTerritoryLocation = null;
    public static String soonestTerritory = null;

    public static void drawBeamWithTitle(WorldRenderContext ctx, Coordinates loc, Color color, String title) {
        MatrixStack matrices = ctx.matrices();
        Camera camera = ctx.gameRenderer().getCamera();
        VertexConsumerProvider vertexConsumerProvider = ctx.consumers();
        if (camera == null || vertexConsumerProvider == null || MinecraftClient.getInstance().player == null) return;

        double titleDeltaX = loc.x() - camera.getCameraPos().x, beaconDeltaX = loc.x() - camera.getCameraPos().x;
        double titleDeltaY = 0, beaconDeltaY = -300;
        double titleDeltaZ = loc.z() - camera.getCameraPos().z, beaconDeltaZ = loc.z() - camera.getCameraPos().z;
        double distSq = beaconDeltaX * titleDeltaX + beaconDeltaY * titleDeltaY + beaconDeltaZ * titleDeltaZ;
        double dist = Math.sqrt(distSq);
        int maxDistance = MinecraftClient.getInstance().options.getClampedViewDistance() * 15;
        if (dist > maxDistance) {
            double scale = maxDistance / dist;

            beaconDeltaX *= scale;
            beaconDeltaZ *= scale;
        }
        if (distSq > 144) {
            titleDeltaX *= 12 / dist;
            titleDeltaZ *= 12 / dist;
        }

        matrices.push();
        matrices.translate(beaconDeltaX, beaconDeltaY, beaconDeltaZ);
        // (matrices, queue, texture, scale, animation time, beam start y, height, color, solid radius, glow radius).
        // The arguments used to be passed in an older order, which drew a beam of height 0.
        float animationTime = camera.getFocusedEntity().age + camera.getLastTickProgress();
        BeaconBlockEntityRenderer.renderBeam(matrices, ctx.commandQueue(), BeaconBlockEntityRenderer.BEAM_TEXTURE, 1.0F, animationTime,
                0, BeaconBlockEntityRenderer.MAX_BEAM_HEIGHT, color.getRGB(), 0.2F, 0.25F);
        matrices.pop();

        matrices.push();
        matrices.translate(titleDeltaX, titleDeltaY, titleDeltaZ);
        matrices.multiply(camera.getRotation());
        matrices.scale(0.05F, -0.05F, 0.05F); // twice the vanilla label size (it floats 12 blocks away); positive X: a mirrored label faces away from the camera and is culled

        // Text goes through the render command queue too (the immediate buffers aren't drawn at this point), and colours
        // need an alpha channel: 0xFFFFFF without one is fully transparent.
        TextRenderer textRenderer = MinecraftClient.getInstance().textRenderer;
        int fullBright = 0xF000F0;
        int background = 0x40000000;
        if (title != null) {
            Text titleText = Text.literal(title);
            ctx.commandQueue().submitText(matrices, -textRenderer.getWidth(titleText) / 2f, 0f, titleText.asOrderedText(), false,
                    TextRenderer.TextLayerType.SEE_THROUGH, fullBright, 0xFFFFFFFF, background, 0);
        }
        Text distance = Text.literal(Math.round(dist) + "m").formatted(Formatting.YELLOW);
        ctx.commandQueue().submitText(matrices, -textRenderer.getWidth(distance) / 2f, -10f, distance.asOrderedText(), false,
                TextRenderer.TextLayerType.SEE_THROUGH, fullBright, 0xFFFFFFFF, background, 0);
        matrices.pop();
    }

    public static void onWorldRender(WorldRenderContext ctx) {
        if (ConfigsHandler.getConfigBoolean("disableAll")) return;
        if (compassLocation != null) {
            drawBeamWithTitle(ctx, compassLocation, new Color(0, 50, 150, 255), compassTerritory);
        }

        if (itemBeaconLocation != null) {
            drawBeamWithTitle(ctx, itemBeaconLocation, new Color(150, 50, 200, 255), itemBeaconTitle);
        }

        if (soonestTerritoryLocation != null && ConfigsHandler.getConfigBoolean("greenBeacon")) {
            drawBeamWithTitle(ctx, soonestTerritoryLocation, new Color(50, 150, 0, 255), soonestTerritory);
        }
    }
}
