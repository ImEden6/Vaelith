package com.mervyn.vaelith.entity;

import com.mervyn.vaelith.Constants;
import com.mervyn.vaelith.block.BrazierBlock;
import com.mervyn.vaelith.folk.FolkLife;
import com.mervyn.vaelith.folk.Resident;
import com.mervyn.vaelith.folk.Rota;
import com.mervyn.vaelith.folk.Rota.Leg;
import com.mervyn.vaelith.folk.Streets;
import com.mervyn.vaelith.folk.Streets.Stop;
import com.mervyn.vaelith.folk.Trip;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.registries.Registries;
import net.minecraft.network.chat.Component;
import net.minecraft.network.syncher.EntityDataAccessor;
import net.minecraft.network.syncher.EntityDataSerializers;
import net.minecraft.network.syncher.SynchedEntityData;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.tags.TagKey;
import net.minecraft.util.Mth;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.PathfinderMob;
import net.minecraft.world.entity.Pose;
import net.minecraft.world.entity.ai.attributes.AttributeSupplier;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.ai.goal.FloatGoal;
import net.minecraft.world.entity.ai.goal.Goal;
import net.minecraft.world.entity.ai.goal.LookAtPlayerGoal;
import net.minecraft.world.entity.ai.goal.PanicGoal;
import net.minecraft.world.entity.ai.goal.RandomLookAroundGoal;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.Vec3;
import org.jetbrains.annotations.Nullable;

import java.util.ArrayList;
import java.util.EnumSet;
import java.util.List;

public class KingdomFolk extends PathfinderMob {

    private static final int STUCK_TICKS = 100;
    private static final double LOOK_AHEAD = 8.0;
    private static final int TALK_TICKS = 60;
    private static final int ALARM_TICKS = 100;
    private static final int LINES = 4;
    private static final int LAMP_REACH = 4;
    public static final TagKey<EntityType<?>> TAG = TagKey.create(Registries.ENTITY_TYPE, ResourceLocation.fromNamespaceAndPath(Constants.MOD_ID, "kingdom_folk"));
    private static final EntityDataAccessor<String> DATA_JOB = SynchedEntityData.defineId(KingdomFolk.class, EntityDataSerializers.STRING);
    private static final EntityDataAccessor<Integer> DATA_LOOK = SynchedEntityData.defineId(KingdomFolk.class, EntityDataSerializers.INT);
    private static final EntityDataAccessor<Integer> DATA_HOUSE = SynchedEntityData.defineId(KingdomFolk.class, EntityDataSerializers.INT);
    private static final EntityDataAccessor<Boolean> DATA_TALKING = SynchedEntityData.defineId(KingdomFolk.class, EntityDataSerializers.BOOLEAN);

    @Nullable
    private FolkLife life;
    private int who;
    @Nullable
    private Stop home;
    @Nullable
    private Stop at;
    @Nullable
    private Stop heading;
    @Nullable
    private Player listener;
    private int talkTicks;
    private int alarm;
    @Nullable
    private Trip trip;
    private int next;
    private Vec3 checkpoint;
    private int sinceCheckpoint;
    private final List<BlockPos> stuckAt = new ArrayList<>();

    public KingdomFolk(EntityType<? extends KingdomFolk> type, Level level) {
        super(type, level);
    }

    public static AttributeSupplier.Builder createAttributes() {
        return Mob.createMobAttributes()
                .add(Attributes.MAX_HEALTH, 20.0)
                .add(Attributes.MOVEMENT_SPEED, 0.25)
                .add(Attributes.FOLLOW_RANGE, 48.0);
    }

    @Override
    protected void defineSynchedData(SynchedEntityData.Builder builder) {
        super.defineSynchedData(builder);
        builder.define(DATA_JOB, "householder");
        builder.define(DATA_LOOK, 0);
        builder.define(DATA_HOUSE, 0);
        builder.define(DATA_TALKING, false);
    }

