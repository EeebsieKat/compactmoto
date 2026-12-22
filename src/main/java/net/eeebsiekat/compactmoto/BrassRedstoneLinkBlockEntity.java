package net.eeebsiekat.compactmoto;

// Brass variant of Create's Redstone Link block entity (MIT-licensed reference
// implementation "RedstoneLinkBlockEntity", Copyright The Create Team,
// https://github.com/Creators-of-Create/Create). Uses Create's LinkBehaviour for
// the wireless frequency network and adds a scroll value for output strength.

import java.util.List;

import org.apache.commons.lang3.tuple.Pair;

import com.mojang.blaze3d.vertex.PoseStack;
import com.simibubi.create.content.redstone.link.LinkBehaviour;
import com.simibubi.create.content.redstone.link.RedstoneLinkFrequencySlot;
import com.simibubi.create.foundation.blockEntity.SmartBlockEntity;
import com.simibubi.create.foundation.blockEntity.behaviour.BlockEntityBehaviour;
import com.simibubi.create.foundation.blockEntity.behaviour.ValueBoxTransform;
import com.simibubi.create.foundation.blockEntity.behaviour.scrollValue.ScrollValueBehaviour;

import dev.engine_room.flywheel.lib.transform.TransformStack;
import net.createmod.catnip.math.AngleHelper;
import net.createmod.catnip.math.VecHelper;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.Direction.Axis;
import net.minecraft.core.HolderLookup;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;
import net.minecraft.world.level.LevelAccessor;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.Vec3;

public class BrassRedstoneLinkBlockEntity extends SmartBlockEntity {

    public static final int MAX_STRENGTH = 15;

    protected LinkBehaviour link;
    protected ScrollValueBehaviour outputStrength;

    private int receivedSignal;
    private boolean receivedSignalChanged;
    private int transmittedSignal;
    private boolean transmitter;

    public BrassRedstoneLinkBlockEntity(BlockPos pos, BlockState state) {
        super(CompactMoto.BRASS_REDSTONE_LINK_BE.get(), pos, state);
    }

    @Override
    public void addBehaviours(List<BlockEntityBehaviour> behaviours) {
        outputStrength = new ScrollValueBehaviour(
                Component.translatable("create.compactmoto.brass_link.output_strength"), this,
                new StrengthValueBoxTransform());
        outputStrength.between(1, MAX_STRENGTH);
        outputStrength.value = MAX_STRENGTH;
        outputStrength.withCallback(i -> onStrengthChanged());
        behaviours.add(outputStrength);
    }

    @Override
    public void addBehavioursDeferred(List<BlockEntityBehaviour> behaviours) {
        createLink();
        behaviours.add(link);
    }

    protected void createLink() {
        Pair<ValueBoxTransform, ValueBoxTransform> slots =
                ValueBoxTransform.Dual.makeSlots(RedstoneLinkFrequencySlot::new);
        link = transmitter ? LinkBehaviour.transmitter(this, slots, this::getSignal)
                : LinkBehaviour.receiver(this, slots, this::setSignal);
    }

    private void onStrengthChanged() {
        if (level == null || level.isClientSide)
            return;
        if (transmitter) {
            // Push the new strength onto the network right away
            transmit(transmittedSignal > 0 ? outputStrength.getValue() : 0);
        } else {
            // Re-emit our output at the new strength
            receivedSignalChanged = true;
        }
    }

    public int getSignal() {
        return transmittedSignal;
    }

    public void setSignal(int power) {
        if (receivedSignal != power)
            receivedSignalChanged = true;
        receivedSignal = power;
    }

    public void transmit(int strength) {
        transmittedSignal = strength;
        if (link != null)
            link.notifySignalChange();
    }

    /** The strength configured with the scroll value (default 15). */
    public int getOutputStrength() {
        return outputStrength == null ? MAX_STRENGTH : outputStrength.getValue();
    }

    /** Redstone strength this link emits as a receiver: fixed value while active. */
    public int getEmittedSignal() {
        return getReceivedSignal() > 0 ? getOutputStrength() : 0;
    }

