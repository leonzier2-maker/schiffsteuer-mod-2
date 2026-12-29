package at.mod.schiffsteuer;

import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.blaze3d.vertex.BufferUploader;
import com.mojang.blaze3d.vertex.DefaultVertexFormat;
import com.mojang.blaze3d.vertex.Tesselator;
import com.mojang.blaze3d.vertex.VertexFormat;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.GameRenderer;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.client.event.RenderLevelStageEvent;
import org.joml.Matrix4f;
import org.joml.Vector3f;

import java.util.Random;

/** Ab Hoehe 400 wird der Himmel zum Weltall, ab 500 ganz schwarz mit Sternen. */
@EventBusSubscriber(modid = Mod_.ID, value = Dist.CLIENT)
public class SpaceSky {
    /** Dunst am Horizont passt zum Planeten. */
    @SubscribeEvent
    static void fog(net.neoforged.neoforge.client.event.ViewportEvent.ComputeFogColor event) {
        var player = Minecraft.getInstance().player;
        if (player == null) return;
        int planet = Planets.at(player.getX(), player.getZ());
        if (planet == Planets.NONE) return;
        boolean moon = planet == Planets.MOON;
        event.setRed(moon ? 0.01f : 0.80f);
        event.setGreen(moon ? 0.01f : 0.53f);
        event.setBlue(moon ? 0.03f : 0.37f);
    }

    @SubscribeEvent
    static void sky(RenderLevelStageEvent event) {
        if (event.getStage() != RenderLevelStageEvent.Stage.AFTER_SKY) return;
        var player = Minecraft.getInstance().player;
        if (player == null) return;
        int planet = Planets.at(player.getX(), player.getZ());
        float fade = planet != Planets.NONE ? 1 : (float) Math.max(0, Math.min(1, (player.getY() - 400) / 100));
        if (fade <= 0) return;
        Matrix4f m = new Matrix4f(event.getModelViewMatrix());

        RenderSystem.enableBlend();
        RenderSystem.defaultBlendFunc();
        RenderSystem.disableDepthTest();
        RenderSystem.depthMask(false);
        RenderSystem.disableCull();
        RenderSystem.setShader(GameRenderer::getPositionColorShader);

        var buf = Tesselator.getInstance().begin(VertexFormat.Mode.QUADS, DefaultVertexFormat.POSITION_COLOR);
        int black = (int) (fade * 255) << 24 | (planet == Planets.MARS ? 0xD8956A : 0x01030A);
        // schwarzer Wuerfel um die Kamera
        float s = 60;
        float[][] faces = {
                {-s, -s, -s, s, -s, -s, s, s, -s, -s, s, -s}, {-s, -s, s, s, -s, s, s, s, s, -s, s, s},
                {-s, -s, -s, -s, -s, s, -s, s, s, -s, s, -s}, {s, -s, -s, s, -s, s, s, s, s, s, s, -s},
                {-s, s, -s, s, s, -s, s, s, s, -s, s, s}, {-s, -s, -s, s, -s, -s, s, -s, s, -s, -s, s}};
        for (float[] f : faces) {
            for (int i = 0; i < 12; i += 3) buf.addVertex(m, f[i], f[i + 1], f[i + 2]).setColor(black);
        }
        // Sterne
        Random r = new Random(7);
        for (int i = 0; i < (planet == Planets.MARS ? 0 : 900); i++) {
            Vector3f d = new Vector3f((float) r.nextGaussian(), (float) r.nextGaussian(), (float) r.nextGaussian()).normalize();
            float size = 0.04f + r.nextFloat() * r.nextFloat() * 0.14f;
            Vector3f a = new Vector3f(0.3f, 1, 0.2f).cross(d).normalize().mul(size);
            Vector3f b = new Vector3f(d).cross(a);
            Vector3f c = new Vector3f(d).mul(50);
            int color = (int) (fade * 255) << 24 | (i % 7 == 0 ? 0xFFE3B0 : i % 5 == 0 ? 0xAFD4FF : 0xFFFFFF);
            buf.addVertex(m, c.x - a.x, c.y - a.y, c.z - a.z).setColor(color);
            buf.addVertex(m, c.x - b.x, c.y - b.y, c.z - b.z).setColor(color);
            buf.addVertex(m, c.x + a.x, c.y + a.y, c.z + a.z).setColor(color);
            buf.addVertex(m, c.x + b.x, c.y + b.y, c.z + b.z).setColor(color);
        }
        // die Erde am Mondhimmel
        if (planet == Planets.MOON) {
            for (int i = 0; i < 32; i++) {
                double a = i * Math.PI / 16, b = (i + 1) * Math.PI / 16;
                buf.addVertex(m, 20, 25, -40).setColor(0xFF3F86D9);
                buf.addVertex(m, 20 + (float) Math.cos(a) * 5, 25 + (float) Math.sin(a) * 5, -40).setColor(0xFF2A5FA8);
                buf.addVertex(m, 20 + (float) Math.cos(b) * 5, 25 + (float) Math.sin(b) * 5, -40).setColor(0xFF2A5FA8);
                buf.addVertex(m, 20, 25, -40).setColor(0xFF3F86D9);
            }
        }
        BufferUploader.drawWithShader(buf.buildOrThrow());

        RenderSystem.enableCull();
        RenderSystem.depthMask(true);
        RenderSystem.enableDepthTest();
    }
}
