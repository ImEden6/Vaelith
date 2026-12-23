package com.mervyn.vaelith.folk;

import com.mervyn.vaelith.folk.FolkTheme.Site;
import com.mervyn.vaelith.folk.FolkTheme.Upkeep;
import com.mervyn.vaelith.folk.Streets.Stop;
import com.mervyn.vaelith.revival.KingdomRevival;
import com.mervyn.vaelith.revival.KingdomRevivalData;
import com.mervyn.vaelith.revival.KingdomRevivalData.KingdomRecord;
import com.mervyn.vaelith.revival.KingdomRevivalData.QuarterState;
import com.mervyn.vaelith.revival.KingdomRevivalData.WorkOrder;
import com.mervyn.vaelith.worldgen.kingdom.KingdomBuildingPiece;
import com.mervyn.vaelith.worldgen.kingdom.KingdomRoadPiece;
import net.minecraft.ChatFormatting;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.network.chat.Component;
import net.minecraft.network.protocol.game.ClientboundSetTitleTextPacket;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.item.trading.MerchantOffer;
import net.minecraft.world.level.levelgen.structure.BoundingBox;
import net.minecraft.world.level.levelgen.structure.StructurePiece;
import org.jetbrains.annotations.Nullable;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.stream.IntStream;

public final class Works {

    public record Building(ResourceLocation template, BoundingBox box, int place, int loads) {
    }

    public record Quarter(String id, List<Building> buildings) {

        public int loads() {
            return buildings.stream().mapToInt(Building::loads).sum();
        }

        private String file(String theme) {
            return theme + "/" + KingdomRevival.stripDistrictIndex(id);
        }
    }

    private record Row(String quarterId, String file, MerchantOffer offer) {
    }

    private static final ResourceLocation STREETS = ResourceLocation.withDefaultNamespace("empty");

    private static final int DAYS_KEPT = 2;
    private static final int BUILDERS = 3;
    private static final int FRONT_REACH = 6;
    private static final int FURTHEST_KERB = 24;

    private final KingdomRecord record;
    private final Upkeep upkeep;
    private final Map<ResourceLocation, Site> sites;
    private final List<Quarter> quarters;
    private final Map<BoundingBox, StructurePiece> pieces = new HashMap<>();
    private final Map<Building, Mending> underWay = new HashMap<>();
    private final Map<String, Commission> commissions = new HashMap<>();
    private final Map<String, List<String>> extras = new HashMap<>();
    private final List<Row> posted = new ArrayList<>();

    public Works(ServerLevel level, KingdomRecord record, FolkTheme theme, List<StructurePiece> built, Commission.Loader files) {
        this.record = record;
        this.upkeep = theme.works().orElseThrow();
        this.sites = theme.sites();
        Map<String, List<Building>> grouped = new HashMap<>();
        List<Building> streets = new ArrayList<>();
        for (StructurePiece piece : built) {
            BoundingBox box = piece.getBoundingBox();
            if (piece instanceof KingdomBuildingPiece building && record.quarter(building.district()) != null) {
                ResourceLocation template = ResourceLocation.parse(building.templateName());
                int place = record.quarter(building.district()).pieceBounds().indexOf(box);
                grouped.computeIfAbsent(building.district(), id -> new ArrayList<>()).add(new Building(template, box, place, upkeep.loads().getOrDefault(template, 1)));
                pieces.put(box, piece);
            } else if (piece instanceof KingdomRoadPiece) {
                streets.add(new Building(STREETS, box, record.palace().pieceBounds().size() + streets.size(), 0));
                pieces.put(box, piece);
            }
        }
        List<Quarter> outer = record.quarters().keySet().stream().map(id -> new Quarter(id, grouped.getOrDefault(id, List.of()))).toList();
        List<Building> palace = new ArrayList<>(grouped.getOrDefault(record.palace().quarterId(), List.of()));
        this.quarters = plan(outer, new Quarter(record.palace().quarterId(), palace), record.center());
        palace.addAll(streets);
        for (Quarter quarter : quarters) {
            String file = quarter.file(record.theme());
            extras.put(file, files.extras(file));
            files.get(file, level.registryAccess()).ifPresent(commission -> commissions.put(file, commission));
            extras.get(file).forEach(extra -> files.get(extra, level.registryAccess()).ifPresent(commission -> commissions.put(extra, commission)));
        }
    }

