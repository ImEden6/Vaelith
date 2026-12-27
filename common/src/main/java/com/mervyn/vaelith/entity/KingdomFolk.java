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
import net.minecraft.core.SectionPos;
import net.minecraft.core.particles.BlockParticleOption;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.core.registries.Registries;
import net.minecraft.network.chat.Component;
import net.minecraft.network.syncher.EntityDataAccessor;
import net.minecraft.network.syncher.EntityDataSerializers;
import net.minecraft.network.syncher.SynchedEntityData;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.tags.TagKey;
import net.minecraft.util.Mth;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.damagesource.DamageType;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityDimensions;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.PathfinderMob;
import net.minecraft.world.entity.Pose;
import net.minecraft.world.entity.ai.attributes.AttributeSupplier;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.ai.control.BodyRotationControl;
import net.minecraft.world.entity.ai.control.LookControl;
import net.minecraft.world.entity.ai.goal.FloatGoal;
import net.minecraft.world.entity.ai.goal.Goal;
import net.minecraft.world.entity.ai.goal.LookAtPlayerGoal;
import net.minecraft.world.entity.ai.goal.PanicGoal;
import net.minecraft.world.entity.ai.goal.RandomLookAroundGoal;
import net.minecraft.world.entity.ai.navigation.GroundPathNavigation;
import net.minecraft.world.entity.ai.navigation.PathNavigation;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.inventory.MerchantMenu;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.trading.Merchant;
import net.minecraft.world.item.trading.MerchantOffer;
import net.minecraft.world.item.trading.MerchantOffers;
import net.minecraft.world.level.ClipContext;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.SoundType;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.pathfinder.BlockPathTypes;
import net.minecraft.world.level.pathfinder.Node;
import net.minecraft.world.level.pathfinder.Path;
import net.minecraft.world.level.pathfinder.PathFinder;
import net.minecraft.world.level.pathfinder.WalkNodeEvaluator;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;
import org.jetbrains.annotations.Nullable;

import java.util.ArrayList;
import java.util.EnumSet;
import java.util.List;
import java.util.Optional;

public class KingdomFolk extends PathfinderMob implements Merchant {

    private static final int STUCK_TICKS = 100;
    private static final double LOOK_AHEAD = 8.0;
    private static final int TALK_TICKS = 60;
    private static final int ALARM_TICKS = 100;
    private static final int LINES = 4;
    private static final int LAMP_REACH = 5;
    private static final int TRADE_REACH = 8;
    private static final double FROM_WALL = 0.2;
    private static final int SETTLE_TICKS = 40;
    private static final int RISE_TICKS = 8;
    private static final float TURN = 20;
    private static final float EYE_HEIGHT = 1.62f;
    public static final TagKey<EntityType<?>> TAG = TagKey.create(Registries.ENTITY_TYPE, new ResourceLocation(Constants.MOD_ID, "kingdom_folk"));
    public static final TagKey<DamageType> PANIC_CAUSES = TagKey.create(Registries.DAMAGE_TYPE, new ResourceLocation(Constants.MOD_ID, "panic_causes"));
    private static final EntityDataAccessor<String> DATA_JOB = SynchedEntityData.defineId(KingdomFolk.class, EntityDataSerializers.STRING);
    private static final EntityDataAccessor<Integer> DATA_LOOK = SynchedEntityData.defineId(KingdomFolk.class, EntityDataSerializers.INT);
    private static final EntityDataAccessor<Integer> DATA_HOUSE = SynchedEntityData.defineId(KingdomFolk.class, EntityDataSerializers.INT);
    private static final EntityDataAccessor<Boolean> DATA_TALKING = SynchedEntityData.defineId(KingdomFolk.class, EntityDataSerializers.BOOLEAN);
    private static final EntityDataAccessor<Boolean> DATA_HAMMER = SynchedEntityData.defineId(KingdomFolk.class, EntityDataSerializers.BOOLEAN);
    private static final EntityDataAccessor<Boolean> DATA_HAMMERING = SynchedEntityData.defineId(KingdomFolk.class, EntityDataSerializers.BOOLEAN);
    private static final EntityDataAccessor<Boolean> DATA_SHARPENING = SynchedEntityData.defineId(KingdomFolk.class, EntityDataSerializers.BOOLEAN);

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
    @Nullable
    private Player customer;
    private MerchantOffers offers = new MerchantOffers();
    private int lastSale;
    private int alarm;
    @Nullable
    private Stop wall;
    @Nullable
    private Stop hut;
    private boolean seated;
    private int rising;
    private int settling;
    @Nullable
    private Vec3 settledAt;
    private int beat;
    private float work;
    private float workBefore;
    private float grind;
    private float grindBefore;
    private float seat;
    private float seatBefore;
    private float talk;
    private float talkBefore;
    private int posture;
    @Nullable
    private Trip trip;
    private int next;
    private Vec3 checkpoint;
    private int sinceCheckpoint;
    private final List<BlockPos> stuckAt = new ArrayList<>();
    private int highest;

