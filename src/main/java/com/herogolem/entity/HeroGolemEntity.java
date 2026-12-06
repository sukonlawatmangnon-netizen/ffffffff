package com.herogolem.entity;

import com.herogolem.registry.ModItems;
import net.minecraft.ChatFormatting;
import net.minecraft.core.BlockPos;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;
import net.minecraft.network.syncher.EntityDataAccessor;
import net.minecraft.network.syncher.EntityDataSerializers;
import net.minecraft.network.syncher.SynchedEntityData;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.tags.DamageTypeTags;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.NeutralMob;
import net.minecraft.world.entity.ai.attributes.Attribute;
import net.minecraft.world.entity.ai.attributes.AttributeInstance;
import net.minecraft.world.entity.ai.attributes.AttributeModifier;
import net.minecraft.world.entity.ai.attributes.AttributeSupplier;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.ai.goal.LookAtPlayerGoal;
import net.minecraft.world.entity.ai.goal.MeleeAttackGoal;
import net.minecraft.world.entity.ai.goal.MoveTowardsRestrictionGoal;
import net.minecraft.world.entity.ai.goal.RandomLookAroundGoal;
import net.minecraft.world.entity.ai.goal.target.HurtByTargetGoal;
import net.minecraft.world.entity.ai.goal.target.NearestAttackableTargetGoal;
import net.minecraft.world.entity.animal.IronGolem;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.entity.monster.Enemy;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ArmorItem;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import org.jetbrains.annotations.Nullable;

import java.util.Comparator;
import java.util.List;
import java.util.UUID;

/**
 * วีรบุรุษ - the Hero Golem.
 *
 * Extends the vanilla {@link IronGolem} so we can re-use its model, animations and sounds.
 *
 * Life-cycle:
 *   DORMANT  -> sleeps in the village cave (invulnerable, no AI). Right-click with 30 iron blocks to awaken.
 *   AWAKENED -> 600 HP knight. Heal with iron ingots (each heal makes him very slightly weaker),
 *               tell him to FOLLOW / GUARD / STAY with an empty hand, equip armour, upgrade him.
 *   LAST STAND -> when he is about to break he throws his sword to you, says a line, then rushes the
 *               monster he is fighting and self-destructs.
 *   ULTIMATE -> Soul Orb: final form, cracked body, huge power, then he dies leaving a flower.
 */
public class HeroGolemEntity extends IronGolem {

    /* ---------------- tuning ---------------- */
    public static final int AWAKEN_COST = 30;                 // iron BLOCKS
    public static final double BASE_HEALTH = 600.0D;
    public static final float HEAL_AMOUNT = 100.0F;           // per iron ingot
    public static final double WEAKNESS_HEALTH_PER_HEAL = 5.0D;   // max HP lost per heal
    public static final double WEAKNESS_DAMAGE_PER_HEAL = 0.1D;   // attack lost per heal
    public static final int WEAKNESS_CAP = 60;                // after 60 heals no further weakening
    public static final float LAST_STAND_RATIO = 0.08F;       // below 8% HP => last stand
    public static final float SACRIFICE_DAMAGE = 120.0F;
    public static final int ULTIMATE_DURATION = 20 * 45;      // 45 s of final power
    public static final int FINAL_WORDS_TICKS = 20 * 5;       // 5 s kneeling + last words
    public static final int MAX_LEVEL = 3;
    private static final int[] UPGRADE_COST = {8, 4, 1};       // diamond / netherite ingot / nether star
    private static final int[] UPGRADE_KILLS = {25, 75, 150};  // condition: kills made by the Hero

    public static final int MODE_FOLLOW = 0;
    public static final int MODE_GUARD = 1;
    public static final int MODE_STAY = 2;

    private static final EntityDataAccessor<Boolean> DATA_AWAKENED = SynchedEntityData.defineId(HeroGolemEntity.class, EntityDataSerializers.BOOLEAN);
    private static final EntityDataAccessor<Boolean> DATA_ULTIMATE = SynchedEntityData.defineId(HeroGolemEntity.class, EntityDataSerializers.BOOLEAN);
    private static final EntityDataAccessor<Boolean> DATA_SACRIFICING = SynchedEntityData.defineId(HeroGolemEntity.class, EntityDataSerializers.BOOLEAN);
    private static final EntityDataAccessor<Integer> DATA_MODE = SynchedEntityData.defineId(HeroGolemEntity.class, EntityDataSerializers.INT);
    private static final EntityDataAccessor<Integer> DATA_LEVEL = SynchedEntityData.defineId(HeroGolemEntity.class, EntityDataSerializers.INT);