    @Override
    public void write(CompoundTag compound, HolderLookup.Provider registries, boolean clientPacket) {
        compound.putBoolean("Transmitter", transmitter);
        compound.putInt("Receive", getReceivedSignal());
        compound.putBoolean("ReceivedChanged", receivedSignalChanged);
        compound.putInt("Transmit", transmittedSignal);
        super.write(compound, registries, clientPacket);
    }

    @Override
    protected void read(CompoundTag compound, HolderLookup.Provider registries, boolean clientPacket) {
        transmitter = compound.getBoolean("Transmitter");
        super.read(compound, registries, clientPacket);

        receivedSignal = compound.getInt("Receive");
        receivedSignalChanged = compound.getBoolean("ReceivedChanged");
        if (level == null || level.isClientSide || !link.newPosition)
            transmittedSignal = compound.getInt("Transmit");
    }

    @Override
    public void tick() {
        super.tick();

        if (isTransmitterBlock() != transmitter) {
            transmitter = isTransmitterBlock();
            LinkBehaviour prevlink = link;
            removeBehaviour(LinkBehaviour.TYPE);
            createLink();
            link.copyItemsFrom(prevlink);
            attachBehaviourLate(link);
        }

        if (transmitter)
            return;
        if (level.isClientSide)
            return;

        BlockState blockState = getBlockState();
        if (!(blockState.getBlock() instanceof BrassRedstoneLinkBlock))
            return;

        if ((getReceivedSignal() > 0) != blockState.getValue(BrassRedstoneLinkBlock.POWERED)) {
            receivedSignalChanged = true;
            level.setBlockAndUpdate(worldPosition, blockState.cycle(BrassRedstoneLinkBlock.POWERED));
        }

        if (receivedSignalChanged) {
            updateSelfAndAttached(blockState);
        }
    }

    @Override
    public void remove() {
        super.remove();

        updateSelfAndAttached(getBlockState());
    }

    public void updateSelfAndAttached(BlockState blockState) {
        Direction attachedFace = blockState.getValue(BrassRedstoneLinkBlock.FACING)
                .getOpposite();
        BlockPos attachedPos = worldPosition.relative(attachedFace);
        level.blockUpdated(worldPosition, level.getBlockState(worldPosition)
                .getBlock());
        level.blockUpdated(attachedPos, level.getBlockState(attachedPos)
                .getBlock());
        receivedSignalChanged = false;
    }

    protected Boolean isTransmitterBlock() {
        return !getBlockState().getValue(BrassRedstoneLinkBlock.RECEIVER);
    }

    public int getReceivedSignal() {
        return receivedSignal;
    }

    /**
     * Sits on the centre of the plate, between the two frequency slots — same
     * orientation logic as RedstoneLinkFrequencySlot.
     */
    private static class StrengthValueBoxTransform extends ValueBoxTransform {

        @Override
        public Vec3 getLocalOffset(LevelAccessor level, BlockPos pos, BlockState state) {
            Direction facing = state.getValue(BrassRedstoneLinkBlock.FACING);

            if (facing.getAxis()
                    .isHorizontal()) {
                Vec3 location = VecHelper.voxelSpace(8f, 8f, 3.02f);
                return rotateHorizontally(state, location);
            }

            Vec3 location = VecHelper.voxelSpace(8f, 3.02f, 8f);
            return VecHelper.rotateCentered(location, facing == Direction.DOWN ? 180 : 0, Axis.X);
        }

        @Override
        public void rotate(LevelAccessor level, BlockPos pos, BlockState state, PoseStack ms) {
            Direction facing = state.getValue(BrassRedstoneLinkBlock.FACING);
            float yRot = facing.getAxis()
                    .isVertical() ? 0 : AngleHelper.horizontalAngle(facing) + 180;
            float xRot = facing == Direction.UP ? 90 : facing == Direction.DOWN ? 270 : 0;
            TransformStack.of(ms)
                    .rotateYDegrees(yRot)
                    .rotateXDegrees(xRot);
        }

        @Override
        public float getScale() {
            return .4f;
        }

    }

}