    public KingdomFolk(EntityType<? extends KingdomFolk> type, Level level) {
        super(type, level);
        setPathfindingMalus(BlockPathTypes.TRAPDOOR, -1);
        lookControl = new LookControl(this) {
            @Override
            protected Optional<Float> getYRotD() {
                return super.getYRotD().map(yaw -> {
                    float turn = Mth.degreesDifference(getYRot(), yaw);
                    return isSitting() ? getYRot() + (Math.abs(turn) > 100 ? 0 : Mth.clamp(turn, -45, 45)) : yaw;
                });
            }
        };
    }

    @Override
    protected PathNavigation createNavigation(Level level) {
        return new FolkNavigation(level);
    }

    @Override
    protected BodyRotationControl createBodyControl() {
        return new BodyRotationControl(this) {
            @Override
            public void clientTick() {
                if (seat > 0 || isSitting() || isSharpening()) {
                    yBodyRot = Mth.rotLerp(0.3f, yBodyRot, getYRot());
                } else {
                    super.clientTick();
                }
            }
        };
    }

    public static AttributeSupplier.Builder createAttributes() {
        return Mob.createMobAttributes()
                .add(Attributes.MAX_HEALTH, 20.0)
                .add(Attributes.MOVEMENT_SPEED, 0.25)
                .add(Attributes.FOLLOW_RANGE, 48.0);
    }

    @Override
    protected float getStandingEyeHeight(Pose pose, EntityDimensions size) {
        return EYE_HEIGHT;
    }

    @Override
    protected void defineSynchedData() {
        super.defineSynchedData();
        entityData.define(DATA_JOB, "householder");
        entityData.define(DATA_LOOK, 0);
        entityData.define(DATA_HOUSE, 0);
        entityData.define(DATA_TALKING, false);
        entityData.define(DATA_HAMMER, false);
        entityData.define(DATA_HAMMERING, false);
        entityData.define(DATA_SHARPENING, false);
    }

