package at.mod.schiffsteuer;

import net.minecraft.core.BlockPos;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.ai.attributes.AttributeModifier;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.levelgen.Heightmap;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.event.level.ChunkEvent;
import net.neoforged.neoforge.event.tick.LevelTickEvent;
import net.neoforged.neoforge.event.tick.PlayerTickEvent;

import java.util.ArrayDeque;

/** Mond und Mars: weit entfernte Gebiete der Oberwelt. */
@EventBusSubscriber(modid = Mod_.ID)
public class Planets {
    static final int NONE = 0, MOON = 1, MARS = 2;
    static final int MOON_X = 100_000, MARS_X = 200_000, RADIUS = 1500;
    private static final ArrayDeque<ChunkPos> TODO = new ArrayDeque<>();

    static int at(double x, double z) {
        if (Math.hypot(x - MOON_X, z) < RADIUS) return MOON;
        if (Math.hypot(x - MARS_X, z) < RADIUS) return MARS;
        return NONE;
    }

    /** Nur neu erzeugte Chunks werden umgebaut, Gebautes bleibt unberuehrt. */
    @SubscribeEvent
    static void load(ChunkEvent.Load event) {
        if (!event.isNewChunk() || !(event.getLevel() instanceof ServerLevel level) || level.dimension() != Level.OVERWORLD) return;
        ChunkPos pos = event.getChunk().getPos();
        if (at(pos.getMiddleBlockX(), pos.getMiddleBlockZ()) != NONE) {
            synchronized (TODO) {
                TODO.add(pos);
            }
        }
    }

    @SubscribeEvent
    static void tick(LevelTickEvent.Post event) {
        if (!(event.getLevel() instanceof ServerLevel level) || level.dimension() != Level.OVERWORLD) return;
        for (int i = 0; i < 3; i++) {
            ChunkPos pos;
            synchronized (TODO) {
                pos = TODO.poll();
            }
            if (pos == null) return;
            reshape(level, pos);
        }
    }

    private static int surface(int x, int z, int planet) {
        double h = 70 + 3 * Math.sin(x * 0.031) * Math.cos(z * 0.027) + 2 * Math.sin((x + z) * 0.071);
        if (planet == MOON) {
            // ein Krater je 48er-Feld
            int cx = Math.floorDiv(x, 48), cz = Math.floorDiv(z, 48);
            int seed = (cx * 73856093) ^ (cz * 19349663);
            double radius = 8 + Math.floorMod(seed, 13);
            double d = Math.hypot(x - (cx * 48 + 24), z - (cz * 48 + 24)) / radius;
            if (d < 1) h -= (1 - d * d) * radius * 0.45;
            else if (d < 1.2) h += 2;
        } else {
            // Felsberge
            double rock = Math.sin(x * 0.045) * Math.sin(z * 0.052);
            if (rock > 0.6) h += (rock - 0.6) * 45;
        }
        return (int) h;
    }

    private static void reshape(ServerLevel level, ChunkPos chunk) {
        BlockPos.MutableBlockPos p = new BlockPos.MutableBlockPos();
        for (int dx = 0; dx < 16; dx++) {
            for (int dz = 0; dz < 16; dz++) {
                int x = chunk.getMinBlockX() + dx, z = chunk.getMinBlockZ() + dz;
                int planet = at(chunk.getMiddleBlockX(), chunk.getMiddleBlockZ());
                int top = level.getHeight(Heightmap.Types.WORLD_SURFACE, x, z);
                int h = surface(x, z, planet);
                for (int y = top; y > h; y--) level.setBlock(p.set(x, y, z), Blocks.AIR.defaultBlockState(), 18);
                int mix = Math.floorMod(x * 31 + z * 17 + (x * z), 11);
                BlockState ground = planet == MOON
                        ? (mix < 2 ? Blocks.ANDESITE : mix < 3 ? Blocks.TUFF : Blocks.LIGHT_GRAY_CONCRETE).defaultBlockState()
                        : (mix < 2 ? Blocks.TERRACOTTA : mix < 4 ? Blocks.ORANGE_TERRACOTTA : Blocks.RED_SANDSTONE).defaultBlockState();
                for (int y = h; y > h - 20; y--) {
                    BlockState old = level.getBlockState(p.set(x, y, z));
                    if (y > h - 5 || old.isAir() || !old.getFluidState().isEmpty()) level.setBlock(p, ground, 18);
                }
            }
        }
    }

    /** Geringere Schwerkraft fuer Spieler. */
    @SubscribeEvent
    static void gravity(PlayerTickEvent.Post event) {
        var player = event.getEntity();
        if (player.level().isClientSide || player.tickCount % 10 != 0) return;
        int planet = player.level().dimension() == Level.OVERWORLD ? at(player.getX(), player.getZ()) : NONE;
        modify(player.getAttribute(Attributes.GRAVITY), planet == MOON ? -0.8 : planet == MARS ? -0.55 : 0,
                AttributeModifier.Operation.ADD_MULTIPLIED_TOTAL);
        modify(player.getAttribute(Attributes.SAFE_FALL_DISTANCE), planet == NONE ? 0 : 12,
                AttributeModifier.Operation.ADD_VALUE);
    }

    private static void modify(net.minecraft.world.entity.ai.attributes.AttributeInstance attribute, double amount,
                               AttributeModifier.Operation operation) {
        if (attribute == null) return;
        var id = ResourceLocation.fromNamespaceAndPath(Mod_.ID, "planet");
        attribute.removeModifier(id);
        if (amount != 0) attribute.addTransientModifier(new AttributeModifier(id, amount, operation));
    }
}
