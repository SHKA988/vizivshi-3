package com.custom.survivormod;

import net.minecraft.core.BlockPos;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.syncher.EntityDataAccessor;
import net.minecraft.network.syncher.EntityDataSerializers;
import net.minecraft.network.syncher.SynchedEntityData;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.util.RandomSource;
import net.minecraft.world.DifficultyInstance;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.EntityDimensions;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.MobSpawnType;
import net.minecraft.world.entity.PathfinderMob;
import net.minecraft.world.entity.Pose;
import net.minecraft.world.entity.SpawnGroupData;
import net.minecraft.world.entity.ai.attributes.AttributeSupplier;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.ai.goal.FloatGoal;
import net.minecraft.world.entity.ai.goal.Goal;
import net.minecraft.world.entity.ai.goal.LookAtPlayerGoal;
import net.minecraft.world.entity.ai.goal.MeleeAttackGoal;
import net.minecraft.world.entity.ai.goal.OpenDoorGoal;
import net.minecraft.world.entity.ai.goal.RandomLookAroundGoal;
import net.minecraft.world.entity.ai.goal.WaterAvoidingRandomStrollGoal;
import net.minecraft.world.entity.ai.goal.target.HurtByTargetGoal;
import net.minecraft.world.entity.ai.goal.target.NearestAttackableTargetGoal;
import net.minecraft.world.entity.ai.navigation.GroundPathNavigation;
import net.minecraft.world.entity.monster.Creeper;
import net.minecraft.world.entity.monster.EnderMan;
import net.minecraft.world.entity.monster.Monster;
import net.minecraft.world.entity.monster.Pillager;
import net.minecraft.world.entity.monster.Zombie;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.trading.Merchant;
import net.minecraft.world.item.trading.MerchantOffer;
import net.minecraft.world.item.trading.MerchantOffers;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.ServerLevelAccessor;

import javax.annotation.Nullable;
import java.util.EnumSet;
import java.util.List;

public class SurvivorEntity extends PathfinderMob implements Merchant {
    public static final int SKIN_COUNT = 6;
    private static final float HOSTILE_TO_PLAYER_CHANCE = 0.10F;   // 10%
    private static final float DEATH_AMMO_DROP_CHANCE = 0.05F;     // 5% шанс дропа 1-7 патронов
    private static final float DEATH_FOOD_DROP_CHANCE = 0.06F;     // 6% шанс дропа 1-3 еды

    private static final EntityDataAccessor<Integer> SKIN_VARIANT =
            SynchedEntityData.defineId(SurvivorEntity.class, EntityDataSerializers.INT);
    private static final EntityDataAccessor<Boolean> HOSTILE_TO_PLAYER =
            SynchedEntityData.defineId(SurvivorEntity.class, EntityDataSerializers.BOOLEAN);

    // Еда для торговли (сладкие ягоды исключены)
    private static final Item[] GOOD_FOOD = {
            Items.COOKED_BEEF,
            Items.COOKED_PORKCHOP,
            Items.COOKED_MUTTON,
            Items.COOKED_CHICKEN,
            Items.COOKED_SALMON,
            Items.GOLDEN_CARROT,
            Items.PUMPKIN_PIE
    };

    private static final Item[] STANDARD_FOOD = {
            Items.BREAD,
            Items.BAKED_POTATO,
            Items.COOKED_COD,
            Items.COOKED_RABBIT,
            Items.APPLE,
            Items.CARROT
    };

    private static final Item[] LIGHT_FOOD = {
            Items.COOKIE,
            Items.MELON_SLICE,
            Items.DRIED_KELP,
            Items.BEETROOT
    };

    // Еда для дропа после смерти (6% шанс, 1-3 шт.)
    private static final Item[] DEATH_DROP_FOOD = {
            Items.COOKED_BEEF,    // Стейк
            Items.SWEET_BERRIES,  // Сладкие ягоды
            Items.BAKED_POTATO,   // Печёный картофель
            Items.CARROT,         // Морковь
            Items.APPLE,          // Яблоко
            Items.BREAD           // Хлеб
    };

