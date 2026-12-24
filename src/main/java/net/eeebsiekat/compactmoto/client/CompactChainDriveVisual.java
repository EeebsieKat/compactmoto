package net.eeebsiekat.compactmoto.client;

import java.util.EnumMap;
import java.util.Map;
import java.util.function.Consumer;

import com.simibubi.create.content.kinetics.KineticDebugger;
import com.simibubi.create.content.kinetics.base.KineticBlockEntityVisual;
import com.simibubi.create.content.kinetics.base.RotatingInstance;
import com.simibubi.create.content.kinetics.belt.BeltVisual;
import com.simibubi.create.content.processing.burner.ScrollInstance;
import com.simibubi.create.foundation.render.AllInstanceTypes;
import dev.engine_room.flywheel.api.instance.Instance;
import dev.engine_room.flywheel.api.instance.Instancer;
import dev.engine_room.flywheel.api.model.Model;
import dev.engine_room.flywheel.api.visualization.VisualizationContext;
import dev.engine_room.flywheel.lib.model.Models;
import dev.engine_room.flywheel.lib.model.baked.PartialModel;
import dev.engine_room.flywheel.lib.transform.TransformStack;
import net.createmod.catnip.render.SpriteShiftEntry;
import net.eeebsiekat.compactmoto.CompactChainDriveBlock;
import net.eeebsiekat.compactmoto.CompactChainDriveBlockEntity;
import net.eeebsiekat.compactmoto.CompactChainDriveHelpers;
import net.eeebsiekat.compactmoto.CompactChainDriveHelpers.ChainConnection;
import net.eeebsiekat.compactmoto.CompactChainDriveHelpers.ChainDirection;
import net.eeebsiekat.compactmoto.CompactChainDriveHelpers.ConnectionType;
import net.minecraft.core.Direction;
import net.minecraft.world.level.LightLayer;
import org.joml.Quaternionf;
import org.joml.Vector3f;

/**
 * Flywheel visual for the compact chain drive, ported from
 * CreateTransmission's TransmissionChainVisual: a scrolling chain loop (the
 * links appear to travel along the run, driven by the wheel's speed) plus
 * spinning shaft stubs on the faces the chain couples through.
 */
public class CompactChainDriveVisual extends KineticBlockEntityVisual<CompactChainDriveBlockEntity> {

    protected final EnumMap<Direction, RotatingInstance> shaftInstances = new EnumMap<>(Direction.class);
    protected ScrollInstance chainInstance;

    public CompactChainDriveVisual(VisualizationContext context, CompactChainDriveBlockEntity blockEntity,
                                   float partialTick) {
        super(context, blockEntity, partialTick);

        ChainDirection facing = ChainDirection.of(blockState.getValue(CompactChainDriveBlock.FACING));
        ChainConnection connection = new ChainConnection(
                blockState.getValue(CompactChainDriveBlock.CONNECTION_SIDE),
                blockState.getValue(CompactChainDriveBlock.CONNECTION_TYPE));

        // Shaft toward the mounting face.
        shaftInstances.put(facing.direction, setupShaftData(facing.direction));

        // Chain instance.
        Instancer<ScrollInstance> chainKey = instancerProvider()
                .instancer(AllInstanceTypes.SCROLLING, Models.partial(getChainModel(connection.type())));
        chainInstance = setupChainData(chainKey.createInstance());

        // Shaft toward the connected sprocket.
        if (connection.type() == ConnectionType.SPROCKET) {
            Direction direction = facing.getDirectionFromSide(connection.side());
            RotatingInstance key = setupShaftData(direction);
            shaftInstances.put(direction, key);
        }

        // Update with other data.
        update(0);
    }

