package net.eeebsiekat.compactmoto;

import com.simibubi.create.content.kinetics.base.IRotate;
import com.simibubi.create.content.kinetics.base.RotatedPillarKineticBlock;
import com.simibubi.create.foundation.block.IBE;
import net.createmod.catnip.data.Iterate;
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
import net.minecraft.world.level.block.Rotation;
import net.minecraft.world.level.block.entity.BlockEntityType;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.StateDefinition.Builder;
import net.minecraft.world.level.block.state.properties.EnumProperty;
import net.minecraft.world.phys.shapes.CollisionContext;
import net.minecraft.world.phys.shapes.VoxelShape;

/**
 * A slim bike chain. AXIS is the <i>rotation</i> axis — parallel to the axles
 * of the sprockets it drives (a compact wheel's axle, an engine's output). The
 * visible chain runs along {@link #CONNECTION}, one of the two axes
 * perpendicular to AXIS, in straight runs of up to {@link #MAX_RUN} blocks.
 *
 * <p>Coupling rules:
 * <ul>
 * <li>chain to chain: a perpendicular neighbour of the same family whose run
 * goes the same way, with the combined run within the cap — see
 * {@link #chainConnected(LevelReader, BlockPos, BlockState, Direction)};
 * 1:1 speed, same direction, like a real chain loop;</li>
 * <li>chain to sprocket: anything else that spins around an axis parallel to
 * AXIS couples 1:1 on any shared face — a wheel at the end of the row whose
 * axle is perpendicular to the run works, exactly like a motorcycle chain.
 * The perpendicular half of this lives in the block entity's
 * {@code propagateRotationTo}, the receiving half in
 * {@link #hasShaftTowards(LevelReader, BlockPos, BlockState, Direction)}.</li>
 * </ul>
 */
