package at.mod.schiffsteuer;

import dev.ryanhcode.sable.api.block.BlockEntitySubLevelActor;
import dev.ryanhcode.sable.api.physics.handle.RigidBodyHandle;
import dev.ryanhcode.sable.sublevel.ServerSubLevel;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.HolderLookup;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.core.particles.SimpleParticleType;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;
import net.minecraft.world.level.levelgen.Heightmap;
import net.minecraft.server.level.ServerPlayer;
import net.neoforged.neoforge.network.PacketDistributor;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import org.joml.Quaterniond;
import org.joml.Vector3d;

import java.util.HashMap;
import java.util.Map;
import java.util.UUID;

public class ConsoleEntity extends BlockEntity implements BlockEntitySubLevelActor {
    static final Map<UUID, ConsoleEntity> PILOTS = new HashMap<>();
    private UUID pilot;
    private ServerPlayer pilotPlayer;
    static final int FLY = 0, HOVER = 1;
    private boolean holding; // Schwebemodus, bleibt auch nach dem Aussteigen an
    private int keys, throttle, packets;
    private long lastInput;
    private double turn, lift;          // weich nachlaufende Lenkung
    private int countdown, travel, grace; // Hyperraum
    private int jumpX, jumpZ;
    private Vector3d destination;
    private static final net.minecraft.server.level.TicketType<net.minecraft.world.level.ChunkPos> AHEAD =
            net.minecraft.server.level.TicketType.create("schiffsteuer_voraus",
                    java.util.Comparator.comparingLong(net.minecraft.world.level.ChunkPos::toLong), 100);
    private Quaterniond base;            // Lage beim Einschalten der Maussteuerung
    private Vector3d baseForward, baseRight;
    private double aimYaw, aimPitch, aimRoll;
    private Vector3d portal, portalRight; // Loch vor dem Schiff
    private double portalRadius;
    private double holdY = Double.NaN;  // Hoehe, die gehalten wird
    private ServerSubLevel lastShip;
    private double speedNow, heightNow;

    public ConsoleEntity(BlockPos pos, BlockState state) {
        super(Mod_.CONSOLE_BE.get(), pos, state);
    }

    void toggle(ServerPlayer player) {
        if (player.getUUID().equals(pilot)) {
            stop();
            return;
        }
        stop();
        ConsoleEntity old = PILOTS.get(player.getUUID());
        if (old != null) old.stop();
        PILOTS.put(player.getUUID(), this);
        pilot = player.getUUID();
        pilotPlayer = player;
        lastInput = level.getGameTime();
        PacketDistributor.sendToPlayer(player, new StatePayload(true, 0, (int) heightNow, mode(), 0));
    }

    void stop() {
        if (pilot != null) {
            PILOTS.remove(pilot, this);
            PacketDistributor.sendToPlayer(pilotPlayer, new StatePayload(false, 0, 0, FLY, 0));
        }
        pilot = null;
        pilotPlayer = null;
        keys = 0;
        throttle = 0;
        countdown = 0;
        travel = 0;
        destination = null;
    }

    void requestJump(int x, int z) {
        if (!(lastShip instanceof ServerSubLevel ship) || !HyperEntity.present(ship, level.getGameTime())) {
            pilotPlayer.displayClientMessage(Component.literal("Kein Hyperantrieb am Schiff!"), true);
            return;
        }
        if (countdown > 0 || travel > 0) return;
        jumpX = Math.max(-29_000_000, Math.min(29_000_000, x));
        jumpZ = Math.max(-29_000_000, Math.min(29_000_000, z));
        countdown = 60;
        openPortal(ship);
    }

    private void openPortal(ServerSubLevel ship) {
        Direction f = getBlockState().getValue(ConsoleBlock.FACING);
        Vector3d ahead = ship.logicalPose().orientation().transform(new Vector3d(f.getStepX(), 0, f.getStepZ()));
        ahead.y = 0;
        ahead.normalize();
        var box = ship.boundingBox();
        double size = Math.max(box.maxX() - box.minX(), box.maxZ() - box.minZ());
        portalRadius = Math.max(4, Math.min(20, size / 2 + 2));
        portalRight = ahead.cross(0, 1, 0, new Vector3d());
        portal = new Vector3d((box.minX() + box.maxX()) / 2, (box.minY() + box.maxY()) / 2, (box.minZ() + box.maxZ()) / 2)
                .add(ahead.mul(size / 2 + 22));
    }

