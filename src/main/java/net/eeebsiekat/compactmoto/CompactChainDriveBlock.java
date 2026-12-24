package net.eeebsiekat.compactmoto;

import com.simibubi.create.content.kinetics.base.IRotate;
import com.simibubi.create.content.kinetics.base.KineticBlock;
import com.simibubi.create.content.kinetics.base.KineticBlockEntity;
import com.simibubi.create.foundation.block.IBE;
import net.createmod.catnip.data.Iterate;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.Direction.Axis;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.item.context.BlockPlaceContext;
import net.minecraft.world.item.context.UseOnContext;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.LevelAccessor;
import net.minecraft.world.level.LevelReader;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Mirror;
import net.minecraft.world.level.block.Rotation;
import net.minecraft.world.level.block.entity.BlockEntityType;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.StateDefinition;
import net.minecraft.world.level.block.state.properties.DirectionProperty;
import net.minecraft.world.level.block.state.properties.EnumProperty;
import net.minecraft.world.phys.shapes.CollisionContext;
import net.minecraft.world.phys.shapes.VoxelShape;

import net.eeebsiekat.compactmoto.CompactChainDriveHelpers.ChainConnection;
import net.eeebsiekat.compactmoto.CompactChainDriveHelpers.ChainDirection;
import net.eeebsiekat.compactmoto.CompactChainDriveHelpers.ChainSide;
import net.eeebsiekat.compactmoto.CompactChainDriveHelpers.ConnectionType;

/**
 * A slim bike chain, reworked to work and look like CreateTransmission's
 * transmission chain: a closed chain loop mounted on one face of the block
 * ({@code FACING}), whose plane additionally turns toward
 * {@code CONNECTION_SIDE} when the chain is connected.
 *
 * <p>Like CT's transmission chain there is exactly one chain loop per block,
 * chains join into longer runs with a matching neighbour, a wrench cycles
 * the connection side, and everything a neighbour needs to know is in the
 * blockstate. On top of that, compact moto's sprocket rule is kept: a chain
 * drives any neighbouring block that spins around a parallel axis — a
 * compact wheel at the end of the row, the engine's output shaft, a belt
 * pulley — exactly like a motorcycle chain driving its wheel.
 *
 * <p>Coupling rules:
 * <ul>
 * <li>chain to chain: a perpendicular neighbour of the same family (same
 * rotation axis) whose connection points back at us, 1:1 speed, same
 * direction, like a real chain loop — see
 * {@link #chainConnected(LevelReader, BlockPos, BlockState, Direction)};</li>
 * <li>chain to sprocket: anything else that spins around an axis parallel to
 * this chain's axle couples 1:1 on any shared face. The perpendicular half
 * of this rule lives in the block entity's {@code propagateRotationTo}, the
 * receiving half in {@link #hasShaftTowards(LevelReader, BlockPos, BlockState, Direction)}.</li>
 * </ul>
 */
public class CompactChainDriveBlock extends KineticBlock implements IBE<CompactChainDriveBlockEntity> {

    /** The face of the block the chain loop is mounted on; the rotation axle is parallel to this face. */
    public static final DirectionProperty FACING = DirectionProperty.create("facing");

    /**
     * Which perpendicular direction the run continues toward. Like CT, the
     * side is kept even when the connection is lost, so the loop keeps its
     * orientation until re-placed or wrenched.
     */
    public static final EnumProperty<ChainSide> CONNECTION_SIDE =
            EnumProperty.create("connection_side", ChainSide.class);

    /** Whether the {@code CONNECTION_SIDE} neighbour is another chain (run) or a sprocket. */
    public static final EnumProperty<ConnectionType> CONNECTION_TYPE =
            EnumProperty.create("connection_type", ConnectionType.class);

    public CompactChainDriveBlock(Properties properties) {
        super(properties);
        registerDefaultState(defaultBlockState()
                .setValue(FACING, Direction.NORTH)
                .setValue(CONNECTION_SIDE, ChainSide.RIGHT)
                .setValue(CONNECTION_TYPE, ConnectionType.NONE));
    }

    // ------------------------------------------------------------------ state definition

    @Override
    protected void createBlockStateDefinition(StateDefinition.Builder<Block, BlockState> builder) {
        super.createBlockStateDefinition(builder.add(FACING, CONNECTION_SIDE, CONNECTION_TYPE));
    }

    // ------------------------------------------------------------------ placement