    private static final UUID MOD_HEALTH = UUID.fromString("a3c1d6a0-5f1e-4b6a-9d11-0000000000a1");
    private static final UUID MOD_ATTACK = UUID.fromString("a3c1d6a0-5f1e-4b6a-9d11-0000000000a2");
    private static final UUID MOD_ARMOR = UUID.fromString("a3c1d6a0-5f1e-4b6a-9d11-0000000000a3");
    private static final UUID MOD_ULT_ATTACK = UUID.fromString("a3c1d6a0-5f1e-4b6a-9d11-0000000000a4");
    private static final UUID MOD_ULT_SPEED = UUID.fromString("a3c1d6a0-5f1e-4b6a-9d11-0000000000a5");

    @Nullable private UUID ownerUUID;
    @Nullable private BlockPos guardPos;
    private int healCount;
    private int kills;
    private int ultimateTicks;
    private int finalTicks;
    private int sacrificeTicks;
    private int attackCooldown;

    public HeroGolemEntity(EntityType<? extends IronGolem> type, Level level) {
        super(type, level);
        this.setPersistenceRequired();
        this.xpReward = 0;
        this.setNoAi(true); // dormant until awakened (readAdditionalSaveData fixes this on load)
    }

    /** Vanilla speed (0.25), 600 HP, full knockback resistance. */
    public static AttributeSupplier.Builder createHeroAttributes() {
        return Mob.createMobAttributes()
                .add(Attributes.MAX_HEALTH, BASE_HEALTH)
                .add(Attributes.MOVEMENT_SPEED, 0.25D)
                .add(Attributes.KNOCKBACK_RESISTANCE, 1.0D)
                .add(Attributes.ATTACK_DAMAGE, 6.0D)       // + 9 from the Hero Sword = 15 (same as an iron golem)
                .add(Attributes.ARMOR, 6.0D)
                .add(Attributes.FOLLOW_RANGE, 40.0D);
    }

    /* ====================================================================== */
    /*  Data / state                                                          */
    /* ====================================================================== */

    @Override
    protected void defineSynchedData() {
        super.defineSynchedData();
        this.entityData.define(DATA_AWAKENED, false);
        this.entityData.define(DATA_ULTIMATE, false);
        this.entityData.define(DATA_SACRIFICING, false);
        this.entityData.define(DATA_MODE, MODE_FOLLOW);
        this.entityData.define(DATA_LEVEL, 0);
    }

    public boolean isAwakened() { return this.entityData.get(DATA_AWAKENED); }
    public boolean isUltimate() { return this.entityData.get(DATA_ULTIMATE); }
    public boolean isSacrificing() { return this.entityData.get(DATA_SACRIFICING); }
    public int getMode() { return this.entityData.get(DATA_MODE); }
    public int getUpgradeLevel() { return this.entityData.get(DATA_LEVEL); }
    public boolean isActiveHero() { return isAwakened() && !isSacrificing() && finalTicks <= 0; }

    @Nullable
    public Player getOwnerPlayer() {
        return ownerUUID == null ? null : this.level().getPlayerByUUID(ownerUUID);
    }

    public boolean isOwner(Entity e) {
        return ownerUUID != null && e.getUUID().equals(ownerUUID);
    }

    /** "ทุกครั้งที่เลือดของผู้เล่นกำลังจะหมด" - the player is close to dying. */
    public boolean isOwnerInDanger(Player owner) {
        return owner.getHealth() <= Math.max(7.0F, owner.getMaxHealth() * 0.3F);
    }

    public void addKill() {
        this.kills++;
    }

    @Override
    public boolean removeWhenFarAway(double distance) {
        return false;
    }

    @Override
    public boolean canAttack(LivingEntity target) {
        if (isOwner(target)) return false;
        if (target instanceof HeroGolemEntity) return false;
        return super.canAttack(target);
    }

    /* ====================================================================== */
    /*  Goals                                                                 */
    /* ====================================================================== */

    @Override
    protected void registerGoals() {
        // highest priority: protect the owner when his health is critical (overrides every mode)
        this.goalSelector.addGoal(1, new HeroGoals.ProtectOwnerGoal(this));
        this.goalSelector.addGoal(2, new HeroGoals.StayGoal(this));
        this.goalSelector.addGoal(3, new MeleeAttackGoal(this, 1.0D, true) {
            @Override public boolean canUse() { return isActiveHero() && super.canUse(); }
            @Override public boolean canContinueToUse() { return isActiveHero() && super.canContinueToUse(); }
        });
        this.goalSelector.addGoal(4, new HeroGoals.FollowOwnerGoal(this));
        this.goalSelector.addGoal(5, new MoveTowardsRestrictionGoal(this, 1.0D)); // used by GUARD mode
        this.goalSelector.addGoal(7, new LookAtPlayerGoal(this, Player.class, 8.0F));
        this.goalSelector.addGoal(8, new RandomLookAroundGoal(this));

        this.targetSelector.addGoal(1, new HeroGoals.OwnerThreatTargetGoal(this));
        this.targetSelector.addGoal(2, new HurtByTargetGoal(this));
        this.targetSelector.addGoal(3, new NearestAttackableTargetGoal<>(this, Mob.class, 5, false, false,
                e -> e instanceof Enemy && !(e instanceof NeutralMob)));
    }

