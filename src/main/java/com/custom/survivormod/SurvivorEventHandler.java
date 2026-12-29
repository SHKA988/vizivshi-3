package com.custom.survivormod;

import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.ai.goal.WrappedGoal;
import net.minecraft.world.entity.ai.goal.target.NearestAttackableTargetGoal;
import net.minecraft.world.entity.monster.Pillager;
import net.minecraft.world.entity.monster.Zombie;
import net.minecraft.world.entity.npc.Villager;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.phys.AABB;
import net.minecraftforge.event.entity.EntityJoinLevelEvent;
import net.minecraftforge.event.entity.living.LivingDropsEvent;
import net.minecraftforge.event.entity.living.LivingHurtEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;

import java.util.List;

/**
 * 1. Делает зомби и разбойников агрессивными к Выжившим.
 * 2. Механика охраны деревни: ближайшие Выжившие-охранники заступаются за жителей и друг за друга.
 * 3. Гарантирует, что само оружие TaCZ не выпадает после смерти Выжившего.
 */
public class SurvivorEventHandler {

    @SubscribeEvent
    public void onEntityJoinLevel(EntityJoinLevelEvent event) {
        if (event.getLevel().isClientSide()) return;

        Entity entity = event.getEntity();
        if (entity instanceof Zombie zombie) {
            addSurvivorTargetGoal(zombie, 3);
        } else if (entity instanceof Pillager pillager) {
            addSurvivorTargetGoal(pillager, 3);
        }
    }

    @SubscribeEvent
    public void onLivingHurt(LivingHurtEvent event) {
        LivingEntity victim = event.getEntity();
        if (victim.level().isClientSide()) return;

        Entity sourceEntity = event.getSource().getEntity();
        if (!(sourceEntity instanceof LivingEntity attacker)) return;
        if (attacker instanceof SurvivorEntity) return;
        if (attacker instanceof Player player && (player.isCreative() || player.isSpectator())) return;

        boolean defendVictim = false;
        double alertRadius = 28.0D;

        if (victim instanceof Villager) {
            defendVictim = true;
        } else if (victim instanceof SurvivorEntity survivor
                && survivor.isVillageGuard()
                && !survivor.isHostileToPlayer()) {
            defendVictim = true;
            alertRadius = 24.0D;
        }

        if (!defendVictim) return;

        AABB box = victim.getBoundingBox().inflate(alertRadius);
        List<SurvivorEntity> guards = victim.level().getEntitiesOfClass(SurvivorEntity.class, box);
        for (SurvivorEntity guard : guards) {
            if (!guard.isAlive() || guard == victim || !guard.isVillageGuard()) continue;
            if (guard.getTarget() == null || !guard.getTarget().isAlive()) {
                guard.stopTrading();
                guard.setTarget(attacker);
            }
        }
    }

    @SubscribeEvent
    public void onLivingDrops(LivingDropsEvent event) {
        if (!(event.getEntity() instanceof SurvivorEntity)) return;
        if (event.getEntity().level().isClientSide()) return;

        event.getDrops().removeIf(itemEntity -> TaczCompat.isTaczGun(itemEntity.getItem()));
    }

    private void addSurvivorTargetGoal(Mob mob, int priority) {
        for (WrappedGoal wrapped : mob.targetSelector.getAvailableGoals()) {
            if (wrapped.getGoal() instanceof TargetSurvivorGoal) {
                return;
            }
        }
        mob.targetSelector.addGoal(priority, new TargetSurvivorGoal(mob));
    }

    private static class TargetSurvivorGoal extends NearestAttackableTargetGoal<SurvivorEntity> {
        public TargetSurvivorGoal(Mob mob) {
            super(mob, SurvivorEntity.class, true);
        }
    }
}