    public static List<Quarter> plan(List<Quarter> outer, Quarter palace, BlockPos plaza) {
        List<Quarter> order = new ArrayList<>(outer.stream().map(quarter -> new Quarter(quarter.id(), quarter.buildings().stream()
                .sorted(Comparator.comparingDouble(building -> building.box().getCenter().atY(plaza.getY()).distSqr(plaza))).toList()))
                .sorted(Comparator.comparingInt(Quarter::loads)).toList());
        order.add(palace);
        return order;
    }

    public List<Quarter> quarters() {
        return quarters;
    }

    public String poster(List<Resident> folk) {
        return upkeep.postedBy().stream().filter(job -> folk.stream().anyMatch(r -> r.job().equals(job))).findFirst().orElse("");
    }

    private int handedIn(Quarter quarter) {
        WorkOrder order = record.commission(quarter.id(), quarter.file(record.theme()));
        return order == null ? 0 : Math.min(order.loads(), quarter.loads());
    }

    @Nullable
    public Quarter open() {
        return quarters.stream().filter(quarter -> handedIn(quarter) < quarter.loads()).findFirst().orElse(null);
    }

    private boolean isMended(Quarter quarter) {
        WorkOrder order = record.commission(quarter.id(), quarter.file(record.theme()));
        return order != null && order.isFinished();
    }

    public List<MerchantOffer> post() {
        posted.clear();
        Quarter open = open();
        if (open != null) {
            post(open, open.file(record.theme()), open.loads());
        }
        for (Quarter quarter : quarters) {
            if (isMended(quarter)) {
                extras.get(quarter.file(record.theme())).stream().filter(commissions::containsKey).forEach(extra -> post(quarter, extra, commissions.get(extra).loads()));
            }
        }
        return posted.stream().map(Row::offer).toList();
    }

    private void post(Quarter quarter, String file, int loads) {
        WorkOrder order = record.commission(quarter.id(), file);
        int left = loads - (order == null ? 0 : order.loads());
        if (left > 0 && commissions.containsKey(file)) {
            commissions.get(file).rows(left).forEach(offer -> posted.add(new Row(quarter.id(), file, offer)));
        }
    }

    public int rows() {
        return posted.size();
    }

    public boolean handIn(int row) {
        Row used = posted.get(row);
        load(used.quarterId(), used.file());
        List<Row> others = posted.stream().filter(other -> other != used && other.quarterId().equals(used.quarterId()) && other.file().equals(used.file())).toList();
        others.forEach(other -> other.offer().increaseUses());
        return !others.isEmpty();
    }

    private void load(String quarterId, String file) {
        WorkOrder order = record.commission(quarterId, file);
        if (order == null) {
            order = new WorkOrder(quarterId, file);
            record.commissions().add(order);
        }
        order.addLoad();
    }

    public int handInFree(int loads) {
        int in = 0;
        for (Quarter open = open(); in < loads && open != null; open = open()) {
            load(open.id(), open.file(record.theme()));
            in++;
        }
        return in;
    }

    public List<MerchantOffer> wares() {
        return record.commissions().stream().filter(WorkOrder::isFinished).map(WorkOrder::file).distinct().filter(commissions::containsKey)
                .flatMap(file -> commissions.get(file).wares().stream()).map(MerchantOffer::copy).toList();
    }

    private Component name(String file) {
        return Component.translatable(commissions.containsKey(file) ? commissions.get(file).title().orElse(titleOf(file)) : titleOf(file));
    }