    @Override
    protected void registerGoals() {
        goalSelector.addGoal(0, new FloatGoal(this));
        goalSelector.addGoal(1, new FolkPanicGoal());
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

    public boolean hasHammer() {
        return entityData.get(DATA_HAMMER);
    }

    public boolean isHammering() {
        return entityData.get(DATA_HAMMERING);
    }

    public void showHammer(boolean held, boolean working) {
        entityData.set(DATA_HAMMER, held);
        entityData.set(DATA_HAMMERING, working);
    }

    public boolean isSharpening() {
        return entityData.get(DATA_SHARPENING);
    }

    public boolean isSitting() {
        return hasPose(Pose.SITTING);
    }

    public void showSharpening() {
        entityData.set(DATA_HAMMER, true);
        entityData.set(DATA_SHARPENING, true);
    }

    public float grind(float partial) {
        return Mth.lerp(partial, grindBefore, grind);
    }

    public float whetAt(float partial) {
        return beat + (isNoAi() ? Math.floorMod(getUUID().getLeastSignificantBits(), Whetting.length(strokes())) : partial);
    }

    public float seat(float partial) {
        float t = Mth.lerp(partial, seatBefore, seat);
        return t * t * (3 - 2 * t);
    }

    public float talk(float partial) {
        float t = Mth.lerp(partial, talkBefore, talk);
        return t * t * (3 - 2 * t);
    }

    public int posture() {
        return posture;
    }

    public static int postureAt(BlockPos pos) {
        return Math.floorMod(pos.getX() + pos.getZ(), 3);
    }

    public boolean sitsMirrored() {
        return (getUUID().getLeastSignificantBits() & 1) == 1;
    }

    public int idle() {
        return Math.floorMod(getUUID().getLeastSignificantBits(), 2400);
    }

    public float work(float partial) {
        return Mth.lerp(partial, workBefore, work);
    }

    public int strokes() {
        return 3 + Math.floorMod(getUUID().getMostSignificantBits(), 3);
    }

    public float beatAt(float partial) {
        return Math.floorMod(getUUID().getLeastSignificantBits(), HammerSwing.length(strokes())) + beat + (isNoAi() ? 0 : partial);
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
        if (isWalking() || isBusy() || alarm > 0) {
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
        } else if (distanceToSqr(Vec3.atBottomCenterOf(at.spot())) > 2.25) {
            getUp();
            walk(new Trip(List.of(at.spot())), at);
        } else if (at.equals(home) && level().noCollision(this, getDimensions(Pose.STANDING).makeBoundingBox(Vec3.atBottomCenterOf(at.spot())))) {
            lieDown(at);
        } else if (at.facing() != null && (hut == null || !isFurnished())) {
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
        if (isSitting()) {
            rising = RISE_TICKS;
        }
        if (isLyingDown() || isSitting()) {
            setPose(Pose.STANDING);
        }
    }

    private void face(float yaw) {
        setYRot(yaw);
        setYBodyRot(yaw);
    }

    private boolean turnTo(float yaw) {
        float turn = Mth.clamp(Mth.degreesDifference(getYRot(), yaw), -TURN, TURN);
        setYHeadRot(getYHeadRot() + turn);
        face(getYRot() + turn);
        return Mth.degreesDifferenceAbs(getYRot(), yaw) < 1;
    }

    @Override
    public Direction getBedOrientation() {
        return isLyingDown() ? Direction.fromYRot(getYRot()).getOpposite() : null;
    }

    public void restAt(@Nullable Stop hut, boolean seated) {
        this.hut = hut;
        this.seated = seated;
    }

    public void build(@Nullable Stop wall) {
        this.wall = wall;
        entityData.set(DATA_HAMMER, wall != null || hut != null && !seated || hasHammer() && (isWalking() || isBusy() || alarm > 0));
    }

    private boolean isAtTheWall() {
        if (wall == null || isWalking() || isBusy() || isLyingDown() || alarm > 0 || !blockPosition().closerThan(wall.spot(), 1.5)) {
            settling = 0;
            settledAt = null;
            return false;
        }
        Vec3 stand = Vec3.atBottomCenterOf(wall.spot()).relative(wall.facing(), -FROM_WALL);
        if (settledAt != null && position().distanceToSqr(settledAt) > 0.04) {
            settledAt = null;
            settling = 0;
        }
        if (settledAt == null) {
            if (settling < SETTLE_TICKS && position().distanceToSqr(stand) > 0.01) {
                settling++;
                getMoveControl().setWantedPosition(stand.x, stand.y, stand.z, 0.6);
                return false;
            }
            settledAt = position();
        }
        face(wall.facing().toYRot());
        getLookControl().setLookAt(getX() + wall.facing().getStepX(), getEyeY(), getZ() + wall.facing().getStepZ());
        return Math.abs(Mth.wrapDegrees(getYHeadRot() - getYRot())) < 30;
    }

    private boolean isAtTheHut() {
        if (!isAtHutSpot() || !onGround() || isBusy() && !isSitting() || isLyingDown() || alarm > 0 || !isFurnished()) {
            return false;
        }
        Vec3 stand = Vec3.atBottomCenterOf(hut.spot());
        if (!isSitting() && position().distanceToSqr(stand) > 0.04) {
            getMoveControl().setWantedPosition(stand.x, stand.y, stand.z, 0.6);
            return false;
        }
        setPos(stand);
        setDeltaMovement(0, getDeltaMovement().y, 0);
        if (!turnTo(hut.facing().toYRot())) {
            return false;
        }
        if (isSitting()) {
            return true;
        }
        getLookControl().setLookAt(getX() + hut.facing().getStepX(), getEyeY(), getZ() + hut.facing().getStepZ());
        return Math.abs(Mth.wrapDegrees(getYHeadRot() - getYRot())) < 30;
    }

    private boolean isAtHutSpot() {
        return hut != null && !isWalking() && blockPosition().closerThan(hut.spot(), 1.5);
    }

    private boolean isFurnished() {
        BlockPos pos = hut.spot().relative(hut.facing(), seated ? -1 : 1);
        BlockState state = level().getBlockState(pos);
        return seated ? state.getCollisionShape(level(), pos).max(Direction.Axis.Y) == 0.5 : state.is(Blocks.GRINDSTONE);
    }

    private void spark() {
        Direction facing = getDirection();
        Vec3 at = position().add(0, 1.02, 0).relative(facing, 0.82);
        for (int i = 0; i < 2; i++) {
            Vec3 speed = Vec3.ZERO.relative(facing, 0.35 + random.nextDouble() * 0.15).relative(facing.getClockWise(), (random.nextDouble() - 0.5) * 0.3);
            level().addParticle(ParticleTypes.CRIT, at.x, at.y, at.z, speed.x, 0.25, speed.z);
        }
    }

    private void chip() {
        Direction facing = getDirection();
        Vec3 from = position().add(0, 1.1, 0).relative(facing.getClockWise(), 0.48);
        BlockHitResult hit = level().clip(new ClipContext(from, from.relative(facing, 1), ClipContext.Block.COLLIDER, ClipContext.Fluid.NONE, this));
        if (hit.getType() == HitResult.Type.MISS) {
            return;
        }
        BlockState state = level().getBlockState(hit.getBlockPos());
        SoundType sound = state.getSoundType();
        Vec3 at = hit.getLocation();
        level().playLocalSound(at.x, at.y, at.z, sound.getHitSound(), SoundSource.NEUTRAL, 0.3f, sound.getPitch() * (0.95f + random.nextFloat() * 0.15f), false);
        Vec3 off = at.relative(facing, -0.05);
        for (int i = 0; i < 4; i++) {
            Vec3 speed = Vec3.ZERO.relative(facing, -0.08).relative(facing.getClockWise(), (random.nextDouble() - 0.5) * 0.1);
            level().addParticle(new BlockParticleOption(ParticleTypes.BLOCK, state), off.x, off.y, off.z, speed.x, 0.05, speed.z);
        }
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
        if (level() instanceof ServerLevel level) {
            if (customer != null) {
                say(player);
            } else if (!trade(level, player)) {
                talk(player);
            }
        }
        return InteractionResult.sidedSuccess(level().isClientSide);
    }

    private void say(Player player) {
        long day = Math.floorDiv(level().getDayTime(), Rota.DAY);
        Component line = Component.translatable("folk.vaelith." + (isAtHutSpot() ? "hut." : "") + job() + "." + Math.floorMod(day + who, LINES));
        player.displayClientMessage(Component.translatable("folk.vaelith.says", getName(), line), true);
    }

    private void talk(Player player) {
        say(player);
        listener = player;
        talkTicks = TALK_TICKS;
        entityData.set(DATA_TALKING, true);
        getNavigation().stop();
    }

    private void stopTalking() {
        talkTicks = 0;
        listener = null;
        entityData.set(DATA_TALKING, false);
    }

    private boolean trade(ServerLevel level, Player player) {
        if (life == null || alarm > 0) {
            return false;
        }
        offers = life.offers(level, who);
        if (offers.isEmpty()) {
            return false;
        }
        stopTalking();
        getNavigation().stop();
        customer = player;
        Component works = life.isAtDesk(who) ? life.works().title() : null;
        openTradingScreen(player, works == null ? getName() : works, 0);
        return true;
    }

    private boolean isBusy() {
        return talkTicks > 0 || customer != null;
    }

    private boolean customerLeft() {
        return alarm > 0 || !customer.isAlive() || distanceToSqr(customer) > TRADE_REACH * TRADE_REACH || !(customer.containerMenu instanceof MerchantMenu);
    }

    @Override
    public void setTradingPlayer(@Nullable Player player) {
        Player was = customer;
        customer = player;
        if (player == null && was != null && was.isAlive() && isAlive()) {
            talk(was);
            Component works = life != null && life.isAtDesk(who) ? life.works().line() : null;
            if (works != null) {
                was.displayClientMessage(works, true);
            }
        }
    }

    @Nullable
    @Override
    public Player getTradingPlayer() {
        return customer;
    }

    @Override
    public MerchantOffers getOffers() {
        return offers;
    }

    @Override
    public void overrideOffers(MerchantOffers offers) {
    }

    @Override
    public void notifyTrade(MerchantOffer offer) {
        offer.increaseUses();
        if (life != null && level() instanceof ServerLevel level) {
            if (life.sold(level, who, offers.indexOf(offer)) && customer != null) {
                customer.sendMerchantOffers(customer.containerMenu.containerId, offers, 0, 0, false, false);
            }
        }
        if (lastSale != tickCount) {
            lastSale = tickCount;
            playSound(getNotifyTradeSound(), 0.6f, 1.2f);
        }
    }

    @Override
    public void notifyTradeUpdated(ItemStack stack) {
    }

    @Override
    public int getVillagerXp() {
        return 0;
    }

    @Override
    public void overrideXp(int xp) {
    }

    @Override
    public boolean showProgressBar() {
        return false;
    }

    @Override
    public SoundEvent getNotifyTradeSound() {
        return SoundEvents.ARMOR_EQUIP_GOLD;
    }

    @Override
    public boolean isClientSide() {
        return level().isClientSide;
    }

    @Override
    public void remove(RemovalReason reason) {
        customer = null;
        super.remove(reason);
    }

    @Override
    public void aiStep() {
        updateSwingTime();
        super.aiStep();
        if (level().isClientSide) {
            if (isHammering()) {
                yBodyRot = Mth.rotLerp(0.3f, yBodyRot, getYRot());
            }
            workBefore = work;
            work = Mth.clamp(work + (isHammering() ? 0.125f : -0.125f), 0, 1);
            grindBefore = grind;
            grind = Mth.clamp(grind + (isSharpening() ? 0.125f : -0.125f), 0, 1);
            if (seat == 0) {
                posture = postureAt(blockPosition());
            }
            seatBefore = seat;
            boolean turned = seat > 0 || Math.abs(Mth.wrapDegrees(yBodyRot - getYRot())) < 20;
            seat = Mth.clamp(seat + (isSitting() ? turned ? 0.125f : 0 : hurtTime > 0 ? -0.25f : -0.125f), 0, 1);
            if (tickCount == 1 && isSitting()) {
                yBodyRot = yBodyRotO = getYRot();
                seat = seatBefore = 1;
            }
            talkBefore = talk;
            talk = Mth.clamp(talk + (isTalking() ? 0.125f : hurtTime > 0 ? -0.25f : -0.125f), 0, 1);
            if (work == 0 && workBefore == 0 && grind == 0 && grindBefore == 0) {
                beat = 0;
            } else if (!isNoAi()) {
                beat++;
                if (isHammering() && work == 1 && HammerSwing.isHit(beatAt(0), strokes())) {
                    chip();
                }
                if (isSharpening() && grind == 1 && Whetting.isSpark(whetAt(0), strokes())) {
                    spark();
                }
            }
        }
    }

    @Override
    protected void customServerAiStep() {
        super.customServerAiStep();
        if (alarm > 0) {
            alarm--;
        }
        if (customer != null && customerLeft()) {
            customer = null;
        }
        if (talkTicks > 0 && (--talkTicks == 0 || alarm > 0 || !listener.isAlive())) {
            stopTalking();
        }
        Player facing = customer != null ? customer : listener;
        if (facing != null) {
            Vec3 to = facing.position().subtract(position());
            setYBodyRot(Mth.rotLerp(0.3f, yBodyRot, (float) (Mth.atan2(to.z, to.x) * Mth.RAD_TO_DEG) - 90));
            getLookControl().setLookAt(facing);
        }
        entityData.set(DATA_HAMMERING, isAtTheWall());
        if (rising > 0) {
            rising--;
        }
        boolean there = isAtTheHut();
        entityData.set(DATA_SHARPENING, there && !seated);
        if (there && seated) {
            setPose(Pose.SITTING);
        } else if (isSitting()) {
            getUp();
        }
    }

    @Override
    public boolean hurt(DamageSource source, float amount) {
        boolean hurt = super.hurt(source, amount);
        if (hurt && !level().isClientSide) {
            getUp();
            alarm = ALARM_TICKS;
            entityData.set(DATA_HAMMERING, false);
            entityData.set(DATA_SHARPENING, false);
        }
        return hurt;
    }

    @Override
    public void die(DamageSource source) {
        super.die(source);
        customer = null;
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
    public boolean canBeLeashed(Player player) {
        return false;
    }

    @Override
    public float getPickRadius() {
        return isSitting() ? 0.25f : super.getPickRadius();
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
    public boolean canChangeDimensions() {
        return false;
    }

    private class FolkNavigation extends GroundPathNavigation {
        FolkNavigation(Level level) {
            super(KingdomFolk.this, level);
        }

        @Override
        protected PathFinder createPathFinder(int maxVisitedNodes) {
            nodeEvaluator = new WalkNodeEvaluator() {
                // Vanilla doesn't check the headroom of a diagonal hop, so anything hanging over the last block stops it
                @Override
                public int getNeighbors(Node[] around, Node from) {
                    int found = super.getNeighbors(around, from);
                    int kept = 0;
                    for (int i = 0; i < found; i++) {
                        boolean diagonal = around[i].x != from.x && around[i].z != from.z;
                        if (around[i].y <= from.y || !diagonal && around[i].y <= highest) {
                            around[kept++] = around[i];
                        }
                    }
                    return kept;
                }
            };
            nodeEvaluator.setCanPassDoors(true);
            return new PathFinder(nodeEvaluator, maxVisitedNodes);
        }

        // Same as vanilla. Forge 1.20.1 puts the middle of a block at 0.8 of it for someone 0.6 wide, so people cut corners going west and north
        @Override
        protected void followThePath() {
            Vec3 at = getTempMobPos();
            Vec3 middle = Vec3.atBottomCenterOf(path.getNextNodePos());
            maxDistanceToWaypoint = 0.75f - getBbWidth() / 2;
            boolean there = Math.abs(getX() - middle.x) <= maxDistanceToWaypoint && Math.abs(getZ() - middle.z) <= maxDistanceToWaypoint && Math.abs(getY() - middle.y) < 1;
            if (there || canCutCorner(path.getNextNode().type) && isPast(at, middle)) {
                path.advance();
            }
            doStuckDetection(at);
        }

        private boolean isPast(Vec3 at, Vec3 middle) {
            if (path.getNextNodeIndex() + 1 >= path.getNodeCount() || !at.closerThan(middle, 2)) {
                return false;
            }
            Vec3 back = middle.subtract(at);
            Vec3 on = Vec3.atBottomCenterOf(path.getNodePos(path.getNextNodeIndex() + 1)).subtract(at);
            return (on.lengthSqr() < back.lengthSqr() || back.lengthSqr() < 0.5) && on.dot(back) < 0;
        }

        @Override
        public Path createPath(BlockPos pos, int accuracy) {
            return level.getChunkSource().getChunkNow(SectionPos.blockToSectionCoord(pos.getX()), SectionPos.blockToSectionCoord(pos.getZ())) == null ? null : super.createPath(pos, accuracy);
        }
    }

    private class FolkPanicGoal extends PanicGoal {
        FolkPanicGoal() {
            super(KingdomFolk.this, 1.5);
        }

        @Override
        protected boolean shouldPanic() {
            return getLastDamageSource() != null && getLastDamageSource().is(PANIC_CAUSES);
        }
    }

    class WalkGoal extends Goal {

        private int repath;

        WalkGoal() {
            setFlags(EnumSet.of(Flag.MOVE));
        }

        @Override
        public boolean canUse() {
            return trip != null && !isBusy() && !isSitting() && rising == 0;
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
                int aim = trip.ahead(next, LOOK_AHEAD);
                BlockPos target = points.get(aim);
                highest = points.subList(next, aim + 1).stream().mapToInt(BlockPos::getY).max().getAsInt();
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
