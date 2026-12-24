package net.eeebsiekat.compactmoto;

import com.simibubi.create.foundation.blockEntity.renderer.SmartBlockEntityRenderer;
import dev.engine_room.flywheel.lib.visualization.SimpleBlockEntityVisualizer;
import dev.ryanhcode.sable.platform.SableEventPlatform;
import net.eeebsiekat.compactmoto.client.CompactChainDriveRenderer;
import net.eeebsiekat.compactmoto.client.CompactChainDriveVisual;
import net.eeebsiekat.compactmoto.client.CompactEngineRenderer;
import net.eeebsiekat.compactmoto.client.CompactEngineVisual;
import net.eeebsiekat.compactmoto.client.CompactMotoModels;
import net.eeebsiekat.compactmoto.client.CompactMotoSpriteShifts;
import net.eeebsiekat.compactmoto.client.CompactWheelRenderer;
import net.eeebsiekat.compactmoto.client.CompactWheelVisual;
import net.minecraft.client.renderer.blockentity.BlockEntityRenderers;
import net.minecraft.core.registries.Registries;
import net.minecraft.network.chat.Component;
import net.minecraft.world.item.BlockItem;
import net.minecraft.world.item.CreativeModeTab;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.block.entity.BlockEntityType;
import net.minecraft.world.level.block.state.BlockBehaviour;
import net.minecraft.world.level.material.MapColor;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.fml.common.Mod;
import net.neoforged.fml.event.lifecycle.FMLClientSetupEvent;
import net.neoforged.fml.loading.FMLEnvironment;
import net.neoforged.neoforge.registries.DeferredBlock;
import net.neoforged.neoforge.registries.DeferredHolder;
import net.neoforged.neoforge.registries.DeferredItem;
import net.neoforged.neoforge.registries.DeferredRegister;

@Mod(CompactMoto.MOD_ID)
public class CompactMoto {

    public static final String MOD_ID = "compactmoto";

    public static final org.slf4j.Logger LOGGER =
            com.mojang.logging.LogUtils.getLogger();

    public static net.minecraft.resources.ResourceLocation asResource(String path) {
        return net.minecraft.resources.ResourceLocation.fromNamespaceAndPath(MOD_ID, path);
    }

    public static final DeferredRegister.Blocks BLOCKS = DeferredRegister.createBlocks(MOD_ID);
    public static final DeferredRegister.Items ITEMS = DeferredRegister.createItems(MOD_ID);
    public static final DeferredRegister<BlockEntityType<?>> BLOCK_ENTITIES =
            DeferredRegister.create(Registries.BLOCK_ENTITY_TYPE, MOD_ID);
    public static final DeferredRegister<CreativeModeTab> TABS =
            DeferredRegister.create(Registries.CREATIVE_MODE_TAB, MOD_ID);

    public static final DeferredBlock<CompactEngineBlock> COMPACT_ENGINE =
            BLOCKS.register("compact_engine", () -> new CompactEngineBlock(
                    BlockBehaviour.Properties.of()
                            .mapColor(MapColor.METAL)
                            .noOcclusion()
                            .strength(3.0f, 3.0f)));

    public static final DeferredItem<BlockItem> COMPACT_ENGINE_ITEM =
            ITEMS.registerSimpleBlockItem(COMPACT_ENGINE);

    public static final DeferredHolder<BlockEntityType<?>, BlockEntityType<CompactEngineBlockEntity>> COMPACT_ENGINE_BE =
            BLOCK_ENTITIES.register("compact_engine", () -> BlockEntityType.Builder
                    .of(CompactEngineBlockEntity::new, COMPACT_ENGINE.get())
                    .build(null));

    // --- Compact Wheels: one shared block entity type for all three sizes ---

    public static final DeferredBlock<CompactWheelBlock> COMPACT_WHEEL_SMALL =
            BLOCKS.register("compact_wheel_small", () -> new CompactWheelBlock(
                    BlockBehaviour.Properties.of()
                            .mapColor(MapColor.METAL)
                            .noOcclusion()
                            .strength(1.5f, 3.0f),
                    WheelSize.SMALL));

    public static final DeferredBlock<CompactWheelBlock> COMPACT_WHEEL_MEDIUM =
            BLOCKS.register("compact_wheel_medium", () -> new CompactWheelBlock(
                    BlockBehaviour.Properties.of()
                            .mapColor(MapColor.METAL)
                            .noOcclusion()
                            .strength(1.5f, 3.0f),
                    WheelSize.MEDIUM));

    public static final DeferredBlock<CompactWheelBlock> COMPACT_WHEEL_LARGE =
            BLOCKS.register("compact_wheel_large", () -> new CompactWheelBlock(
                    BlockBehaviour.Properties.of()
                            .mapColor(MapColor.METAL)
                            .noOcclusion()
                            .strength(1.5f, 3.0f),
                    WheelSize.LARGE));

    public static final DeferredItem<BlockItem> COMPACT_WHEEL_SMALL_ITEM =
            ITEMS.registerSimpleBlockItem(COMPACT_WHEEL_SMALL);
    public static final DeferredItem<BlockItem> COMPACT_WHEEL_MEDIUM_ITEM =
            ITEMS.registerSimpleBlockItem(COMPACT_WHEEL_MEDIUM);
    public static final DeferredItem<BlockItem> COMPACT_WHEEL_LARGE_ITEM =
            ITEMS.registerSimpleBlockItem(COMPACT_WHEEL_LARGE);

