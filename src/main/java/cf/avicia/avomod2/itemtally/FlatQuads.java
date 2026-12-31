package cf.avicia.avomod2.itemtally;

import com.mojang.blaze3d.platform.NativeImage;
import com.mojang.blaze3d.vertex.PoseStack;
import java.util.ArrayList;
import java.util.IdentityHashMap;
import java.util.List;
import java.util.Map;
import net.minecraft.client.model.geom.builders.UVPair;
import net.minecraft.client.renderer.item.ItemStackRenderState;
import net.minecraft.client.renderer.texture.TextureAtlasSprite;
import net.minecraft.client.resources.model.geometry.BakedQuad;
import net.minecraft.client.resources.model.geometry.ItemQuads;
import org.joml.Vector3f;
import org.joml.Vector3fc;

/** Looks at the pixels on the quads of an item model. */
final class FlatQuads {
    /** By the loaded model, so that a resource pack that loads later is noticed. */
    private static final Map<ItemQuads, List<Vector3f>> visiblePoints = new IdentityHashMap<>();

    private FlatQuads() {}

    /** In pixels, from the top left corner of the slot. */
    record Bounds(float left, float top, float right, float bottom) {
        float width() { return right - left; }
        float height() { return bottom - top; }
        float centerX() { return (left + right) / 2; }
        float centerY() { return (top + bottom) / 2; }
    }

    /** Where the visible pixels of an item are. Its model says little about that, as most textures have empty edges. Null if nothing is visible. */
    static Bounds visibleBounds(ItemStackRenderState state) {
        if (visiblePoints.size() > 200) visiblePoints.clear(); // left over from before a resource pack was reloaded
        List<Vector3f> points = new ArrayList<>();
        for (int i = 0; i < state.activeLayerCount; i++) {
            ItemStackRenderState.LayerRenderState layer = state.layers[i];
            PoseStack.Pose pose = new PoseStack.Pose();
            layer.applyTransform(pose);
            // Without quads it's a special model, like a shield.
            List<? extends Vector3fc> visible = layer.quads.isEmpty() ? List.of(layer.extents.get()) : visiblePoints.computeIfAbsent(layer.quads, FlatQuads::visiblePoints);
            for (Vector3fc point : visible) points.add(point.mulPosition(pose.pose(), new Vector3f()));
        }
        if (points.isEmpty()) return null;
        float left = Float.MAX_VALUE, top = Float.MAX_VALUE, right = -Float.MAX_VALUE, bottom = -Float.MAX_VALUE;
        for (Vector3f p : points) {
            left = Math.min(left, 8 + 16 * p.x);
            right = Math.max(right, 8 + 16 * p.x);
            top = Math.min(top, 8 - 16 * p.y);
            bottom = Math.max(bottom, 8 - 16 * p.y);
        }
        return right > left && bottom > top ? new Bounds(left, top, right, bottom) : null;
    }

    private static List<Vector3f> visiblePoints(ItemQuads quads) {
        List<Vector3f> points = new ArrayList<>();
        for (BakedQuad quad : quads.all()) addVisible(quad, points);
        return points;
    }

    private static void addVisible(BakedQuad quad, List<Vector3f> points) {
        Texels texels = Texels.of(quad);
        if (texels == null) return;
        for (int v = texels.top; v < texels.bottom; v++) {
            int first = -1, last = -1;
            for (int u = texels.left; u < texels.right; u++) {
                if (texels.image.getPixel(u, v) >>> 24 < 26) continue; // the game doesn't draw these
                if (first < 0) first = u;
                last = u;
            }
            if (first < 0) continue;
            for (int x : new int[]{first, last + 1}) for (int y : new int[]{v, v + 1}) points.add(texels.position(x, y));
        }
    }

