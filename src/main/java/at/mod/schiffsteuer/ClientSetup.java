package at.mod.schiffsteuer;

import net.minecraft.client.renderer.entity.NoopRenderer;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.neoforge.client.event.EntityRenderersEvent;

/** Nur auf dem Client geladen. */
final class ClientSetup {
    static void register(IEventBus bus) {
        bus.addListener((EntityRenderersEvent.RegisterRenderers e) ->
                e.registerEntityRenderer(Mod_.SEAT_ENTITY.get(), NoopRenderer::new));
    }
}