    /* ====================================================================== */
    /*  Damage handling - this is where the "last stand" is triggered         */
    /* ====================================================================== */

    @Override
    public boolean hurt(DamageSource source, float amount) {
        boolean bypass = source.is(DamageTypeTags.BYPASSES_INVULNERABILITY); // /kill, void
        if (this.level().isClientSide || bypass) return super.hurt(source, amount);

        if (!isAwakened() || isUltimate() || isSacrificing()) return false; // sleeping / final form / mid-rush

        Entity attacker = source.getEntity();
        if (attacker != null && isOwner(attacker)) return false;

        if (this.getHealth() - amount <= this.getMaxHealth() * LAST_STAND_RATIO) {
            startSacrifice(attacker);
            return false;
        }
        return super.hurt(source, amount);
    }

    /** vanilla iron-golem style attack, with a splash in the final form. */
    @Override
    public boolean doHurtTarget(Entity target) {
        boolean hit = super.doHurtTarget(target);
        if (hit && isUltimate() && this.level() instanceof ServerLevel sl) {
            sl.sendParticles(ParticleTypes.SWEEP_ATTACK, target.getX(), target.getY(0.5D), target.getZ(), 6, 1.0D, 0.4D, 1.0D, 0.0D);
            for (LivingEntity e : sl.getEntitiesOfClass(LivingEntity.class, target.getBoundingBox().inflate(3.5D),
                    e -> e != this && e != target && isHostileTarget(e))) {
                e.hurt(this.damageSources().mobAttack(this), 18.0F);
            }
        }
        return hit;
    }

    /** helper used by goals + stay mode */
    public void tryMeleeAttack(LivingEntity target) {
        if (attackCooldown > 0 || !target.isAlive()) return;
        double reach = this.getBbWidth() * 2.0F * this.getBbWidth() * 2.0F + target.getBbWidth();
        if (this.distanceToSqr(target) <= reach) {
            this.attackCooldown = 20;
            this.doHurtTarget(target);
        }
    }

    private boolean isHostileTarget(LivingEntity e) {
        return e.isAlive() && e instanceof Enemy && !(e instanceof NeutralMob) && !isOwner(e);
    }

    @Nullable
    public LivingEntity findNearestEnemy(Vec3 around, double range) {
        AABB box = new AABB(around, around).inflate(range);
        List<Mob> list = this.level().getEntitiesOfClass(Mob.class, box, e -> e != this && isHostileTarget(e) && this.canAttack(e));
        return list.stream().min(Comparator.comparingDouble(e -> e.distanceToSqr(around))).orElse(null);
    }

    /* ====================================================================== */
    /*  Tick                                                                  */
    /* ====================================================================== */

    @Override
    public void aiStep() {
        super.aiStep();
        if (this.level().isClientSide || !(this.level() instanceof ServerLevel sl)) return;
        if (attackCooldown > 0) attackCooldown--;

        if (!isAwakened()) {
            if (this.tickCount % 20 == 0) {
                sl.sendParticles(ParticleTypes.ENCHANT, getX(), getY() + 2.4D, getZ(), 8, 0.6D, 0.5D, 0.6D, 0.6D);
                sl.sendParticles(ParticleTypes.SOUL, getX(), getY() + 1.0D, getZ(), 2, 0.5D, 0.5D, 0.5D, 0.01D);
            }
            return;
        }
        if (finalTicks > 0) { tickFinalWords(sl); return; }
        if (isSacrificing()) { tickSacrifice(sl); return; }
        if (isUltimate()) tickUltimate(sl);

        if (this.tickCount % 20 == 0 && getMode() == MODE_FOLLOW) {
            Player owner = getOwnerPlayer();
            if (owner != null && owner.isAlive() && this.distanceToSqr(owner) > 40 * 40) teleportNear(owner);
        }
    }

    public void teleportNear(Player owner) {
        for (int i = 0; i < 16; i++) {
            double x = owner.getX() + this.random.nextInt(7) - 3;
            double z = owner.getZ() + this.random.nextInt(7) - 3;
            double y = owner.getY();
            AABB moved = this.getBoundingBox().move(x - getX(), y - getY(), z - getZ());
            if (this.level().noCollision(this, moved)) {
                this.moveTo(x, y, z, this.getYRot(), this.getXRot());
                this.getNavigation().stop();
                this.level().playSound(null, x, y, z, SoundEvents.ENDERMAN_TELEPORT, SoundSource.NEUTRAL, 1.0F, 0.8F);
                return;
            }
        }
    }

