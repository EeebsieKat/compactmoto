package net.eeebsiekat.compactmoto.client;

import java.util.function.Consumer;

import com.simibubi.create.AllPartialModels;
import com.simibubi.create.content.kinetics.base.KineticBlockEntityVisual;
import com.simibubi.create.content.kinetics.base.RotatingInstance;
import com.simibubi.create.foundation.render.AllInstanceTypes;

import dev.engine_room.flywheel.api.instance.Instance;
import dev.engine_room.flywheel.api.visualization.VisualizationContext;
import dev.engine_room.flywheel.lib.instance.AbstractInstance;
import dev.engine_room.flywheel.lib.instance.FlatLit;
import dev.engine_room.flywheel.lib.model.Models;
import dev.engine_room.flywheel.lib.visual.SimpleTickableVisual;
import net.eeebsiekat.compactmoto.CompactEngineBlock;
import net.eeebsiekat.compactmoto.CompactEngineBlockEntity;
import net.minecraft.core.Direction;

public class CompactEngineVisual extends KineticBlockEntityVisual<CompactEngineBlockEntity>
        implements SimpleTickableVisual {

    protected RotatingInstance frontShaft;
    protected RotatingInstance sideShaft;

    public CompactEngineVisual(VisualizationContext context, CompactEngineBlockEntity blockEntity, float partialTick) {
        super(context, blockEntity, partialTick);

        Direction facing = blockState.getValue(CompactEngineBlock.FACING);
        Direction side = sideShaftDirection(facing);

        // Crank stub poking out the facing face
        frontShaft = instancerProvider()
                .instancer(AllInstanceTypes.ROTATING, Models.partial(AllPartialModels.SHAFT_HALF))
                .createInstance();
        frontShaft.setup(blockEntity)
                .setPosition(getVisualPosition())
                .rotateToFace(Direction.SOUTH, facing)
                .setChanged();

        // Full through-shaft across the two side faces
        sideShaft = instancerProvider()
                .instancer(AllInstanceTypes.ROTATING, Models.partial(AllPartialModels.SHAFT))
                .createInstance();
        sideShaft.setup(blockEntity, side.getAxis(), blockEntity.getSpeed())
                .setPosition(getVisualPosition())
                .rotateToFace(Direction.UP, side)
                .setChanged();
    }

    /** The axis your hasShaftTowards sides live on: perpendicular in the horizontal plane (X for vertical facings). */
    public static Direction sideShaftDirection(Direction facing) {
        return facing.getAxis().isHorizontal() ? facing.getClockWise() : Direction.EAST;
    }

    @Override
    public void update(float pt) {
        Direction side = sideShaftDirection(blockState.getValue(CompactEngineBlock.FACING));
        frontShaft.setup(blockEntity)
                .setChanged();
        sideShaft.setup(blockEntity, side.getAxis(), blockEntity.getSpeed())
                .setChanged();
    }

    @Override
    public void tick(Context context) {
        applyOverstressEffect(blockEntity, frontShaft);
        applyOverstressEffect(blockEntity, sideShaft);
    }

    @Override
    public void updateLight(float partialTick) {
        relight(new FlatLit[] { frontShaft, sideShaft });
    }

    @Override
    protected void _delete() {
        frontShaft.delete();
        sideShaft.delete();
    }

    @Override
    public void collectCrumblingInstances(Consumer<Instance> consumer) {
        consumer.accept(frontShaft);
        consumer.accept(sideShaft);
    }
}