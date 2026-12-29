package com.custom.survivormod;

import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.RandomSource;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.item.ItemStack;
import net.minecraftforge.fml.ModList;

import javax.annotation.Nullable;
import java.lang.reflect.Method;
import java.util.ArrayList;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.function.Supplier;

/**
 * Reflection bridge to TaCZ 1.2.0-hotfix2 API.
 * Weapon pool restricted strictly to pistols, shotguns, SMGs, and rifles (rifle, dmr, sniper).
 */
public final class TaczCompat {
    private static boolean initialized = false;
    private static boolean available = false;

    private static Method mGetAllCommonGunIndex;
    private static Method mGetCommonGunIndex;
    private static Method mGetCommonAmmoIndex;

    private static Method mGetIGunOrNull;
    private static Method mGetGunId;
    private static Method mGetCurrentAmmoCount;
    private static Method mSetCurrentAmmoCount;
    private static Method mHasBulletInBarrel;
    private static Method mSetBulletInBarrel;
    private static Method mSetHeatAmount;
    private static Method mSetOverheatLocked;

    private static Method mGunBuilderCreate;
    private static Method mGunBuilderSetId;
    private static Method mGunBuilderSetCount;
    private static Method mGunBuilderSetAmmoCount;
    private static Method mGunBuilderSetFireMode;
    private static Method mGunBuilderSetAmmoInBarrel;
    private static Method mGunBuilderBuild;

    private static Method mAmmoBuilderCreate;
    private static Method mAmmoBuilderSetId;
    private static Method mAmmoBuilderSetCount;
    private static Method mAmmoBuilderBuild;

    private static Method mFromLivingEntity;
    private static Method mOpInitialData;
    private static Method mOpDraw;
    private static Method mOpBolt;
    private static Method mOpAim;
    private static Method mOpShoot;
    private static Method mOpGetSynDrawCoolDown;
    private static Method mOpGetSynShootCoolDown;
    private static Method mOpGetSynIsBolting;
    private static Method mOpGetCacheProperty;

    private static Method mIndexGetType;
    private static Method mIndexGetGunData;
    private static Method mIndexGetBulletData;
    private static Method mAmmoIndexGetStackSize;

    private static Method mGunDataGetAmmoId;
    private static Method mGunDataGetAmmoAmount;
    private static Method mGunDataGetBolt;
    private static Method mGunDataGetFireModeSet;
    private static Method mGunDataGetReloadData;
    private static Method mGunDataGetChargeData;

    private static Method mReloadDataGetType;
    private static Method mBulletDataGetExplosionData;
    private static Method mExplosionDataIsExplode;

    private static List<ResourceLocation> cachedGunPool = null;
    private static List<ResourceLocation> cachedTradeAmmoPool = null;

    private TaczCompat() {}

