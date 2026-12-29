package at.mod.schiffsteuer;

import dev.ryanhcode.sable.api.block.BlockEntitySubLevelActor;
import dev.ryanhcode.sable.sublevel.ServerSubLevel;
import net.minecraft.core.BlockPos;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;

import java.util.Map;
import java.util.WeakHashMap;

public class HyperEntity extends BlockEntity implements BlockEntitySubLevelActor {
    private static final Map<ServerSubLevel, Long> SEEN = new WeakHashMap<>();

    public HyperEntity(BlockPos pos, BlockState state) {
        super(Mod_.HYPER_BE.get(), pos, state);
    }

    @Override
    public void sable$tick(ServerSubLevel ship) {
        SEEN.put(ship, level.getGameTime());
    }

    static boolean present(ServerSubLevel ship, long now) {
        Long t = SEEN.get(ship);
        return t != null && now - t <= 5;
    }
}