    /** Ringe aus Licht, die sich oeffnen. */
    private void drawPortal() {
        if (!(level instanceof ServerLevel server) || countdown % 3 != 0) return;
        double open = Math.min(1, (60 - countdown) / 30.0);
        double spin = countdown * 0.12;
        ring(server, ParticleTypes.END_ROD, portalRadius * open, spin, 48);
        ring(server, ParticleTypes.SOUL_FIRE_FLAME, portalRadius * open * 1.18, -spin, 56);
        ring(server, ParticleTypes.SOUL_FIRE_FLAME, portalRadius * open * 0.75, spin * 2, 32);
        ring(server, ParticleTypes.SQUID_INK, portalRadius * open * 0.35, -spin, 16);
    }

    private void ring(ServerLevel server, SimpleParticleType type, double r, double spin, int points) {
        for (int i = 0; i < points; i++) {
            double a = spin + i * Math.PI * 2 / points;
            server.sendParticles(pilotPlayer, type, true,
                    portal.x + portalRight.x * Math.cos(a) * r,
                    portal.y + Math.sin(a) * r,
                    portal.z + portalRight.z * Math.cos(a) * r,
                    1, 0, 0, 0, 0);
        }
    }

    /** Spielt Countdown und Flugzeit ab und sucht am Ende einen freien Platz. */
    @Override
    public void sable$tick(ServerSubLevel ship) {
        lastShip = ship;
        if (pilot != null) loadAhead(ship);
        if (grace > 0) grace--;
        if (pilot == null) return;
        if (countdown > 0) {
            drawPortal();
            if (--countdown == 0) {
                var pos = ship.logicalPose().position();
                double dist = Math.hypot(jumpX - pos.x(), jumpZ - pos.z());
                travel = (int) Math.min(400, 60 + dist / 25); // 3 s + 1 s je 500 Bloecke, max. 20 s
            }
        } else if (travel > 0 && --travel == 0) {
            destination = findFreeSpot(ship);
        }
    }

    /** Laedt das Gebiet um das Schiff und in Flugrichtung, bevor es dort ankommt. */
    private void loadAhead(ServerSubLevel ship) {
        if (!(level instanceof ServerLevel server) || level.getGameTime() % 5 != 0) return;
        var pos = ship.logicalPose().position();
        var last = ship.lastPose().position();
        double vx = (pos.x() - last.x()) * 20, vz = (pos.z() - last.z()) * 20; // Bloecke pro Sekunde
        for (int seconds = 0; seconds <= 3; seconds++) {
            var chunk = new net.minecraft.world.level.ChunkPos(
                    ((int) Math.floor(pos.x() + vx * seconds)) >> 4, ((int) Math.floor(pos.z() + vz * seconds)) >> 4);
            server.getChunkSource().addRegionTicket(AHEAD, chunk, 4, chunk);
        }
    }

    private Vector3d findFreeSpot(ServerSubLevel ship) {
        var pos = ship.logicalPose().position();
        var box = ship.boundingBox();
        double dx = jumpX - pos.x(), dz = jumpZ - pos.z();
        int x0 = (int) Math.floor(box.minX() + dx) - 2, x1 = (int) Math.ceil(box.maxX() + dx) + 2;
        int z0 = (int) Math.floor(box.minZ() + dz) - 2, z1 = (int) Math.ceil(box.maxZ() + dz) + 2;
        x1 = Math.min(x1, x0 + 64);
        z1 = Math.min(z1, z0 + 64);
        int highest = level.getMinBuildHeight();
        for (int x = x0; x <= x1; x++) {
            for (int z = z0; z <= z1; z++) {
                level.getChunk(x >> 4, z >> 4); // Zielgebiet laden
                highest = Math.max(highest, level.getHeight(Heightmap.Types.MOTION_BLOCKING, x, z));
            }
        }
        if (level instanceof ServerLevel server) {
            var center = new net.minecraft.world.level.ChunkPos(jumpX >> 4, jumpZ >> 4);
            server.getChunkSource().addRegionTicket(net.minecraft.server.level.TicketType.PORTAL, center, 5,
                    new BlockPos(jumpX, 0, jumpZ));
        }
        double y = Math.max(pos.y(), highest + (pos.y() - box.minY()) + 5);
        return new Vector3d(jumpX, y, jumpZ);
    }