    public static synchronized boolean isAvailable() {
        if (initialized) {
            return available;
        }
        initialized = true;
        if (!ModList.get().isLoaded("tacz")) {
            available = false;
            return false;
        }
        try {
            Class<?> timelessApi = Class.forName("com.tacz.guns.api.TimelessAPI");
            mGetAllCommonGunIndex = timelessApi.getMethod("getAllCommonGunIndex");
            mGetCommonGunIndex = timelessApi.getMethod("getCommonGunIndex", ResourceLocation.class);
            mGetCommonAmmoIndex = timelessApi.getMethod("getCommonAmmoIndex", ResourceLocation.class);

            Class<?> iGun = Class.forName("com.tacz.guns.api.item.IGun");
            mGetIGunOrNull = iGun.getMethod("getIGunOrNull", ItemStack.class);
            mGetGunId = iGun.getMethod("getGunId", ItemStack.class);
            mGetCurrentAmmoCount = iGun.getMethod("getCurrentAmmoCount", ItemStack.class);
            mSetCurrentAmmoCount = iGun.getMethod("setCurrentAmmoCount", ItemStack.class, int.class);
            mHasBulletInBarrel = iGun.getMethod("hasBulletInBarrel", ItemStack.class);
            mSetBulletInBarrel = iGun.getMethod("setBulletInBarrel", ItemStack.class, boolean.class);
            mSetHeatAmount = iGun.getMethod("setHeatAmount", ItemStack.class, float.class);
            mSetOverheatLocked = iGun.getMethod("setOverheatLocked", ItemStack.class, boolean.class);

            Class<?> fireModeCls = Class.forName("com.tacz.guns.api.item.gun.FireMode");
            Class<?> gunBuilder = Class.forName("com.tacz.guns.api.item.builder.GunItemBuilder");
            mGunBuilderCreate = gunBuilder.getMethod("create");
            mGunBuilderSetId = gunBuilder.getMethod("setId", ResourceLocation.class);
            mGunBuilderSetCount = gunBuilder.getMethod("setCount", int.class);
            mGunBuilderSetAmmoCount = gunBuilder.getMethod("setAmmoCount", int.class);
            mGunBuilderSetFireMode = gunBuilder.getMethod("setFireMode", fireModeCls);
            mGunBuilderSetAmmoInBarrel = gunBuilder.getMethod("setAmmoInBarrel", boolean.class);
            mGunBuilderBuild = gunBuilder.getMethod("build");

            Class<?> ammoBuilder = Class.forName("com.tacz.guns.api.item.builder.AmmoItemBuilder");
            mAmmoBuilderCreate = ammoBuilder.getMethod("create");
            mAmmoBuilderSetId = ammoBuilder.getMethod("setId", ResourceLocation.class);
            mAmmoBuilderSetCount = ammoBuilder.getMethod("setCount", int.class);
            mAmmoBuilderBuild = ammoBuilder.getMethod("build");

            Class<?> iGunOp = Class.forName("com.tacz.guns.api.entity.IGunOperator");
            mFromLivingEntity = iGunOp.getMethod("fromLivingEntity", LivingEntity.class);
            mOpInitialData = iGunOp.getMethod("initialData");
            mOpDraw = iGunOp.getMethod("draw", Supplier.class);
            mOpBolt = iGunOp.getMethod("bolt");
            mOpAim = iGunOp.getMethod("aim", boolean.class);
            mOpShoot = iGunOp.getMethod("shoot", Supplier.class, Supplier.class);
            mOpGetSynDrawCoolDown = iGunOp.getMethod("getSynDrawCoolDown");
            mOpGetSynShootCoolDown = iGunOp.getMethod("getSynShootCoolDown");
            mOpGetSynIsBolting = iGunOp.getMethod("getSynIsBolting");
            mOpGetCacheProperty = iGunOp.getMethod("getCacheProperty");

            Class<?> commonGunIndex = Class.forName("com.tacz.guns.resource.index.CommonGunIndex");
            mIndexGetType = commonGunIndex.getMethod("getType");
            mIndexGetGunData = commonGunIndex.getMethod("getGunData");
            mIndexGetBulletData = commonGunIndex.getMethod("getBulletData");

            Class<?> commonAmmoIndex = Class.forName("com.tacz.guns.resource.index.CommonAmmoIndex");
            mAmmoIndexGetStackSize = commonAmmoIndex.getMethod("getStackSize");

            Class<?> gunData = Class.forName("com.tacz.guns.resource.pojo.data.gun.GunData");
            mGunDataGetAmmoId = gunData.getMethod("getAmmoId");
            mGunDataGetAmmoAmount = gunData.getMethod("getAmmoAmount");
            mGunDataGetBolt = gunData.getMethod("getBolt");
            mGunDataGetFireModeSet = gunData.getMethod("getFireModeSet");
            mGunDataGetReloadData = gunData.getMethod("getReloadData");
            mGunDataGetChargeData = gunData.getMethod("getChargeData", fireModeCls);

            Class<?> reloadData = Class.forName("com.tacz.guns.resource.pojo.data.gun.GunReloadData");
            mReloadDataGetType = reloadData.getMethod("getType");

            Class<?> bulletData = Class.forName("com.tacz.guns.resource.pojo.data.gun.BulletData");
            mBulletDataGetExplosionData = bulletData.getMethod("getExplosionData");

            Class<?> explosionData = Class.forName("com.tacz.guns.resource.pojo.data.gun.ExplosionData");
            mExplosionDataIsExplode = explosionData.getMethod("isExplode");

            available = true;
            SurvivorMod.LOGGER.info("TaCZ API successfully hooked for Survivor Mod.");
        } catch (Throwable t) {
            available = false;
            SurvivorMod.LOGGER.error("Failed to initialize TaCZ reflection bridge", t);
        }
        return available;
    }

    public static boolean isTaczGun(ItemStack stack) {
        if (!isAvailable() || stack == null || stack.isEmpty()) {
            return false;
        }
        try {
            return mGetIGunOrNull.invoke(null, stack) != null;
        } catch (Throwable t) {
            return false;
        }
    }

    @Nullable
    public static ResourceLocation getGunId(ItemStack stack) {
        if (!isAvailable() || stack == null || stack.isEmpty()) {
            return null;
        }
        try {
            Object iGun = mGetIGunOrNull.invoke(null, stack);
            if (iGun == null) return null;
            return (ResourceLocation) mGetGunId.invoke(iGun, stack);
        } catch (Throwable t) {
            return null;
        }
    }

