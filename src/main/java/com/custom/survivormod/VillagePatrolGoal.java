package com.custom.survivormod;

import net.minecraft.core.BlockPos;
import net.minecraft.util.RandomSource;
import net.minecraft.world.entity.ai.goal.Goal;
import net.minecraft.world.entity.ai.util.DefaultRandomPos;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.levelgen.Heightmap;
import net.minecraft.world.phys.Vec3;

import javax.annotation.Nullable;
import java.util.EnumSet;

/**
 * Патрулирование деревни Выжившими-охранниками.
 * Выжившие обходят территорию вокруг центра деревни, делают короткие остановки для осмотра
 * и возвращаются назад, если отошли слишком далеко.
 */
public class VillagePatrolGoal extends Goal {
    private final SurvivorEntity survivor;
    private final double speedModifier;

    @Nullable
    private Vec3 currentWaypoint;
    private int waitTicks = 0;
    private int stuckTicks = 0;

    public VillagePatrolGoal(SurvivorEntity survivor, double speedModifier) {
        this.survivor = survivor;
        this.speedModifier = speedModifier;
        this.setFlags(EnumSet.of(Flag.MOVE));
    }

    @Override
    public boolean canUse() {
        if (!this.survivor.isVillageGuard() || this.survivor.getVillageCenter() == null) {
            return false;
        }
        if (this.survivor.isTrading() || this.survivor.getTarget() != null) {
            return false;
        }
        if (this.waitTicks > 0) {
            --this.waitTicks;
            return false;
        }
        this.currentWaypoint = pickNextWaypoint();
        return this.currentWaypoint != null;
    }

    @Override
    public boolean canContinueToUse() {
        if (!this.survivor.isVillageGuard() || this.survivor.getVillageCenter() == null) {
            return false;
        }
        if (this.survivor.isTrading() || this.survivor.getTarget() != null) {
            return false;
        }
        if (this.currentWaypoint == null) {
            return false;
        }
        return !this.survivor.getNavigation().isDone() && this.stuckTicks < 200;
    }

    @Override
    public void start() {
        this.stuckTicks = 0;
        if (this.currentWaypoint != null) {
            this.survivor.getNavigation().moveTo(
                    this.currentWaypoint.x,
                    this.currentWaypoint.y,
                    this.currentWaypoint.z,
                    this.speedModifier
            );
        }
    }

    @Override
    public void tick() {
        ++this.stuckTicks;
    }

    @Override
    public void stop() {
        this.currentWaypoint = null;
        this.stuckTicks = 0;
        this.waitTicks = 40 + this.survivor.getRandom().nextInt(80);
    }

    @Nullable
    private Vec3 pickNextWaypoint() {
        BlockPos center = this.survivor.getVillageCenter();
        if (center == null) {
            return null;
        }
        int radius = Math.max(16, this.survivor.getVillageRadius());
        double distFromCenterSqr = this.survivor.distanceToSqr(
                center.getX() + 0.5D,
                center.getY(),
                center.getZ() + 0.5D
        );

        // Если выживший отошёл далеко от деревни — возвращаем к центру
        if (distFromCenterSqr > (double) ((radius + 8) * (radius + 8))) {
            Vec3 towardCenter = DefaultRandomPos.getPosTowards(
                    this.survivor,
                    16,
                    7,
                    Vec3.atBottomCenterOf(center),
                    Math.PI / 2.0D
            );
            return towardCenter != null ? towardCenter : Vec3.atBottomCenterOf(center);
        }

        Level level = this.survivor.level();
        RandomSource random = this.survivor.getRandom();

        // Выбираем точку патруля в пределах радиуса деревни
        for (int attempt = 0; attempt < 10; attempt++) {
            double angle = random.nextDouble() * Math.PI * 2.0D;
            double dist = (0.25D + random.nextDouble() * 0.75D) * radius;
            int tx = center.getX() + (int) Math.round(Math.cos(angle) * dist);
            int tz = center.getZ() + (int) Math.round(Math.sin(angle) * dist);

            BlockPos query = new BlockPos(tx, center.getY(), tz);
            if (!level.hasChunkAt(query)) continue;

            BlockPos surface = level.getHeightmapPos(Heightmap.Types.MOTION_BLOCKING_NO_LEAVES, query);
            if (Math.abs(surface.getY() - this.survivor.getBlockY()) > 12) continue;

            BlockState ground = level.getBlockState(surface.below());
            BlockState feet = level.getBlockState(surface);
            BlockState head = level.getBlockState(surface.above());
            if (ground.blocksMotion() && ground.getFluidState().isEmpty()
                    && !feet.blocksMotion() && feet.getFluidState().isEmpty()
                    && !head.blocksMotion() && head.getFluidState().isEmpty()) {
                return Vec3.atBottomCenterOf(surface);
            }
        }

        // Резервный вариант — плавный шаг поблизости к центру деревни
        return DefaultRandomPos.getPosTowards(
                this.survivor,
                12,
                6,
                Vec3.atBottomCenterOf(center),
                Math.PI
        );
    }
}
