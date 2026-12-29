package at.mod.schiffsteuer;

import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.ResourceLocation;
import net.neoforged.neoforge.network.handling.IPayloadContext;

public record StatePayload(boolean active, int speed, int height, int mode, int jump) implements CustomPacketPayload {
    static final Type<StatePayload> TYPE = new Type<>(ResourceLocation.fromNamespaceAndPath(Mod_.ID, "state"));
    static final StreamCodec<RegistryFriendlyByteBuf, StatePayload> CODEC = StreamCodec.composite(
            ByteBufCodecs.BOOL, StatePayload::active,
            ByteBufCodecs.VAR_INT, StatePayload::speed,
            ByteBufCodecs.VAR_INT, StatePayload::height,
            ByteBufCodecs.VAR_INT, StatePayload::mode,
            ByteBufCodecs.VAR_INT, StatePayload::jump, StatePayload::new);

    /** Letzter Stand, den der Server geschickt hat (nur auf dem Client benutzt). */
    static volatile StatePayload current = new StatePayload(false, 0, 0, 0, 0);

    @Override
    public Type<StatePayload> type() {
        return TYPE;
    }

    static void handle(StatePayload msg, IPayloadContext ctx) {
        ctx.enqueueWork(() -> current = msg);
    }
}