    @Override
    protected void registerGoals() {
        goalSelector.addGoal(0, new FloatGoal(this));
        goalSelector.addGoal(1, new PanicGoal(this, 1.5));
        goalSelector.addGoal(2, new WalkGoal());
        goalSelector.addGoal(3, new LookAtPlayerGoal(this, Player.class, 6.0f));
        goalSelector.addGoal(4, new RandomLookAroundGoal(this));
    }

    public String job() {
        return entityData.get(DATA_JOB);
    }

    public int look() {
        return entityData.get(DATA_LOOK);
    }

    public int house() {
        return entityData.get(DATA_HOUSE);
    }

    public boolean isTalking() {
        return entityData.get(DATA_TALKING);
    }

    public boolean isLyingDown() {
        return hasPose(Pose.SLEEPING);
    }

    public void dress(String job, int house, int look) {
        entityData.set(DATA_JOB, job);
        entityData.set(DATA_LOOK, look);
        entityData.set(DATA_HOUSE, house);
    }

    public void embody(FolkLife life, int who, Resident resident, int house) {
        this.life = life;
        this.who = who;
        this.home = resident.home();
        dress(resident.job(), house, resident.look());
        setCustomName(Component.literal(resident.fullName()));
    }

    public void walk(Trip trip, Stop to) {
        walk(trip);
        at = null;
        heading = to;
    }

    public void follow(Leg leg, Streets streets) {
        if (isWalking() || talkTicks > 0 || alarm > 0) {
            return;
        }
        if (heading != null) {
            at = heading;
            heading = null;
        }
        if (at == null || !at.equals(leg.to())) {
            getUp();
            Trip there = at == null ? null : streets.trip(at, leg.to());
            walk(there == null ? new Trip(List.of(leg.to().spot())) : there, leg.to());
        } else if (distanceToSqr(at.spot().getBottomCenter()) > 2.25) {
            getUp();
            walk(new Trip(List.of(at.spot())), at);
        } else if (at.equals(home) && level().noCollision(this, getDimensions(Pose.STANDING).makeBoundingBox(at.spot().getBottomCenter()))) {
            lieDown(at);
        } else if (at.facing() != null) {
            face(at.facing().toYRot());
        }
    }

    private void lieDown(Stop bed) {
        if (isLyingDown()) {
            return;
        }
        getNavigation().stop();
        moveTo(bed.spot().getX() + 0.5, bed.spot().getY(), bed.spot().getZ() + 0.5, bed.facing().toYRot(), 0);
        face(bed.facing().toYRot());
        setPose(Pose.SLEEPING);
    }

    private void getUp() {
        if (isLyingDown()) {
            setPose(Pose.STANDING);
        }
    }

    private void face(float yaw) {
        setYRot(yaw);
        setYBodyRot(yaw);
    }

    @Override
    public Direction getBedOrientation() {
        return isLyingDown() ? Direction.fromYRot(getYRot()).getOpposite() : null;
    }

    public void tendBraziers() {
        if (isLyingDown()) {
            return;
        }
        for (BlockPos pos : BlockPos.withinManhattan(blockPosition(), LAMP_REACH, 2, LAMP_REACH)) {
            if (pos.distToCenterSqr(getX(), pos.getY() + 0.5, getZ()) <= LAMP_REACH * LAMP_REACH + 1 && BrazierBlock.light(level(), pos.immutable(), this)) {
                swing(InteractionHand.MAIN_HAND);
                return;
            }
        }
    }

    @Override
    protected InteractionResult mobInteract(Player player, InteractionHand hand) {
        if (hand != InteractionHand.MAIN_HAND || !isAlive() || isLyingDown()) {
            return InteractionResult.PASS;
        }
        if (!level().isClientSide) {
            long day = Math.floorDiv(level().getDayTime(), Rota.DAY);
            Component line = Component.translatable("folk.vaelith." + job() + "." + Math.floorMod(day + who, LINES));
            player.displayClientMessage(Component.translatable("folk.vaelith.says", getName(), line), true);
            listener = player;
            talkTicks = TALK_TICKS;
            entityData.set(DATA_TALKING, true);
            getNavigation().stop();
        }
        return InteractionResult.sidedSuccess(level().isClientSide);
    }