    /**
     * Covers all pixels that are neither the lightest nor the darkest with the lightest: a class tile consists of
     * its colour, a dark border, and something in between for the shadow of the class symbol.
     */
    static List<BakedQuad> withoutShadow(BakedQuad quad) {
        Texels texels = Texels.of(quad);
        if (texels == null) return List.of();
        int lightest = -1, darkest = 256, lightestU = 0, lightestV = 0;
        for (int v = texels.top; v < texels.bottom; v++) for (int u = texels.left; u < texels.right; u++) {
            int brightness = brightness(texels.image.getPixel(u, v));
            if (brightness < 0) continue;
            darkest = Math.min(darkest, brightness);
            if (brightness > lightest) {
                lightest = brightness;
                lightestU = u;
                lightestV = v;
            }
        }
        TextureAtlasSprite sprite = quad.materialInfo().sprite();
        long uv = UVPair.pack(sprite.getU((lightestU + 0.5f) / sprite.contents().width()), sprite.getV((lightestV + 0.5f) / sprite.contents().height()));
        List<BakedQuad> cover = new ArrayList<>();
        for (int v = texels.top; v < texels.bottom; v++) for (int u = texels.left; u < texels.right; u++) {
            int start = u;
            while (u < texels.right && isBetween(brightness(texels.image.getPixel(u, v)), darkest, lightest)) u++;
            if (u > start) cover.add(texels.part(start, v, u, v + 1, uv));
        }
        return cover;
    }

    private static boolean isBetween(int brightness, int darkest, int lightest) {
        return brightness > darkest && brightness < lightest;
    }

    /** -1 if the pixel isn't visible. */
    private static int brightness(int argb) {
        return argb >>> 24 < 26 ? -1 : ((argb >> 16 & 255) + (argb >> 8 & 255) + (argb & 255)) / 3;
    }

    /** The part of a texture that is on a quad. */
    private record Texels(BakedQuad quad, NativeImage image, int left, int top, int right, int bottom, Vector3fc origin, Vector3fc alongU, Vector3fc alongV) {
        /** Null if the quad shows less than a pixel. */
        static Texels of(BakedQuad quad) {
            TextureAtlasSprite sprite = quad.materialInfo().sprite();
            NativeImage image = sprite.contents().originalImage;
            if (image.isClosed()) return null;
            int[] u = new int[4], v = new int[4];
            int left = Integer.MAX_VALUE, top = Integer.MAX_VALUE, right = 0, bottom = 0;
            for (int i = 0; i < 4; i++) {
                u[i] = texel(UVPair.unpackU(quad.packedUV(i)), sprite.getU0(), sprite.getU1(), sprite.contents().width());
                v[i] = texel(UVPair.unpackV(quad.packedUV(i)), sprite.getV0(), sprite.getV1(), sprite.contents().height());
                left = Math.min(left, u[i]);
                right = Math.max(right, u[i]);
                top = Math.min(top, v[i]);
                bottom = Math.max(bottom, v[i]);
            }
            Vector3fc origin = null, endU = null, endV = null;
            for (int i = 0; i < 4; i++) {
                if (u[i] == left && v[i] == top) origin = quad.position(i);
                if (u[i] == right && v[i] == top) endU = quad.position(i);
                if (u[i] == left && v[i] == bottom) endV = quad.position(i);
            }
            if (left >= right || top >= bottom || origin == null || endU == null || endV == null) return null;
            return new Texels(quad, image, left, top, right, bottom, origin,
                    endU.sub(origin, new Vector3f()).div(right - left), endV.sub(origin, new Vector3f()).div(bottom - top));
        }

        private static int texel(float uv, float from, float to, int size) {
            return Math.clamp(Math.round((uv - from) / (to - from) * size), 0, size);
        }

        Vector3f position(float u, float v) {
            return new Vector3f(origin).fma(u - left, alongU).fma(v - top, alongV);
        }

        /** A quad just in front of this part of the quad, in the colour at the given place in the texture. */
        BakedQuad part(int fromU, int fromV, int toU, int toV, long uv) {
            Vector3f[] corners = new Vector3f[4];
            Vector3f middle = position((left + right) / 2f, (top + bottom) / 2f);
            for (int i = 0; i < 4; i++) { // in the same order, or it would face the other way
                Vector3f corner = quad.position(i).sub(middle, new Vector3f());
                corners[i] = position(corner.dot(alongU) < 0 ? fromU : toU, corner.dot(alongV) < 0 ? fromV : toV)
                        .add(quad.direction().getStepX() * 0.002f, quad.direction().getStepY() * 0.002f, quad.direction().getStepZ() * 0.002f);
            }
            return new BakedQuad(corners[0], corners[1], corners[2], corners[3], uv, uv, uv, uv, quad.direction(), quad.materialInfo());
        }
    }
}