    public static final DeferredHolder<BlockEntityType<?>, BlockEntityType<CompactWheelBlockEntity>> COMPACT_WHEEL_BE =
            BLOCK_ENTITIES.register("compact_wheel", () -> BlockEntityType.Builder
                    .of(CompactWheelBlockEntity::new,
                            COMPACT_WHEEL_SMALL.get(), COMPACT_WHEEL_MEDIUM.get(), COMPACT_WHEEL_LARGE.get())
                    .build(null));

    // --- Brass Redstone Link: like Create's link, but the output strength is configurable ---

    public static final DeferredBlock<BrassRedstoneLinkBlock> BRASS_REDSTONE_LINK =
            BLOCKS.register("brass_redstone_link", () -> new BrassRedstoneLinkBlock(
                    BlockBehaviour.Properties.of()
                            .mapColor(MapColor.COLOR_ORANGE)
                            .noOcclusion()
                            .strength(3.0f, 3.0f)));

    public static final DeferredItem<BlockItem> BRASS_REDSTONE_LINK_ITEM =
            ITEMS.registerSimpleBlockItem(BRASS_REDSTONE_LINK);

    public static final DeferredHolder<BlockEntityType<?>, BlockEntityType<BrassRedstoneLinkBlockEntity>> BRASS_REDSTONE_LINK_BE =
            BLOCK_ENTITIES.register("brass_redstone_link", () -> BlockEntityType.Builder
                    .of(BrassRedstoneLinkBlockEntity::new, BRASS_REDSTONE_LINK.get())
                    .build(null));

    public static final DeferredBlock<CompactChainDriveBlock> COMPACT_CHAIN_DRIVE =
            BLOCKS.register("compact_chain_drive", () -> new CompactChainDriveBlock(
                    BlockBehaviour.Properties.of()
                            .mapColor(MapColor.METAL)
                            .noOcclusion()
                            .strength(1.5f, 3.0f)));

    public static final DeferredItem<BlockItem> COMPACT_CHAIN_DRIVE_ITEM =
            ITEMS.registerSimpleBlockItem(COMPACT_CHAIN_DRIVE);

    public static final DeferredHolder<BlockEntityType<?>, BlockEntityType<CompactChainDriveBlockEntity>> COMPACT_CHAIN_DRIVE_BE =
            BLOCK_ENTITIES.register("compact_chain_drive", () -> BlockEntityType.Builder
                    .of(CompactChainDriveBlockEntity::new, COMPACT_CHAIN_DRIVE.get())
                    .build(null));

    public static final DeferredHolder<CreativeModeTab, CreativeModeTab> TAB =
            TABS.register("compactmoto", () -> CreativeModeTab.builder()
                    .title(Component.translatable("itemGroup.compactmoto"))
                    .icon(() -> new ItemStack(COMPACT_ENGINE_ITEM.get()))
                    .displayItems((parameters, output) -> {
                        output.accept(COMPACT_ENGINE_ITEM.get());
                        output.accept(COMPACT_WHEEL_SMALL_ITEM.get());
                        output.accept(COMPACT_WHEEL_MEDIUM_ITEM.get());
                        output.accept(COMPACT_WHEEL_LARGE_ITEM.get());
                        output.accept(BRASS_REDSTONE_LINK_ITEM.get());
                        output.accept(COMPACT_CHAIN_DRIVE_ITEM.get());
                    })
                    .build());

    public CompactMoto(IEventBus modEventBus) {
        BLOCKS.register(modEventBus);
        ITEMS.register(modEventBus);
        BLOCK_ENTITIES.register(modEventBus);
        TABS.register(modEventBus);

        // Flush the compact wheels' batched physics forces once per Sable physics tick
        SableEventPlatform.INSTANCE.onPhysicsTick(
                (physicsSystem, timeStep) -> CompactWheelBlockEntity.applyAllBatchedForces());

        if (FMLEnvironment.dist.isClient())
            modEventBus.addListener(this::onClientSetup);
    }

    private void onClientSetup(FMLClientSetupEvent event) {
        event.enqueueWork(() -> {
            SimpleBlockEntityVisualizer.builder(COMPACT_ENGINE_BE.get())
                    .factory(CompactEngineVisual::new)
                    .apply();
            BlockEntityRenderers.register(COMPACT_ENGINE_BE.get(), CompactEngineRenderer::new);

            SimpleBlockEntityVisualizer.builder(COMPACT_WHEEL_BE.get())
                    .factory(CompactWheelVisual::new)
                    .neverSkipVanillaRender()
                    .apply();
            BlockEntityRenderers.register(COMPACT_WHEEL_BE.get(), CompactWheelRenderer::new);

            // Renders the frequency slot items; scroll value handled by Create's global handlers
            BlockEntityRenderers.register(BRASS_REDSTONE_LINK_BE.get(), SmartBlockEntityRenderer::new);

            // Compact chain drive: CT-style scrolling chain loop with shaft stubs.
            CompactMotoModels.init();
            CompactMotoSpriteShifts.init();
            SimpleBlockEntityVisualizer.builder(COMPACT_CHAIN_DRIVE_BE.get())
                    .factory(CompactChainDriveVisual::new)
                    .apply();
            BlockEntityRenderers.register(COMPACT_CHAIN_DRIVE_BE.get(), CompactChainDriveRenderer::new);
        });
    }
}