    /* ====================================================================== */
    /*  Last stand: throw sword -> quote -> rush -> self destruct             */
    /* ====================================================================== */

    private void startSacrifice(@Nullable Entity attacker) {
        this.entityData.set(DATA_SACRIFICING, true);
        this.sacrificeTicks = 0;

        LivingEntity target = this.getTarget();
        if (target == null || !target.isAlive()) {
            if (attacker instanceof LivingEntity le && !(le instanceof Player) && this.canAttack(le)) target = le;
            else target = findNearestEnemy(this.position(), 20.0D);
        }
        this.setTarget(target);

        throwSwordToOwner();
        say(Component.translatable("message.hero_golem.last_stand." + (1 + this.random.nextInt(3))));
        this.addEffect(new MobEffectInstance(MobEffects.MOVEMENT_SPEED, 20 * 15, 1, false, false));
        this.addEffect(new MobEffectInstance(MobEffects.GLOWING, 20 * 15, 0, false, false));
        this.playSound(SoundEvents.IRON_GOLEM_DAMAGE, 2.0F, 0.5F);
        if (this.level() instanceof ServerLevel sl) {
            sl.sendParticles(ParticleTypes.FLASH, getX(), getY(1.5D), getZ(), 1, 0, 0, 0, 0);
        }
    }

    private void throwSwordToOwner() {
        ItemStack sword = this.getMainHandItem().copy();
        if (sword.isEmpty()) sword = new ItemStack(ModItems.HERO_SWORD.get());
        this.setItemSlot(EquipmentSlot.MAINHAND, ItemStack.EMPTY);

        ItemEntity drop = new ItemEntity(this.level(), getX(), getEyeY(), getZ(), sword);
        Player owner = getOwnerPlayer();
        Vec3 vel = new Vec3(0.0D, 0.3D, 0.0D);
        if (owner != null) {
            Vec3 dir = owner.position().add(0.0D, owner.getBbHeight() * 0.5D, 0.0D).subtract(drop.position());
            double len = dir.length();
            if (len > 0.5D) vel = dir.scale(1.0D / len).scale(Math.min(1.15D, 0.25D + len * 0.08D)).add(0.0D, 0.25D, 0.0D);
        }
        drop.setDeltaMovement(vel);
        drop.setPickUpDelay(10);
        drop.setUnlimitedLifetime();
        this.level().addFreshEntity(drop);
        this.playSound(SoundEvents.TRIDENT_THROW, 1.5F, 0.6F);
    }

    private void tickSacrifice(ServerLevel sl) {
        sacrificeTicks++;
        LivingEntity t = this.getTarget();
        if (t == null || !t.isAlive()) {
            t = findNearestEnemy(this.position(), 20.0D);
            this.setTarget(t);
        }
        sl.sendParticles(ParticleTypes.FLAME, getX(), getY(1.0D), getZ(), 3, 0.4D, 0.8D, 0.4D, 0.02D);
        if (t != null) {
            this.getLookControl().setLookAt(t, 30.0F, 30.0F);
            this.getNavigation().moveTo(t, 1.7D);
            if (this.distanceToSqr(t) < 9.0D || sacrificeTicks > 160) detonate(sl);
        } else if (sacrificeTicks > 40) {
            detonate(sl); // nothing to take with him - he just crumbles
        }
        if (sacrificeTicks > 220) detonate(sl);
    }

    private void detonate(ServerLevel sl) {
        sl.sendParticles(ParticleTypes.EXPLOSION_EMITTER, getX(), getY(1.0D), getZ(), 1, 0, 0, 0, 0);
        sl.sendParticles(ParticleTypes.SOUL_FIRE_FLAME, getX(), getY(1.0D), getZ(), 80, 1.5D, 1.5D, 1.5D, 0.1D);
        sl.playSound(null, getX(), getY(), getZ(), SoundEvents.GENERIC_EXPLODE, SoundSource.HOSTILE, 4.0F, 0.8F);
        LivingEntity target = this.getTarget();
        for (LivingEntity e : sl.getEntitiesOfClass(LivingEntity.class, this.getBoundingBox().inflate(6.0D),
                e -> e != this && (isHostileTarget(e) || e == target) && !(e instanceof Player))) {
            e.hurt(this.damageSources().explosion(this, this), SACRIFICE_DAMAGE);
        }
        dropGear();
        this.discard(); // no block damage on purpose - the Hero protects the world
    }

    /* ====================================================================== */
    /*  Ultimate form (Soul Orb)                                              */
    /* ====================================================================== */

