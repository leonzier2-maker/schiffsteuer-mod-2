package at.mod.schiffsteuer;

import dev.ryanhcode.sable.api.block.BlockEntitySubLevelActor;
import dev.ryanhcode.sable.sublevel.ServerSubLevel;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.HolderLookup;
import net.minecraft.core.particles.DustParticleOptions;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.level.ClipContext;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;
import net.minecraft.world.phys.shapes.CollisionContext;
import org.joml.Vector3d;
import org.joml.Vector3f;

import java.util.Map;
import java.util.UUID;
import java.util.WeakHashMap;

public class BlasterEntity extends BlockEntity implements BlockEntitySubLevelActor {
    /** Wann und von wem auf diesem Schiff zuletzt abgedrueckt wurde. */
    record Trigger(long time, UUID pilot) {}
    static final Map<ServerSubLevel, Trigger> FIRE = new WeakHashMap<>();

    private int color = 0xFF2020;
    private long nextShot;

    public BlasterEntity(BlockPos pos, BlockState state) {
        super(Mod_.BLASTER_BE.get(), pos, state);
    }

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
        if (tag.contains("color")) color = tag.getInt("color");
    }

    @Override
    public void sable$tick(ServerSubLevel ship) {
        long now = level.getGameTime();
        Trigger t = FIRE.get(ship);
        if (t == null || now - t.time() > 2 || now < nextShot || !(level instanceof ServerLevel server)) return;
        var pilot = server.getServer().getPlayerList().getPlayer(t.pilot());
        if (pilot == null) return;
        nextShot = now + 3;

        Direction f = getBlockState().getValue(BlasterBlock.FACING);
        var pose = ship.logicalPose();
        Vector3d a = pose.transformPosition(new Vector3d(worldPosition.getX() + 0.5 + f.getStepX() * 1.1,
                worldPosition.getY() + 0.5, worldPosition.getZ() + 0.5 + f.getStepZ() * 1.1));
        Vector3d d = pose.orientation().transform(new Vector3d(f.getStepX(), 0, f.getStepZ()));
        Vec3 from = new Vec3(a.x, a.y, a.z), dir = new Vec3(d.x, d.y, d.z);
        HitResult hit = server.clip(new ClipContext(from, from.add(dir.scale(96)),
                ClipContext.Block.COLLIDER, ClipContext.Fluid.NONE, CollisionContext.empty()));
        double length = hit.getType() == HitResult.Type.MISS ? 96 : Math.min(96, from.distanceTo(hit.getLocation()));

        var dust = new DustParticleOptions(new Vector3f(
                ((color >> 16) & 255) / 255f, ((color >> 8) & 255) / 255f, (color & 255) / 255f), 1.4f);
        server.playSound(null, a.x, a.y, a.z, SoundEvents.FIREWORK_ROCKET_BLAST, SoundSource.BLOCKS, 1.0f, 1.8f);
        for (double s = 0; s < length; s += 0.6) {
            Vec3 p = from.add(dir.scale(s));
            server.sendParticles(dust, p.x, p.y, p.z, 1, 0, 0, 0, 0);
            for (LivingEntity e : server.getEntitiesOfClass(LivingEntity.class, new AABB(p, p).inflate(0.4))) {
                if (e != pilot) e.hurt(server.damageSources().playerAttack(pilot), 6);
            }
        }
        if (length < 96) {
            Vec3 end = from.add(dir.scale(length));
            // Knall und Schaden an Wesen, Bloecke bleiben heil
            server.explode(null, end.x, end.y, end.z, 1.5f, Level.ExplosionInteraction.NONE);
        }
    }
}
