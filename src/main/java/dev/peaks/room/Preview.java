// SPDX-License-Identifier: GPL-3.0-or-later
package dev.peaks.room;

import com.mojang.blaze3d.vertex.PoseStack;
import com.viaversion.viafabricplus.util.bedrock.DressingRoomModel;
import java.awt.image.BufferedImage;
import java.lang.Math;
import java.util.*;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.model.geom.ModelPart;
import net.minecraft.client.model.geom.builders.CubeDeformation;
import net.minecraft.client.model.player.PlayerModel;
import org.joml.*;

// An orthographic model projection with a UV hit map. Painting addresses the original atlas.
final class Preview {
    record Pixel(BufferedImage image, int x, int y) {
        int color() {
            return image.getRGB(x, y);
        }
        void set(int color) {
            image.setRGB(x, y, color);
        }
    }
    private static final class Layer {
        final ModelPart model;
        final BufferedImage texture;
        final DressingRoomModel.Strip strip;
        final int height;
        final String source;
        int frame;

        Layer(ModelPart model, BufferedImage texture, DressingRoomModel.Strip strip, String source) {
            this.model = model;
            this.texture = texture;
            this.strip = strip;
            this.source = source;
            this.height = texture.getHeight() / (strip == null ? 1 : strip.frames());
        }
    }
    final boolean classic;
    final boolean mesh;
    record Point(float x, float y, float z, float u, float v) {}
    record Surface(String region, String source) {}
    private final List<Layer> layers = new ArrayList<>();
    private final int w, h;
    private final Pixel[] hits;
    private final Surface[] surfaces;
    private final float[] depth;

    Preview(Look look, int w, int h) {
        this.w = w;
        this.h = h;
        hits = new Pixel[w * h];
        surfaces = new Surface[w * h];
        depth = new float[w * h];
        var skin = look.skin();
        var selected = look.model();
        classic = selected.classic();
        mesh = selected.mesh();
        if (selected.base() != null) {
            layers.add(new Layer(selected.base().bake(look.slim()).root(), skin.skinData(), null, "Skin texture"));
        } else if (classic) {
            var model = PlayerModel.createMesh(CubeDeformation.NONE, look.slim()).getRoot().bake(64, 64);
            layers.add(new Layer(model, skin.skinData(), null, "Skin texture"));
        }
        for (var strip : selected.strips()) {
            layers.add(new Layer(strip.geometry().bake(look.slim()).root(), strip.image(), strip, strip.body() ? "Animated body" : "Animated face"));
        }
        if (look.cape() && skin.capeData() != null) {
            var panel = new ModelPart.Cube(0, 0, -5, 0, 2.5f, 10, 16, 1, 0, 0, 0, false, 64, 32,
                    EnumSet.allOf(net.minecraft.core.Direction.class));
            var cape = new ModelPart(List.of(panel), Map.of());
            cape.xRot = 0.18f;
            layers.add(new Layer(cape, skin.capeData(), null, "Cape texture"));
        }
    }

    boolean animate(int ticks) {
        boolean changed = false;
        for (var layer : layers) {
            if (layer.strip == null) continue;
            int frame = layer.strip.frame(ticks);
            changed |= layer.frame != frame;
            layer.frame = frame;
        }
        return changed;
    }

    void project(float yaw, float pitch, float zoom) {
        Arrays.fill(depth, Float.POSITIVE_INFINITY);
        Arrays.fill(hits, null);
        float scale = Math.min(w / 23f, h / 36f) * zoom;
        var camera = new Matrix4f()
                             .translation(w / 2f, h / 2f, 0)
                             .scale(scale)
                             .rotateX(pitch)
                             .rotateY(yaw)
                             .translate(0, -8, 0)
                             .scale(16);
        for (var layer : layers) {
            layer.model.visit(new PoseStack(), (pose, path, index, cube) -> {
                var m = new Matrix4f(camera).mul(pose.pose());
                var surface = new Surface(region(path, layer.source), layer.source);
                for (var face : cube.polygons) {
                    var v = face.vertices();
                    var a = point(m, v[0]);
                    var b = point(m, v[1]);
                    for (int i = 2; i < v.length; i++) {
                        var c = point(m, v[i]);
                        triangle(a, b, c, layer, surface);
                        b = c;
                    }
                }
            });
        }
    }