    public static String getGunType(@Nullable ResourceLocation gunId) {
        if (!isAvailable() || gunId == null) return "rifle";
        try {
            Optional<?> opt = (Optional<?>) mGetCommonGunIndex.invoke(null, gunId);
            if (opt.isPresent()) {
                Object type = mIndexGetType.invoke(opt.get());
                if (type != null) return type.toString();
            }
        } catch (Throwable ignored) {}
        return "rifle";
    }

    private static synchronized void ensurePoolsBuilt() {
        if (cachedGunPool != null && !cachedGunPool.isEmpty()) {
            return;
        }
        List<ResourceLocation> guns = new ArrayList<>();
        Set<ResourceLocation> ammos = new LinkedHashSet<>();
        try {
            @SuppressWarnings("unchecked")
            Set<Map.Entry<ResourceLocation, Object>> entries =
                    (Set<Map.Entry<ResourceLocation, Object>>) mGetAllCommonGunIndex.invoke(null);
            for (Map.Entry<ResourceLocation, Object> entry : entries) {
                ResourceLocation id = entry.getKey();
                Object index = entry.getValue();
                if (isGunSuitableForSurvivor(index)) {
                    guns.add(id);
                    Object gunData = mIndexGetGunData.invoke(index);
                    if (gunData != null) {
                        ResourceLocation ammoId = (ResourceLocation) mGunDataGetAmmoId.invoke(gunData);
                        if (ammoId != null) {
                            ammos.add(ammoId);
                        }
                    }
                }
            }
        } catch (Throwable t) {
            SurvivorMod.LOGGER.error("Failed to build TaCZ gun/ammo pools", t);
        }
        if (!guns.isEmpty()) {
            cachedGunPool = guns;
            cachedTradeAmmoPool = new ArrayList<>(ammos);
        }
    }

    private static boolean isGunSuitableForSurvivor(Object commonGunIndex) {
        try {
            String type = String.valueOf(mIndexGetType.invoke(commonGunIndex)).toLowerCase();
            // Только пистолеты, дробовики, ПП и винтовки (rifle, dmr, sniper)
            if (!"pistol".equals(type)
                    && !"shotgun".equals(type)
                    && !"smg".equals(type)
                    && !"rifle".equals(type)
                    && !"dmr".equals(type)
                    && !"sniper".equals(type)) {
                return false;
            }
            Object gunData = mIndexGetGunData.invoke(commonGunIndex);
            Object bulletData = mIndexGetBulletData.invoke(commonGunIndex);
            if (gunData == null || bulletData == null) {
                return false;
            }
            int ammoAmount = (int) mGunDataGetAmmoAmount.invoke(gunData);
            if (ammoAmount <= 0) {
                return false;
            }
            Object explosionData = mBulletDataGetExplosionData.invoke(bulletData);
            if (explosionData != null && (boolean) mExplosionDataIsExplode.invoke(explosionData)) {
                return false;
            }
            Object reloadData = mGunDataGetReloadData.invoke(gunData);
            if (reloadData != null) {
                Object feedType = mReloadDataGetType.invoke(reloadData);
                if (feedType != null && "INVENTORY".equals(feedType.toString())) {
                    return false;
                }
            }
            List<?> modes = (List<?>) mGunDataGetFireModeSet.invoke(gunData);
            if (modes == null || modes.isEmpty()) {
                return false;
            }
            Object chosenMode = pickPreferredFireMode(modes);
            if (chosenMode != null && mGunDataGetChargeData.invoke(gunData, chosenMode) != null) {
                return false;
            }
            return true;
        } catch (Throwable t) {
            return false;
        }
    }

    @Nullable
    private static Object pickPreferredFireMode(List<?> modes) {
        for (Object m : modes) {
            if ("AUTO".equals(m.toString())) return m;
        }
        for (Object m : modes) {
            if ("BURST".equals(m.toString())) return m;
        }
        for (Object m : modes) {
            if ("SEMI".equals(m.toString())) return m;
        }
        return modes.isEmpty() ? null : modes.get(0);
    }

    public static ItemStack createRandomGun(RandomSource random) {
        if (!isAvailable()) {
            return ItemStack.EMPTY;
        }
        ensurePoolsBuilt();
        if (cachedGunPool == null || cachedGunPool.isEmpty()) {
            return ItemStack.EMPTY;
        }
        ResourceLocation gunId = cachedGunPool.get(random.nextInt(cachedGunPool.size()));
        return createGunById(gunId);
    }

