package com.mervyn.vaelith.entity;

import com.mervyn.vaelith.revival.KingdomRevival;
import com.mervyn.vaelith.revival.KingdomRevivalData;
import net.minecraft.core.BlockPos;
import net.minecraft.core.particles.BlockParticleOption;
import net.minecraft.core.particles.DustParticleOptions;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.syncher.EntityDataAccessor;
import net.minecraft.network.syncher.EntityDataSerializers;
import net.minecraft.network.syncher.SynchedEntityData;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.util.Mth;
import net.minecraft.world.DifficultyInstance;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityDimensions;
import net.minecraft.world.entity.EntityEvent;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.MobSpawnType;
import net.minecraft.world.entity.Pose;
import net.minecraft.world.entity.SpawnGroupData;
import net.minecraft.world.entity.ai.attributes.AttributeSupplier;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.ai.goal.Goal;
import net.minecraft.world.entity.ai.goal.LookAtPlayerGoal;
import net.minecraft.world.entity.ai.goal.MeleeAttackGoal;
import net.minecraft.world.entity.ai.goal.RandomLookAroundGoal;
import net.minecraft.world.entity.ai.goal.WaterAvoidingRandomStrollGoal;
import net.minecraft.world.entity.ai.goal.target.HurtByTargetGoal;
import net.minecraft.world.entity.ai.goal.target.NearestAttackableTargetGoal;
import net.minecraft.world.entity.monster.Monster;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.ServerLevelAccessor;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.AABB;
import org.jetbrains.annotations.Nullable;
import org.joml.Vector3f;

import java.util.EnumSet;

public class BronzeSentinel extends Monster {

    public static final int SLAM_WINDUP = 24;
    public static final int SLAM_COOLDOWN = 120;
    public static final double SLAM_RADIUS = 4.0;
    public static final float SLAM_DAMAGE = 10.0f;
    public static final int SWING_TICKS = 10;
    private static final float EYE_HEIGHT = 2.35f;
    private static final double SWING_REACH = Math.sqrt(2.04f) - 0.6f;
    private static final EntityDataAccessor<Integer> DATA_SLAM = SynchedEntityData.defineId(BronzeSentinel.class, EntityDataSerializers.INT);
    private static final DustParticleOptions AMBER = new DustParticleOptions(new Vector3f(0.97f, 0.62f, 0.2f), 1.6f);

    private int slamCooldown;
    private int swingTicks;
    private boolean heavySwing;
    private int windupTicks;

    public BronzeSentinel(EntityType<? extends BronzeSentinel> type, Level level) {
        super(type, level);
        xpReward = 25;
        setMaxUpStep(1.0f);
    }

    public static AttributeSupplier.Builder createAttributes() {
        return Monster.createMonsterAttributes()
                .add(Attributes.MAX_HEALTH, 56.0)
                .add(Attributes.ARMOR, 8.0)
                .add(Attributes.KNOCKBACK_RESISTANCE, 0.7)
                .add(Attributes.MOVEMENT_SPEED, 0.2)
                .add(Attributes.ATTACK_DAMAGE, 9.0)
                .add(Attributes.ATTACK_KNOCKBACK, 1.0)
                .add(Attributes.FOLLOW_RANGE, 24.0);
    }

    @Override
    protected float getStandingEyeHeight(Pose pose, EntityDimensions size) {
        return EYE_HEIGHT;
    }

    @Override
    protected void defineSynchedData() {
        super.defineSynchedData();
        entityData.define(DATA_SLAM, 0);
    }

    @Override
    protected void registerGoals() {
        goalSelector.addGoal(1, new SlamGoal());
        goalSelector.addGoal(2, new SwingGoal());
        goalSelector.addGoal(5, new WaterAvoidingRandomStrollGoal(this, 0.6));
        goalSelector.addGoal(6, new LookAtPlayerGoal(this, Player.class, 10.0f));
        goalSelector.addGoal(7, new RandomLookAroundGoal(this));
        targetSelector.addGoal(1, new HurtByTargetGoal(this, BronzeSentinel.class));
        targetSelector.addGoal(2, new NearestAttackableTargetGoal<>(this, Player.class, true));
    }

