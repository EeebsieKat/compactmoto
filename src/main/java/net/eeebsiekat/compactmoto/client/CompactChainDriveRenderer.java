package net.eeebsiekat.compactmoto.client;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import com.simibubi.create.foundation.blockEntity.renderer.SafeBlockEntityRenderer;
import dev.engine_room.flywheel.api.visualization.VisualizationManager;
import net.createmod.catnip.animation.AnimationTickHolder;
import net.createmod.catnip.render.CachedBuffers;
import net.createmod.catnip.render.SuperByteBuffer;
import net.eeebsiekat.compactmoto.CompactChainDriveBlock;
import net.eeebsiekat.compactmoto.CompactChainDriveBlockEntity;
import net.eeebsiekat.compactmoto.CompactChainDriveHelpers;
import net.eeebsiekat.compactmoto.CompactChainDriveHelpers.ChainConnection;
import net.eeebsiekat.compactmoto.CompactChainDriveHelpers.ChainDirection;
import net.eeebsiekat.compactmoto.CompactChainDriveHelpers.ConnectionType;
import dev.engine_room.flywheel.lib.model.baked.PartialModel;
import dev.engine_room.flywheel.lib.transform.PoseTransformStack;
import dev.engine_room.flywheel.lib.transform.TransformStack;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.client.renderer.blockentity.BlockEntityRendererProvider;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.world.level.block.state.BlockState;
import org.joml.Quaternionf;

import static com.simibubi.create.content.kinetics.base.KineticBlockEntityRenderer.getAngleForBe;
import static com.simibubi.create.content.kinetics.base.KineticBlockEntityRenderer.kineticRotationTransform;

/**
 * Vanilla fallback renderer for the compact chain drive, ported from
 * CreateTransmission's TransmissionChainRenderer: draws the chain loop with
 * a scrolling link texture plus the spinning shaft stubs when Flywheel
 * instancing is unavailable.
 */
public class CompactChainDriveRenderer extends SafeBlockEntityRenderer<CompactChainDriveBlockEntity> {

    public CompactChainDriveRenderer(BlockEntityRendererProvider.Context context) {}

    @Override
    protected void renderSafe(CompactChainDriveBlockEntity be, float partialTicks, PoseStack ms,
                              MultiBufferSource buffer, int light, int overlay) {
        BlockState blockState = be.getBlockState();

        if (VisualizationManager.supportsVisualization(be.getLevel()))
            return;

        renderChain(be, ms, buffer, light, blockState);

        ChainConnection connection = new ChainConnection(
                blockState.getValue(CompactChainDriveBlock.CONNECTION_SIDE),
                blockState.getValue(CompactChainDriveBlock.CONNECTION_TYPE));
        Direction facing = blockState.getValue(CompactChainDriveBlock.FACING);

        if (connection.type() == ConnectionType.SPROCKET)
            renderShaft(be, ms, buffer, light, blockState,
                    ChainDirection.of(facing).getDirectionFromSide(connection.side()));

        renderShaft(be, ms, buffer, light, blockState, facing);
    }

    private void renderShaft(CompactChainDriveBlockEntity be, PoseStack ms, MultiBufferSource buffer,
                             int light, BlockState blockState, Direction facing) {
        VertexConsumer vb = buffer.getBuffer(RenderType.solid());

        BlockPos pos = be.getBlockPos();
        Direction.Axis axis = facing.getAxis();
        SuperByteBuffer superByteBuffer = kineticRotationTransform(
                CachedBuffers.partial(CompactMotoModels.CHAIN_SHAFT, blockState),
                be, axis, getAngleForBe(be, pos, axis), light);

        PoseStack ps = new PoseStack();
        PoseTransformStack msrShaft = TransformStack.of(ps);
        msrShaft.rotateCentered(CompactChainDriveHelpers.getBlockRotation(facing.getOpposite()));
        superByteBuffer.light(light).transform(ps).renderInto(ms, vb);
    }

    private void renderChain(CompactChainDriveBlockEntity be, PoseStack ms, MultiBufferSource buffer,
                             int light, BlockState blockState) {
        float renderTick = AnimationTickHolder.getRenderTime(be.getLevel());
        VertexConsumer vb = buffer.getBuffer(RenderType.solid());

        ChainConnection connection = new ChainConnection(
                blockState.getValue(CompactChainDriveBlock.CONNECTION_SIDE),
                blockState.getValue(CompactChainDriveBlock.CONNECTION_TYPE));
        Direction facing = blockState.getValue(CompactChainDriveBlock.FACING);

        // Prepare model.
        PartialModel chainPartial = getChainModel(connection.type());
        SuperByteBuffer chainBuffer = CachedBuffers.partial(chainPartial, blockState);
        chainBuffer.light(light);

        // Texture scroll.
        float speed = getChainRotationalSpeed(facing, be);
        if (speed != 0) {
            float scrollMult = 0.5f;
            float spriteSize = CompactMotoSpriteShifts.CHAIN.getTarget().getV1()
                    - CompactMotoSpriteShifts.CHAIN.getTarget().getV0();
            double scroll = speed * renderTick / (31.5 * 16);
            scroll = scroll - Math.floor(scroll);
            scroll = scroll * spriteSize * scrollMult;

            chainBuffer.shiftUVScrolling(CompactMotoSpriteShifts.CHAIN, (float) scroll);
        }

        // Rotate the model.
        PoseStack localTransforms = new PoseStack();
        PoseTransformStack msr = TransformStack.of(localTransforms);
        Quaternionf rotation = CompactChainDriveHelpers.getRotation(be);
        msr.rotateCentered(rotation);

        chainBuffer.transform(localTransforms)
                .renderInto(ms, vb);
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
     * Retrieves the correct rotation speed of the chain for the facing direction.
     */
    private static float getChainRotationalSpeed(Direction direction, CompactChainDriveBlockEntity be) {
        return direction.getAxisDirection().getStep() * -be.getSpeed() * 0.415f;
    }
}
