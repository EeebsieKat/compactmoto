package net.eeebsiekat.compactmoto.client;

import com.mojang.blaze3d.vertex.PoseStack;
import com.simibubi.create.AllPartialModels;
import com.simibubi.create.content.kinetics.base.KineticBlockEntityRenderer;

import dev.engine_room.flywheel.api.visualization.VisualizationManager;
import net.createmod.catnip.animation.AnimationTickHolder;
import net.createmod.catnip.render.CachedBuffers;
import net.createmod.catnip.render.SuperByteBuffer;
import net.eeebsiekat.compactmoto.CompactEngineBlock;
import net.eeebsiekat.compactmoto.CompactEngineBlockEntity;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.client.renderer.blockentity.BlockEntityRendererProvider;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.Direction.Axis;
import net.minecraft.world.level.block.state.BlockState;

public class CompactEngineRenderer extends KineticBlockEntityRenderer<CompactEngineBlockEntity> {

    public CompactEngineRenderer(BlockEntityRendererProvider.Context context) {
        super(context);
    }

    @Override
    protected void renderSafe(CompactEngineBlockEntity be, float partialTicks, PoseStack ms, MultiBufferSource buffer,
                              int light, int overlay) {
        if (VisualizationManager.supportsVisualization(be.getLevel()))
            return;

        BlockState state = be.getBlockState();
        Direction facing = state.getValue(CompactEngineBlock.FACING);
        Direction side = CompactEngineVisual.sideShaftDirection(facing);

        // Front crank + both side stubs; the side pair reads as one continuous shaft
        for (Direction direction : new Direction[] { facing, side, side.getOpposite() }) {
            SuperByteBuffer shaft = CachedBuffers.partialFacing(AllPartialModels.SHAFT_HALF, state, direction);
            Axis axis = direction.getAxis();
            BlockPos pos = be.getBlockPos();
            float time = AnimationTickHolder.getRenderTime(be.getLevel());
            float angle = (time * be.getSpeed() * 3f / 10) % 360;
            angle += getRotationOffsetForPosition(be, pos, axis);
            angle = angle / 180f * (float) Math.PI;
            kineticRotationTransform(shaft, be, axis, angle, light);
            shaft.renderInto(ms, buffer.getBuffer(RenderType.solid()));
        }
    }
}