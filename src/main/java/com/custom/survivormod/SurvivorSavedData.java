package com.custom.survivormod;

import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.StringTag;
import net.minecraft.nbt.Tag;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.util.Mth;
import net.minecraft.world.level.saveddata.SavedData;

import java.util.HashSet;
import java.util.Set;

/**
 * Хранит обработанные деревни и таймер/шанс спавна странствующих Выживших (как у странствующего торговца).
 */
public class SurvivorSavedData extends SavedData {
    private static final String DATA_NAME = "survivormod_structures";
    public static final int DEFAULT_WANDER_SPAWN_DELAY = 24000;
    public static final int DEFAULT_WANDER_SPAWN_CHANCE = 25;
    public static final int MAX_WANDER_SPAWN_CHANCE = 75;

    private final Set<String> processedStructures = new HashSet<>();
    private int wanderSpawnDelay = DEFAULT_WANDER_SPAWN_DELAY;
    private int wanderSpawnChance = DEFAULT_WANDER_SPAWN_CHANCE;

    public SurvivorSavedData() {}

    public static SurvivorSavedData get(ServerLevel overworld) {
        return overworld.getDataStorage().computeIfAbsent(
                SurvivorSavedData::load,
                SurvivorSavedData::new,
                DATA_NAME
        );
    }

    public static SurvivorSavedData load(CompoundTag tag) {
        SurvivorSavedData data = new SurvivorSavedData();
        ListTag list = tag.getList("Processed", Tag.TAG_STRING);
        for (int i = 0; i < list.size(); i++) {
            data.processedStructures.add(list.getString(i));
        }
        if (tag.contains("WanderSpawnDelay")) {
            data.wanderSpawnDelay = tag.getInt("WanderSpawnDelay");
        }
        if (tag.contains("WanderSpawnChance")) {
            data.wanderSpawnChance = Mth.clamp(tag.getInt("WanderSpawnChance"), DEFAULT_WANDER_SPAWN_CHANCE, MAX_WANDER_SPAWN_CHANCE);
        }
        return data;
    }

    @Override
    public CompoundTag save(CompoundTag tag) {
        ListTag list = new ListTag();
        for (String key : this.processedStructures) {
            list.add(StringTag.valueOf(key));
        }
        tag.put("Processed", list);
        tag.putInt("WanderSpawnDelay", this.wanderSpawnDelay);
        tag.putInt("WanderSpawnChance", this.wanderSpawnChance);
        return tag;
    }

    public boolean isProcessed(String key) {
        return this.processedStructures.contains(key);
    }

    public void markProcessed(String key) {
        if (this.processedStructures.add(key)) {
            this.setDirty();
        }
    }

    public int getWanderSpawnDelay() {
        return this.wanderSpawnDelay;
    }

    public void setWanderSpawnDelay(int delay) {
        this.wanderSpawnDelay = delay;
        this.setDirty();
    }

    public int getWanderSpawnChance() {
        return this.wanderSpawnChance;
    }

    public void setWanderSpawnChance(int chance) {
        this.wanderSpawnChance = Mth.clamp(chance, DEFAULT_WANDER_SPAWN_CHANCE, MAX_WANDER_SPAWN_CHANCE);
        this.setDirty();
    }
}
