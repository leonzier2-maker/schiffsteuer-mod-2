package at.mod.schiffsteuer;

import dev.ryanhcode.sable.api.block.BlockEntitySubLevelActor;
import dev.ryanhcode.sable.sublevel.ServerSubLevel;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.HolderLookup;
import net.minecraft.core.particles.DustParticleOptions;
import net.minecraft.core.particles.ParticleOptions;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import org.joml.Vector3d;
import org.joml.Vector3f;

import java.util.HashMap;
import java.util.Map;
import java.util.WeakHashMap;

public class EngineEntity extends BlockEntity implements BlockEntitySubLevelActor {
    private static final Map<ServerSubLevel, Map<BlockPos, Long>> SEEN = new WeakHashMap<>();
    /** Wann zuletzt auf diesem Schiff Gas gegeben wurde. */
    static final Map<ServerSubLevel, Long> THRUST = new WeakHashMap<>();

    public EngineEntity(BlockPos pos, BlockState state) {
        super(Mod_.ENGINE_BE.get(), pos, state);
    }

    private int color = -1; // -1 = normale Flamme

    void setColor(int rgb) {
        color = rgb;
        setChanged();
    }

    @Override
    protected void saveAdditional(CompoundTag tag, HolderLookup.Provider provider) {
        super.saveAdditional(tag, provider);
        tag.putInt("color", color);
    }

    @Override
    protected void loadAdditional(CompoundTag tag, HolderLookup.Provider provider) {
        super.loadAdditional(tag, provider);
        color = tag.contains("color") ? tag.getInt("color") : -1;
    }

    @Override
    public void sable$tick(ServerSubLevel ship) {
        long now = level.getGameTime();
        SEEN.computeIfAbsent(ship, s -> new HashMap<>()).put(worldPosition, now);
        Long t = THRUST.get(ship);
        if (t == null || now - t > 3 || !(level instanceof ServerLevel server)) return;
        Direction back = getBlockState().getValue(EngineBlock.FACING).getOpposite();
        Vector3d p = ship.logicalPose().transformPosition(new Vector3d(
                worldPosition.getX() + 0.5 + back.getStepX() * 0.8,
                worldPosition.getY() + 0.5,
                worldPosition.getZ() + 0.5 + back.getStepZ() * 0.8));
        ParticleOptions flame = color == -1 ? ParticleTypes.FLAME : new DustParticleOptions(new Vector3f(
                ((color >> 16) & 255) / 255f, ((color >> 8) & 255) / 255f, (color & 255) / 255f), 1.6f);
        server.sendParticles(flame, p.x, p.y, p.z, 8, 0.12, 0.12, 0.12, 0.02);
    }

    static int count(ServerSubLevel ship, long now) {
        Map<BlockPos, Long> engines = SEEN.get(ship);
        if (engines == null) return 0;
        engines.values().removeIf(t -> now - t > 5);
        return engines.size();
    }
}