    private static String titleOf(String file) {
        return "commission.vaelith." + file.substring(file.indexOf('/') + 1);
    }

    @Nullable
    public Component title() {
        Quarter open = open();
        return open == null ? null : Component.translatable("container.vaelith.works", name(open.file(record.theme())), handedIn(open), open.loads());
    }

    @Nullable
    public Component line() {
        Quarter open = open();
        if (open == null || !commissions.containsKey(open.file(record.theme()))) {
            return null;
        }
        List<MerchantOffer> rows = commissions.get(open.file(record.theme())).rows(1);
        if (rows.isEmpty()) {
            return null;
        }
        var first = rows.getFirst().getCostA();
        var second = rows.getFirst().getCostB();
        Component name = name(open.file(record.theme()));
        int left = open.loads() - handedIn(open);
        return second.isEmpty() ? Component.translatable("folk.vaelith.works.one", name, left, first.getCount(), first.getHoverName())
                : Component.translatable("folk.vaelith.works.two", name, left, first.getCount(), first.getHoverName(), second.getCount(), second.getHoverName());
    }

    public Component status(QuarterState state, List<Resident> folk) {
        Quarter quarter = quarters.stream().filter(q -> q.id().equals(state.quarterId())).findFirst().orElseThrow();
        Component name = name(quarter.file(record.theme()));
        Quarter open = open();
        if (isMended(quarter)) {
            return Component.translatable("message.vaelith.altar.mended", name);
        }
        if (open == null || handedIn(quarter) >= quarter.loads()) {
            return Component.translatable("message.vaelith.altar.mending", name);
        }
        if (open != quarter) {
            return Component.translatable("message.vaelith.altar.later", name, handedIn(quarter), quarter.loads(), name(open.file(record.theme())));
        }
        return Component.translatable("message.vaelith.altar.works." + poster(folk), name, handedIn(quarter), quarter.loads());
    }

    public void startDay(ServerLevel level, long day) {
        if (record.sites().containsKey(day)) {
            return;
        }
        String next = quarters.stream().flatMap(quarter -> quarter.buildings().stream().filter(building -> sites.containsKey(building.template()) && !isMended(quarter, building))
                .map(building -> quarter.id() + "/" + building.place())).findFirst().orElse("");
        record.sites().keySet().removeIf(old -> Math.abs(old - day) > DAYS_KEPT);
        record.sites().put(day, next);
        KingdomRevivalData.get(level).setDirty();
    }

    private boolean isMended(Quarter quarter, Building building) {
        WorkOrder order = record.commission(quarter.id(), quarter.file(record.theme()));
        return order != null && order.mended().contains(building.place());
    }

    public List<Stop> site(Streets streets, long day) {
        String at = record.sites().getOrDefault(day, "");
        for (Quarter quarter : quarters) {
            for (Building building : quarter.buildings()) {
                if (at.equals(quarter.id() + "/" + building.place()) && sites.containsKey(building.template()) && pieces.get(building.box()) instanceof KingdomBuildingPiece piece) {
                    return front(streets, piece.toWorld(sites.get(building.template()).door()), piece.getRotation().rotate(Direction.SOUTH));
                }
            }
        }
        return List.of();
    }

    public static List<Stop> front(Streets streets, BlockPos door, Direction out) {
        List<Stop> spots = new ArrayList<>();
        BlockPos kerb = IntStream.rangeClosed(1, FURTHEST_KERB).mapToObj(steps -> door.relative(out, steps)).filter(pos -> streets.isOpen(pos.getX(), pos.getZ())).findFirst().orElseGet(() -> streets.nearestOpen(door));
        if (kerb == null) {
            return spots;
        }
        for (int steps = 0; steps < FRONT_REACH; steps++) {
            for (int side = 2; side <= FRONT_REACH && spots.size() < BUILDERS; side++) {
                for (Direction way : List.of(out.getClockWise(), out.getCounterClockWise())) {
                    BlockPos spot = kerb.relative(out, steps).relative(way, side);
                    if (spots.size() < BUILDERS && streets.isOpen(spot.getX(), spot.getZ()) && spots.stream().noneMatch(taken -> taken.spot().distManhattan(spot) < 2)) {
                        spots.add(new Stop(spot, null, out.getOpposite()));
                    }
                }
            }
        }
        return spots;
    }

