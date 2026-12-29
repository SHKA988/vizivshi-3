package com.custom.survivormod;

import net.minecraft.world.item.Item;
import net.minecraftforge.common.ForgeSpawnEggItem;
import net.minecraftforge.registries.DeferredRegister;
import net.minecraftforge.registries.ForgeRegistries;
import net.minecraftforge.registries.RegistryObject;

public final class ModItems {
    public static final DeferredRegister<Item> ITEMS =
            DeferredRegister.create(ForgeRegistries.ITEMS, SurvivorMod.MOD_ID);

    public static final RegistryObject<Item> SURVIVOR_SPAWN_EGG =
            ITEMS.register("survivor_spawn_egg", () ->
                    new ForgeSpawnEggItem(
                            ModEntities.SURVIVOR,
                            0x4A5D3F,
                            0x8C6B4A,
                            new Item.Properties()
                    )
            );

    private ModItems() {}
}