    Point point(Matrix4f m, ModelPart.Vertex v) {
        var position = m.transformPosition(v.worldX(), v.worldY(), v.worldZ(), new Vector3f());
        return new Point(position.x, position.y, position.z, v.u(), v.v());
    }
    void triangle(Point a, Point b, Point c, Layer layer, Surface surface) {
        float bx = b.x - a.x, by = b.y - a.y, cx = c.x - a.x, cy = c.y - a.y;
        float det = bx * cy - cx * by;
        if (Math.abs(det) < 0.0001f)
            return;
        int left = Math.max(0, (int) Math.min(a.x, Math.min(b.x, c.x)));
        int right = Math.min(w - 1, (int) Math.max(a.x, Math.max(b.x, c.x)));
        int top = Math.max(0, (int) Math.min(a.y, Math.min(b.y, c.y)));
        int bottom = Math.min(h - 1, (int) Math.max(a.y, Math.max(b.y, c.y)));
        var tex = layer.texture;
        int th = layer.height;
        for (int y = top; y <= bottom; y++)
            for (int x = left; x <= right; x++) {
                float dx = x + 0.5f - a.x, dy = y + 0.5f - a.y;
                float j = (dx * cy - dy * cx) / det, k = (dy * bx - dx * by) / det, i = 1 - j - k;
                if (i < -.0001f || j < -.0001f || k < -.0001f)
                    continue;
                float z = i * a.z + j * b.z + k * c.z;
                int off = x + y * w;
                if (z > depth[off])
                    continue;
                int u = Math.clamp((int) ((a.u * i + b.u * j + c.u * k) * tex.getWidth()), 0, tex.getWidth() - 1);
                int v = Math.clamp((int) ((a.v * i + b.v * j + c.v * k) * th), 0, th - 1);
                v += layer.frame * th;
                if ((tex.getRGB(u, v) >>> 24) < 10)
                    continue;
                depth[off] = z;
                hits[off] = new Pixel(tex, u, v);
                surfaces[off] = surface;
            }
    }
    static String region(String path, String source) {
        if (source.equals("Cape texture")) return "Cape";
        String[] parts = path.toLowerCase(Locale.ROOT).replace("_", "").split("/");
        for (int i = parts.length - 1; i >= 0; i--) {
            String part = parts[i];
            if (part.startsWith("rightarm") || part.startsWith("rightsleeve") || part.startsWith("righthand")) return "Right arm";
            if (part.startsWith("leftarm") || part.startsWith("leftsleeve") || part.startsWith("lefthand")) return "Left arm";
            if (part.startsWith("rightleg") || part.startsWith("rightpants")) return "Right leg";
            if (part.startsWith("leftleg") || part.startsWith("leftpants")) return "Left leg";
            if (part.equals("head") || part.equals("hat")) return "Head";
            if (part.equals("body") || part.equals("torso") || part.equals("jacket")) return "Body";
        }
        return "Custom geometry";
    }

    Surface surfaceAt(int x, int y) {
        return at(x, y) == null ? null : surfaces[x + y * w];
    }

    Pixel at(int x, int y) {
        return x < 0 || x >= w || y < 0 || y >= h ? null : hits[x + y * w];
    }
    private int color(int i) {
        return hits[i] == null ? 0 : hits[i].color();
    }
    void draw(GuiGraphicsExtractor g, int left, int top) {
        for (int y = 0; y < h; y++) {
            for (int x = 0; x < w;) {
                int start = x, c = color(y * w + x++);
                while (x < w && color(y * w + x) == c) x++;
                if (c != 0)
                    g.fill(left + start, top + y, left + x, top + y + 1, c);
            }
        }
    }
}