    @Override
    public BlockState getStateForPlacement(BlockPlaceContext context) {
        if (context.getPlayer() == null)
            return defaultBlockState();

        // Face the clicked block, like CT.
        Direction facing = context.getClickedFace().getOpposite();
        BlockState state = defaultBlockState().setValue(FACING, facing);

        // Snap to the rotation axis of whatever we are placed against: clicking a
        // wheel's rim or the side of another chain drive lines the new chain up
        // with the sprockets automatically. Sneaking skips the snap.
        Axis preferred = preferredAxis(context);
        if (preferred != null && preferred != facing.getAxis()) {
            Direction chosen = pickFacingOnAxis(preferred, context.getNearestLookingDirection());
            if (chosen != null)
                state = state.setValue(FACING, chosen);
        }

        // Find a first connection, like CT's updateState on placement.
        ChainConnection first = findFirstConnection(context.getLevel(), context.getClickedPos(),
                state, ChainSide.values());
        if (first.side() != null)
            state = state.setValue(CONNECTION_SIDE, first.side())
                    .setValue(CONNECTION_TYPE, first.type());

        return state;
    }

    /**
     * The rotation axis the new chain should adopt: the axis of the block we
     * clicked, or the common axis of the rotating neighbours around the
     * placement pos. Null when nothing suggests an axis (or sneaking).
     */
    private static Axis preferredAxis(BlockPlaceContext context) {
        if (context.getPlayer() != null && context.getPlayer().isShiftKeyDown())
            return null;

        Level level = context.getLevel();
        BlockPos pos = context.getClickedPos();

        Axis clicked = rotationAxisOf(level.getBlockState(
                pos.relative(context.getClickedFace().getOpposite())));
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
                return null;
        }
        return candidate;
    }

    private static Axis rotationAxisOf(BlockState state) {
        return state.getBlock() instanceof IRotate def ? def.getRotationAxis(state) : null;
    }

    /**
     * The FACING (mounting face) whose axis matches the preferred rotation
     * axis. Any face on that axis works; prefer the half that faces away
     * from where the player is looking so the loop is visible to them.
     */
    private static Direction pickFacingOnAxis(Axis preferred, Direction look) {
        for (Direction face : Iterate.directions) {
            if (face.getAxis() == preferred && face.getAxisDirection() != look.getAxisDirection())
                return face;
        }
        for (Direction face : Iterate.directions) {
            if (face.getAxis() == preferred)
                return face;
        }
        return null;
    }

    // ------------------------------------------------------------------ neighbour updates

    @Override
    protected BlockState updateShape(BlockState state, Direction face, BlockState neighbour,
                                     LevelAccessor level, BlockPos pos, BlockPos neighbourPos) {
        return refreshConnections(state, level, pos);
    }

    /**
     * updateShape is not reliably called on existing blocks when a neighbour is
     * <i>broken</i>, so re-derive the connection here too. CONNECTION_* only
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

    // ------------------------------------------------------------------ connection logic (CT-style)

    /**
     * Re-derive CONNECTION_TYPE from the neighbours, CT style. A connected
     * chain keeps its side and only re-checks the type; an unconnected chain
     * tries to find a new connection like CT's updateState.
     */
    public static BlockState refreshConnections(BlockState state, LevelReader level, BlockPos pos) {
        if (isConnected(state)) {
            ConnectionType type = queryWorldForConnection(level, pos, state, state.getValue(CONNECTION_SIDE));
            return state.setValue(CONNECTION_TYPE, type);
        }

        ChainConnection first = findFirstConnection(level, pos, state, ChainSide.values());
        if (first.side() != null)
            return state.setValue(CONNECTION_SIDE, first.side())
                    .setValue(CONNECTION_TYPE, first.type());
        return state.setValue(CONNECTION_TYPE, ConnectionType.NONE);
    }

    /**
     * True when the chain run continues toward {@code face}: the neighbour is
     * another chain drive facing the same way, whose own connection points
     * back at us. Used for the visuals and for the real coupling in the
     * block entity, so the two can never disagree.
     */
    public static boolean chainConnected(LevelReader level, BlockPos pos, BlockState state, Direction face) {
        if (face.getAxis() == state.getValue(FACING).getAxis())
            return false;
        BlockState neighbour = level.getBlockState(pos.relative(face));
        if (!isChainFamily(neighbour, state))
            return false;
        ChainSide side = ChainDirection.of(state.getValue(FACING)).getSideFromDirection(face);
        return neighbour.getValue(FACING) == state.getValue(FACING)
                && neighbour.getValue(CONNECTION_TYPE) == ConnectionType.CHAIN
                && neighbour.getValue(CONNECTION_SIDE) == ChainSide.opposite(side);
    }

    /**
     * A same-family chain neighbour: a chain drive whose FACING shares our
     * rotation axis — the two loops sit end to end and form one straight run.
     */
    public static boolean isChainFamily(BlockState state, BlockState like) {
        return state.getBlock() instanceof CompactChainDriveBlock
                && state.getValue(FACING).getAxis() == like.getValue(FACING).getAxis();
    }

    /**
     * Finds the connection type by querying the world for the block on the
     * given side, mirroring CT's queryWorldForConnection but with compact
     * moto's sprocket rule: any IRotate neighbour spinning around a parallel
     * axis counts (a wheel, the engine output, a belt pulley), not just belts.
     */
    public static ConnectionType queryWorldForConnection(LevelReader level, BlockPos pos,
                                                         BlockState state, ChainSide side) {
        Direction face = ChainDirection.of(state.getValue(FACING)).getDirectionFromSide(side);
        BlockState neighbour = level.getBlockState(pos.relative(face));

        if (neighbour.getBlock() instanceof CompactChainDriveBlock) {
            // Like CT: a chain neighbour is a valid connection when it faces
            // the same way and either points back at us (the run already
            // exists) or is itself unconnected (both are fresh, the pair can
            // form a run).
            boolean sameFacing = neighbour.getValue(FACING) == state.getValue(FACING);
            ChainSide neighbourSide = neighbour.getValue(CONNECTION_SIDE);
            boolean pointsBack = neighbour.getValue(CONNECTION_TYPE) == ConnectionType.CHAIN
                    && neighbourSide == ChainSide.opposite(side);
            // Like CT: an unconnected same-facing chain is always available;
            // the pair settles into a mutual connection via neighbour updates.
            boolean neighbourAvailable = neighbour.getValue(CONNECTION_TYPE) == ConnectionType.NONE;
            if (sameFacing && (pointsBack || neighbourAvailable))
                return ConnectionType.CHAIN;
            return ConnectionType.NONE;
        }

        if (neighbour.getBlock() instanceof IRotate def)
            return def.getRotationAxis(neighbour) == state.getValue(FACING).getAxis()
                    ? ConnectionType.SPROCKET : ConnectionType.NONE;

        return ConnectionType.NONE;
    }

    /**
     * Gets the connection type from the block state. It does not query the
     * world for neighbour blocks.
     */
    public static ConnectionType getConnection(BlockState state) {
        if (!(state.getBlock() instanceof CompactChainDriveBlock))
            return ConnectionType.NONE;
        return state.getValue(CONNECTION_TYPE);
    }

    /** True if in the given state the chain is connected to something. */
    public static boolean isConnected(BlockState state) {
        return getConnection(state) != ConnectionType.NONE;
    }

    /** True if the chain is connected from the given side (regardless of type). */
    public static boolean isSideConnected(BlockState state, ChainSide side) {
        if (!(state.getBlock() instanceof CompactChainDriveBlock))
            return false;
        return state.getValue(CONNECTION_TYPE) != ConnectionType.NONE
                && state.getValue(CONNECTION_SIDE) == side;
    }

    /**
     * Finds the first connection available to the chain by querying the world
     * for blocks from the given sides, in order.
     */
    public static ChainConnection findFirstConnection(LevelReader level, BlockPos pos,
                                                      BlockState state, ChainSide[] sides) {
        for (ChainSide side : sides) {
            ConnectionType connection = queryWorldForConnection(level, pos, state, side);
            if (connection != ConnectionType.NONE)
                return new ChainConnection(side, connection);
        }
        return new ChainConnection(null, ConnectionType.NONE);
    }

    /**
     * CT-style wrench cycling: each wrench use advances to the next
     * connection around the block; when the current connection is the only
     * one it is re-selected (the search wraps with the current side last),
     * and when nothing is available the chain keeps its orientation and
     * drops to NONE.
     */
    @Override
    public InteractionResult onWrenched(BlockState state, UseOnContext context) {
        if (context.getLevel().isClientSide)
            return InteractionResult.SUCCESS;

        Level level = context.getLevel();
        BlockPos pos = context.getClickedPos();
        ChainSide side = isConnected(state) ? state.getValue(CONNECTION_SIDE) : ChainSide.TOP;

        ChainConnection next = findFirstConnection(level, pos, state,
                ChainSide.valuesFrom(side, false));

        if (next.side() != null)
            state = state.setValue(CONNECTION_SIDE, next.side());

        state = state.setValue(CONNECTION_TYPE, next.type());

        KineticBlockEntity.switchToBlockState(level, pos, state);
        return InteractionResult.SUCCESS;
    }

    // ------------------------------------------------------------------ kinetics

    @Override
    public boolean hasShaftTowards(LevelReader world, BlockPos pos, BlockState state, Direction face) {
        // The mounting face itself is where the axle is, like CT.
        if (face == state.getValue(FACING))
            return true;

        // Perpendicular pickup: a sprocket neighbour (wheel, engine output,
        // belt pulley) spinning around a parallel axis couples here. Fellow
        // chain drives couple through the run logic (chainConnected), so
        // nothing bypasses the back-connection requirement.
        ChainSide side = ChainDirection.of(state.getValue(FACING)).getSideFromDirection(face);
        if (side == null)
            return false;
        BlockState neighbour = world.getBlockState(pos.relative(face));
        if (neighbour.getBlock() instanceof CompactChainDriveBlock)
            return chainConnected(world, pos, state, face);
        return isSideConnected(state, side)
                && neighbour.getBlock() instanceof IRotate def
                && def.getRotationAxis(neighbour) == state.getValue(FACING).getAxis();
    }

    @Override
    public Axis getRotationAxis(BlockState state) {
        return state.getValue(FACING).getAxis();
    }

    @Override
    protected boolean areStatesKineticallyEquivalent(BlockState oldState, BlockState newState) {
        boolean oldConnected = isConnected(oldState);
        boolean newConnected = isConnected(newState);
        return super.areStatesKineticallyEquivalent(oldState, newState)
                && oldConnected == newConnected
                && oldState.getValue(FACING) == newState.getValue(FACING)
                && (!newConnected || oldState.getValue(CONNECTION_SIDE) == newState.getValue(CONNECTION_SIDE));
    }

    // ------------------------------------------------------------------ shape

    @Override
    protected VoxelShape getShape(BlockState state, BlockGetter level, BlockPos pos, CollisionContext context) {
        return CompactChainDriveShapes.getShape(state);
    }

    // ------------------------------------------------------------------ mirroring

    @Override
    public BlockState rotate(BlockState state, Rotation rot) {
        Direction facing = state.getValue(FACING);

        if (rot == Rotation.NONE)
            return state;

        // Rotate the side only if the chain is facing a vertical direction.
        if (facing.getAxis().isVertical())
            return rotateSide(state, rot == Rotation.CLOCKWISE_180 ? rot : rot.getRotated(Rotation.CLOCKWISE_180));

        state = state.setValue(FACING, rot.rotate(facing));
        return state;
    }

    @Override
    public BlockState mirror(BlockState state, Mirror mirror) {
        Direction facing = state.getValue(FACING);
        state = state.setValue(FACING, mirror.mirror(facing));

        if (isConnected(state))
            state = mirrorSide(state, mirror);

        return state;
    }

    /**
     * Mirrors the side inside the state, CT style.
     */
    private BlockState mirrorSide(BlockState state, Mirror mirror) {
        Direction facing = state.getValue(FACING);
        ChainSide side = state.getValue(CONNECTION_SIDE);

        if (mirror == Mirror.NONE)
            return state;

        // If the chain is facing a horizontal direction left and right always switch side.
        if (facing.getAxis().isHorizontal()) {
            if (side == ChainSide.LEFT || side == ChainSide.RIGHT)
                return state.setValue(CONNECTION_SIDE, ChainSide.opposite(side));
            return state;
        }

        // Switch side accordingly to the mirror direction.
        if (mirror == Mirror.FRONT_BACK && (side == ChainSide.LEFT || side == ChainSide.RIGHT))
            state = state.setValue(CONNECTION_SIDE, ChainSide.opposite(side));
        else if (mirror == Mirror.LEFT_RIGHT && (side == ChainSide.TOP || side == ChainSide.BOTTOM))
            state = state.setValue(CONNECTION_SIDE, ChainSide.opposite(side));

        return state;
    }

    /**
     * Rotates the side inside the state, CT style.
     */
    private static BlockState rotateSide(BlockState state, Rotation rotation) {
        Direction facing = state.getValue(FACING);
        ChainSide side = state.getValue(CONNECTION_SIDE);

        // If the chain is facing down it needs rotating in the opposite direction.
        if (facing == Direction.DOWN && rotation != Rotation.CLOCKWISE_180)
            rotation = rotation == Rotation.CLOCKWISE_90 ? Rotation.COUNTERCLOCKWISE_90 : Rotation.CLOCKWISE_90;

        return state.setValue(CONNECTION_SIDE, ChainSide.rotate(side, rotation));
    }

    // ------------------------------------------------------------------ block entity

    @Override
    public Class<CompactChainDriveBlockEntity> getBlockEntityClass() {
        return CompactChainDriveBlockEntity.class;
    }

    @Override
    public BlockEntityType<? extends CompactChainDriveBlockEntity> getBlockEntityType() {
        return CompactMoto.COMPACT_CHAIN_DRIVE_BE.get();
    }
}
