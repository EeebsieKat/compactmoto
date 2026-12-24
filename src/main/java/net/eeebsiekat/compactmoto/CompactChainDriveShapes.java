package net.eeebsiekat.compactmoto;

import net.createmod.catnip.math.VoxelShaper;
import net.minecraft.core.Direction;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.shapes.VoxelShape;

/**
 * Collision shapes for the compact chain drive, ported from
 * CreateTransmission's CTShapes: a slim loop pinned to the mounting face,
 * plus the strip of chain crossing the block toward the connected side.
 *
 * <p>All shapes are defined in the north-facing frame (loop pinned to the
 * north face, z 0..2) and handed to {@link VoxelShaper#forDirectional},
 * which derives the other five facings. In this frame, for a NORTH-facing
 * chain: RIGHT is EAST (+X), LEFT is WEST (-X), TOP is UP (+Y), BOTTOM is
 * DOWN (-Y).
 */
public class CompactChainDriveShapes {

    private CompactChainDriveShapes() {}

    // Loop only, pinned to the north face.
    private static final VoxelShape SHAPE_CHAIN = Block.box(5, 5, 0, 11, 11, 2);

    // Loop plus the strip of chain continuing toward the connected side.
    private static final VoxelShape SHAPE_CONNECTED_RIGHT = Block.box(5, 5, 0, 16, 11, 2);
    private static final VoxelShape SHAPE_CONNECTED_LEFT = Block.box(0, 5, 0, 11, 11, 2);
    private static final VoxelShape SHAPE_CONNECTED_TOP = Block.box(5, 5, 0, 11, 16, 2);
    private static final VoxelShape SHAPE_CONNECTED_BOTTOM = Block.box(5, 0, 0, 11, 11, 2);

    private static final VoxelShaper SHAPER_CHAIN =
            VoxelShaper.forDirectional(SHAPE_CHAIN, Direction.NORTH);
    private static final VoxelShaper SHAPER_CONNECTED_RIGHT =
            VoxelShaper.forDirectional(SHAPE_CONNECTED_RIGHT, Direction.NORTH);
    private static final VoxelShaper SHAPER_CONNECTED_TOP =
            VoxelShaper.forDirectional(SHAPE_CONNECTED_TOP, Direction.NORTH);
    private static final VoxelShaper SHAPER_CONNECTED_BOTTOM =
            VoxelShaper.forDirectional(SHAPE_CONNECTED_BOTTOM, Direction.NORTH);
    private static final VoxelShaper SHAPER_CONNECTED_LEFT =
            VoxelShaper.forDirectional(SHAPE_CONNECTED_LEFT, Direction.NORTH);

    public static VoxelShape getShape(BlockState state) {
        CompactChainDriveHelpers.ConnectionType type = CompactChainDriveBlock.getConnection(state);
        Direction facing = state.getValue(CompactChainDriveBlock.FACING);

        if (type == CompactChainDriveHelpers.ConnectionType.NONE)
            return SHAPER_CHAIN.get(facing);

        // Connected (chain run or sprocket): the loop plus the strip toward
        // the connected side; same silhouette either way.
        CompactChainDriveHelpers.ChainSide side =
                state.getValue(CompactChainDriveBlock.CONNECTION_SIDE);
        return switch (side) {
            case TOP -> SHAPER_CONNECTED_TOP.get(facing);
            case RIGHT -> SHAPER_CONNECTED_RIGHT.get(facing);
            case BOTTOM -> SHAPER_CONNECTED_BOTTOM.get(facing);
            case LEFT -> SHAPER_CONNECTED_LEFT.get(facing);
        };
    }
}