    @Nullable
    private Player tradingPlayer;
    @Nullable
    private MerchantOffers offers;
    private boolean initializedAttributes = false;

    @Nullable
    private ResourceLocation savedGunId;
    private boolean villageGuard = false;
    @Nullable
    private BlockPos villageCenter;
    private int villageRadius = 36;

    // Таймер ухода как у странствующего торговца (0 = постоянный моб, >0 = странствующий)
    private int despawnDelay = 0;

    public SurvivorEntity(EntityType<? extends PathfinderMob> type, Level level) {
        super(type, level);
        if (this.getNavigation() instanceof GroundPathNavigation nav) {
            nav.setCanOpenDoors(true);
        }
        this.setDropChance(EquipmentSlot.MAINHAND, 0.0F);
        this.setDropChance(EquipmentSlot.OFFHAND, 0.0F);
    }

    public static AttributeSupplier.Builder createAttributes() {
        return PathfinderMob.createMobAttributes()
                .add(Attributes.MAX_HEALTH, 20.0D) // 10 сердец
                .add(Attributes.MOVEMENT_SPEED, 0.31D)
                .add(Attributes.FOLLOW_RANGE, 32.0D)
                .add(Attributes.ATTACK_DAMAGE, 3.0D);
    }

    @Override
    protected void defineSynchedData() {
        super.defineSynchedData();
        this.entityData.define(SKIN_VARIANT, 0);
        this.entityData.define(HOSTILE_TO_PLAYER, false);
    }

    @Override
    protected void registerGoals() {
        this.goalSelector.addGoal(0, new FloatGoal(this));
        this.goalSelector.addGoal(1, new TradeWithPlayerGoal(this));
        this.goalSelector.addGoal(2, new OpenDoorGoal(this, true));
        this.goalSelector.addGoal(3, new SurvivorGunAttackGoal(this, 1.05D, 28.0F));
        this.goalSelector.addGoal(4, new MeleeAttackGoal(this, 1.1D, false) {
            @Override
            public boolean canUse() {
                return !SurvivorEntity.this.isTrading()
                        && !TaczCompat.isTaczGun(SurvivorEntity.this.getMainHandItem())
                        && super.canUse();
            }
        });
        this.goalSelector.addGoal(5, new VillagePatrolGoal(this, 0.90D));
        this.goalSelector.addGoal(6, new WaterAvoidingRandomStrollGoal(this, 0.85D) {
            @Override
            public boolean canUse() {
                return !SurvivorEntity.this.isVillageGuard() && super.canUse();
            }
        });
        this.goalSelector.addGoal(7, new LookAtPlayerGoal(this, Player.class, 8.0F));
        this.goalSelector.addGoal(8, new RandomLookAroundGoal(this));

        this.targetSelector.addGoal(1, new HurtByTargetGoal(this) {
            @Override
            public boolean canUse() {
                if (this.mob.getLastHurtByMob() instanceof SurvivorEntity) {
                    return false;
                }
                return super.canUse();
            }
        });
        // Всегда агрессивны к зомби и разбойникам
        this.targetSelector.addGoal(2, new NearestAttackableTargetGoal<>(this, Zombie.class, true));
        this.targetSelector.addGoal(2, new NearestAttackableTargetGoal<>(this, Pillager.class, true));
        // Охрана деревни: защищают деревню от всех враждебных монстров (кроме криперов и эндерменов)
        this.targetSelector.addGoal(2, new NearestAttackableTargetGoal<>(
                this,
                Monster.class,
                10,
                true,
                false,
                entity -> this.isVillageGuard()
                        && !(entity instanceof Creeper)
                        && !(entity instanceof EnderMan)
        ));
        // С шансом 10% агрессивен к игроку
        this.targetSelector.addGoal(3, new NearestAttackableTargetGoal<>(
                this,
                Player.class,
                10,
                true,
                false,
                entity -> this.isHostileToPlayer()
        ));
    }

    @Override
    protected float getStandingEyeHeight(Pose pose, EntityDimensions dimensions) {
        return pose == Pose.CROUCHING ? 1.27F : 1.62F;
    }

