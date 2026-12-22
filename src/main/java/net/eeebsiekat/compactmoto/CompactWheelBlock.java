package net.eeebsiekat.compactmoto;

import com.simibubi.create.content.kinetics.base.RotatedPillarKineticBlock;
import com.simibubi.create.foundation.block.IBE;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.level.LevelReader;
import net.minecraft.world.level.block.RenderShape;
import net.minecraft.world.level.block.entity.BlockEntityType;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.shapes.CollisionContext;
import net.minecraft.world.phys.shapes.Shapes;
import net.minecraft.world.phys.shapes.VoxelShape;

import java.util.EnumMap;
import java.util.Map;


public class CompactWheelBlock extends RotatedPillarKineticBlock implements IBE<CompactWheelBlockEntity> {

    /** Tire thickness along the axle, in pixels (6/16 blocks). */
    public static final float THICKNESS_PX = 6f;

    private static final Map<WheelSize, Map<Direction.Axis, VoxelShape>> SHAPES = new EnumMap<>(WheelSize.class);

    static {
        for (WheelSize size : WheelSize.values()) {
            float r = size.pixelRadius();
            float halfT = THICKNESS_PX / 2f;
            float min = 8 - r, max = 8 + r, minT = 8 - halfT, maxT = 8 + halfT;
            Map<Direction.Axis, VoxelShape> byAxis = new EnumMap<>(Direction.Axis.class);
            byAxis.put(Direction.Axis.Y, box(min, minT, min, max, maxT, max));
            byAxis.put(Direction.Axis.X, box(minT, min, min, maxT, max, max));
            byAxis.put(Direction.Axis.Z, box(min, min, minT, max, max, maxT));
            SHAPES.put(size, byAxis);
        }
    }

    private final WheelSize size;

    public CompactWheelBlock(Properties properties, WheelSize size) {
        super(properties);
        this.size = size;
    }

    public WheelSize getWheelSize() {
        return size;
    }

    @Override
    protected VoxelShape getShape(BlockState state, BlockGetter level, BlockPos pos, CollisionContext context) {
        return SHAPES.get(size).get(state.getValue(AXIS));
    }

    @Override
    protected RenderShape getRenderShape(BlockState state) {
        // The wheel model is rendered (and animated) by the block entity renderer
        return RenderShape.ENTITYBLOCK_ANIMATED;
    }

    /** Lets links and levers attach, without changing what the wheel collides with. */
    @Override
    protected VoxelShape getBlockSupportShape(BlockState state, BlockGetter level, BlockPos pos) {
        return Shapes.block();
    }

    @Override
    public Direction.Axis getRotationAxis(BlockState state) {
        return state.getValue(AXIS);
    }

    /** Accepts rotation from either side along the axis — a shaft can be plugged into both faces. */
    @Override
    public boolean hasShaftTowards(LevelReader world, BlockPos pos, BlockState state, Direction face) {
        return face.getAxis() == getRotationAxis(state);
    }

    @Override
    public boolean hideStressImpact() {
        return true;
    }

    @Override
    public float getParticleTargetRadius() {
        return 2f;
    }

    @Override
    public float getParticleInitialRadius() {
        return 1.75f;
    }

    @Override
    public Class<CompactWheelBlockEntity> getBlockEntityClass() {
        return CompactWheelBlockEntity.class;
    }

    @Override
    public BlockEntityType<? extends CompactWheelBlockEntity> getBlockEntityType() {
        return CompactMoto.COMPACT_WHEEL_BE.get();
    }
}