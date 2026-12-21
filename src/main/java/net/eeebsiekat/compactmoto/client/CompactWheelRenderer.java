package net.eeebsiekat.compactmoto.client;

import com.mojang.blaze3d.vertex.PoseStack;
import com.simibubi.create.content.kinetics.base.KineticBlockEntityRenderer;

import dev.engine_room.flywheel.api.visualization.VisualizationManager;
import net.createmod.catnip.render.CachedBuffers;
import net.createmod.catnip.render.SuperByteBuffer;
import net.eeebsiekat.compactmoto.CompactWheelBlock;
import net.eeebsiekat.compactmoto.CompactWheelBlockEntity;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.client.renderer.blockentity.BlockEntityRendererProvider;
import net.minecraft.core.Direction.Axis;
import net.minecraft.world.level.block.state.BlockState;

/**
 * Renders the compact wheel: the axis-oriented disc model from the blockstate, spun by
 * the wheel's tracked angle and turned by its steering yaw. A Create shaft hub is drawn
 * by the vanilla kinetic renderer path when flywheel isn't handling visuals.
 */
public class CompactWheelRenderer extends KineticBlockEntityRenderer<CompactWheelBlockEntity> {

    public CompactWheelRenderer(BlockEntityRendererProvider.Context context) {
        super(context);
    }

    @Override
    protected void renderSafe(CompactWheelBlockEntity be, float partialTicks, PoseStack ms, MultiBufferSource buffer,
                              int light, int overlay) {
        // Shaft hub (fallback only; with flywheel the visual handles it)
        if (!VisualizationManager.supportsVisualization(be.getLevel()))
            super.renderSafe(be, partialTicks, ms, buffer, light, overlay);

        BlockState state = be.getBlockState();
        float spin = be.getLerpedAngle(partialTicks);
        float yaw = (float) be.getLerpedYaw(partialTicks); // radians

        // The blockstate model is already oriented along the wheel's axis
        SuperByteBuffer wheel = CachedBuffers.block(state);
        // Spin around the wheel's own axle, then turn the spun wheel with the steering yaw
        // (both transforms take radians)
        kineticRotationTransform(wheel, be, state.getValue(CompactWheelBlock.AXIS), spin, light);
        if (yaw != 0)
            wheel.rotateCentered(yaw, Axis.Y);
        wheel.renderInto(ms, buffer.getBuffer(RenderType.solid()));
    }

    @Override
    protected BlockState getRenderedBlockState(CompactWheelBlockEntity be) {
        return shaft(getRotationAxisOf(be));
    }
}