    public void startUltimate(Player player) {
        this.entityData.set(DATA_ULTIMATE, true);
        this.ultimateTicks = ULTIMATE_DURATION;
        refreshModifiers();
        // "ใกล้จะตายแล้ว ตัวเก็บแตก" - last gasp: almost no health left, but unstoppable
        this.setHealth(Math.max(1.0F, this.getMaxHealth() * 0.04F));
        this.addEffect(new MobEffectInstance(MobEffects.GLOWING, ULTIMATE_DURATION, 0, false, false));
        this.addEffect(new MobEffectInstance(MobEffects.DAMAGE_RESISTANCE, ULTIMATE_DURATION, 4, false, false));
        this.playSound(SoundEvents.WITHER_SPAWN, 2.0F, 0.6F);
        if (this.level() instanceof ServerLevel sl) {
            sl.sendParticles(ParticleTypes.FLASH, getX(), getY(1.5D), getZ(), 1, 0, 0, 0, 0);
            sl.sendParticles(ParticleTypes.REVERSE_PORTAL, getX(), getY(1.0D), getZ(), 120, 0.8D, 1.5D, 0.8D, 0.2D);
        }
        say(Component.translatable("message.hero_golem.ultimate_start"));
    }

    private void tickUltimate(ServerLevel sl) {
        ultimateTicks--;
        if (this.tickCount % 2 == 0) {
            sl.sendParticles(ParticleTypes.SOUL_FIRE_FLAME, getX(), getY(1.2D), getZ(), 3, 0.5D, 1.1D, 0.5D, 0.03D);
            sl.sendParticles(ParticleTypes.LARGE_SMOKE, getX(), getY(2.2D), getZ(), 1, 0.3D, 0.3D, 0.3D, 0.01D);
        }
        if (this.tickCount % 40 == 0) {
            // shockwave around him
            sl.playSound(null, getX(), getY(), getZ(), SoundEvents.GENERIC_EXPLODE, SoundSource.NEUTRAL, 1.5F, 1.3F);
            sl.sendParticles(ParticleTypes.EXPLOSION, getX(), getY(0.2D), getZ(), 12, 2.5D, 0.1D, 2.5D, 0.0D);
            for (LivingEntity e : sl.getEntitiesOfClass(LivingEntity.class, this.getBoundingBox().inflate(6.0D),
                    e -> e != this && isHostileTarget(e))) {
                e.hurt(this.damageSources().mobAttack(this), 25.0F);
            }
        }
        if (ultimateTicks <= 0) beginFinalWords();
    }

    private void beginFinalWords() {
        this.finalTicks = FINAL_WORDS_TICKS;
        this.setTarget(null);
        this.setItemSlot(EquipmentSlot.MAINHAND, ItemStack.EMPTY);
        this.getNavigation().stop();
        this.setNoAi(true);
        this.offerFlower(true); // raises his arm - the renderer draws a poppy in his hand
        // "ประโยคสุดท้าย"
        say(Component.translatable("message.hero_golem.final_words"));
    }

    private void tickFinalWords(ServerLevel sl) {
        this.setDeltaMovement(0.0D, this.getDeltaMovement().y, 0.0D);
        finalTicks--;
        if (this.tickCount % 3 == 0) {
            sl.sendParticles(ParticleTypes.END_ROD, getX(), getY(2.0D), getZ(), 2, 0.5D, 1.0D, 0.5D, 0.02D);
        }
        if (finalTicks <= 0) {
            sl.sendParticles(ParticleTypes.CLOUD, getX(), getY(1.0D), getZ(), 60, 0.8D, 1.4D, 0.8D, 0.05D);
            sl.sendParticles(ParticleTypes.HAPPY_VILLAGER, getX(), getY(0.5D), getZ(), 25, 0.8D, 0.4D, 0.8D, 0.0D);
            sl.playSound(null, getX(), getY(), getZ(), SoundEvents.IRON_GOLEM_DEATH, SoundSource.NEUTRAL, 2.0F, 0.7F);
            this.spawnAtLocation(new ItemStack(Items.POPPY)); // ดอกไม้ที่ทิ้งไว้
            dropGear();
            this.discard();
        }
    }

    private void dropGear() {
        for (EquipmentSlot slot : EquipmentSlot.values()) {
            if (slot.getType() == EquipmentSlot.Type.ARMOR) {
                ItemStack s = this.getItemBySlot(slot);
                if (!s.isEmpty()) {
                    this.spawnAtLocation(s.copy());
                    this.setItemSlot(slot, ItemStack.EMPTY);
                }
            }
        }
    }

    /* ====================================================================== */
    /*  Player interaction                                                    */
    /* ====================================================================== */