    public static ItemStack createGunById(ResourceLocation gunId) {
        if (!isAvailable() || gunId == null) {
            return ItemStack.EMPTY;
        }
        try {
            Optional<?> opt = (Optional<?>) mGetCommonGunIndex.invoke(null, gunId);
            if (opt.isEmpty()) {
                return ItemStack.EMPTY;
            }
            Object index = opt.get();
            Object gunData = mIndexGetGunData.invoke(index);
            int maxAmmo = Math.max(1, (int) mGunDataGetAmmoAmount.invoke(gunData));
            List<?> modes = (List<?>) mGunDataGetFireModeSet.invoke(gunData);
            Object mode = pickPreferredFireMode(modes);
            Object bolt = mGunDataGetBolt.invoke(gunData);
            boolean needsBarrel = bolt != null && !"OPEN_BOLT".equals(bolt.toString());

            Object builder = mGunBuilderCreate.invoke(null);
            mGunBuilderSetId.invoke(builder, gunId);
            mGunBuilderSetCount.invoke(builder, 1);
            mGunBuilderSetAmmoCount.invoke(builder, maxAmmo);
            if (mode != null) {
                mGunBuilderSetFireMode.invoke(builder, mode);
            }
            mGunBuilderSetAmmoInBarrel.invoke(builder, needsBarrel);
            return (ItemStack) mGunBuilderBuild.invoke(builder);
        } catch (Throwable t) {
            SurvivorMod.LOGGER.error("Failed to create TaCZ gun {}", gunId, t);
            return ItemStack.EMPTY;
        }
    }

    public static List<ResourceLocation> getTradeAmmoPool() {
        if (!isAvailable()) {
            return List.of();
        }
        ensurePoolsBuilt();
        return cachedTradeAmmoPool == null ? List.of() : cachedTradeAmmoPool;
    }

    public static int getAmmoStackSize(ResourceLocation ammoId) {
        if (!isAvailable() || ammoId == null) return 60;
        try {
            Optional<?> opt = (Optional<?>) mGetCommonAmmoIndex.invoke(null, ammoId);
            if (opt.isPresent()) {
                int size = (int) mAmmoIndexGetStackSize.invoke(opt.get());
                return Math.max(1, size);
            }
        } catch (Throwable ignored) {}
        return 60;
    }

    public static ItemStack createAmmoStack(ResourceLocation ammoId, int count) {
        if (!isAvailable() || ammoId == null || count <= 0) {
            return ItemStack.EMPTY;
        }
        try {
            int maxStack = getAmmoStackSize(ammoId);
            int clamped = Math.min(count, maxStack);
            Object builder = mAmmoBuilderCreate.invoke(null);
            mAmmoBuilderSetId.invoke(builder, ammoId);
            mAmmoBuilderSetCount.invoke(builder, clamped);
            return (ItemStack) mAmmoBuilderBuild.invoke(builder);
        } catch (Throwable t) {
            SurvivorMod.LOGGER.error("Failed to create TaCZ ammo {}", ammoId, t);
            return ItemStack.EMPTY;
        }
    }

    public static ItemStack createAmmoForGun(@Nullable ResourceLocation gunId, int count) {
        if (!isAvailable() || gunId == null || count <= 0) {
            return ItemStack.EMPTY;
        }
        try {
            Optional<?> opt = (Optional<?>) mGetCommonGunIndex.invoke(null, gunId);
            if (opt.isEmpty()) {
                return ItemStack.EMPTY;
            }
            Object gunData = mIndexGetGunData.invoke(opt.get());
            ResourceLocation ammoId = (ResourceLocation) mGunDataGetAmmoId.invoke(gunData);
            if (ammoId == null) {
                return ItemStack.EMPTY;
            }
            return createAmmoStack(ammoId, count);
        } catch (Throwable t) {
            SurvivorMod.LOGGER.error("Failed to create TaCZ ammo for gun {}", gunId, t);
            return ItemStack.EMPTY;
        }
    }

    public static void refillGun(ItemStack stack) {
        if (!isAvailable() || stack.isEmpty()) return;
        try {
            Object iGun = mGetIGunOrNull.invoke(null, stack);
            if (iGun == null) return;
            ResourceLocation gunId = (ResourceLocation) mGetGunId.invoke(iGun, stack);
            Optional<?> opt = (Optional<?>) mGetCommonGunIndex.invoke(null, gunId);
            if (opt.isEmpty()) return;
            Object gunData = mIndexGetGunData.invoke(opt.get());
            int maxAmmo = Math.max(1, (int) mGunDataGetAmmoAmount.invoke(gunData));
            Object bolt = mGunDataGetBolt.invoke(gunData);
            boolean needsBarrel = bolt != null && !"OPEN_BOLT".equals(bolt.toString());

            mSetCurrentAmmoCount.invoke(iGun, stack, maxAmmo);
            if (needsBarrel) {
                mSetBulletInBarrel.invoke(iGun, stack, true);
            }
        } catch (Throwable ignored) {}
    }

