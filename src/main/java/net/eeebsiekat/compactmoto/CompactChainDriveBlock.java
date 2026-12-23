package net.eeebsiekat.compactmoto;

import com.simibubi.create.content.kinetics.base.RotatedPillarKineticBlock;
import com.simibubi.create.foundation.block.IBE;
import net.createmod.catnip.lang.Lang;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.Direction.Axis;
import net.minecraft.core.Direction.AxisDirection;
import net.minecraft.util.StringRepresentable;
import net.minecraft.world.item.context.BlockPlaceContext;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.LevelAccessor;
import net.minecraft.world.level.LevelReader;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Mirror;
import net.minecraft.world.level.block.entity.BlockEntityType;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.StateDefinition.Builder;
import net.minecraft.world.level.block.state.properties.EnumProperty;
import net.minecraft.world.phys.shapes.CollisionContext;
import net.minecraft.world.phys.shapes.VoxelShape;

/**
 * A slim drive chain: passes rotation in a straight line along its axis, up to
 * {@link #MAX_RUN} blocks per run. No corners — the chain only ever runs along
 * the pillar axis, and a 6th block in a row simply refuses to couple (both
 * {@code hasShaftTowards} checks must agree, so the cap is symmetric).
 *
 * <p>Modeled on Create's ChainDriveBlock, but ours connects along the axis
 * instead of perpendicular to it, which removes the whole
 * connected-along-first-coordinate branch of that block's state machine.
 */