    @Override
    public InteractionResult mobInteract(Player player, InteractionHand hand) {
        if (hand != InteractionHand.MAIN_HAND) return InteractionResult.PASS;
        boolean client = this.level().isClientSide;
        ItemStack held = player.getItemInHand(hand);

        // ---- sleeping: needs 30 iron blocks ----
        if (!isAwakened()) {
            if (!client) {
                if (held.is(Items.IRON_BLOCK)) tryAwaken(player);
                else player.displayClientMessage(Component.translatable("message.hero_golem.dormant_hint", AWAKEN_COST), true);
            }
            return InteractionResult.sidedSuccess(client);
        }
        if (isSacrificing() || finalTicks > 0) return InteractionResult.PASS;

        if (ownerUUID == null && !client) ownerUUID = player.getUUID();
        if (!isOwner(player)) {
            if (!client) player.displayClientMessage(Component.translatable("message.hero_golem.not_owner"), true);
            return InteractionResult.sidedSuccess(client);
        }

        // ---- Soul Orb: final form ----
        if (held.is(ModItems.SOUL_ORB.get())) {
            if (!client) {
                if (isUltimate()) {
                    player.displayClientMessage(Component.translatable("message.hero_golem.already_ultimate"), true);
                } else {
                    if (!player.getAbilities().instabuild) held.shrink(1);
                    startUltimate(player);
                }
            }
            return InteractionResult.sidedSuccess(client);
        }
        if (isUltimate()) return InteractionResult.PASS;

        // ---- iron ingot: heal (and weaken a little) ----
        if (held.is(Items.IRON_INGOT)) {
            if (!client) tryHeal(player, held);
            return InteractionResult.sidedSuccess(client);
        }

        // ---- armour ----
        if (held.getItem() instanceof ArmorItem armor) {
            if (!client) equipArmor(player, held, armor);
            return InteractionResult.sidedSuccess(client);
        }

        // ---- upgrade ----
        if (getUpgradeLevel() < MAX_LEVEL && held.is(upgradeItem(getUpgradeLevel()))) {
            if (!client) tryUpgrade(player);
            return InteractionResult.sidedSuccess(client);
        }

        // ---- empty hand: change mode / (sneak) status ----
        if (held.isEmpty()) {
            if (!client) {
                if (player.isShiftKeyDown()) sendStatus(player);
                else cycleMode(player);
            }
            return InteractionResult.sidedSuccess(client);
        }
        return InteractionResult.PASS;
    }

    private void tryAwaken(Player player) {
        boolean creative = player.getAbilities().instabuild;
        int have = countItem(player, Items.IRON_BLOCK);
        if (!creative && have < AWAKEN_COST) {
            player.displayClientMessage(Component.translatable("message.hero_golem.need_iron", AWAKEN_COST, have), true);
            return;
        }
        if (!creative) removeItem(player, Items.IRON_BLOCK, AWAKEN_COST);

        this.entityData.set(DATA_AWAKENED, true);
        this.ownerUUID = player.getUUID();
        this.setNoAi(false);
        this.setPlayerCreated(true);
        this.guardPos = this.blockPosition();
        refreshModifiers();
        this.setHealth(this.getMaxHealth());
        this.setItemSlot(EquipmentSlot.MAINHAND, new ItemStack(ModItems.HERO_SWORD.get()));
        this.setDropChance(EquipmentSlot.MAINHAND, 0.0F);
        this.playSound(SoundEvents.IRON_GOLEM_REPAIR, 2.0F, 0.5F);
        this.playSound(SoundEvents.BEACON_ACTIVATE, 1.5F, 0.7F);
        if (this.level() instanceof ServerLevel sl) {
            sl.sendParticles(ParticleTypes.END_ROD, getX(), getY(1.0D), getZ(), 60, 0.6D, 1.2D, 0.6D, 0.08D);
            sl.sendParticles(ParticleTypes.EXPLOSION, getX(), getY(0.2D), getZ(), 6, 1.0D, 0.1D, 1.0D, 0.0D);
        }
        say(Component.translatable("message.hero_golem.awaken"));
    }

    private void tryHeal(Player player, ItemStack held) {
        if (this.getHealth() >= this.getMaxHealth()) {
            player.displayClientMessage(Component.translatable("message.hero_golem.full_health"), true);
            return;
        }
        if (!player.getAbilities().instabuild) held.shrink(1);
        this.healCount++;
        refreshModifiers();                // slightly lowers max HP + attack
        this.heal(HEAL_AMOUNT);
        this.playSound(SoundEvents.IRON_GOLEM_REPAIR, 1.0F, 1.0F);
        if (this.level() instanceof ServerLevel sl) {
            sl.sendParticles(ParticleTypes.HAPPY_VILLAGER, getX(), getY(1.5D), getZ(), 8, 0.6D, 0.8D, 0.6D, 0.0D);
        }
        int weak = Math.min(healCount, WEAKNESS_CAP);
        player.displayClientMessage(Component.translatable("message.hero_golem.healed",
                (int) this.getHealth(), (int) this.getMaxHealth(), (int) (weak * WEAKNESS_HEALTH_PER_HEAL)), true);
    }

