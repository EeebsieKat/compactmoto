package net.eeebsiekat.compactmoto;

import com.simibubi.create.content.kinetics.base.KineticBlockEntity;
import net.minecraft.core.BlockPos;
import net.minecraft.world.level.block.entity.BlockEntityType;
import net.minecraft.world.level.block.state.BlockState;

/**
 * Plain kinetic relay — the block itself does all the connection and
 * part logic, so this is intentionally empty for now.
 */
public class CompactChainDriveBlockEntity extends KineticBlockEntity {

    public CompactChainDriveBlockEntity(BlockPos pos, BlockState state) {
        super(CompactMoto.COMPACT_CHAIN_DRIVE_BE.get(), pos, state);
    }
}