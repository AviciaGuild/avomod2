package cf.avicia.avomod2.utils;

import cf.avicia.avomod2.client.configs.ConfigsHandler;
import com.mojang.blaze3d.vertex.PoseStack;
import net.fabricmc.fabric.api.client.rendering.v1.world.WorldRenderContext;
import net.minecraft.ChatFormatting;
import net.minecraft.client.Camera;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.blockentity.BeaconRenderer;
import net.minecraft.network.chat.Component;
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
        Minecraft client = Minecraft.getInstance();
        if (itemBeaconLocation == null || client.player == null) return;
        double dx = itemBeaconLocation.x() - client.player.getX(), dz = itemBeaconLocation.z() - client.player.getZ();
        if (Math.sqrt(dx * dx + dz * dz) <= Math.max(itemBeaconRadius, 4) + 4) {
            client.player.displayClientMessage(Component.literal("[AvoMod] ").withStyle(ChatFormatting.DARK_AQUA)
                    .append(Component.literal("Arrived at " + itemBeaconTitle + ", beacon cleared").withStyle(ChatFormatting.GRAY)), false);
            // Only the beam: a totem recommendation stays visible once you're there (cleared with /am beacon clear).
            itemBeaconLocation = null;
            itemBeaconTitle = null;
            itemBeaconRadius = 0;
        }
    }

    /** Horizontal distance from the player, or -1 without a player. */
    public static long distanceTo(Coordinates location) {
        Minecraft client = Minecraft.getInstance();
        if (client.player == null || location == null) return -1;
        double dx = location.x() - client.player.getX(), dz = location.z() - client.player.getZ();
        return Math.round(Math.sqrt(dx * dx + dz * dz));
    }

    public static Coordinates soonestTerritoryLocation = null;
    public static String soonestTerritory = null;

    public static void drawBeamWithTitle(WorldRenderContext ctx, Coordinates loc, Color color, String title) {
        PoseStack matrices = ctx.matrices();
        Camera camera = ctx.gameRenderer().getMainCamera();
        MultiBufferSource vertexConsumerProvider = ctx.consumers();
        if (camera == null || vertexConsumerProvider == null || Minecraft.getInstance().player == null) return;

        double titleDeltaX = loc.x() - camera.position().x, beaconDeltaX = loc.x() - camera.position().x;
        double titleDeltaY = 0, beaconDeltaY = -300;
        double titleDeltaZ = loc.z() - camera.position().z, beaconDeltaZ = loc.z() - camera.position().z;
        double distSq = beaconDeltaX * titleDeltaX + beaconDeltaY * titleDeltaY + beaconDeltaZ * titleDeltaZ;
        double dist = Math.sqrt(distSq);
        int maxDistance = Minecraft.getInstance().options.getEffectiveRenderDistance() * 15;
        if (dist > maxDistance) {
            double scale = maxDistance / dist;

            beaconDeltaX *= scale;
            beaconDeltaZ *= scale;
        }
        if (distSq > 144) {
            titleDeltaX *= 12 / dist;
            titleDeltaZ *= 12 / dist;
        }

        matrices.pushPose();
        matrices.translate(beaconDeltaX, beaconDeltaY, beaconDeltaZ);
        // (matrices, queue, texture, scale, animation time, beam start y, height, color, solid radius, glow radius).
        // The arguments used to be passed in an older order, which drew a beam of height 0.
        float animationTime = camera.entity().tickCount + camera.getPartialTickTime();
        BeaconRenderer.submitBeaconBeam(matrices, ctx.commandQueue(), BeaconRenderer.BEAM_LOCATION, 1.0F, animationTime,
                0, BeaconRenderer.MAX_RENDER_Y, color.getRGB(), 0.2F, 0.25F);
        matrices.popPose();

        matrices.pushPose();
        matrices.translate(titleDeltaX, titleDeltaY, titleDeltaZ);
        matrices.mulPose(camera.rotation());
        matrices.scale(0.05F, -0.05F, 0.05F); // twice the vanilla label size (it floats 12 blocks away); positive X: a mirrored label faces away from the camera and is culled

        // Text goes through the render command queue too (the immediate buffers aren't drawn at this point), and colours
        // need an alpha channel: 0xFFFFFF without one is fully transparent.
        Font textRenderer = Minecraft.getInstance().font;
        int fullBright = 0xF000F0;
        int background = 0x40000000;
        if (title != null) {
            Component titleText = Component.literal(title);
            ctx.commandQueue().submitText(matrices, -textRenderer.width(titleText) / 2f, 0f, titleText.getVisualOrderText(), false,
                    Font.DisplayMode.SEE_THROUGH, fullBright, 0xFFFFFFFF, background, 0);
        }
        Component distance = Component.literal(Math.round(dist) + "m").withStyle(ChatFormatting.YELLOW);
        ctx.commandQueue().submitText(matrices, -textRenderer.width(distance) / 2f, -10f, distance.getVisualOrderText(), false,
                Font.DisplayMode.SEE_THROUGH, fullBright, 0xFFFFFFFF, background, 0);
        matrices.popPose();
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