    private void equipArmor(Player player, ItemStack held, ArmorItem armor) {
        EquipmentSlot slot = armor.getEquipmentSlot();
        ItemStack old = this.getItemBySlot(slot);
        this.setItemSlot(slot, held.copyWithCount(1));
        this.setDropChance(slot, 1.0F);
        if (!player.getAbilities().instabuild) held.shrink(1);
        if (!old.isEmpty()) this.spawnAtLocation(old);
        this.playSound(SoundEvents.ARMOR_EQUIP_IRON, 1.0F, 1.0F);
        player.displayClientMessage(Component.translatable("message.hero_golem.armor_equipped", held.getHoverName()), true);
    }

    private static Item upgradeItem(int level) {
        return switch (level) {
            case 0 -> Items.DIAMOND;
            case 1 -> Items.NETHERITE_INGOT;
            default -> Items.NETHER_STAR;
        };
    }

    /**
     * Upgrade conditions (all must be true):
     *   1. the Hero has at least N kills (25 / 75 / 150)
     *   2. the Hero is at >= 50% health
     *   3. you pay the cost (8 diamonds / 4 netherite ingots / 1 nether star)
     */
    private void tryUpgrade(Player player) {
        int lv = getUpgradeLevel();
        boolean creative = player.getAbilities().instabuild;
        if (kills < UPGRADE_KILLS[lv]) {
            player.displayClientMessage(Component.translatable("message.hero_golem.upgrade_kills", kills, UPGRADE_KILLS[lv]), true);
            return;
        }
        if (this.getHealth() < this.getMaxHealth() * 0.5F) {
            player.displayClientMessage(Component.translatable("message.hero_golem.upgrade_health"), true);
            return;
        }
        Item cost = upgradeItem(lv);
        int have = countItem(player, cost);
        if (!creative && have < UPGRADE_COST[lv]) {
            player.displayClientMessage(Component.translatable("message.hero_golem.upgrade_items",
                    UPGRADE_COST[lv], cost.getDescription(), have), true);
            return;
        }
        if (!creative) removeItem(player, cost, UPGRADE_COST[lv]);
        this.entityData.set(DATA_LEVEL, lv + 1);
        refreshModifiers();
        this.heal(HEAL_AMOUNT);
        this.playSound(SoundEvents.PLAYER_LEVELUP, 1.5F, 0.6F);
        if (this.level() instanceof ServerLevel sl) {
            sl.sendParticles(ParticleTypes.TOTEM_OF_UNDYING, getX(), getY(1.5D), getZ(), 40, 0.6D, 1.2D, 0.6D, 0.3D);
        }
        player.displayClientMessage(Component.translatable("message.hero_golem.upgraded", lv + 1), true);
    }

    private void cycleMode(Player player) {
        int next = (getMode() + 1) % 3;
        this.entityData.set(DATA_MODE, next);
        applyMode();
        player.displayClientMessage(Component.translatable("message.hero_golem.mode." + next), true);
        this.playSound(SoundEvents.IRON_GOLEM_STEP, 1.0F, 1.0F);
    }

    private void applyMode() {
        if (getMode() == MODE_GUARD) {
            this.guardPos = this.blockPosition();
            this.restrictTo(guardPos, 12);
        } else {
            this.clearRestriction();
        }
        if (getMode() == MODE_STAY) this.getNavigation().stop();
    }

    private void sendStatus(Player player) {
        int weak = Math.min(healCount, WEAKNESS_CAP);
        player.sendSystemMessage(Component.translatable("message.hero_golem.status",
                (int) getHealth(), (int) getMaxHealth(), getUpgradeLevel(), MAX_LEVEL, kills, weak,
                Component.translatable("message.hero_golem.mode." + getMode())).withStyle(ChatFormatting.LIGHT_PURPLE));
        if (getUpgradeLevel() < MAX_LEVEL) {
            int lv = getUpgradeLevel();
            player.sendSystemMessage(Component.translatable("message.hero_golem.status_next",
                    UPGRADE_COST[lv], upgradeItem(lv).getDescription(), UPGRADE_KILLS[lv]).withStyle(ChatFormatting.GRAY));
        }
    }

    /* ====================================================================== */
    /*  Modifiers (upgrade bonus, weakness from healing, ultimate boost)      */
    /* ====================================================================== */

