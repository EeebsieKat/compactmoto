package net.eeebsiekat.compactmoto;

import com.simibubi.create.content.kinetics.base.GeneratingKineticBlockEntity;
import com.simibubi.create.foundation.utility.CreateLang;

import java.util.List;

import net.minecraft.ChatFormatting;
import net.minecraft.core.BlockPos;
import net.minecraft.core.HolderLookup;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.crafting.RecipeType;
import net.minecraft.world.level.block.state.BlockState;

public class CompactEngineBlockEntity extends GeneratingKineticBlockEntity {

    /** Max rotation speed in RPM at full throttle (redstone signal 15). */
    public static final float GENERATED_SPEED = 128;
    /** Stress units provided at full speed. */
    public static final float STRESS_CAPACITY = 16384;
    /** Multiplier on an item's vanilla furnace burn time -- this engine sips fuel. */
    public static final int SLOW_BURN_MULTIPLIER = 4;
    /** Fuel tank cap in burn ticks (~10 coal's worth). */
    public static final int MAX_BURN_TICKS = 64_000;

    private int burnTicks;  // remaining fuel, measured in ticks of runtime
    private float throttle; // 0..1, from redstone signal

    public CompactEngineBlockEntity(BlockPos pos, BlockState state) {
        super(CompactMoto.COMPACT_ENGINE_BE.get(), pos, state);
    }

    @Override
    public void initialize() {
        throttle = computeThrottle();
        super.initialize();
        if (!hasSource() || getGeneratedSpeed() > getTheoreticalSpeed())
            updateGeneratedRotation();
    }

    @Override
    public void tick() {
        super.tick();
        if (level == null || level.isClientSide)
            return;

        // Burn fuel only while the engine is actually turning
        if (throttle > 0 && burnTicks > 0)
            burnTicks--;

        // Keep the client's fuel display ticking (~1 packet/sec while running)
        if (burnTicks > 0 && throttle > 0 && level.getGameTime() % 20 == 0)
            sendData();

        float target = computeThrottle();
        if (target != throttle) {
            throttle = target;
            updateGeneratedRotation();
        }
    }

    /** Redstone 0..15 -> throttle 0..1. No signal or no fuel = engine off. */
    private float computeThrottle() {
        if (level == null || burnTicks <= 0)
            return 0;
        return level.getBestNeighborSignal(worldPosition) / 15f;
    }

    /** Right-click with a fuel item. Returns true if the item was accepted. */
    public boolean tryInsertFuel(Player player, ItemStack stack) {
        int burnTime = stack.getBurnTime(RecipeType.SMELTING);
        if (burnTime <= 0)
            return false;

        if (level != null && !level.isClientSide) {
            burnTicks = Math.min(burnTicks + burnTime * SLOW_BURN_MULTIPLIER, MAX_BURN_TICKS);
            if (!player.isCreative())
                stack.shrink(1);
            player.displayClientMessage(Component.literal("Fuel: " + burnTicks / 20 + "s"), true);
        }
        return true;
    }

    @Override
    public float getGeneratedSpeed() {
        return convertToDirection(GENERATED_SPEED * throttle,
                getBlockState().getValue(CompactEngineBlock.FACING));
    }

    @Override
    public float calculateAddedStressCapacity() {
        // Create's contract: BASE capacity at 1 RPM -- the network multiplies by |speed|.
        lastCapacityProvided = STRESS_CAPACITY / GENERATED_SPEED;
        return lastCapacityProvided;
    }

    // ---- Goggles ----

    @Override
    public boolean addToGoggleTooltip(List<Component> tooltip, boolean isPlayerSneaking) {
        super.addToGoggleTooltip(tooltip, isPlayerSneaking);

        CreateLang.translate("gui.goggles.kinetic_stats")
                .forGoggles(tooltip);

        // Speed
        CreateLang.translate("compactmoto.goggles.speed")
                .style(ChatFormatting.GRAY)
                .forGoggles(tooltip);
        CreateLang.number(Math.abs(getSpeed()))
                .translate("compactmoto.goggles.rpm")
                .style(ChatFormatting.AQUA)
                .forGoggles(tooltip, 1);

        // Stress output at current speed
        CreateLang.translate("compactmoto.goggles.stress")
                .style(ChatFormatting.GRAY)
                .forGoggles(tooltip);
        CreateLang.number(Math.abs(getSpeed()) * calculateAddedStressCapacity())
                .translate("compactmoto.goggles.su")
                .style(ChatFormatting.AQUA)
                .forGoggles(tooltip, 1);

        // Fuel remaining
        CreateLang.translate("compactmoto.goggles.fuel")
                .style(ChatFormatting.GRAY)
                .forGoggles(tooltip);
        int seconds = burnTicks / 20;
        CreateLang.builder()
                .add(Component.literal(String.format("%d:%02d", seconds / 60, seconds % 60))
                        .withStyle(ChatFormatting.AQUA))
                .add(Component.literal(" remaining")
                        .withStyle(ChatFormatting.DARK_GRAY))
                .forGoggles(tooltip, 1);

        return true;
    }

    @Override
    protected void write(CompoundTag tag, HolderLookup.Provider registries, boolean clientPacket) {
        super.write(tag, registries, clientPacket);
        tag.putInt("BurnTicks", burnTicks);
    }

    @Override
    protected void read(CompoundTag tag, HolderLookup.Provider registries, boolean clientPacket) {
        super.read(tag, registries, clientPacket);
        burnTicks = tag.getInt("BurnTicks");
    }
}