    @Override
    public void update(float partialTick) {
        Direction facing = blockState.getValue(CompactChainDriveBlock.FACING);

        // Update shafts.
        for (Map.Entry<Direction, RotatingInstance> key : shaftInstances.entrySet()) {
            Direction direction = key.getKey();
            Direction.Axis axis = direction.getAxis();

            key.getValue().setRotationAxis(axis)
                    .setRotationOffset(rotationOffset(blockState, axis, blockEntity.getBlockPos()))
                    .setRotationalSpeed(blockEntity.getSpeed() * RotatingInstance.SPEED_MULTIPLIER);

            if (KineticDebugger.isActive())
                key.getValue().setColor(blockEntity);

            key.getValue().setChanged();
        }

        // Update chain: the links scroll along the run with the wheel's speed.
        chainInstance.setSpriteShift(CompactMotoSpriteShifts.CHAIN, 1f, 0.5f)
                .speed(0, getChainRotationalSpeed(facing) * BeltVisual.MAGIC_SCROLL_MULTIPLIER)
                .colorRgb(RotatingInstance.colorFromBE(blockEntity))
                .setChanged();
    }

    @Override
    public void updateLight(float partialTick) {
        shaftInstances.forEach((direction, rotatingData) -> relight(pos, rotatingData));

        if (chainInstance != null)
            relight(pos, chainInstance);
    }

    @Override
    public void collectCrumblingInstances(Consumer<Instance> consumer) {
        consumer.accept(chainInstance);
        shaftInstances.forEach((direction, rotatingInstance) -> consumer.accept(rotatingInstance));
    }

    @Override
    protected void _delete() {
        chainInstance.delete();
        shaftInstances.values().forEach(RotatingInstance::delete);
        shaftInstances.clear();
    }

    /**
     * Gets the correct chain model based on the connection type, like CT.
     */
    private PartialModel getChainModel(ConnectionType connectionType) {
        if (connectionType == ConnectionType.NONE)
            return CompactMotoModels.CHAIN;

        return connectionType == ConnectionType.CHAIN
                ? CompactMotoModels.CHAIN_CONNECTED : CompactMotoModels.CHAIN_BELT;
    }

    /**
     * Sets the starting data for a shaft model instance facing the given direction.
     */
    private RotatingInstance setupShaftData(Direction direction) {
        int blockLight = level.getBrightness(LightLayer.BLOCK, pos);
        int skyLight = level.getBrightness(LightLayer.SKY, pos);

        Instancer<RotatingInstance> shaft = instancerProvider()
                .instancer(AllInstanceTypes.ROTATING, getShaftModel(direction));

        Vector3f location = new Vector3f(getVisualPosition().getX(),
                getVisualPosition().getY(), getVisualPosition().getZ());

        RotatingInstance instance = shaft.createInstance();
        instance.setRotationAxis(direction.getAxis())
                .setPosition(location)
                .light(blockLight, skyLight);

        return instance;
    }

    private Model getShaftModel(Direction direction) {
        return Models.partial(CompactMotoModels.CHAIN_SHAFT, direction, (axis, modelTransform) -> {
            var msr = TransformStack.of(modelTransform);
            msr.center();
            msr.rotateToFace(direction.getOpposite());
            msr.uncenter();
        });
    }

    /**
     * Sets the starting data for the chain model instance: rotated onto its
     * face and, when connected, toward the connected side.
     */
    private ScrollInstance setupChainData(ScrollInstance instance) {
        Direction facing = blockState.getValue(CompactChainDriveBlock.FACING);
        Quaternionf rotation = CompactChainDriveHelpers.getBlockRotation(facing);

        if (blockEntity.isConnected()) {
            CompactChainDriveHelpers.ChainSide side =
                    blockState.getValue(CompactChainDriveBlock.CONNECTION_SIDE);
            Quaternionf connectionRotation =
                    new Quaternionf().fromAxisAngleRad(facing.getOpposite().step(), (float) side.getRotationAngle());
            rotation = connectionRotation.mul(rotation);
        }

        instance.setSpriteShift(CompactMotoSpriteShifts.CHAIN, 1f, 0.5f)
                .position(getVisualPosition())
                .rotation(rotation)
                .speed(0, getChainRotationalSpeed(facing))
                .offset(0f, 0f)
                .colorRgb(RotatingInstance.colorFromBE(blockEntity))
                .setChanged();

        return instance;
    }

    /**
     * Retrieves the correct rotation speed of the chain for the facing direction.
     */
    private float getChainRotationalSpeed(Direction direction) {
        return direction.getAxisDirection().getStep() * -blockEntity.getSpeed() * 0.415f;
    }
}
