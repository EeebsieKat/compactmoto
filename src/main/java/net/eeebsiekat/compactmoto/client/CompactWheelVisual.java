package net.eeebsiekat.compactmoto.client;

import java.util.function.Consumer;

import com.simibubi.create.AllPartialModels;
import com.simibubi.create.content.kinetics.base.KineticBlockEntityVisual;
import com.simibubi.create.content.kinetics.base.RotatingInstance;
import com.simibubi.create.foundation.render.AllInstanceTypes;

import dev.engine_room.flywheel.api.instance.Instance;
import dev.engine_room.flywheel.api.visualization.VisualizationContext;
import dev.engine_room.flywheel.lib.instance.FlatLit;
import dev.engine_room.flywheel.lib.model.Models;
import dev.engine_room.flywheel.lib.visual.SimpleTickableVisual;
import net.eeebsiekat.compactmoto.CompactWheelBlock;
import net.eeebsiekat.compactmoto.CompactWheelBlockEntity;
import net.minecraft.core.Direction;

/**
 * Flywheel visual for the compact wheel: a spinning Create shaft as the wheel's hub.
 * The tire disc itself is rendered by the block entity renderer (which is always active),
 * so only the hub needs an instanced counterpart here.
 */
public class CompactWheelVisual extends KineticBlockEntityVisual<CompactWheelBlockEntity>
        implements SimpleTickableVisual {

    protected RotatingInstance shaft;

    public CompactWheelVisual(VisualizationContext context, CompactWheelBlockEntity blockEntity, float partialTick) {
        super(context, blockEntity, partialTick);

        shaft = instancerProvider()
                .instancer(AllInstanceTypes.ROTATING, Models.partial(AllPartialModels.SHAFT))
                .createInstance();
        shaft.rotateToFace(Direction.UP, blockState.getValue(CompactWheelBlock.AXIS))
                .setup(blockEntity, blockState.getValue(CompactWheelBlock.AXIS), blockEntity.getSpeed())
                .setPosition(getVisualPosition())
                .setChanged();
        shaft.setup(blockEntity, blockState.getValue(CompactWheelBlock.AXIS), blockEntity.getSpeed())
                .setPosition(getVisualPosition())
                .setChanged();
    }

    @Override
    public void update(float pt) {
        shaft.setup(blockEntity, blockState.getValue(CompactWheelBlock.AXIS), blockEntity.getSpeed())
                .setChanged();
    }

    @Override
    public void tick(Context context) {
        applyOverstressEffect(blockEntity, shaft);
    }

    @Override
    public void updateLight(float partialTick) {
        relight(new FlatLit[] { shaft });
    }

    @Override
    protected void _delete() {
        shaft.delete();
    }

    @Override
    public void collectCrumblingInstances(Consumer<Instance> consumer) {
        consumer.accept(shaft);
    }
}