    private void arrive(ServerSubLevel ship, RigidBodyHandle handle) {
        var pos = ship.logicalPose().position();
        Vector3d delta = destination.sub(pos.x(), pos.y(), pos.z(), new Vector3d());
        Vector3d local = new Vector3d(worldPosition.getX() + 0.5, worldPosition.getY() + 0.5, worldPosition.getZ() + 0.5);
        Vector3d world = ship.logicalPose().transformPosition(new Vector3d(local));
        Vector3d p = new Vector3d(pilotPlayer.getX(), pilotPlayer.getY(), pilotPlayer.getZ());
        // Sitzende wandern von selbst mit, Stehende werden mitversetzt
        boolean standing = p.distance(world) < p.distance(local);
        var b = ship.boundingBox();
        var crew = level.getEntities(pilotPlayer, new net.minecraft.world.phys.AABB(
                b.minX(), b.minY(), b.minZ(), b.maxX(), b.maxY() + 2, b.maxZ()), e -> !e.isPassenger());
        handle.addLinearAndAngularVelocity(
                handle.getLinearVelocity(new Vector3d()).negate(), handle.getAngularVelocity(new Vector3d()).negate());
        handle.teleport(destination, ship.logicalPose().orientation());
        for (var e : crew) e.teleportTo(e.getX() + delta.x, e.getY() + delta.y + 0.2, e.getZ() + delta.z);
        if (standing) pilotPlayer.teleportTo(p.x + delta.x, p.y + delta.y + 0.2, p.z + delta.z);
        destination = null;
        holdY = Double.NaN;
        holding = true;
        grace = 100;
        lastInput = level.getGameTime() + 200;
        setChanged();
    }

    private int mode() {
        return holding ? HOVER : FLY;
    }

    /** H: Schwebemodus an oder aus. */
    void toggleHover() {
        holding = !holding;
        setChanged();
    }

    void mouse(int x, int y) {
        aimYaw -= Math.max(-400, Math.min(400, x)) * 0.003;
        aimPitch -= Math.max(-400, Math.min(400, y)) * 0.003;
    }

    void input(int newKeys, int newThrottle) {
        keys = newKeys;
        throttle = Math.max(-25, Math.min(100, newThrottle));
        lastInput = level.getGameTime();
        if ((keys & InputPayload.FIRE) != 0 && lastShip != null) {
            BlasterEntity.FIRE.put(lastShip, new BlasterEntity.Trigger(level.getGameTime(), pilot));
        }
        if (++packets % 4 == 0) {
            PacketDistributor.sendToPlayer(pilotPlayer, new StatePayload(true, (int) Math.round(speedNow), (int) heightNow, mode(), countdown > 0 ? -countdown : travel));
        }
    }

    private int axis(int plus, int minus) {
        return ((keys & plus) != 0 ? 1 : 0) - ((keys & minus) != 0 ? 1 : 0);
    }