    public static void resetHeat(ItemStack stack) {
        if (!isAvailable() || stack.isEmpty()) return;
        try {
            Object iGun = mGetIGunOrNull.invoke(null, stack);
            if (iGun == null) return;
            mSetHeatAmount.invoke(iGun, stack, 0.0F);
            mSetOverheatLocked.invoke(iGun, stack, false);
        } catch (Throwable ignored) {}
    }

    public static boolean hasAmmoLoaded(ItemStack stack) {
        if (!isAvailable() || stack.isEmpty()) return false;
        try {
            Object iGun = mGetIGunOrNull.invoke(null, stack);
            if (iGun == null) return false;
            int mag = (int) mGetCurrentAmmoCount.invoke(iGun, stack);
            boolean barrel = (boolean) mHasBulletInBarrel.invoke(iGun, stack);
            return mag > 0 || barrel;
        } catch (Throwable t) {
            return false;
        }
    }

    public static void initAndDraw(LivingEntity entity) {
        if (!isAvailable()) return;
        try {
            Object op = mFromLivingEntity.invoke(null, entity);
            if (op == null) return;
            mOpInitialData.invoke(op);
            mOpDraw.invoke(op, (Supplier<ItemStack>) entity::getMainHandItem);
        } catch (Throwable ignored) {}
    }

    public static void drawGun(LivingEntity entity) {
        if (!isAvailable()) return;
        try {
            Object op = mFromLivingEntity.invoke(null, entity);
            if (op == null) return;
            mOpDraw.invoke(op, (Supplier<ItemStack>) entity::getMainHandItem);
        } catch (Throwable ignored) {}
    }

    public static boolean hasCacheProperty(LivingEntity entity) {
        if (!isAvailable()) return false;
        try {
            Object op = mFromLivingEntity.invoke(null, entity);
            return op != null && mOpGetCacheProperty.invoke(op) != null;
        } catch (Throwable t) {
            return false;
        }
    }

    public static long getDrawCooldown(LivingEntity entity) {
        if (!isAvailable()) return 0L;
        try {
            Object op = mFromLivingEntity.invoke(null, entity);
            return op == null ? 0L : (long) mOpGetSynDrawCoolDown.invoke(op);
        } catch (Throwable t) {
            return 0L;
        }
    }

    public static long getShootCooldown(LivingEntity entity) {
        if (!isAvailable()) return 0L;
        try {
            Object op = mFromLivingEntity.invoke(null, entity);
            return op == null ? 0L : (long) mOpGetSynShootCoolDown.invoke(op);
        } catch (Throwable t) {
            return 0L;
        }
    }

    public static boolean isBolting(LivingEntity entity) {
        if (!isAvailable()) return false;
        try {
            Object op = mFromLivingEntity.invoke(null, entity);
            return op != null && (boolean) mOpGetSynIsBolting.invoke(op);
        } catch (Throwable t) {
            return false;
        }
    }

    public static void bolt(LivingEntity entity) {
        if (!isAvailable()) return;
        try {
            Object op = mFromLivingEntity.invoke(null, entity);
            if (op != null) {
                mOpBolt.invoke(op);
            }
        } catch (Throwable ignored) {}
    }

    public static void setAiming(LivingEntity entity, boolean aim) {
        if (!isAvailable()) return;
        try {
            Object op = mFromLivingEntity.invoke(null, entity);
            if (op != null) {
                mOpAim.invoke(op, aim);
            }
        } catch (Throwable ignored) {}
    }

    public static String shoot(LivingEntity entity, float pitch, float yaw) {
        if (!isAvailable()) return "UNKNOWN_FAIL";
        try {
            Object op = mFromLivingEntity.invoke(null, entity);
            if (op == null) return "UNKNOWN_FAIL";
            Supplier<Float> pitchSup = () -> pitch;
            Supplier<Float> yawSup = () -> yaw;
            Object res = mOpShoot.invoke(op, pitchSup, yawSup);
            return res == null ? "UNKNOWN_FAIL" : res.toString();
        } catch (Throwable t) {
            return "UNKNOWN_FAIL";
        }
    }
}