    @Override
    protected void customServerAiStep() {
        super.customServerAiStep();
        if (alarm > 0) {
            alarm--;
        }
        if (talkTicks > 0) {
            if (--talkTicks == 0 || alarm > 0 || !listener.isAlive()) {
                talkTicks = 0;
                listener = null;
                entityData.set(DATA_TALKING, false);
            } else {
                Vec3 to = listener.position().subtract(position());
                setYBodyRot(Mth.rotLerp(0.3f, yBodyRot, (float) (Mth.atan2(to.z, to.x) * Mth.RAD_TO_DEG) - 90));
                getLookControl().setLookAt(listener);
            }
        }
    }

    @Override
    public boolean hurt(DamageSource source, float amount) {
        boolean hurt = super.hurt(source, amount);
        if (hurt && !level().isClientSide) {
            getUp();
            alarm = ALARM_TICKS;
        }
        return hurt;
    }

    @Override
    public void die(DamageSource source) {
        super.die(source);
        if (life != null && level() instanceof ServerLevel level) {
            life.died(level, who);
            life = null;
        }
    }

    @Override
    protected void playStepSound(BlockPos pos, BlockState state) {
        playSound(SoundEvents.WOOL_STEP, 0.15f, 1.0f);
    }

    @Override
    public boolean canBeLeashed() {
        return false;
    }

    @Override
    protected boolean canRide(Entity vehicle) {
        return false;
    }

    public void walk(Trip trip) {
        this.trip = trip;
        this.next = 0;
        this.checkpoint = position();
        this.sinceCheckpoint = 0;
    }

    public boolean isWalking() {
        return trip != null;
    }

    public List<BlockPos> stuckAt() {
        return stuckAt;
    }

    @Override
    public boolean requiresCustomPersistence() {
        return true;
    }

    @Override
    protected void doPush(Entity entity) {
        if (!(entity instanceof KingdomFolk)) {
            super.doPush(entity);
        }
    }

    @Override
    public boolean canUsePortal(boolean allowPassengers) {
        return false;
    }

    class WalkGoal extends Goal {

        private int repath;

        WalkGoal() {
            setFlags(EnumSet.of(Flag.MOVE));
        }

        @Override
        public boolean canUse() {
            return trip != null && talkTicks == 0;
        }

        @Override
        public void start() {
            repath = 0;
        }

        @Override
        public void stop() {
            getNavigation().stop();
        }

        @Override
        public boolean requiresUpdateEveryTick() {
            return true;
        }

        @Override
        public void tick() {
            if (trip == null) {
                return;
            }
            List<BlockPos> points = trip.points();
            for (int i = trip.ahead(next, LOOK_AHEAD); i >= next; i--) {
                Vec3 point = Vec3.atBottomCenterOf(points.get(i));
                if (Math.abs(point.y - getY()) < 1.5 && point.subtract(position()).horizontalDistanceSqr() < 1.0) {
                    next = i + 1;
                    break;
                }
            }
            if (next >= points.size()) {
                trip = null;
                return;
            }
            if (++sinceCheckpoint >= STUCK_TICKS) {
                if (position().distanceToSqr(checkpoint) < 2.25) {
                    skipAhead(points);
                    if (trip == null) {
                        return;
                    }
                }
                checkpoint = position();
                sinceCheckpoint = 0;
            }
            if (--repath <= 0 || getNavigation().isDone()) {
                BlockPos target = points.get(trip.ahead(next, LOOK_AHEAD));
                getNavigation().moveTo(getNavigation().createPath(target, 0), 1.0);
                repath = 20;
            }
        }

        private void skipAhead(List<BlockPos> points) {
            Constants.LOG.debug("{} got stuck at {} on the way to {}", getUUID(), blockPosition(), points.get(next));
            stuckAt.add(blockPosition());
            while (next < points.size()) {
                Vec3 to = Vec3.atBottomCenterOf(points.get(next++));
                if (level().noCollision(KingdomFolk.this, getDimensions(getPose()).makeBoundingBox(to))) {
                    moveTo(to.x, to.y, to.z);
                    getNavigation().stop();
                    break;
                }
            }
            if (next >= points.size()) {
                trip = null;
            }
        }
    }
}
