package com.custom.survivormod;

import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.ai.goal.Goal;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.phys.Vec3;

import java.util.EnumSet;

public class SurvivorGunAttackGoal extends Goal {
    private final SurvivorEntity survivor;
    private final double speedModifier;
    private final float attackRadiusSqr;

    private int seeTime;
    private int strafingTime = -1;
    private boolean strafingClockwise;
    private boolean strafingBackwards;

    private int reloadTicks = 0;
    private int nextShotDelay = 0;
    private int burstRemaining = 0;
    private boolean gunDrawn = false;

    public SurvivorGunAttackGoal(SurvivorEntity survivor, double speedModifier, float attackRadius) {
        this.survivor = survivor;
        this.speedModifier = speedModifier;
        this.attackRadiusSqr = attackRadius * attackRadius;
        this.setFlags(EnumSet.of(Flag.MOVE, Flag.LOOK));
    }

    @Override
    public boolean canUse() {
        if (this.survivor.isTrading()) {
            return false;
        }
        LivingEntity target = this.survivor.getTarget();
        return target != null
                && target.isAlive()
                && TaczCompat.isTaczGun(this.survivor.getMainHandItem());
    }

    @Override
    public boolean canContinueToUse() {
        if (this.survivor.isTrading()) {
            return false;
        }
        return (this.canUse() || !this.survivor.getNavigation().isDone())
                && TaczCompat.isTaczGun(this.survivor.getMainHandItem());
    }

    @Override
    public void start() {
        super.start();
        this.survivor.setAggressive(true);
        if (!this.gunDrawn || !TaczCompat.hasCacheProperty(this.survivor)) {
            TaczCompat.initAndDraw(this.survivor);
            this.gunDrawn = true;
        }
    }

    @Override
    public void stop() {
        super.stop();
        this.survivor.setAggressive(false);
        this.seeTime = 0;
        this.nextShotDelay = 0;
        this.burstRemaining = 0;
        TaczCompat.setAiming(this.survivor, false);
    }

    @Override
    public boolean requiresUpdateEveryTick() {
        return true;
    }

    @Override
    public void tick() {
        LivingEntity target = this.survivor.getTarget();
        if (target == null || !target.isAlive()) {
            return;
        }

        ItemStack gunStack = this.survivor.getMainHandItem();
        if (!TaczCompat.isTaczGun(gunStack)) {
            return;
        }

        if (!this.gunDrawn || !TaczCompat.hasCacheProperty(this.survivor)) {
            TaczCompat.initAndDraw(this.survivor);
            this.gunDrawn = true;
            return;
        }

        double distSqr = this.survivor.distanceToSqr(target.getX(), target.getY(), target.getZ());
        boolean canSee = this.survivor.getSensing().hasLineOfSight(target);

        if (canSee) {
            ++this.seeTime;
        } else {
            this.seeTime = 0;
        }

        if (distSqr <= (double) this.attackRadiusSqr && this.seeTime >= 10) {
            this.survivor.getNavigation().stop();
            ++this.strafingTime;
        } else {
            this.survivor.getNavigation().moveTo(target, this.speedModifier);
            this.strafingTime = -1;
        }

        if (this.strafingTime >= 20) {
            if (this.survivor.getRandom().nextFloat() < 0.3F) {
                this.strafingClockwise = !this.strafingClockwise;
            }
            if (this.survivor.getRandom().nextFloat() < 0.3F) {
                this.strafingBackwards = !this.strafingBackwards;
            }
            this.strafingTime = 0;
        }

        if (this.strafingTime > -1) {
            if (distSqr > (double) (this.attackRadiusSqr * 0.70F)) {
                this.strafingBackwards = false;
            } else if (distSqr < (double) (this.attackRadiusSqr * 0.14F)) {
                this.strafingBackwards = true;
            }
            this.survivor.getMoveControl().strafe(
                    this.strafingBackwards ? -0.55F : 0.55F,
                    this.strafingClockwise ? 0.55F : -0.55F
            );
            this.survivor.lookAt(target, 30.0F, 30.0F);
        } else {
            this.survivor.getLookControl().setLookAt(target, 30.0F, 30.0F);
        }

        if (this.reloadTicks > 0) {
            --this.reloadTicks;
            TaczCompat.setAiming(this.survivor, false);
            if (this.reloadTicks == 0) {
                TaczCompat.refillGun(gunStack);
            }
            return;
        }

        if (this.nextShotDelay > 0) {
            --this.nextShotDelay;
            return;
        }

        if (!canSee || distSqr > (double) (this.attackRadiusSqr * 1.15F)) {
            TaczCompat.setAiming(this.survivor, false);
            return;
        }

        if (TaczCompat.getDrawCooldown(this.survivor) > 0L || TaczCompat.isBolting(this.survivor)) {
            return;
        }

        if (!TaczCompat.hasAmmoLoaded(gunStack)) {
            this.reloadTicks = 50;
            return;
        }

        if (TaczCompat.getShootCooldown(this.survivor) > 0L) {
            return;
        }

        this.survivor.setSprinting(false);
        TaczCompat.setAiming(this.survivor, true);

        Vec3 eyePos = this.survivor.getEyePosition();
        double dx = target.getX() - eyePos.x;
        double dy = target.getY(0.55D) - eyePos.y;
        double dz = target.getZ() - eyePos.z;
        double horizDist = Math.sqrt(dx * dx + dz * dz);

        float spreadYaw = (this.survivor.getRandom().nextFloat() - 0.5F) * 4.0F;
        float spreadPitch = (this.survivor.getRandom().nextFloat() - 0.5F) * 3.0F;

        float yaw = (float) (Mth.atan2(dz, dx) * (180.0D / Math.PI)) - 90.0F + spreadYaw;
        float pitch = (float) (-(Mth.atan2(dy, horizDist) * (180.0D / Math.PI))) + spreadPitch;

        this.survivor.setYRot(yaw);
        this.survivor.setYHeadRot(yaw);
        this.survivor.setXRot(pitch);

        String result = TaczCompat.shoot(this.survivor, pitch, yaw);
        switch (result) {
            case "SUCCESS" -> applyFiringCadence(gunStack);
            case "NEED_BOLT" -> {
                TaczCompat.bolt(this.survivor);
                this.nextShotDelay = 12;
            }
            case "NO_AMMO" -> this.reloadTicks = 50;
            case "NOT_DRAW" -> {
                TaczCompat.drawGun(this.survivor);
                this.nextShotDelay = 10;
            }
            case "OVERHEATED" -> {
                TaczCompat.resetHeat(gunStack);
                this.nextShotDelay = 30;
            }
            default -> this.nextShotDelay = 4;
        }
    }

    private void applyFiringCadence(ItemStack gunStack) {
        ResourceLocation gunId = TaczCompat.getGunId(gunStack);
        String type = TaczCompat.getGunType(gunId).toLowerCase();

        switch (type) {
            case "smg", "rifle" -> {
                if (this.burstRemaining <= 0) {
                    this.burstRemaining = 2 + this.survivor.getRandom().nextInt(3);
                }
                --this.burstRemaining;
                if (this.burstRemaining > 0) {
                    this.nextShotDelay = 3;
                } else {
                    this.nextShotDelay = 16 + this.survivor.getRandom().nextInt(12);
                }
            }
            case "shotgun" -> this.nextShotDelay = 22 + this.survivor.getRandom().nextInt(12);
            case "dmr", "sniper" -> this.nextShotDelay = 28 + this.survivor.getRandom().nextInt(14);
            default -> this.nextShotDelay = 11 + this.survivor.getRandom().nextInt(8); // pistol
        }
    }
}
