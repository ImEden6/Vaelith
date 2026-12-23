package com.mervyn.vaelith.entity;

import com.mervyn.vaelith.Constants;
import com.mervyn.vaelith.folk.Trip;
import net.minecraft.core.BlockPos;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.PathfinderMob;
import net.minecraft.world.entity.ai.attributes.AttributeSupplier;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.ai.goal.FloatGoal;
import net.minecraft.world.entity.ai.goal.Goal;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.Vec3;
import org.jetbrains.annotations.Nullable;

import java.util.ArrayList;
import java.util.EnumSet;
import java.util.List;

public class KingdomFolk extends PathfinderMob {

    private static final int STUCK_TICKS = 100;
    private static final double LOOK_AHEAD = 8.0;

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
    protected void registerGoals() {
        goalSelector.addGoal(0, new FloatGoal(this));
        goalSelector.addGoal(2, new WalkGoal());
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
            return trip != null;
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
