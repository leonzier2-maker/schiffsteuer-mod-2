package at.mod.schiffsteuer;

import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.components.EditBox;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.network.chat.Component;
import net.neoforged.neoforge.network.PacketDistributor;

public class JumpScreen extends Screen {
    private EditBox x, z;

    JumpScreen() {
        super(Component.literal("Hyperraum-Ziel"));
    }

    @Override
    protected void init() {
        x = box(height / 2 - 30, "X", (int) minecraft.player.getX());
        z = box(height / 2, "Z", (int) minecraft.player.getZ());
        addRenderableWidget(Button.builder(Component.literal("SPRINGEN"), b -> jump())
                .bounds(width / 2 - 60, height / 2 + 30, 120, 20).build());
        planet("Mond", Planets.MOON_X, width / 2 - 60);
        planet("Mars", Planets.MARS_X, width / 2 + 2);
    }

    private void planet(String name, int targetX, int left) {
        addRenderableWidget(Button.builder(Component.literal(name), b -> {
            PacketDistributor.sendToServer(new JumpPayload(targetX, 0));
            onClose();
        }).bounds(left, height / 2 + 54, 58, 20).build());
    }

    private EditBox box(int y, String name, int value) {
        EditBox e = new EditBox(font, width / 2 - 60, y, 120, 20, Component.literal(name));
        e.setValue(String.valueOf(value));
        e.setFilter(s -> s.matches("-?\\d{0,7}"));
        return addRenderableWidget(e);
    }

    private void jump() {
        try {
            PacketDistributor.sendToServer(new JumpPayload(Integer.parseInt(x.getValue()), Integer.parseInt(z.getValue())));
            onClose();
        } catch (NumberFormatException ignored) {
            // unvollstaendige Eingabe
        }
    }

    @Override
    public void render(GuiGraphics g, int mouseX, int mouseY, float partial) {
        super.render(g, mouseX, mouseY, partial);
        g.drawCenteredString(font, title, width / 2, height / 2 - 55, 0xFF5FF0DD);
        g.drawString(font, "X", width / 2 - 74, height / 2 - 24, 0xFFFFFFFF);
        g.drawString(font, "Z", width / 2 - 74, height / 2 + 6, 0xFFFFFFFF);
    }

    @Override
    public boolean isPauseScreen() {
        return false;
    }
}
