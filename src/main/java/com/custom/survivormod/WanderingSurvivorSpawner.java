package com.custom.survivormod;

import net.minecraft.commands.Commands;
import net.minecraft.core.BlockPos;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.util.Mth;
import net.minecraft.util.RandomSource;
import net.minecraft.world.entity.MobSpawnType;
import net.minecraft.world.level.GameRules;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.levelgen.Heightmap;
import net.minecraft.world.phys.AABB;
import net.minecraftforge.event.RegisterCommandsEvent;
import net.minecraftforge.event.TickEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;

import javax.annotation.Nullable;
import java.util.ArrayList;
import java.util.List;

/**
 * Спавн Выживших вне деревень (в обычном мире и возле структур) по полной механике Странствующего торговца:
 * - Проверка каждые 1200 тиков (1 минута), цикл попытки — раз в 24000 тиков (1 игровой день).
 * - Накопительный шанс: 25% -> 50% -> 75% (в сочетании с проверкой 1/10: эффективные 2.5% -> 5.0% -> 7.5% в день).
 * - При успешном спавне шанс сбрасывается обратно на 25%.
 * - Появляется 1 Выживший на поверхности в радиусе до 48 блоков от игрока.
 * - Странствующий Выживший уходит (деспавнится) через 48000 тиков (2 игровых дня / 40 минут), если не торгует и не в бою.
 */
public class WanderingSurvivorSpawner {
    private static final int TICK_DELAY = 1200;       // 1 минута (как у WanderingTraderSpawner)
    private static final int SPAWN_DELAY = 24000;     // 1 игровой день
    private static final int MIN_SPAWN_CHANCE = 25;
    private static final int MAX_SPAWN_CHANCE = 75;
    private static final int SPAWN_CHANCE_STEP = 25;
    private static final int DESPAWN_DELAY = 48000;   // 2 игровых дня (40 минут)

    private int tickDelay = TICK_DELAY;

    @SubscribeEvent
    public void onLevelTick(TickEvent.LevelTickEvent event) {
        if (event.phase != TickEvent.Phase.END) return;
        if (!(event.level instanceof ServerLevel level)) return;
        if (!level.dimension().equals(Level.OVERWORLD)) return;
        if (!level.getGameRules().getBoolean(GameRules.RULE_DOMOBSPAWNING)) return;

        if (--this.tickDelay > 0) {
            return;
        }
        this.tickDelay = TICK_DELAY;

        SurvivorSavedData data = SurvivorSavedData.get(level);
        int delay = data.getWanderSpawnDelay() - TICK_DELAY;
        data.setWanderSpawnDelay(delay);

        if (delay > 0) {
            return;
        }

        // Новый суточный цикл
        data.setWanderSpawnDelay(SPAWN_DELAY);

        int currentChance = data.getWanderSpawnChance();
        int nextChance = Mth.clamp(currentChance + SPAWN_CHANCE_STEP, MIN_SPAWN_CHANCE, MAX_SPAWN_CHANCE);
        data.setWanderSpawnChance(nextChance);

        RandomSource random = level.getRandom();
        if (random.nextInt(100) > currentChance) {
            return;
        }

        if (trySpawnWanderingSurvivor(level, random, false)) {
            data.setWanderSpawnChance(MIN_SPAWN_CHANCE);
        }
    }

    @SubscribeEvent
    public void onRegisterCommands(RegisterCommandsEvent event) {
        event.getDispatcher().register(
                Commands.literal("survivor")
                        .requires(src -> src.hasPermission(2))
                        .then(Commands.literal("spawn").executes(ctx -> {
                            ServerLevel overworld = ctx.getSource().getServer().overworld();
                            ServerPlayer player = ctx.getSource().getPlayer();
                            boolean ok = player != null && player.level() == overworld
                                    ? spawnNearPlayer(overworld, player, overworld.getRandom())
                                    : trySpawnWanderingSurvivor(overworld, overworld.getRandom(), true);
                            if (ok) {
                                ctx.getSource().sendSuccess(
                                        () -> Component.literal("Странствующий Выживший появился поблизости!"),
                                        true
                                );
                                return 1;
                            }
                            ctx.getSource().sendFailure(Component.literal("Не удалось найти безопасную поверхность для спавна."));
                            return 0;
                        }))
                        .then(Commands.literal("status").executes(ctx -> {
                            ServerLevel overworld = ctx.getSource().getServer().overworld();
                            SurvivorSavedData data = SurvivorSavedData.get(overworld);
                            int delaySec = Math.max(0, data.getWanderSpawnDelay() / 20);
                            int baseChance = data.getWanderSpawnChance();
                            double effective = baseChance / 10.0D;
                            ctx.getSource().sendSuccess(
                                    () -> Component.literal("До следующей проверки странствующего Выжившего: "
                                            + delaySec + " сек. Текущий шанс: " + effective + "% (базовый " + baseChance + "%)."),
                                    false
                            );
                            return 1;
                        }))
        );
    }

