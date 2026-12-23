package net.eeebsiekat.compactmoto;

import com.simibubi.create.content.kinetics.base.IRotate;
import com.simibubi.create.content.kinetics.base.KineticBlockEntity;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.entity.BlockEntityType;
import net.minecraft.world.level.block.state.BlockState;

/**
 * The rotation relay of the compact chain drive. Create's propagator consults
 * these hooks before its built-in shaft/cog rules, which is what lets the chain
 * grip "sprockets" that sit perpendicular to the run: a compact wheel at the
 * end of a chain row couples 1:1 even though its axle is perpendicular to the
 * face it shares with the chain.
 */
public class CompactChainDriveBlockEntity extends KineticBlockEntity {

    public CompactChainDriveBlockEntity(BlockPos pos, BlockState state) {
        super(CompactMoto.COMPACT_CHAIN_DRIVE_BE.get(), pos, state);
    }

    @Override
    public float propagateRotationTo(KineticBlockEntity target, BlockState stateFrom, BlockState stateTo,
                                     BlockPos diff, boolean connectedViaAxes, boolean connectedViaCogs) {
        // Standard shaft contact (a shaft or gearbox plugged into our axis
        // faces) is already covered by the built-in rules.
        if (connectedViaAxes)
            return 0;

        Direction direction = Direction.getNearest(diff.getX(), diff.getY(), diff.getZ());
        Block targetBlock = stateTo.getBlock();

        // Chain to chain: the straight, capped run.
        if (targetBlock instanceof CompactChainDriveBlock)
            return getLevel() != null && CompactChainDriveBlock
                    .chainConnected(getLevel(), getBlockPos(), stateFrom, direction) ? 1 : 0;

        // Sprocket: anything that spins around an axis parallel to ours, on any
        // shared face — a wheel's rim at the end of the row, a crossing cog.
        if (targetBlock instanceof IRotate def)
            return def.getRotationAxis(stateTo) == stateFrom.getValue(CompactChainDriveBlock.AXIS) ? 1 : 0;

        return 0;
    }

    @Override
    public boolean isCustomConnection(KineticBlockEntity other, BlockState state, BlockState otherState) {
        return propagateRotationTo(other, state, otherState,
                other.getBlockPos()
                        .subtract(getBlockPos()), false, false) != 0;
    }
}