    @Override
    public boolean removeWhenFarAway(double distanceToClosestPlayer) {
        return false;
    }

    public int getSkinVariant() {
        return this.entityData.get(SKIN_VARIANT);
    }

    public void setSkinVariant(int variant) {
        this.entityData.set(SKIN_VARIANT, Math.floorMod(variant, SKIN_COUNT));
    }

    /**
     * Скины 1, 3 и 5 имеют тонкие руки (Alex / slim),
     * скины 0, 2 и 4 — классические (Steve / wide).
     */
    public boolean isSlim() {
        int v = getSkinVariant();
        return v == 1 || v == 3 || v == 5;
    }

    public boolean isHostileToPlayer() {
        return this.entityData.get(HOSTILE_TO_PLAYER);
    }

    public void setHostileToPlayer(boolean hostile) {
        this.entityData.set(HOSTILE_TO_PLAYER, hostile);
    }

    public void assignVillageGuard(BlockPos center, int radius) {
        this.villageGuard = true;
        this.villageCenter = center.immutable();
        this.villageRadius = Math.max(16, Math.min(64, radius));
        this.despawnDelay = 0; // Охранники деревни не деспавнятся
    }

    public boolean isVillageGuard() {
        return this.villageGuard;
    }

    @Nullable
    public BlockPos getVillageCenter() {
        return this.villageCenter;
    }

    public int getVillageRadius() {
        return this.villageRadius;
    }

    public void setDespawnDelay(int ticks) {
        this.despawnDelay = Math.max(0, ticks);
    }

    public int getDespawnDelay() {
        return this.despawnDelay;
    }

    public boolean isTrading() {
        return this.tradingPlayer != null;
    }

    public void stopTrading() {
        this.setTradingPlayer(null);
    }

    @Nullable
    @Override
    public SpawnGroupData finalizeSpawn(ServerLevelAccessor level,
                                        DifficultyInstance difficulty,
                                        MobSpawnType spawnType,
                                        @Nullable SpawnGroupData spawnGroupData,
                                        @Nullable CompoundTag dataTag) {
        SpawnGroupData data = super.finalizeSpawn(level, difficulty, spawnType, spawnGroupData, dataTag);
        initializeSurvivor(level.getRandom());
        return data;
    }

    private void initializeSurvivor(RandomSource random) {
        if (!this.initializedAttributes) {
            this.initializedAttributes = true;
            this.setSkinVariant(random.nextInt(SKIN_COUNT));
            this.setHostileToPlayer(random.nextFloat() < HOSTILE_TO_PLAYER_CHANCE);
        }
        equipRandomTaczGun(random);
        if (this.offers == null) {
            this.offers = generateTradeOffers(random);
        }
        this.setDropChance(EquipmentSlot.MAINHAND, 0.0F);
        this.setDropChance(EquipmentSlot.OFFHAND, 0.0F);
    }

    public void equipRandomTaczGun(RandomSource random) {
        if (!TaczCompat.isAvailable()) return;
        if (!TaczCompat.isTaczGun(this.getMainHandItem())) {
            ItemStack gun = this.savedGunId != null
                    ? TaczCompat.createGunById(this.savedGunId)
                    : ItemStack.EMPTY;
            if (gun.isEmpty()) {
                gun = TaczCompat.createRandomGun(random);
            }
            if (!gun.isEmpty()) {
                this.setItemSlot(EquipmentSlot.MAINHAND, gun);
            }
        }
        ItemStack current = this.getMainHandItem();
        if (TaczCompat.isTaczGun(current)) {
            this.savedGunId = TaczCompat.getGunId(current);
            TaczCompat.initAndDraw(this);
        }
    }