    private boolean trySpawnWanderingSurvivor(ServerLevel level, RandomSource random, boolean force) {
        List<ServerPlayer> candidates = new ArrayList<>();
        for (ServerPlayer player : level.players()) {
            if (!player.isSpectator() && player.isAlive()) {
                candidates.add(player);
            }
        }
        if (candidates.isEmpty()) {
            return false;
        }

        // Как в ванильном WanderingTraderSpawner: дополнительная проверка 1 из 10
        if (!force && random.nextInt(10) != 0) {
            return false;
        }

        ServerPlayer targetPlayer = candidates.get(random.nextInt(candidates.size()));

        // Не спавним второго странствующего выжившего, если рядом уже есть один
        if (!force && hasWanderingSurvivorNearby(level, targetPlayer.blockPosition())) {
            return false;
        }

        return spawnNearPlayer(level, targetPlayer, random);
    }

    private boolean hasWanderingSurvivorNearby(ServerLevel level, BlockPos center) {
        AABB box = new AABB(center).inflate(96.0D);
        List<SurvivorEntity> nearby = level.getEntitiesOfClass(SurvivorEntity.class, box);
        for (SurvivorEntity s : nearby) {
            if (!s.isVillageGuard()) {
                return true;
            }
        }
        return false;
    }

    private boolean spawnNearPlayer(ServerLevel level, ServerPlayer player, RandomSource random) {
        BlockPos spawnPos = findSpawnPositionNear(level, player.blockPosition(), 48, random);
        if (spawnPos == null) {
            return false;
        }

        SurvivorEntity survivor = ModEntities.SURVIVOR.get().create(level);
        if (survivor == null) {
            return false;
        }

        survivor.moveTo(
                spawnPos.getX() + 0.5D,
                spawnPos.getY(),
                spawnPos.getZ() + 0.5D,
                random.nextFloat() * 360.0F,
                0.0F
        );
        survivor.finalizeSpawn(level, level.getCurrentDifficultyAt(spawnPos), MobSpawnType.EVENT, null, null);
        survivor.setDespawnDelay(DESPAWN_DELAY);

        return level.addFreshEntity(survivor);
    }

    @Nullable
    private BlockPos findSpawnPositionNear(ServerLevel level, BlockPos center, int maxRadius, RandomSource random) {
        for (int attempt = 0; attempt < 20; attempt++) {
            int dx = random.nextInt(maxRadius * 2 + 1) - maxRadius;
            int dz = random.nextInt(maxRadius * 2 + 1) - maxRadius;

            // Не спавним прямо перед лицом игрока
            if (dx * dx + dz * dz < 16 * 16) continue;

            int x = center.getX() + dx;
            int z = center.getZ() + dz;
            BlockPos query = new BlockPos(x, 0, z);
            if (!level.hasChunkAt(query)) continue;

            BlockPos surface = level.getHeightmapPos(Heightmap.Types.MOTION_BLOCKING_NO_LEAVES, query);
            if (!level.canSeeSky(surface)) continue;

            BlockState ground = level.getBlockState(surface.below());
            BlockState feet = level.getBlockState(surface);
            BlockState head = level.getBlockState(surface.above());

            if (ground.blocksMotion() && ground.getFluidState().isEmpty()
                    && !feet.blocksMotion() && feet.getFluidState().isEmpty()
                    && !head.blocksMotion() && head.getFluidState().isEmpty()) {
                return surface;
            }
        }
        return null;
    }
}