    public void refreshModifiers() {
        int weak = Math.min(healCount, WEAKNESS_CAP);
        int lv = getUpgradeLevel();
        setModifier(Attributes.MAX_HEALTH, MOD_HEALTH, "hero_progress", 100.0D * lv - WEAKNESS_HEALTH_PER_HEAL * weak);
        setModifier(Attributes.ATTACK_DAMAGE, MOD_ATTACK, "hero_progress", 3.0D * lv - WEAKNESS_DAMAGE_PER_HEAL * weak);
        setModifier(Attributes.ARMOR, MOD_ARMOR, "hero_progress", 2.0D * lv);
        setModifier(Attributes.ATTACK_DAMAGE, MOD_ULT_ATTACK, "hero_ultimate", isUltimate() ? 35.0D : 0.0D);
        setModifier(Attributes.MOVEMENT_SPEED, MOD_ULT_SPEED, "hero_ultimate", isUltimate() ? 0.12D : 0.0D);
        if (this.getHealth() > this.getMaxHealth()) this.setHealth(this.getMaxHealth());
    }

    private void setModifier(Attribute attribute, UUID id, String name, double amount) {
        AttributeInstance inst = this.getAttribute(attribute);
        if (inst == null) return;
        inst.removeModifier(id);
        if (amount != 0.0D) {
            inst.addPermanentModifier(new AttributeModifier(id, name, amount, AttributeModifier.Operation.ADDITION));
        }
    }

    /* ====================================================================== */
    /*  Helpers                                                               */
    /* ====================================================================== */

    private void say(Component msg) {
        if (!(this.level() instanceof ServerLevel sl)) return;
        Component full = Component.translatable("chat.type.text", this.getDisplayName(),
                msg.copy().withStyle(ChatFormatting.LIGHT_PURPLE, ChatFormatting.ITALIC));
        for (ServerPlayer p : sl.players()) {
            if (p.distanceToSqr(this) < 64.0D * 64.0D || isOwner(p)) p.sendSystemMessage(full);
        }
    }

    private static int countItem(Player p, Item item) {
        int n = 0;
        for (ItemStack s : p.getInventory().items) if (s.is(item)) n += s.getCount();
        for (ItemStack s : p.getInventory().offhand) if (s.is(item)) n += s.getCount();
        return n;
    }

    private static void removeItem(Player p, Item item, int amount) {
        int left = amount;
        for (ItemStack s : p.getInventory().items) {
            if (left <= 0) return;
            if (s.is(item)) {
                int take = Math.min(left, s.getCount());
                s.shrink(take);
                left -= take;
            }
        }
        for (ItemStack s : p.getInventory().offhand) {
            if (left <= 0) return;
            if (s.is(item)) {
                int take = Math.min(left, s.getCount());
                s.shrink(take);
                left -= take;
            }
        }
    }

    /* ====================================================================== */
    /*  Save / load                                                           */
    /* ====================================================================== */

    @Override
    public void addAdditionalSaveData(CompoundTag tag) {
        super.addAdditionalSaveData(tag);
        tag.putBoolean("Awakened", isAwakened());
        tag.putBoolean("Ultimate", isUltimate());
        tag.putBoolean("Sacrificing", isSacrificing());
        tag.putInt("HeroMode", getMode());
        tag.putInt("HeroLevel", getUpgradeLevel());
        tag.putInt("HealCount", healCount);
        tag.putInt("Kills", kills);
        tag.putInt("UltimateTicks", ultimateTicks);
        tag.putInt("FinalTicks", finalTicks);
        tag.putInt("SacrificeTicks", sacrificeTicks);
        if (ownerUUID != null) tag.putUUID("HeroOwner", ownerUUID);
        if (guardPos != null) {
            tag.putInt("GuardX", guardPos.getX());
            tag.putInt("GuardY", guardPos.getY());
            tag.putInt("GuardZ", guardPos.getZ());
        }
    }

    @Override
    public void readAdditionalSaveData(CompoundTag tag) {
        super.readAdditionalSaveData(tag);
        this.entityData.set(DATA_AWAKENED, tag.getBoolean("Awakened"));
        this.entityData.set(DATA_ULTIMATE, tag.getBoolean("Ultimate"));
        this.entityData.set(DATA_SACRIFICING, tag.getBoolean("Sacrificing"));
        this.entityData.set(DATA_MODE, tag.getInt("HeroMode"));
        this.entityData.set(DATA_LEVEL, tag.getInt("HeroLevel"));
        this.healCount = tag.getInt("HealCount");
        this.kills = tag.getInt("Kills");
        this.ultimateTicks = tag.getInt("UltimateTicks");
        this.finalTicks = tag.getInt("FinalTicks");
        this.sacrificeTicks = tag.getInt("SacrificeTicks");
        this.ownerUUID = tag.hasUUID("HeroOwner") ? tag.getUUID("HeroOwner") : null;
        if (tag.contains("GuardX")) {
            this.guardPos = new BlockPos(tag.getInt("GuardX"), tag.getInt("GuardY"), tag.getInt("GuardZ"));
        }
        this.setNoAi(!isAwakened() || finalTicks > 0);
        if (isAwakened()) {
            refreshModifiers();
            if (getMode() == MODE_GUARD && guardPos != null) this.restrictTo(guardPos, 12);
        }
    }
}