    @Override
    public void tick() {
        super.tick();
        if (!this.level().isClientSide()) {
            if (!this.initializedAttributes) {
                initializeSurvivor(this.random);
            } else if (!TaczCompat.isTaczGun(this.getMainHandItem()) && TaczCompat.isAvailable()) {
                equipRandomTaczGun(this.random);
            }

            if (this.tradingPlayer != null) {
                if (!this.tradingPlayer.isAlive()
                        || this.tradingPlayer.distanceToSqr(this) > 64.0D
                        || this.isHostileToPlayer()) {
                    this.stopTrading();
                }
            }

            // Таймер деспавна для странствующих Выживших (как у странствующего торговца)
            if (this.despawnDelay > 0 && !this.villageGuard && !this.isTrading() && this.getTarget() == null) {
                if (--this.despawnDelay == 0) {
                    this.discard();
                }
            }
        }
    }

    @Override
    protected InteractionResult mobInteract(Player player, InteractionHand hand) {
        if (hand != InteractionHand.MAIN_HAND) {
            return InteractionResult.PASS;
        }
        if (!this.isAlive() || this.isTrading() || this.isHostileToPlayer() || this.getTarget() == player) {
            return InteractionResult.PASS;
        }
        if (!this.level().isClientSide()) {
            MerchantOffers currentOffers = this.getOffers();
            if (!currentOffers.isEmpty()) {
                this.setTradingPlayer(player);
                this.openTradingScreen(player, this.getDisplayName(), 1);
            }
        }
        return InteractionResult.sidedSuccess(this.level().isClientSide());
    }

    @Override
    public boolean hurt(DamageSource source, float amount) {
        if (source.getEntity() instanceof SurvivorEntity) {
            return false;
        }
        boolean result = super.hurt(source, amount);
        if (result && !this.level().isClientSide()) {
            this.stopTrading();
        }
        return result;
    }

    @Override
    public void die(DamageSource damageSource) {
        this.stopTrading();
        super.die(damageSource);
    }

    @Override
    protected void dropCustomDeathLoot(DamageSource source, int looting, boolean recentlyHit) {
        super.dropCustomDeathLoot(source, looting, recentlyHit);
        if (this.level().isClientSide()) {
            return;
        }

        // Шанс 5%: выпадение от 1 до 7 патронов (от оружия выжившего)
        if (this.random.nextFloat() < DEATH_AMMO_DROP_CHANCE && TaczCompat.isAvailable()) {
            int ammoCount = 1 + this.random.nextInt(7); // 1..7
            ResourceLocation gunId = TaczCompat.getGunId(this.getMainHandItem());
            if (gunId == null) {
                gunId = this.savedGunId;
            }
            ItemStack ammoDrop = TaczCompat.createAmmoForGun(gunId, ammoCount);
            if (ammoDrop.isEmpty()) {
                List<ResourceLocation> pool = TaczCompat.getTradeAmmoPool();
                if (!pool.isEmpty()) {
                    ResourceLocation randomAmmo = pool.get(this.random.nextInt(pool.size()));
                    ammoDrop = TaczCompat.createAmmoStack(randomAmmo, ammoCount);
                }
            }
            if (!ammoDrop.isEmpty()) {
                this.spawnAtLocation(ammoDrop);
            }
        }

        // Шанс 6%: выпадение от 1 до 3 еды из заданного списка
        if (this.random.nextFloat() < DEATH_FOOD_DROP_CHANCE) {
            int foodCount = 1 + this.random.nextInt(3); // 1..3
            Item food = DEATH_DROP_FOOD[this.random.nextInt(DEATH_DROP_FOOD.length)];
            this.spawnAtLocation(new ItemStack(food, foodCount));
        }
    }

    /**
     * Запрещает случайный биомный спавн — моб появляется только в деревнях,
     * через спавнер странствующих Выживших, яйцо призыва или команды.
     */
    public static boolean checkSurvivorSpawnRules(EntityType<SurvivorEntity> type,
                                                  ServerLevelAccessor level,
                                                  MobSpawnType spawnType,
                                                  BlockPos pos,
                                                  RandomSource random) {
        return spawnType == MobSpawnType.SPAWN_EGG
                || spawnType == MobSpawnType.COMMAND
                || spawnType == MobSpawnType.EVENT
                || spawnType == MobSpawnType.STRUCTURE;
    }

    // --- Торговля (Merchant) ---

