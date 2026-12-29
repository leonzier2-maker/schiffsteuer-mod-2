package at.mod.schiffsteuer;

import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.ResourceLocation;
import net.neoforged.neoforge.network.handling.IPayloadContext;

public record InputPayload(int keys, int throttle, int mouseX, int mouseY) implements CustomPacketPayload {
    static final int FORWARD = 1, BACK = 2, LEFT = 4, RIGHT = 8, UP = 16, DOWN = 32, EXIT = 64, HOVER = 128, ROLL_LEFT = 256, ROLL_RIGHT = 512, MOUSE = 1024, FIRE = 2048, DODGE_LEFT = 4096, DODGE_RIGHT = 8192, BOOST = 16384;
    static final Type<InputPayload> TYPE = new Type<>(ResourceLocation.fromNamespaceAndPath(Mod_.ID, "input"));
    static final StreamCodec<RegistryFriendlyByteBuf, InputPayload> CODEC =
            StreamCodec.composite(ByteBufCodecs.VAR_INT, InputPayload::keys,
                    ByteBufCodecs.VAR_INT, InputPayload::throttle,
                    ByteBufCodecs.VAR_INT, InputPayload::mouseX, ByteBufCodecs.VAR_INT, InputPayload::mouseY, InputPayload::new);

    @Override
    public Type<InputPayload> type() {
        return TYPE;
    }

    static void handle(InputPayload msg, IPayloadContext ctx) {
        ctx.enqueueWork(() -> {
            ConsoleEntity console = ConsoleEntity.PILOTS.get(ctx.player().getUUID());
            if (console == null || console.isRemoved() || console.getLevel() != ctx.player().level()) {
                ConsoleEntity.PILOTS.remove(ctx.player().getUUID());
                net.neoforged.neoforge.network.PacketDistributor.sendToPlayer(
                        (net.minecraft.server.level.ServerPlayer) ctx.player(), new StatePayload(false, 0, 0, 0, 0));
            } else {
                if (msg.keys() == InputPayload.EXIT) console.stop();
                else {
                    if ((msg.keys() & InputPayload.HOVER) != 0) console.toggleHover();
                    console.mouse(msg.mouseX(), msg.mouseY());
                    console.input(msg.keys(), msg.throttle());
                }
            }
        });
    }
}
