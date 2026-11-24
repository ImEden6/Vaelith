package com.mervyn.vaelith.item;

import com.mervyn.vaelith.Constants;
import com.mervyn.vaelith.revival.EngineRegistry;
import com.mervyn.vaelith.revival.KingdomRevivalData;
import com.mervyn.vaelith.revival.KingdomRevivalData.KingdomRecord;
import com.mervyn.vaelith.revival.KingdomRevivalData.QuarterState;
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
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.levelgen.structure.Structure;
import net.minecraft.world.phys.Vec3;
import org.jetbrains.annotations.Nullable;
import org.joml.Vector3f;

public class DepthAstrolabeItem extends Item {

    public static final TagKey<Structure> MAJOR_SITES = TagKey.create(Registries.STRUCTURE, ResourceLocation.fromNamespaceAndPath(Constants.MOD_ID, "major_sites"));
    public static final TagKey<Item> FUEL = TagKey.create(Registries.ITEM, ResourceLocation.fromNamespaceAndPath(Constants.MOD_ID, "astrolabe_fuel"));
    public static final int COOLDOWN = 100;
    public static final int SEARCH_RINGS = 64;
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
        ItemStack focus = focusItem(player);
        if (focus != null) {
            EngineRegistry.DistrictEngines district = EngineRegistry.INSTANCE.findByFocus(focus);
            if (district != null) {
                player.getCooldowns().addCooldown(this, COOLDOWN);
                BlockPos target = resolveQuarterTarget(server, player.blockPosition(), district);
                if (target == null) {
                    player.displayClientMessage(Component.translatable("message.vaelith.astrolabe.nothing").withStyle(ChatFormatting.GRAY), true);
                    level.playSound(null, player.blockPosition(), SoundEvents.AMETHYST_BLOCK_RESONATE, SoundSource.PLAYERS, 0.8f, 0.5f);
                    return InteractionResultHolder.consume(astrolabe);
                }
                if (!player.getAbilities().instabuild) {
                    focus.consume(1, player);
                }
                double dx = target.getX() + 0.5 - player.getX();
                double dz = target.getZ() + 0.5 - player.getZ();
                double distance = Math.sqrt(dx * dx + dz * dz);
                arc(server, serverPlayer, dx / Math.max(distance, 1), dz / Math.max(distance, 1));
                player.displayClientMessage(Component.translatable("message.vaelith.astrolabe.band." + band(distance)).withStyle(ChatFormatting.GOLD), true);
                level.playSound(null, player.blockPosition(), SoundEvents.AMETHYST_BLOCK_CHIME, SoundSource.PLAYERS, 1.0f, 0.9f);
                return InteractionResultHolder.consume(astrolabe);
            }
        }
        ItemStack fuel = fuel(player);
        if (fuel == null) {
            player.displayClientMessage(Component.translatable("message.vaelith.astrolabe.no_fuel").withStyle(ChatFormatting.GOLD), true);
            return InteractionResultHolder.fail(astrolabe);
        }
        player.getCooldowns().addCooldown(this, COOLDOWN);
        BlockPos site = server.findNearestMapStructure(MAJOR_SITES, player.blockPosition(), SEARCH_RINGS, false);
        if (site == null) {
            player.displayClientMessage(Component.translatable("message.vaelith.astrolabe.nothing").withStyle(ChatFormatting.GRAY), true);
            level.playSound(null, player.blockPosition(), SoundEvents.AMETHYST_BLOCK_RESONATE, SoundSource.PLAYERS, 0.8f, 0.5f);
            return InteractionResultHolder.consume(astrolabe);
        }
        fuel.consume(1, player);
        double dx = site.getX() + 0.5 - player.getX();
        double dz = site.getZ() + 0.5 - player.getZ();
        double distance = Math.sqrt(dx * dx + dz * dz);
        arc(server, serverPlayer, dx / Math.max(distance, 1), dz / Math.max(distance, 1));
        player.displayClientMessage(Component.translatable("message.vaelith.astrolabe.band." + band(distance)).withStyle(ChatFormatting.GOLD), true);
        level.playSound(null, player.blockPosition(), SoundEvents.AMETHYST_BLOCK_CHIME, SoundSource.PLAYERS, 1.0f, 0.7f);
        return InteractionResultHolder.consume(astrolabe);
    }

    public static int band(double distance) {
        for (int i = 0; i < BANDS.length; i++) {
            if (distance < BANDS[i]) {
                return i;
            }
        }
        return BANDS.length;
    }

    @Nullable
    public static BlockPos resolveQuarterTarget(ServerLevel level, BlockPos from, EngineRegistry.DistrictEngines district) {
        for (EngineRegistry.EngineEntry entry : district.engines()) {
            if (entry.siteStructureTag() != null) {
                BlockPos found = level.findNearestMapStructure(entry.siteStructureTag(), from, SEARCH_RINGS, false);
                if (found != null) {
                    return found;
                }
            }
        }
        KingdomRecord nearest = KingdomRevivalData.get(level).findNearest(from);
        if (nearest != null) {
            if ("palace".equals(district.district())) {
                return nearest.palace().anchorPos();
            }
            for (QuarterState q : nearest.quarters().values()) {
                if (q.districtType().equals(district.district())) {
                    return q.anchorPos();
                }
            }
        }
        return null;
    }

    @Nullable
    private static ItemStack focusItem(Player player) {
        for (ItemStack stack : player.getInventory().items) {
            if (EngineRegistry.INSTANCE.findByFocus(stack) != null) {
                return stack;
            }
        }
        ItemStack off = player.getOffhandItem();
        return EngineRegistry.INSTANCE.findByFocus(off) != null ? off : null;
    }

    @Nullable
    private static ItemStack fuel(Player player) {
        if (player.getAbilities().instabuild) {
            return ItemStack.EMPTY;
        }
        for (ItemStack stack : player.getInventory().items) {
            if (stack.is(FUEL)) {
                return stack;
            }
        }
        ItemStack off = player.getOffhandItem();
        return off.is(FUEL) ? off : null;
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