    @Override
    public boolean canAttack(LivingEntity target) {
        return super.canAttack(target) && !(target instanceof Player && (getTags().contains(KingdomRevival.TAG_TAMED) || inRestoredKingdom()));
    }

    private boolean inRestoredKingdom() {
        return level() instanceof ServerLevel level && KingdomRevivalData.get(level).isRestoredAt(blockPosition());
    }

    public int slamTicks() {
        return entityData.get(DATA_SLAM);
    }

    public int swingTicks() {
        return swingTicks;
    }

    public boolean heavySwing() {
        return heavySwing;
    }

    public int windupTicks() {
        return windupTicks;
    }

    public boolean canSlam() {
        return slamCooldown <= 0 && getHealth() <= getMaxHealth() / 2;
    }

    public void startSlam() {
        entityData.set(DATA_SLAM, SLAM_WINDUP);
        playSound(SoundEvents.RESPAWN_ANCHOR_CHARGE, 1.2f, 0.5f);
    }

    @Override
    public void aiStep() {
        super.aiStep();
        if (swingTicks > 0) {
            swingTicks--;
        }
        if (level().isClientSide) {
            windupTicks = slamTicks() > 0 ? Math.max(windupTicks + 1, SLAM_WINDUP - slamTicks()) : 0;
            return;
        }
        if (slamCooldown > 0) {
            slamCooldown--;
        }
        int slam = slamTicks();
        if (slam > 0 && isAlive()) {
            entityData.set(DATA_SLAM, slam - 1);
            if (slam % 4 == 0) {
                telegraph((ServerLevel) level(), 1.0 - (slam - 1) / (double) SLAM_WINDUP);
            }
            if (slam == 1) {
                shockwave((ServerLevel) level());
            }
        }
    }

    private void telegraph(ServerLevel level, double progress) {
        double radius = SLAM_RADIUS * (0.4 + 0.6 * progress);
        for (int i = 0; i < 24; i++) {
            double a = i * Mth.TWO_PI / 24;
            level.sendParticles(AMBER, getX() + Math.cos(a) * radius, getY() + 0.1, getZ() + Math.sin(a) * radius, 1, 0, 0, 0, 0);
        }
    }

    private void shockwave(ServerLevel level) {
        slamCooldown = SLAM_COOLDOWN;
        swingTicks = SWING_TICKS;
        level.broadcastEntityEvent(this, EntityEvent.START_ATTACKING);
        level.playSound(null, getX(), getY(), getZ(), SoundEvents.GENERIC_EXPLODE, SoundSource.HOSTILE, 1.0f, 0.6f);
        level.playSound(null, getX(), getY(), getZ(), SoundEvents.ANVIL_LAND, SoundSource.HOSTILE, 1.0f, 0.5f);
        BlockState ground = level.getBlockState(getOnPos());
        if (!ground.isAir()) {
            level.sendParticles(new BlockParticleOption(ParticleTypes.BLOCK, ground), getX(), getY() + 0.1, getZ(), 60, SLAM_RADIUS / 2, 0.1, SLAM_RADIUS / 2, 0.2);
        }
        level.sendParticles(ParticleTypes.EXPLOSION, getX(), getY() + 0.2, getZ(), 3, 1.0, 0.1, 1.0, 0);
        AABB area = getBoundingBox().inflate(SLAM_RADIUS, 1.0, SLAM_RADIUS);
        boolean tamed = getTags().contains(KingdomRevival.TAG_TAMED);
        boolean sparesFolk = tamed || inRestoredKingdom();
        for (LivingEntity target : level.getEntitiesOfClass(LivingEntity.class, area, e -> e != this && !(e instanceof BronzeSentinel) && e.isAlive()
                && !(tamed && (e instanceof Player || e.getTags().contains(KingdomRevival.TAG_TAMED)))
                && !(sparesFolk && e.getType().is(KingdomFolk.TAG)))) {
            double dx = target.getX() - getX();
            double dz = target.getZ() - getZ();
            if (dx * dx + dz * dz > SLAM_RADIUS * SLAM_RADIUS || target.getY() > getY() + 1.5) {
                continue;
            }
            if (target.hurt(damageSources().mobAttack(this), SLAM_DAMAGE)) {
                double len = Math.max(0.1, Math.sqrt(dx * dx + dz * dz));
                target.push(dx / len * 1.1, 0.45, dz / len * 1.1);
                target.hurtMarked = true;
            }
        }
    }

