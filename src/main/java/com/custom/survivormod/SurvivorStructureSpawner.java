package com.custom.survivormod;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Holder;
import net.minecraft.core.Registry;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.ResourceKey;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.tags.StructureTags;
import net.minecraft.util.RandomSource;
import net.minecraft.world.entity.MobSpawnType;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.chunk.LevelChunk;
import net.minecraft.world.level.levelgen.Heightmap;
import net.minecraft.world.level.levelgen.structure.BoundingBox;
import net.minecraft.world.level.levelgen.structure.Structure;
import net.minecraft.world.level.levelgen.structure.StructureStart;
import net.minecraft.world.phys.AABB;
import net.minecraftforge.event.TickEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;

import javax.annotation.Nullable;
import java.util.Map;
import java.util.Optional;

/**
 * Спавнит Выживших-охранников в деревнях (всегда, максимум 5 на деревню, с патрулём и охраной).
 * Спавн вне деревень и возле других структур теперь выполняется через WanderingSurvivorSpawner (как у странствующего торговца).
 */
public class SurvivorStructureSpawner {
    private static final int MAX_VILLAGE_SURVIVORS = 5;
    private static final int SCAN_RADIUS_CHUNKS = 5;

    @SubscribeEvent
    public void onLevelTick(TickEvent.LevelTickEvent event) {
        if (event.phase != TickEvent.Phase.END) return;
        if (!(event.level instanceof ServerLevel level)) return;
        if (!level.dimension().equals(Level.OVERWORLD)) return;
        if (level.getGameTime() % 40L != 0L) return;
        if (level.players().isEmpty()) return;

        SurvivorSavedData savedData = SurvivorSavedData.get(level);
        Registry<Structure> structureRegistry = level.registryAccess().registryOrThrow(Registries.STRUCTURE);
        RandomSource random = level.getRandom();

        for (ServerPlayer player : level.players()) {
            if (player.isSpectator()) continue;

            ChunkPos centerChunk = player.chunkPosition();
            for (int dx = -SCAN_RADIUS_CHUNKS; dx <= SCAN_RADIUS_CHUNKS; dx++) {
                for (int dz = -SCAN_RADIUS_CHUNKS; dz <= SCAN_RADIUS_CHUNKS; dz++) {
                    LevelChunk chunk = level.getChunkSource().getChunkNow(centerChunk.x + dx, centerChunk.z + dz);
                    if (chunk == null) continue;

                    Map<Structure, StructureStart> starts = chunk.getAllStarts();
                    if (starts.isEmpty()) continue;

                    for (Map.Entry<Structure, StructureStart> entry : starts.entrySet()) {
                        Structure structure = entry.getKey();
                        StructureStart start = entry.getValue();
                        if (start == null || !start.isValid()) continue;

                        ResourceLocation structId = structureRegistry.getKey(structure);
                        if (!isVillage(structureRegistry, structId)) continue;

                        BoundingBox box = start.getBoundingBox();
                        BlockPos boxCenter = box.getCenter();
                        if (!level.hasChunkAt(boxCenter)) continue;

                        String uniqueKey = (structId != null ? structId.toString() : "village")
                                + "@" + start.getChunkPos().toLong();

                        if (savedData.isProcessed(uniqueKey)) continue;
                        savedData.markProcessed(uniqueKey);

                        spawnInVillage(level, box, random);
                    }
                }
            }
        }
    }

    private boolean isVillage(Registry<Structure> registry, @Nullable ResourceLocation structId) {
        if (structId == null) return false;
        ResourceKey<Structure> key = ResourceKey.create(Registries.STRUCTURE, structId);
        Optional<Holder.Reference<Structure>> holder = registry.getHolder(key);
        if (holder.isPresent() && holder.get().is(StructureTags.VILLAGE)) {
            return true;
        }
        return structId.getPath().contains("village");
    }

    private void spawnInVillage(ServerLevel level, BoundingBox box, RandomSource random) {
        AABB checkBox = new AABB(
                box.minX() - 24, box.minY() - 16, box.minZ() - 24,
                box.maxX() + 24, box.maxY() + 24, box.maxZ() + 24
        );
        int existing = level.getEntitiesOfClass(SurvivorEntity.class, checkBox).size();
        int availableSlots = MAX_VILLAGE_SURVIVORS - existing;
        if (availableSlots <= 0) return;

        BlockPos center = box.getCenter();
        int surfaceY = level.getHeight(Heightmap.Types.MOTION_BLOCKING_NO_LEAVES, center.getX(), center.getZ());
        BlockPos villageCenter = new BlockPos(center.getX(), surfaceY, center.getZ());
        int villageRadius = Math.max(24, Math.min(56, Math.max(box.getXSpan(), box.getZSpan()) / 2));

        int targetCount = Math.min(availableSlots, 3 + random.nextInt(3));
        for (int i = 0; i < targetCount; i++) {
            BlockPos pos = findSafeSurfaceInBox(level, box, random);
            if (pos != null) {
                SurvivorEntity guard = spawnPersistentSurvivor(level, pos, random);
                if (guard != null) {
                    guard.assignVillageGuard(villageCenter, villageRadius);
                }
            }
        }
    }

    @Nullable
    private SurvivorEntity spawnPersistentSurvivor(ServerLevel level, BlockPos pos, RandomSource random) {
        SurvivorEntity survivor = ModEntities.SURVIVOR.get().create(level);
        if (survivor == null) return null;

        survivor.moveTo(pos.getX() + 0.5D, pos.getY(), pos.getZ() + 0.5D, random.nextFloat() * 360.0F, 0.0F);
        survivor.finalizeSpawn(level, level.getCurrentDifficultyAt(pos), MobSpawnType.STRUCTURE, null, null);
        survivor.setPersistenceRequired();
        if (level.addFreshEntity(survivor)) {
            return survivor;
        }
        return null;
    }

    @Nullable
    private BlockPos findSafeSurfaceInBox(ServerLevel level, BoundingBox box, RandomSource random) {
        int spanX = Math.max(1, box.getXSpan());
        int spanZ = Math.max(1, box.getZSpan());

        for (int attempt = 0; attempt < 30; attempt++) {
            int x = box.minX() + random.nextInt(spanX);
            int z = box.minZ() + random.nextInt(spanZ);
            BlockPos query = new BlockPos(x, 0, z);
            if (!level.hasChunkAt(query)) continue;

            BlockPos surface = level.getHeightmapPos(Heightmap.Types.MOTION_BLOCKING_NO_LEAVES, query);
            if (isSafeStandingPos(level, surface)) {
                return surface;
            }
        }
        return null;
    }

    private boolean isSafeStandingPos(ServerLevel level, BlockPos pos) {
        BlockState ground = level.getBlockState(pos.below());
        BlockState feet = level.getBlockState(pos);
        BlockState head = level.getBlockState(pos.above());

        return ground.blocksMotion()
                && ground.getFluidState().isEmpty()
                && !feet.blocksMotion()
                && feet.getFluidState().isEmpty()
                && !head.blocksMotion()
                && head.getFluidState().isEmpty();
    }
}
