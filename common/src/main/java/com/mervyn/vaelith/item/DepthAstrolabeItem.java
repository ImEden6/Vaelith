package com.mervyn.vaelith.item;

import com.mervyn.vaelith.Constants;
import com.mervyn.vaelith.revival.EngineRegistry;
import com.mervyn.vaelith.revival.KingdomRevivalData;
import com.mervyn.vaelith.revival.KingdomRevivalData.KingdomRecord;
import com.mervyn.vaelith.revival.KingdomRevivalData.QuarterState;
import com.mervyn.vaelith.worldgen.StructureSearch;
import net.minecraft.ChatFormatting;
import net.minecraft.core.BlockPos;
import net.minecraft.core.particles.DustParticleOptions;
import net.minecraft.core.registries.Registries;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.tags.TagKey;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResultHolder;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.levelgen.structure.Structure;
import net.minecraft.world.phys.Vec3;
import org.jetbrains.annotations.Nullable;
import org.joml.Vector3f;

import java.util.Collections;
import java.util.Comparator;
import java.util.List;
import java.util.Objects;
import java.util.Set;
import java.util.WeakHashMap;
import java.util.concurrent.CompletableFuture;

public class DepthAstrolabeItem extends Item {

    public static final TagKey<Structure> MAJOR_SITES = TagKey.create(Registries.STRUCTURE, new ResourceLocation(Constants.MOD_ID, "major_sites"));
    public static final TagKey<Item> FUEL = TagKey.create(Registries.ITEM, new ResourceLocation(Constants.MOD_ID, "astrolabe_fuel"));
    public static final int COOLDOWN = 100;
    private static final Set<ServerPlayer> SEARCHING = Collections.synchronizedSet(Collections.newSetFromMap(new WeakHashMap<>()));
    private static final int[] BANDS = {96, 320, 1000};
    private static final DustParticleOptions ARC = new DustParticleOptions(new Vector3f(0.97f, 0.76f, 0.37f), 1.0f);

    public DepthAstrolabeItem(Properties properties) {
        super(properties);
    }

    @Override
    public InteractionResultHolder<ItemStack> use(Level level, Player player, InteractionHand hand) {
        ItemStack astrolabe = player.getItemInHand(hand);
        if (!(level instanceof ServerLevel server) || !(player instanceof ServerPlayer serverPlayer)) {
            return InteractionResultHolder.sidedSuccess(astrolabe, level.isClientSide);
        }
        if (SEARCHING.contains(serverPlayer)) {
            return InteractionResultHolder.fail(astrolabe);
        }
        ItemStack focus = player.getItemInHand(hand == InteractionHand.MAIN_HAND ? InteractionHand.OFF_HAND : InteractionHand.MAIN_HAND);
        EngineRegistry.DistrictEngines district = EngineRegistry.INSTANCE.findByFocus(focus);
        if (district != null) {
            player.getCooldowns().addCooldown(this, COOLDOWN);
            turn(server, serverPlayer, resolveQuarterTarget(server, player.blockPosition(), district), district.focusItemTag(), 0.9f);
            return InteractionResultHolder.consume(astrolabe);
        }
        if (!player.getAbilities().instabuild && find(player, FUEL).isEmpty()) {
            player.displayClientMessage(Component.translatable("message.vaelith.astrolabe.no_fuel").withStyle(ChatFormatting.GOLD), true);
            return InteractionResultHolder.fail(astrolabe);
        }
        player.getCooldowns().addCooldown(this, COOLDOWN);
        turn(server, serverPlayer, StructureSearch.nearest(server, MAJOR_SITES, player.blockPosition(), VisitedSites.get(server).of(serverPlayer)), FUEL, 0.7f);
        return InteractionResultHolder.consume(astrolabe);
    }

    public static void turn(ServerLevel level, ServerPlayer player, CompletableFuture<BlockPos> search, TagKey<Item> fuel, float pitch) {
        SEARCHING.add(player);
        search.whenComplete((target, error) -> {
            SEARCHING.remove(player);
            if (error != null) {
                Constants.LOG.error("Astrolabe search failed", error);
            } else if (player.isAlive() && !player.hasDisconnected() && player.level() == level) {
                settle(level, player, target, fuel, pitch);
            }
        });
        if (SEARCHING.contains(player)) {
            player.displayClientMessage(Component.translatable("message.vaelith.astrolabe.turning").withStyle(ChatFormatting.GRAY), true);
        }
    }

