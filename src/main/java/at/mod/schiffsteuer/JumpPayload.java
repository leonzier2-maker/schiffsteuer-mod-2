package at.mod.schiffsteuer;

import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.ResourceLocation;
import net.neoforged.neoforge.network.handling.IPayloadContext;

public record JumpPayload(int x, int z) implements CustomPacketPayload {
    static final Type<JumpPayload> TYPE = new Type<>(ResourceLocation.fromNamespaceAndPath(Mod_.ID, "jump"));
    static final StreamCodec<RegistryFriendlyByteBuf, JumpPayload> CODEC = StreamCodec.composite(
            ByteBufCodecs.VAR_INT, JumpPayload::x, ByteBufCodecs.VAR_INT, JumpPayload::z, JumpPayload::new);

    @Override
    public Type<JumpPayload> type() {
        return TYPE;
    }

    static void handle(JumpPayload msg, IPayloadContext ctx) {
        ctx.enqueueWork(() -> {
            ConsoleEntity console = ConsoleEntity.PILOTS.get(ctx.player().getUUID());
            if (console != null && console.getLevel() == ctx.player().level()) console.requestJump(msg.x(), msg.z());
        });
    }
}