    public void mend(ServerLevel level) {
        for (Quarter quarter : quarters) {
            String file = quarter.file(record.theme());
            WorkOrder order = record.commission(quarter.id(), file);
            if (order != null && !order.isFinished() && mend(level, quarter, order)) {
                return;
            }
            for (String extra : extras.get(file)) {
                WorkOrder more = record.commission(quarter.id(), extra);
                if (more != null && !more.isFinished() && commissions.containsKey(extra) && more.loads() >= commissions.get(extra).loads()) {
                    hang(level, quarter, more, commissions.get(extra));
                }
            }
        }
    }

    private boolean mend(ServerLevel level, Quarter quarter, WorkOrder order) {
        int left = order.loads();
        for (Building building : quarter.buildings()) {
            int shares = Math.max(1, building.loads());
            int share = building.loads() > 0 ? Math.min(left, shares) : order.loads() >= quarter.loads() ? 1 : 0;
            left -= building.loads() > 0 ? share : 0;
            if (share == 0) {
                return false;
            }
            if (order.mended().contains(building.place()) || !isLoaded(level, building.box())) {
                continue;
            }
            Mending mending = underWay.computeIfAbsent(building, b -> new Mending(pieces.get(b.box()), upkeep));
            if (share < shares && mending.isDone(share, shares)) {
                continue;
            }
            mending.clean(level, share, shares);
            if (share == shares && mending.isDone(share, shares)) {
                mending.hang(level, upkeep.adds().getOrDefault(building.template(), List.of()));
                underWay.remove(building);
                order.mended().add(building.place());
                if (quarter.buildings().stream().allMatch(b -> order.mended().contains(b.place()))) {
                    finish(level, quarter, order);
                }
                KingdomRevivalData.get(level).setDirty();
            }
            return true;
        }
        return false;
    }

    private void hang(ServerLevel level, Quarter quarter, WorkOrder order, Commission commission) {
        List<Building> wanted = quarter.buildings().stream().filter(b -> commission.adds().containsKey(b.template())).toList();
        for (Building building : wanted) {
            if (!order.mended().contains(building.place()) && isLoaded(level, building.box())) {
                new Mending(pieces.get(building.box()), upkeep).hang(level, commission.adds().get(building.template()));
                order.mended().add(building.place());
                KingdomRevivalData.get(level).setDirty();
            }
        }
        if (wanted.stream().allMatch(b -> order.mended().contains(b.place()))) {
            record.finish(order);
            KingdomRevivalData.get(level).setDirty();
        }
    }

    private static boolean isLoaded(ServerLevel level, BoundingBox box) {
        return level.hasChunksAt(box.minX(), box.minZ(), box.maxX(), box.maxZ());
    }

    private void finish(ServerLevel level, Quarter quarter, WorkOrder order) {
        record.finish(order);
        QuarterState state = record.quarter(quarter.id());
        state.setRevivalStage(KingdomRevivalData.REBUILT);
        for (ServerPlayer player : level.players()) {
            if (!record.cavernBounds().isInside(player.blockPosition())) {
                continue;
            }
            if (state == record.palace()) {
                player.connection.send(new ClientboundSetTitleTextPacket(Component.translatable("message.vaelith.works.rebuilt." + record.theme()).withStyle(ChatFormatting.GOLD)));
                player.playNotifySound(SoundEvents.BEACON_ACTIVATE, SoundSource.AMBIENT, 1.0f, 1.0f);
            } else {
                player.displayClientMessage(Component.translatable("message.vaelith.works.mended", name(quarter.file(record.theme()))).withStyle(ChatFormatting.GOLD), true);
            }
        }
    }
}