public class CompactChainDriveBlock extends RotatedPillarKineticBlock
        implements IBE<CompactChainDriveBlockEntity> {

    /** Maximum chain drives in one straight run. */
    public static final int MAX_RUN = 5;

    /** The axis the visible chain runs along; always perpendicular to AXIS. */
    public static final EnumProperty<Axis> CONNECTION = EnumProperty.create("connection", Axis.class);
    public static final EnumProperty<Part> PART = EnumProperty.create("part", Part.class);

    public CompactChainDriveBlock(Properties properties) {
        super(properties);
        registerDefaultState(defaultBlockState()
                .setValue(CONNECTION, Axis.X)
                .setValue(PART, Part.NONE));
    }

    @Override
    protected void createBlockStateDefinition(Builder<Block, BlockState> builder) {
        // AXIS (from the pillar super class) first, so blockstate variant keys
        // read "axis=...,connection=...,part=..." in registration order.
        super.createBlockStateDefinition(builder);
        builder.add(CONNECTION);
        builder.add(PART);
    }

    // ------------------------------------------------------------------ placement

    @Override
    public BlockState getStateForPlacement(BlockPlaceContext context) {
        Axis lookAxis = context.getNearestLookingDirection()
                .getAxis();
        Axis axis = lookAxis;
        if (context.getPlayer() == null || !context.getPlayer()
                .isShiftKeyDown())
            axis = preferredAxis(context, lookAxis);
        BlockState state = defaultBlockState()
                .setValue(AXIS, axis)
                .setValue(CONNECTION, defaultConnection(axis));
        return refreshConnections(state, context.getLevel(), context.getClickedPos());
    }

    /**
     * Snap to the rotation axis of whatever we are placed against: clicking a
     * wheel's rim or the side of another chain drive lines the new chain up
     * with the sprockets automatically. Sneaking skips the snap.
     */
    private static Axis preferredAxis(BlockPlaceContext context, Axis fallback) {
        Level level = context.getLevel();
        BlockPos pos = context.getClickedPos();

        Axis clicked = rotationAxisOf(level.getBlockState(pos.relative(context.getClickedFace()
                .getOpposite())));
        if (clicked != null)
            return clicked;

        Axis candidate = null;
        for (Direction face : Iterate.directions) {
            Axis neighbourAxis = rotationAxisOf(level.getBlockState(pos.relative(face)));
            if (neighbourAxis == null)
                continue;
            if (candidate == null)
                candidate = neighbourAxis;
            else if (candidate != neighbourAxis)
                return fallback;
        }
        return candidate != null ? candidate : fallback;
    }

    private static Axis rotationAxisOf(BlockState state) {
        return state.getBlock() instanceof IRotate def ? def.getRotationAxis(state) : null;
    }

    private static Axis defaultConnection(Axis axis) {
        return axis == Axis.X ? Axis.Z : Axis.X;
    }

    // ------------------------------------------------------------------ neighbour updates

    @Override
    protected BlockState updateShape(BlockState state, Direction face, BlockState neighbour,
                                     LevelAccessor level, BlockPos pos, BlockPos neighbourPos) {
        return refreshConnections(state, level, pos);
    }

    /**
     * updateShape is not reliably called on existing blocks when a neighbour is
     * <i>broken</i>, so re-derive the connection here too. CONNECTION/PART only
     * feed the visuals and the same checks the physics uses, so a client-only
     * block update is enough.
     */
    @Override
    public void neighborChanged(BlockState state, Level level, BlockPos pos, Block block,
                                BlockPos fromPos, boolean isMoving) {
        if (level.isClientSide)
            return;
        BlockState refreshed = refreshConnections(state, level, pos);
        if (refreshed != state)
            level.setBlock(pos, refreshed, Block.UPDATE_CLIENTS);
    }

    // ------------------------------------------------------------------ chain run logic

    /**
     * Re-derive CONNECTION and PART from the chain drives around us. The
     * connection axis only ever changes to follow a same-family chain neighbour
     * sitting on a perpendicular face.
     */
    public static BlockState refreshConnections(BlockState state, LevelReader level, BlockPos pos) {
        Axis axis = state.getValue(AXIS);
        Axis connection = state.getValue(CONNECTION);
        if (connection == axis || !hasChainNeighbour(level, pos, axis, connection))
            for (Axis candidate : Axis.values()) {
                if (candidate == axis || !hasChainNeighbour(level, pos, axis, candidate))
                    continue;
                connection = candidate;
                break;
            }
        state = state.setValue(CONNECTION, connection);

        Direction negative = Direction.fromAxisAndDirection(connection, AxisDirection.NEGATIVE);
        boolean towardsNegative = chainConnected(level, pos, state, negative);
        boolean towardsPositive = chainConnected(level, pos, state, negative.getOpposite());
        Part part = towardsNegative && towardsPositive ? Part.MIDDLE
                : towardsPositive ? Part.END
                : towardsNegative ? Part.START
                : Part.NONE;
        return state.setValue(PART, part);
    }

    private static boolean hasChainNeighbour(LevelReader level, BlockPos pos, Axis axis, Axis along) {
        for (AxisDirection direction : AxisDirection.values())
            if (isChainFamily(level.getBlockState(pos.relative(
                    Direction.fromAxisAndDirection(along, direction))), axis))
                return true;
        return false;
    }

    /**
     * True when the chain continues toward {@code face}: the neighbour is a
     * chain drive of the same family (same rotation axis) whose run goes along
     * the face axis too, and the combined run on both sides stays within
     * {@link #MAX_RUN}. Used for the visuals (parts) and for the real coupling
     * in the block entity, so the two can never disagree.
     */
    public static boolean chainConnected(LevelReader level, BlockPos pos, BlockState state, Direction face) {
        if (face.getAxis() != state.getValue(CONNECTION))
            return false;
        BlockState neighbour = level.getBlockState(pos.relative(face));
        if (!isChainFamily(neighbour, state.getValue(AXIS)))
            return false;
        if (neighbour.getValue(CONNECTION) != face.getAxis())
            return false;
        int run = 2 // this block + the neighbour
                + chainRun(level, pos.relative(face.getOpposite()), face.getOpposite(),
                state.getValue(AXIS), face.getAxis())
                + chainRun(level, pos.relative(face)
                .relative(face), face, state.getValue(AXIS), face.getAxis());
        return run <= MAX_RUN;
    }

    private static boolean isChainFamily(BlockState state, Axis axis) {
        return state.getBlock() instanceof CompactChainDriveBlock && state.getValue(AXIS) == axis;
    }

    /** Consecutive same-family chain drives starting at {@code start} walking {@code dir}. */
    private static int chainRun(LevelReader level, BlockPos start, Direction dir, Axis axis, Axis connection) {
        int n = 0;
        BlockPos p = start;
        while (n < MAX_RUN) {
            BlockState s = level.getBlockState(p);
            if (!(isChainFamily(s, axis) && s.getValue(CONNECTION) == connection))
                break;
            n++;
            p = p.relative(dir);
        }
        return n;
    }

    // ------------------------------------------------------------------ kinetics

    @Override
    public boolean hasShaftTowards(LevelReader world, BlockPos pos, BlockState state, Direction face) {
        Axis axis = state.getValue(AXIS);
        if (face.getAxis() == axis)
            return true;
        // Perpendicular pickup: a neighbour that spins around a parallel axis
        // (an engine's side output) can feed the chain from the side. Fellow
        // chain drives are excluded here on purpose — their coupling goes
        // through the run logic, so nothing bypasses the run cap.
        BlockState neighbour = world.getBlockState(pos.relative(face));
        if (neighbour.getBlock() instanceof CompactChainDriveBlock)
            return false;
        return neighbour.getBlock() instanceof IRotate def && def.getRotationAxis(neighbour) == axis;
    }

    @Override
    public Axis getRotationAxis(BlockState state) {
        return state.getValue(AXIS);
    }

    // ------------------------------------------------------------------ shape

    @Override
    protected VoxelShape getShape(BlockState state, BlockGetter level, BlockPos pos, CollisionContext context) {
        Axis axis = state.getValue(AXIS);
        Axis connection = state.getValue(CONNECTION);

        double[] min = new double[3];
        double[] max = new double[3];

        span(min, max, connection, 0, 16); // the run
        span(min, max, axis, 5, 11);       // generous around the 3px-thick strip
        span(min, max, thirdAxis(axis, connection), 5, 11); // around the 4px-tall strip

        return box(min[0], min[1], min[2], max[0], max[1], max[2]);
    }

    private static void span(double[] min, double[] max, Axis axis, double minVal, double maxVal) {
        int i = axis.ordinal();
        min[i] = minVal;
        max[i] = maxVal;
    }

    private static Axis thirdAxis(Axis axis, Axis connection) {
        for (Axis candidate : Axis.values())
            if (candidate != axis && candidate != connection)
                return candidate;
        return axis;
    }

    // ------------------------------------------------------------------ mirroring

    @Override
    public BlockState rotate(BlockState state, Rotation rot) {
        Direction rotated = rot.rotate(
                Direction.fromAxisAndDirection(state.getValue(CONNECTION), AxisDirection.POSITIVE));
        BlockState result = state
                .setValue(AXIS, rot.rotate(Direction.fromAxisAndDirection(state.getValue(AXIS),
                                AxisDirection.POSITIVE))
                        .getAxis())
                .setValue(CONNECTION, rotated.getAxis());
        if (rotated.getAxisDirection() == AxisDirection.NEGATIVE)
            return reversePart(result);
        return result;
    }

    @Override
    public BlockState mirror(BlockState state, Mirror mirror) {
        // Mirrors flip directions but never swap axes, so only the connection
        // direction can reverse — start and end caps trade places.
        Direction mirrored = mirror.mirror(
                Direction.fromAxisAndDirection(state.getValue(CONNECTION), AxisDirection.POSITIVE));
        BlockState result = state.setValue(CONNECTION, mirrored.getAxis());
        if (mirrored.getAxisDirection() == AxisDirection.NEGATIVE)
            return reversePart(result);
        return result;
    }

    private static BlockState reversePart(BlockState state) {
        return switch (state.getValue(PART)) {
            case START -> state.setValue(PART, Part.END);
            case END -> state.setValue(PART, Part.START);
            default -> state;
        };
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