    private void flyByMouse(ServerSubLevel ship, RigidBodyHandle handle, double dt, Vector3d level3d, Vector3d velocity) {
        Direction f = getBlockState().getValue(ConsoleBlock.FACING);
        Vector3d local = new Vector3d(f.getStepX(), 0, f.getStepZ());
        var rot = ship.logicalPose().orientation();
        if (base == null) {
            Vector3d ahead = rot.transform(new Vector3d(local));
            ahead.y = 0;
            ahead.normalize();
            base = new Quaterniond().rotationTo(local, ahead); // waagrecht starten
            baseForward = ahead;
            baseRight = ahead.cross(0, 1, 0, new Vector3d());
            aimYaw = aimPitch = aimRoll = 0;
        }
        aimYaw += turn * 1.2 * dt;
        aimRoll += (((keys & InputPayload.ROLL_RIGHT) != 0 ? 1 : 0) - ((keys & InputPayload.ROLL_LEFT) != 0 ? 1 : 0)) * 2.2 * dt;

        Quaterniond wanted = new Quaterniond().rotationY(aimYaw)
                .mul(new Quaterniond().rotationAxis(aimPitch, baseRight.x, baseRight.y, baseRight.z))
                .mul(new Quaterniond().rotationAxis(aimRoll, baseForward.x, baseForward.y, baseForward.z))
                .mul(base);

        // Gas wirkt in Richtung der Nase, Leertaste/Shift zusaetzlich senkrecht
        if (throttle != 0) {
            double speed = Math.hypot(level3d.x, level3d.z) * Math.signum(throttle);
            Vector3d nose = wanted.transform(new Vector3d(local)).mul(speed);
            nose.y += lift * 8;
            holdY = heightNow;
            level3d.set(nose);
        }
        Vector3d dv = level3d.sub(velocity, new Vector3d()).mul(Math.min(1, 2.2 * agility * dt));
        dv.y += 11 * dt;

        Quaterniond error = wanted.mul(new Quaterniond(rot).conjugate(), new Quaterniond());
        double sign = error.w < 0 ? -1 : 1;
        Vector3d spin = new Vector3d(error.x, error.y, error.z).mul(6 * sign);
        Vector3d dw = spin.sub(handle.getAngularVelocity(new Vector3d())).mul(Math.min(1, 6 * dt));
        handle.addLinearAndAngularVelocity(dv, dw);
    }

    private boolean tooFar(ServerSubLevel ship) {
        // Sitzende koennen in Schiffs-Koordinaten stehen, deshalb beide Abstaende pruefen
        Vector3d local = new Vector3d(worldPosition.getX() + 0.5, worldPosition.getY() + 0.5, worldPosition.getZ() + 0.5);
        Vector3d world = ship.logicalPose().transformPosition(new Vector3d(local));
        Vector3d p = new Vector3d(pilotPlayer.getX(), pilotPlayer.getY(), pilotPlayer.getZ());
        return Math.min(p.distance(local), p.distance(world)) > 6;
    }

    @Override
    protected void saveAdditional(CompoundTag tag, HolderLookup.Provider provider) {
        super.saveAdditional(tag, provider);
        tag.putBoolean("holding", holding);
    }

    @Override
    protected void loadAdditional(CompoundTag tag, HolderLookup.Provider provider) {
        super.loadAdditional(tag, provider);
        holding = tag.getBoolean("holding");
    }