    private MerchantOffers generateTradeOffers(RandomSource random) {
        MerchantOffers list = new MerchantOffers();
        List<ResourceLocation> ammoPool = TaczCompat.getTradeAmmoPool();
        if (ammoPool.isEmpty()) {
            return list;
        }

        int offerCount = 1 + random.nextInt(4); // от 1 до 4 торгов
        for (int i = 0; i < offerCount; i++) {
            boolean buyAmmoWithFood;
            if (offerCount == 1) {
                buyAmmoWithFood = random.nextBoolean();
            } else if (i == 0) {
                buyAmmoWithFood = true;  // Еда -> Патроны
            } else if (i == 1) {
                buyAmmoWithFood = false; // Патроны -> Еда
            } else {
                buyAmmoWithFood = random.nextBoolean();
            }

            ResourceLocation ammoId = ammoPool.get(random.nextInt(ammoPool.size()));
            int ammoStackLimit = TaczCompat.getAmmoStackSize(ammoId);

            int ammoCount;
            if (ammoStackLimit >= 50) {
                ammoCount = 8 + random.nextInt(9);  // 8-16 патронов
            } else if (ammoStackLimit >= 36) {
                ammoCount = 5 + random.nextInt(6);  // 5-10 патронов
            } else {
                ammoCount = 3 + random.nextInt(4);  // 3-6 патронов
            }
            ItemStack ammoStack = TaczCompat.createAmmoStack(ammoId, ammoCount);
            if (ammoStack.isEmpty()) continue;

            ItemStack foodStack = createReasonableFoodStack(random);
            int maxUses = 6 + random.nextInt(7); // 6-12 обменов

            if (buyAmmoWithFood) {
                list.add(new MerchantOffer(foodStack, ammoStack, maxUses, 2, 0.05F));
            } else {
                list.add(new MerchantOffer(ammoStack, foodStack, maxUses, 2, 0.05F));
            }
        }
        return list;
    }

    private ItemStack createReasonableFoodStack(RandomSource random) {
        int tier = random.nextInt(3);
        if (tier == 0) {
            Item item = GOOD_FOOD[random.nextInt(GOOD_FOOD.length)];
            return new ItemStack(item, 2 + random.nextInt(3)); // 2-4 шт.
        } else if (tier == 1) {
            Item item = STANDARD_FOOD[random.nextInt(STANDARD_FOOD.length)];
            return new ItemStack(item, 4 + random.nextInt(4)); // 4-7 шт.
        } else {
            Item item = LIGHT_FOOD[random.nextInt(LIGHT_FOOD.length)];
            return new ItemStack(item, 6 + random.nextInt(5)); // 6-10 шт.
        }
    }

    @Override
    public void setTradingPlayer(@Nullable Player player) {
        this.tradingPlayer = player;
    }

    @Nullable
    @Override
    public Player getTradingPlayer() {
        return this.tradingPlayer;
    }

    @Override
    public MerchantOffers getOffers() {
        if (this.offers == null) {
            this.offers = generateTradeOffers(this.random);
        }
        return this.offers;
    }

    @Override
    public void overrideOffers(MerchantOffers offers) {
        this.offers = offers;
    }

    @Override
    public void notifyTrade(MerchantOffer offer) {
        offer.increaseUses();
        this.ambientSoundTime = -this.getAmbientSoundInterval();
        if (this.level() instanceof ServerLevel) {
            this.playSound(this.getNotifyTradeSound(), 1.0F, 1.0F);
        }
    }

    @Override
    public void notifyTradeUpdated(ItemStack stack) {
        if (!this.level().isClientSide() && this.ambientSoundTime > -this.getAmbientSoundInterval() + 20) {
            this.ambientSoundTime = -this.getAmbientSoundInterval();
            this.playSound(stack.isEmpty() ? SoundEvents.VILLAGER_NO : SoundEvents.VILLAGER_YES, 1.0F, 1.0F);
        }
    }

    @Override
    public int getVillagerXp() {
        return 0;
    }

    @Override
    public void overrideXp(int xp) {}