public class CompactChainDriveBlock extends RotatedPillarKineticBlock
        implements IBE<CompactChainDriveBlockEntity> {

    /** Maximum chain drives in one straight run. */
    public static final int MAX_RUN = 5;

    public static final EnumProperty<Part> PART = EnumProperty.create("part", Part.class);

    private static final VoxelShape SHAPE_Y = box(6, 0, 6, 10, 16, 10);
    private static final VoxelShape SHAPE_X = box(0, 6, 6, 16, 10, 10);
    private static final VoxelShape SHAPE_Z = box(6, 6, 0, 10, 10, 16);

    public CompactChainDriveBlock(Properties properties) {
        super(properties);
        registerDefaultState(defaultBlockState().setValue(PART, Part.NONE));
    }

    @Override
    protected void createBlockStateDefinition(Builder<Block, BlockState> builder) {
        // AXIS (from the pillar super class) first, so blockstate keys read "axis=...,part=..."
        super.createBlockStateDefinition(builder);
        builder.add(PART);
    }

    @Override
    public BlockState getStateForPlacement(BlockPlaceContext context) {
        Axis axis = context.getNearestLookingDirection()
                .getAxis();
        BlockState state = defaultBlockState().setValue(AXIS, axis);
        return state.setValue(PART, computePart(context.getLevel(), context.getClickedPos(), state));
    }

    @Override
    protected BlockState updateShape(BlockState state, Direction face, BlockState neighbour,
                                     LevelAccessor level, BlockPos pos, BlockPos neighbourPos) {
        if (face.getAxis() != state.getValue(AXIS))
            return state;
        return state.setValue(PART, computePart(level, pos, state));
    }

    /**
     * updateShape is not reliably called on existing blocks when a neighbour is
     * <i>broken</i>, so re-derive the part here too. Part changes never affect
     * connectivity (only visuals), so a client-only block update is enough.
     */
    @Override
    public void neighborChanged(BlockState state, Level level, BlockPos pos, Block block,
                                BlockPos fromPos, boolean isMoving) {
        if (level.isClientSide)
            return;
        Part part = computePart(level, pos, state);
        if (part != state.getValue(PART))
            level.setBlock(pos, state.setValue(PART, part), Block.UPDATE_CLIENTS);
    }

    @Override
    public boolean hasShaftTowards(LevelReader world, BlockPos pos, BlockState state, Direction face) {
        if (face.getAxis() != state.getValue(AXIS))
            return false;
        // Shafts, engines, gearboxes ... can always plug into a run end. Only a
        // fellow chain drive is subject to the run-length cap.
        if (!(world.getBlockState(pos.relative(face)).getBlock() instanceof CompactChainDriveBlock))
            return true;
        return chainConnected(world, pos, state, face);
    }

    @Override
    public Axis getRotationAxis(BlockState state) {
        return state.getValue(AXIS);
    }

    @Override
    protected VoxelShape getShape(BlockState state, BlockGetter level, BlockPos pos, CollisionContext context) {
        return switch (state.getValue(AXIS)) {
            case X -> SHAPE_X;
            case Z -> SHAPE_Z;
            default -> SHAPE_Y;
        };
    }

    @Override
    public BlockState mirror(BlockState state, Mirror mirror) {
        BlockState mirrored = super.mirror(state, mirror);
        // Mirroring across the chain's axis flips which end is "positive",
        // so start and end caps trade places.
        Direction positive = Direction.fromAxisAndDirection(state.getValue(AXIS), AxisDirection.POSITIVE);
        if (mirror.mirror(positive) == positive)
            return mirrored;
        Part part = mirrored.getValue(PART);
        if (part == Part.START)
            return mirrored.setValue(PART, Part.END);
        if (part == Part.END)
            return mirrored.setValue(PART, Part.START);
        return mirrored;
    }

    // ------------------------------------------------------------------ chain run logic

    /** Consecutive chain drives starting at {@code start} walking {@code dir} (start counted). */
    private static int chainRun(LevelReader level, BlockPos start, Direction dir) {
        int n = 0;
        BlockPos p = start;
        while (n < MAX_RUN) {
            if (!(level.getBlockState(p).getBlock() instanceof CompactChainDriveBlock))
                break;
            n++;
            p = p.relative(dir);
        }
        return n;
    }

    /**
     * True when the chain continues toward {@code face}: the neighbour is a chain drive
     * on the same axis and the combined run (both sides, including us and the neighbour)
     * stays within {@link #MAX_RUN}. Used for both the visuals (parts) and the actual
     * shaft coupling in {@link #hasShaftTowards}, so the two can never disagree.
     */
    private static boolean chainConnected(LevelReader level, BlockPos pos, BlockState state, Direction face) {
        BlockState neighbour = level.getBlockState(pos.relative(face));
        if (!(neighbour.getBlock() instanceof CompactChainDriveBlock))
            return false;
        if (neighbour.getValue(AXIS) != state.getValue(AXIS))
            return false;
        int run = 2 // this block + the neighbour
                + chainRun(level, pos.relative(face.getOpposite()), face.getOpposite())
                + chainRun(level, pos.relative(face).relative(face), face);
        return run <= MAX_RUN;
    }

    private static Part computePart(LevelReader level, BlockPos pos, BlockState state) {
        Axis axis = state.getValue(AXIS);
        boolean negative = chainConnected(level, pos, state,
                Direction.fromAxisAndDirection(axis, AxisDirection.NEGATIVE));
        boolean positive = chainConnected(level, pos, state,
                Direction.fromAxisAndDirection(axis, AxisDirection.POSITIVE));
        if (negative && positive)
            return Part.MIDDLE;
        if (positive)
            return Part.END;
        if (negative)
            return Part.START;
        return Part.NONE;
    }

    public enum Part implements StringRepresentable {
        NONE, START, MIDDLE, END;

        @Override
        public String getSerializedName() {
            return Lang.asId(name());
        }
    }

    @Override
    public Class<CompactChainDriveBlockEntity> getBlockEntityClass() {
        return CompactChainDriveBlockEntity.class;
    }

    @Override
    public BlockEntityType<? extends CompactChainDriveBlockEntity> getBlockEntityType() {
        return CompactMoto.COMPACT_CHAIN_DRIVE_BE.get();
    }
}