    @Override
    public void sable$physicsTick(ServerSubLevel ship, RigidBodyHandle handle, double dt) {
        if (isRemoved()) {
            stop();
            return;
        }
        if (pilot != null && level.getGameTime() - lastInput > 40) stop();
        // Zu weit weg vom Pult: Pilot fliegt raus, das Schiff bleibt stehen
        if (destination != null && pilot != null) {
            arrive(ship, handle);
            return;
        }
        boolean jumping = countdown > 0 || travel > 0;
        if (pilot != null && !jumping && grace == 0 && tooFar(ship)) {
            stop();
            holding = true;
            setChanged();
        }
        // Antrieb laeuft im Schwebemodus immer, sonst nur solange der Pilot lenkt
        boolean thrust = pilot != null && (throttle != 0 || (keys & (InputPayload.UP | InputPayload.DOWN)) != 0);
        boolean space = ship.logicalPose().position().y() > 500; // Weltall: keine Schwerkraft
        if (!holding && !thrust && !jumping && !space) {
            holdY = Double.NaN;
            return;
        }

        var rot = ship.logicalPose().orientation();
        Direction f = getBlockState().getValue(ConsoleBlock.FACING);
        Vector3d forward = rot.transform(new Vector3d(f.getStepX(), 0, f.getStepZ()));
        forward.y = 0;
        if (forward.lengthSquared() > 1e-6) forward.normalize();

        Vector3d velocity = handle.getLinearVelocity(new Vector3d());
        speedNow = velocity.length();
        heightNow = ship.logicalPose().position().y();

        var size = ship.boundingBox();
        double agility = Math.max(0.5, Math.min(1.4, 8 / Math.max(1, Math.max(size.maxX() - size.minX(), size.maxZ() - size.minZ()))));
        turn += ((jumping ? 0 : axis(InputPayload.LEFT, InputPayload.RIGHT)) - turn) * Math.min(1, 4 * dt);
        lift += ((jumping ? 0 : axis(InputPayload.UP, InputPayload.DOWN)) - lift) * Math.min(1, 5 * dt);

        int engines = EngineEntity.count(ship, level.getGameTime());
        double top = Math.min(72, 40 + 8 * engines);
        if (getBlockState().is(Mod_.CREATIVE.get())) top = 100;
        if ((keys & InputPayload.BOOST) != 0) top *= 1.6;
        double run = countdown > 0 && countdown <= 30 ? 40 : 0;
        Vector3d target = forward.mul(jumping ? run : throttle / 100.0 * top);
        // Ist das Gebiet voraus noch nicht geladen, wartet das Schiff kurz
        if (level instanceof ServerLevel server && target.lengthSquared() > 1) {
            var p = ship.logicalPose().position();
            Vector3d next = new Vector3d(target).mul(0.75).add(p.x(), p.y(), p.z());
            if (!server.isPositionEntityTicking(BlockPos.containing(next.x, next.y, next.z))) target.mul(0.1);
        }
        // seitlich ausweichen
        double side = jumping ? 0 : axis(InputPayload.DODGE_RIGHT, InputPayload.DODGE_LEFT) * 18;
        Direction d = getBlockState().getValue(ConsoleBlock.FACING).getClockWise();
        Vector3d sideways = rot.transform(new Vector3d(d.getStepX(), 0, d.getStepZ()));
        target.add(sideways.x * side, 0, sideways.z * side);
        if (throttle > 0 || run > 0) EngineEntity.THRUST.put(ship, level.getGameTime());
        // Ohne Hoch/Runter wird die Hoehe aktiv gehalten, damit nichts wegdriftet
        boolean steering = !jumping && axis(InputPayload.UP, InputPayload.DOWN) != 0;
        if (steering || Math.abs(lift) > 0.05 || Double.isNaN(holdY)) {
            holdY = heightNow;
            target.y = lift * 8;
        } else {
            target.y = Math.max(-6, Math.min(6, (holdY - heightNow) * 1.5));
        }

        if (pilot != null && !jumping && (keys & InputPayload.MOUSE) != 0) {
            flyByMouse(ship, handle, dt, target, velocity);
            return;
        }
        base = null;

        // Im All treibt das Schiff ohne Schub weiter (H bremst)
        if (space && !holding && !jumping && throttle == 0) {
            target.x = velocity.x;
            target.z = velocity.z;
            if (axis(InputPayload.UP, InputPayload.DOWN) == 0) {
                target.y = velocity.y;
                holdY = Double.NaN;
            }
        }
        // Bremsen greift deutlich staerker als Beschleunigen
        double braking = Math.hypot(target.x, target.z) < Math.hypot(velocity.x, velocity.z) ? 8 : 1.4 * agility;
        Vector3d dv = target.sub(velocity).mul(Math.min(1, braking * dt), Math.min(1, 6 * dt), Math.min(1, braking * dt));
        dv.y += 11 * dt; // Schwerkraft ausgleichen

        // Schiff gerade halten und mit A/D drehen
        Vector3d up = rot.transform(new Vector3d(0, 1, 0));
        // Kurvenlage und Nase hoch/runter, damit man das Fliegen sieht
        Vector3d heading = rot.transform(new Vector3d(f.getStepX(), 0, f.getStepZ()));
        heading.y = 0;
        heading.normalize();
        Vector3d right = heading.cross(0, 1, 0, new Vector3d());
        double roll = turn * (0.1 + 0.15 * Math.abs(throttle) / 100.0);
        double pitch = lift * 0.15;
        Vector3d wanted = new Vector3d(0, 1, 0)
                .sub(right.mul(roll))
                .sub(heading.mul(pitch))
                .normalize();
        Vector3d spin = up.cross(wanted, new Vector3d()).mul(2);
        spin.y += turn * 0.9;
        Vector3d dw = spin.sub(handle.getAngularVelocity(new Vector3d())).mul(Math.min(1, 6 * dt));

        handle.addLinearAndAngularVelocity(dv, dw);
    }
}