    private static void settle(ServerLevel level, ServerPlayer player, @Nullable BlockPos target, TagKey<Item> fuel, float pitch) {
        ItemStack spent = find(player, fuel);
        boolean paid = player.getAbilities().instabuild || !spent.isEmpty();
        if (target == null || !paid) {
            player.displayClientMessage(Component.translatable("message.vaelith.astrolabe." + (paid ? "nothing" : "fuel_gone")).withStyle(ChatFormatting.GRAY), true);
            level.playSound(null, player.blockPosition(), SoundEvents.AMETHYST_BLOCK_RESONATE, SoundSource.PLAYERS, 0.8f, 0.5f);
            return;
        }
        if (!player.getAbilities().instabuild) {
            spent.shrink(1);
        }
        double dx = target.getX() + 0.5 - player.getX();
        double dz = target.getZ() + 0.5 - player.getZ();
        double distance = Math.sqrt(dx * dx + dz * dz);
        arc(level, player, dx / Math.max(distance, 1), dz / Math.max(distance, 1));
        player.displayClientMessage(Component.translatable("message.vaelith.astrolabe.band." + band(distance)).withStyle(ChatFormatting.GOLD), true);
        level.playSound(null, player.blockPosition(), SoundEvents.AMETHYST_BLOCK_CHIME, SoundSource.PLAYERS, 1.0f, pitch);
    }

    @Override
    public void inventoryTick(ItemStack stack, Level level, Entity entity, int slot, boolean selected) {
        if (entity instanceof ServerPlayer player && level.getGameTime() % 40 == 0 && SEARCHING.contains(player)) {
            player.displayClientMessage(Component.translatable("message.vaelith.astrolabe.turning").withStyle(ChatFormatting.GRAY), true);
        }
    }

    public static int band(double distance) {
        for (int i = 0; i < BANDS.length; i++) {
            if (distance < BANDS[i]) {
                return i;
            }
        }
        return BANDS.length;
    }

    public static CompletableFuture<BlockPos> resolveQuarterTarget(ServerLevel level, BlockPos from, EngineRegistry.DistrictEngines district) {
        KingdomRecord nearest = KingdomRevivalData.get(level).findNearest(from, district.district());
        EngineRegistry.DistrictEngines own = nearest != null ? EngineRegistry.INSTANCE.get(nearest.theme(), district.district()) : null;
        List<TagKey<Structure>> sites = (own != null ? own : district).engines().stream()
                .map(EngineRegistry.EngineEntry::siteStructureTag)
                .filter(Objects::nonNull)
                .distinct()
                .toList();
        CompletableFuture<BlockPos> search = CompletableFuture.completedFuture(null);
        for (TagKey<Structure> site : sites) {
            search = search.thenCompose(found -> found != null ? CompletableFuture.completedFuture(found) : StructureSearch.nearest(level, site, from));
        }
        return search.thenApply(found -> found != null || nearest == null ? found : altar(nearest, from, district.district()));
    }

    @Nullable
    private static BlockPos altar(KingdomRecord kingdom, BlockPos from, String district) {
        return kingdom.allQuarters().stream()
                .filter(q -> q.districtType().equals(district))
                .min(Comparator.comparing(QuarterState::isRevived).thenComparingDouble(q -> q.anchorPos().distSqr(from)))
                .map(QuarterState::anchorPos)
                .orElse(null);
    }

    private static ItemStack find(Player player, TagKey<Item> tag) {
        for (InteractionHand hand : InteractionHand.values()) {
            if (player.getItemInHand(hand).is(tag)) {
                return player.getItemInHand(hand);
            }
        }
        return player.getInventory().items.stream().filter(stack -> stack.is(tag)).findFirst().orElse(ItemStack.EMPTY);
    }

    private static void arc(ServerLevel level, ServerPlayer player, double dirX, double dirZ) {
        Vec3 eye = player.getEyePosition();
        for (int i = 1; i <= 16; i++) {
            double t = i / 16.0;
            double reach = 1.0 + t * 6.0;
            double lift = Math.sin(t * Math.PI) * 1.2 - 0.4;
            level.sendParticles(player, ARC, true, eye.x + dirX * reach, eye.y + lift, eye.z + dirZ * reach, 2, 0.02, 0.02, 0.02, 0);
        }
    }
}