    @Override
    public boolean doHurtTarget(Entity target) {
        swingTicks = SWING_TICKS;
        level().broadcastEntityEvent(this, EntityEvent.START_ATTACKING);
        playSound(SoundEvents.IRON_GOLEM_ATTACK, 1.0f, 0.6f);
        return super.doHurtTarget(target);
    }

    @Override
    public void handleEntityEvent(byte id) {
        if (id == EntityEvent.START_ATTACKING) {
            if (slamTicks() > 0 || swingTicks == 0) {
                heavySwing = slamTicks() > 0;
                swingTicks = SWING_TICKS;
            }
        } else {
            super.handleEntityEvent(id);
        }
    }

    @Override
    public SpawnGroupData finalizeSpawn(ServerLevelAccessor level, DifficultyInstance difficulty, MobSpawnType type, @Nullable SpawnGroupData data, @Nullable CompoundTag tag) {
        if (type == MobSpawnType.STRUCTURE) {
            setPersistenceRequired();
        }
        return super.finalizeSpawn(level, difficulty, type, data, tag);
    }

    @Override
    public void addAdditionalSaveData(CompoundTag tag) {
        super.addAdditionalSaveData(tag);
        tag.putInt("SlamCooldown", slamCooldown);
    }

    @Override
    public void readAdditionalSaveData(CompoundTag tag) {
        super.readAdditionalSaveData(tag);
        slamCooldown = tag.getInt("SlamCooldown");
    }

    @Override
    protected SoundEvent getHurtSound(DamageSource source) {
        return SoundEvents.IRON_GOLEM_HURT;
    }

    @Override
    protected SoundEvent getDeathSound() {
        return SoundEvents.IRON_GOLEM_DEATH;
    }

    @Override
    protected void playStepSound(BlockPos pos, BlockState state) {
        playSound(SoundEvents.IRON_GOLEM_STEP, 1.0f, 0.6f);
    }

    @Override
    public float getVoicePitch() {
        return 0.6f;
    }

    @Override
    public int getMaxHeadYRot() {
        return 50;
    }

    // Reaches as far as a 1.21.1 mob, 1.20.1 measures from the feet. Vanilla Backport asks this instead of the goal
    @Override
    public boolean isWithinMeleeAttackRange(LivingEntity target) {
        return getBoundingBox().inflate(SWING_REACH, 0, SWING_REACH).intersects(target.getBoundingBox());
    }

    class SwingGoal extends MeleeAttackGoal {

        SwingGoal() {
            super(BronzeSentinel.this, 1.0, true);
        }

        @Override
        protected double getAttackReachSqr(LivingEntity target) {
            return isWithinMeleeAttackRange(target) ? Double.MAX_VALUE : -1;
        }

        @Override
        protected void checkAndPerformAttack(LivingEntity target, double distance) {
            if (getSensing().hasLineOfSight(target)) {
                super.checkAndPerformAttack(target, distance);
            }
        }
    }

    class SlamGoal extends Goal {

        SlamGoal() {
            setFlags(EnumSet.of(Flag.MOVE, Flag.LOOK, Flag.JUMP));
        }

        @Override
        public boolean canUse() {
            LivingEntity target = getTarget();
            return target != null && target.isAlive() && canSlam() && onGround() && distanceToSqr(target) < (SLAM_RADIUS - 0.5) * (SLAM_RADIUS - 0.5);
        }

        @Override
        public boolean canContinueToUse() {
            return slamTicks() > 0;
        }

        @Override
        public void start() {
            getNavigation().stop();
            startSlam();
        }

        @Override
        public boolean requiresUpdateEveryTick() {
            return true;
        }

        @Override
        public void tick() {
            LivingEntity target = getTarget();
            if (target != null) {
                getLookControl().setLookAt(target, 30.0f, 30.0f);
            }
        }
    }
}
