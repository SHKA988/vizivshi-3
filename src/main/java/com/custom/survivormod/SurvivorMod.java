package com.custom.survivormod;

import com.mojang.logging.LogUtils;
import net.minecraft.world.entity.SpawnPlacements;
import net.minecraft.world.item.CreativeModeTabs;
import net.minecraft.world.level.levelgen.Heightmap;
import net.minecraftforge.common.MinecraftForge;
import net.minecraftforge.event.BuildCreativeModeTabContentsEvent;
import net.minecraftforge.event.entity.EntityAttributeCreationEvent;
import net.minecraftforge.event.entity.SpawnPlacementRegisterEvent;
import net.minecraftforge.eventbus.api.IEventBus;
import net.minecraftforge.fml.common.Mod;
import net.minecraftforge.fml.javafmlmod.FMLJavaModLoadingContext;
import org.slf4j.Logger;

@Mod(SurvivorMod.MOD_ID)
public class SurvivorMod {
    public static final String MOD_ID = "survivormod";
    public static final Logger LOGGER = LogUtils.getLogger();

    public SurvivorMod() {
        IEventBus modBus = FMLJavaModLoadingContext.get().getModEventBus();

        ModEntities.ENTITY_TYPES.register(modBus);
        ModItems.ITEMS.register(modBus);

        modBus.addListener(this::registerAttributes);
        modBus.addListener(this::registerSpawnPlacements);
        modBus.addListener(this::addCreativeTabItems);

        MinecraftForge.EVENT_BUS.register(new SurvivorEventHandler());
        MinecraftForge.EVENT_BUS.register(new SurvivorStructureSpawner());
        MinecraftForge.EVENT_BUS.register(new WanderingSurvivorSpawner());

        LOGGER.info("Survivor Mod v1.2.0 initialized.");
    }

    private void registerAttributes(EntityAttributeCreationEvent event) {
        event.put(ModEntities.SURVIVOR.get(), SurvivorEntity.createAttributes().build());
    }

    private void registerSpawnPlacements(SpawnPlacementRegisterEvent event) {
        event.register(
                ModEntities.SURVIVOR.get(),
                SpawnPlacements.Type.ON_GROUND,
                Heightmap.Types.MOTION_BLOCKING_NO_LEAVES,
                SurvivorEntity::checkSurvivorSpawnRules,
                SpawnPlacementRegisterEvent.Operation.REPLACE
        );
    }

    private void addCreativeTabItems(BuildCreativeModeTabContentsEvent event) {
        if (event.getTabKey() == CreativeModeTabs.SPAWN_EGGS) {
            event.accept(ModItems.SURVIVOR_SPAWN_EGG);
        }
    }
}
