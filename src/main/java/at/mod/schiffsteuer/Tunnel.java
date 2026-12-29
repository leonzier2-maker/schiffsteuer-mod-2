package at.mod.schiffsteuer;

import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.blaze3d.vertex.BufferUploader;
import com.mojang.blaze3d.vertex.DefaultVertexFormat;
import com.mojang.blaze3d.vertex.Tesselator;
import com.mojang.blaze3d.vertex.VertexFormat;
import net.minecraft.Util;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.renderer.GameRenderer;
import net.minecraft.resources.ResourceLocation;

/** Hyperraum: eine perspektivische Roehre aus wirbelnden blauen Lichtwolken. */
final class Tunnel {
    private static final ResourceLocation CLOUDS =
            ResourceLocation.fromNamespaceAndPath(Mod_.ID, "textures/gui/hyperraum.png");

    static void draw(GuiGraphics g) {
        float time = (Util.getMillis() % 100_000) / 1000f;
        g.fill(0, 0, g.guiWidth(), g.guiHeight(), 0xFF020818);
        g.flush();
        RenderSystem.enableBlend();
        RenderSystem.defaultBlendFunc();
        RenderSystem.setShader(GameRenderer::getPositionTexColorShader);
        RenderSystem.setShaderTexture(0, CLOUDS);
        tube(g, time * 0.9f, time * 0.03f, 1f, 255);
        tube(g, time * 1.7f, -time * 0.05f, 2f, 110);
        // weisses Licht am Ende der Roehre
        float cx = g.guiWidth() / 2f, cy = g.guiHeight() / 2f;
        var pose = g.pose();
        for (int ring = 7; ring >= 1; ring--) {
            int r = ring * 6;
            for (int i = 0; i < 6; i++) {
                pose.pushPose();
                pose.translate(cx, cy, 0);
                pose.mulPose(com.mojang.math.Axis.ZP.rotation(i * 0.2618f));
                g.fill(-r, -r, r, r, 0x0CDDF0FF);
                pose.popPose();
            }
        }
        g.flush();
    }

    private static void tube(GuiGraphics g, float travel, float spin, float repeat, int strength) {
        var matrix = g.pose().last().pose();
        float cx = g.guiWidth() / 2f, cy = g.guiHeight() / 2f;
        float max = (float) Math.hypot(cx, cy) * 1.05f;
        int segments = 72, rings = 28;
        var buf = Tesselator.getInstance().begin(VertexFormat.Mode.QUADS, DefaultVertexFormat.POSITION_TEX_COLOR);
        for (int k = 0; k < rings; k++) {
            float a = k / (float) rings, b = (k + 1) / (float) rings;
            for (int i = 0; i < segments; i++) {
                float[][] corners = {{a, i}, {b, i}, {b, i + 1}, {a, i + 1}};
                for (float[] c : corners) {
                    float r = 0.02f + c[0] * c[0] * 0.98f;
                    double angle = c[1] * Math.PI * 2 / segments;
                    float u = c[1] / segments * repeat + spin + 0.04f / (r + 0.1f);
                    float v = 0.22f / (r + 0.06f) + travel; // Tiefe: innen gestaucht
                    int alpha = (int) (strength * Math.min(1f, c[0] * 2.2f));
                    buf.addVertex(matrix, cx + (float) Math.cos(angle) * r * max, cy + (float) Math.sin(angle) * r * max, 0)
                            .setUv(u, v).setColor(alpha << 24 | 0xFFFFFF);
                }
            }
        }
        RenderSystem.disableCull();
        BufferUploader.drawWithShader(buf.buildOrThrow());
        RenderSystem.enableCull();
    }

    static void flash(GuiGraphics g, long since) {
        long age = Util.getMillis() - since;
        if (age < 700) {
            int alpha = (int) (255 * (1 - age / 700f));
            if (alpha > 4) g.fill(0, 0, g.guiWidth(), g.guiHeight(), (alpha << 24) | 0xEAF6FF);
        }
    }
}