    @Override
    public boolean showProgressBar() {
        return false;
    }

    @Override
    public SoundEvent getNotifyTradeSound() {
        return SoundEvents.VILLAGER_YES;
    }

    @Override
    public boolean isClientSide() {
        return this.level().isClientSide();
    }

    // --- Сохранение в NBT ---

    @Override
    public void addAdditionalSaveData(CompoundTag tag) {
        super.addAdditionalSaveData(tag);
        tag.putBoolean("SurvivorInitialized", this.initializedAttributes);
        tag.putInt("SkinVariant", this.getSkinVariant());
        tag.putBoolean("HostileToPlayer", this.isHostileToPlayer());
        tag.putInt("DespawnDelay", this.despawnDelay);
        if (this.savedGunId != null) {
            tag.putString("SavedGunId", this.savedGunId.toString());
        }
        tag.putBoolean("IsVillageGuard", this.villageGuard);
        tag.putInt("VillageRadius", this.villageRadius);
        if (this.villageCenter != null) {
            tag.putInt("VillageCenterX", this.villageCenter.getX());
            tag.putInt("VillageCenterY", this.villageCenter.getY());
            tag.putInt("VillageCenterZ", this.villageCenter.getZ());
        }
        if (this.offers != null) {
            tag.put("Offers", this.offers.createTag());
        }
    }

    @Override
    public void readAdditionalSaveData(CompoundTag tag) {
        super.readAdditionalSaveData(tag);
        this.initializedAttributes = tag.getBoolean("SurvivorInitialized");
        if (tag.contains("SkinVariant")) {
            this.setSkinVariant(tag.getInt("SkinVariant"));
        }
        if (tag.contains("HostileToPlayer")) {
            this.setHostileToPlayer(tag.getBoolean("HostileToPlayer"));
        }
        if (tag.contains("DespawnDelay")) {
            this.despawnDelay = Math.max(0, tag.getInt("DespawnDelay"));
        }
        if (tag.contains("SavedGunId")) {
            this.savedGunId = ResourceLocation.tryParse(tag.getString("SavedGunId"));
        }
        this.villageGuard = tag.getBoolean("IsVillageGuard");
        if (tag.contains("VillageRadius")) {
            this.villageRadius = Math.max(16, Math.min(64, tag.getInt("VillageRadius")));
        }
        if (tag.contains("VillageCenterX") && tag.contains("VillageCenterY") && tag.contains("VillageCenterZ")) {
            this.villageCenter = new BlockPos(
                    tag.getInt("VillageCenterX"),
                    tag.getInt("VillageCenterY"),
                    tag.getInt("VillageCenterZ")
            );
        }
        if (tag.contains("Offers", 10)) {
            this.offers = new MerchantOffers(tag.getCompound("Offers"));
        }
    }

    @Override
    protected SoundEvent getHurtSound(DamageSource source) {
        return SoundEvents.PLAYER_HURT;
    }

    @Override
    protected SoundEvent getDeathSound() {
        return SoundEvents.PLAYER_DEATH;
    }

    private static class TradeWithPlayerGoal extends Goal {
        private final SurvivorEntity survivor;

        public TradeWithPlayerGoal(SurvivorEntity survivor) {
            this.survivor = survivor;
            this.setFlags(EnumSet.of(Flag.JUMP, Flag.MOVE, Flag.LOOK));
        }

        @Override
        public boolean canUse() {
            if (!this.survivor.isAlive() || this.survivor.isInWater() || this.survivor.hurtMarked) {
                return false;
            }
            Player player = this.survivor.getTradingPlayer();
            return player != null && this.survivor.distanceToSqr(player) <= 36.0D && player.containerMenu != null;
        }

        @Override
        public void start() {
            this.survivor.getNavigation().stop();
        }

        @Override
        public void tick() {
            Player player = this.survivor.getTradingPlayer();
            if (player != null) {
                this.survivor.getLookControl().setLookAt(player, 30.0F, 30.0F);
            }
        }

        @Override
        public void stop() {
            this.survivor.stopTrading();
        }
    }
}
