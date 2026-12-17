package net.eeebsiekat.compactmoto;

import com.simibubi.create.AllPartialModels;
import com.simibubi.create.content.kinetics.base.OrientedRotatingVisual;
import dev.engine_room.flywheel.lib.visualization.SimpleBlockEntityVisualizer;
import net.eeebsiekat.compactmoto.client.CompactEngineRenderer;
import net.eeebsiekat.compactmoto.client.CompactEngineVisual;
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

    public static final DeferredHolder<CreativeModeTab, CreativeModeTab> TAB =
            TABS.register("compactmoto", () -> CreativeModeTab.builder()
                    .title(Component.translatable("itemGroup.compactmoto"))
                    .icon(() -> new ItemStack(COMPACT_ENGINE_ITEM.get()))
                    .displayItems((parameters, output) -> output.accept(COMPACT_ENGINE_ITEM.get()))
                    .build());

    public CompactMoto(IEventBus modEventBus) {
        BLOCKS.register(modEventBus);
        ITEMS.register(modEventBus);
        BLOCK_ENTITIES.register(modEventBus);
        TABS.register(modEventBus);

        if (FMLEnvironment.dist.isClient())
            modEventBus.addListener(this::onClientSetup);
    }

    private void onClientSetup(FMLClientSetupEvent event) {
        event.enqueueWork(() -> {
            SimpleBlockEntityVisualizer.builder(COMPACT_ENGINE_BE.get())
                    .factory(CompactEngineVisual::new)
                    .apply();
            BlockEntityRenderers.register(COMPACT_ENGINE_BE.get(), CompactEngineRenderer::new);
        });
    }
}