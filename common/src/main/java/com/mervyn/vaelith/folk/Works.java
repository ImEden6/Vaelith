package com.mervyn.vaelith.folk;

import com.mervyn.vaelith.folk.Belongings.Choice;
import com.mervyn.vaelith.folk.FolkTheme.Belonging;
import com.mervyn.vaelith.folk.FolkTheme.Fixture;
import com.mervyn.vaelith.folk.FolkTheme.Lodge;
import com.mervyn.vaelith.folk.FolkTheme.Site;
import com.mervyn.vaelith.folk.FolkTheme.Upkeep;
import com.mervyn.vaelith.folk.Rota.Worksite;
import com.mervyn.vaelith.folk.Streets.Stop;
import com.mervyn.vaelith.revival.KingdomRevival;
import com.mervyn.vaelith.revival.KingdomRevivalData;
import com.mervyn.vaelith.revival.KingdomRevivalData.KingdomRecord;
import com.mervyn.vaelith.revival.KingdomRevivalData.QuarterState;
import com.mervyn.vaelith.revival.KingdomRevivalData.WorkOrder;
import com.mervyn.vaelith.worldgen.kingdom.KingdomBuildingPiece;
import com.mervyn.vaelith.worldgen.kingdom.Mendable;
import net.minecraft.ChatFormatting;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.registries.Registries;
import net.minecraft.nbt.NbtUtils;
import net.minecraft.network.chat.Component;
import net.minecraft.network.protocol.game.ClientboundSetTitleTextPacket;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.item.trading.MerchantOffer;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.levelgen.structure.BoundingBox;
import net.minecraft.world.level.levelgen.structure.StructurePiece;
import org.jetbrains.annotations.Nullable;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.function.BooleanSupplier;

public final class Works {

    public record Building(ResourceLocation template, BoundingBox box, int place, int loads) {
    }

    public record Quarter(String id, List<Building> buildings) {

        public int loads() {
            return Math.max(1, buildings.stream().mapToInt(Building::loads).sum());
        }

        private String file(String theme) {
            return theme + "/" + KingdomRevival.stripDistrictIndex(id);
        }
    }

    private record Row(String quarterId, String file, MerchantOffer offer) {
    }

    private static final int DAYS_KEPT = 2;

    private final KingdomRecord record;
    private final Upkeep upkeep;
    private final int shiftStarts;
    private final List<Quarter> quarters;
    private final Map<Building, KingdomBuildingPiece> pieces = new HashMap<>();
    private final Map<String, List<Mendable>> grounds = new HashMap<>();
    private final Map<Building, Mending> underWay = new HashMap<>();
    private final Map<Mendable, Sweep> sweeps = new HashMap<>();
    private final Map<String, Commission> commissions = new HashMap<>();
    private final Map<String, List<String>> extras = new HashMap<>();
    private final List<Row> posted = new ArrayList<>();

    public Works(ServerLevel level, KingdomRecord record, FolkTheme theme, List<StructurePiece> built, Commission.Loader files) {
        this.record = record;
        this.upkeep = theme.works().orElseThrow();
        this.shiftStarts = theme.shiftStarts();
        Map<String, List<Building>> grouped = new HashMap<>();
        for (StructurePiece piece : built) {
            if (!(piece instanceof Mendable part) || record.quarter(part.quarter()) == null) {
                continue;
            }
            if (piece instanceof KingdomBuildingPiece building) {
                BoundingBox box = piece.getBoundingBox();
                ResourceLocation template = new ResourceLocation(building.templateName());
                int place = record.quarter(part.quarter()).pieceBounds().indexOf(box);
                Building one = new Building(template, box, place, upkeep.loads().getOrDefault(template, 1));
                grouped.computeIfAbsent(part.quarter(), id -> new ArrayList<>()).add(one);
                pieces.put(one, building);
            } else {
                grounds.computeIfAbsent(part.quarter(), id -> new ArrayList<>()).add(part);
            }
        }
        List<Quarter> outer = record.quarters().keySet().stream().map(id -> new Quarter(id, grouped.getOrDefault(id, List.of()))).toList();
        this.quarters = plan(outer, new Quarter(record.palace().quarterId(), grouped.getOrDefault(record.palace().quarterId(), List.of())), record.center());
        for (Quarter quarter : quarters) {
            String file = quarter.file(record.theme());
            extras.put(file, files.extras(file));
            files.get(file, level.registryAccess()).ifPresent(commission -> commissions.put(file, commission));
            extras.get(file).forEach(extra -> files.get(extra, level.registryAccess()).ifPresent(commission -> commissions.put(extra, commission)));
        }
    }

    public static List<Quarter> plan(List<Quarter> outer, Quarter palace, BlockPos plaza) {
        List<Quarter> order = new ArrayList<>(outer.stream().map(quarter -> new Quarter(quarter.id(), quarter.buildings().stream()
                .sorted(Comparator.comparing((Building building) -> building.loads() == 0).thenComparingDouble(building -> building.box().getCenter().atY(plaza.getY()).distSqr(plaza))).toList()))
                .sorted(Comparator.comparingInt(Quarter::loads)).toList());
        order.add(palace);
        return order;
    }

    public List<Quarter> quarters() {
        return quarters;
    }

    @Nullable
    public Lodge lodge() {
        return upkeep.hut().orElse(null);
    }

    public List<String> posters(List<Resident> folk) {
        return upkeep.posters(folk);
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
                .flatMap(file -> commissions.get(file).wares().stream()).map(offer -> new MerchantOffer(offer.createTag())).toList();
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
        var first = rows.get(0).getCostA();
        var second = rows.get(0).getCostB();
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
        return Component.translatable("message.vaelith.altar.works." + String.join("_", posters(folk)), name, handedIn(quarter), quarter.loads());
    }

    public boolean startDay(ServerLevel level) {
        long day = FolkLife.today(level);
        if (Math.floorMod(level.getDayTime(), Rota.DAY) < shiftStarts) {
            record.sites().remove(day);
            record.doneAt().remove(day);
            return false;
        }
        if (record.sites().containsKey(day)) {
            return false;
        }
        String next = quarters.stream().flatMap(quarter -> quarter.buildings().stream().filter(building -> upkeep.builders().containsKey(building.template()) && !isMended(quarter, building))
                .map(building -> address(quarter, building))).findFirst().orElse("");
        record.sites().keySet().removeIf(old -> Math.abs(old - day) > DAYS_KEPT);
        record.doneAt().keySet().removeIf(old -> Math.abs(old - day) > DAYS_KEPT);
        record.sites().put(day, next);
        KingdomRevivalData.get(level).setDirty();
        return true;
    }

    private static String address(Quarter quarter, Building building) {
        return quarter.id() + "/" + building.place();
    }

    private boolean isMended(Quarter quarter, Building building) {
        WorkOrder order = record.commission(quarter.id(), quarter.file(record.theme()));
        return order != null && order.mended().contains(building.place());
    }

    public Worksite site(long day) {
        List<Stop> hut = hut();
        String at = record.sites().getOrDefault(day, "");
        for (Quarter quarter : quarters) {
            for (Building building : quarter.buildings()) {
                if (at.equals(address(quarter, building))) {
                    KingdomBuildingPiece piece = pieces.get(building);
                    List<Stop> wall = upkeep.builders().getOrDefault(building.template(), List.of()).stream()
                            .map(spot -> new Stop(piece.toWorld(spot.pos()), null, piece.getRotation().rotate(spot.facing()))).toList();
                    return new Worksite(wall, record.doneAt().getOrDefault(day, Worksite.NOT_YET), hut);
                }
            }
        }
        return new Worksite(List.of(), Worksite.NOT_YET, hut);
    }

    public List<Stop> hut() {
        Lodge lodge = lodge();
        if (lodge == null || record.hut() == null || record.hut().isEmpty()) {
            return List.of();
        }
        Hut hut = record.hut().get();
        return lodge.spots().stream().map(spot -> new Stop(hut.toWorld(spot.pos()), hut.toWorld(lodge.door()), hut.rotation().rotate(spot.facing()))).toList();
    }

    public boolean mend(ServerLevel level) {
        return mend(level, () -> false);
    }

    public boolean mend(ServerLevel level, BooleanSupplier buildersOnTheWay) {
        long today = FolkLife.today(level);
        boolean wasDone = record.doneAt().containsKey(today);
        mendNext(level, buildersOnTheWay);
        takeStacks(level);
        return !wasDone && record.doneAt().containsKey(today);
    }

    private void takeStacks(ServerLevel level) {
        Lodge lodge = lodge();
        if (lodge == null || record.hut() == null || record.hut().isEmpty()) {
            return;
        }
        Hut hut = record.hut().get();
        int gone = lodge.stacks().size() * (int) quarters.stream().filter(this::isMended).count() / quarters.size();
        if (record.taken() >= gone || !isLoaded(level, hut.box().inflatedBy(1))) {
            return;
        }
        for (Fixture fixture : lodge.stacks().subList(record.taken(), gone).stream().flatMap(List::stream).toList()) {
            BlockPos pos = hut.toWorld(fixture.pos());
            BlockState state = NbtUtils.readBlockState(level.holderLookup(Registries.BLOCK), fixture.block()).rotate(hut.rotation());
            if (level.getBlockState(pos) == state && level.isEmptyBlock(pos.above()) && !holdsSomething(level, pos, state)) {
                level.setBlockAndUpdate(pos, Blocks.AIR.defaultBlockState());
            }
        }
        record.setTaken(gone);
        KingdomRevivalData.get(level).setDirty();
    }

    private static boolean holdsSomething(ServerLevel level, BlockPos pos, BlockState state) {
        level.setBlock(pos, Blocks.AIR.defaultBlockState(), Block.UPDATE_KNOWN_SHAPE);
        boolean holds = Direction.Plane.HORIZONTAL.stream().map(pos::relative).anyMatch(side -> !level.getBlockState(side).canSurvive(level, side));
        level.setBlock(pos, state, Block.UPDATE_KNOWN_SHAPE);
        return holds;
    }

    private void mendNext(ServerLevel level, BooleanSupplier buildersOnTheWay) {
        for (Quarter quarter : quarters) {
            String file = quarter.file(record.theme());
            WorkOrder order = record.commission(quarter.id(), file);
            if (order != null && !order.isFinished() && mend(level, quarter, order, buildersOnTheWay)) {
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

    private boolean mend(ServerLevel level, Quarter quarter, WorkOrder order, BooleanSupplier buildersOnTheWay) {
        long today = FolkLife.today(level);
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
            Mending mending = underWay.computeIfAbsent(building, b -> new Mending(pieces.get(b), upkeep));
            if (share < shares && mending.isDone(share, shares)) {
                continue;
            }
            boolean picked = address(quarter, building).equals(record.sites().get(today));
            if (picked && buildersOnTheWay.getAsBoolean()) {
                continue;
            }
            mending.clean(level, share, shares);
            if (mending.isDone(share, shares)) {
                List<List<Fixture>> groups = upkeep.adds().getOrDefault(building.template(), List.of());
                mending.hang(level, groups.subList(0, groups.size() * share / shares));
            }
            if (share == shares && mending.isDone(share, shares)) {
                underWay.remove(building);
                order.mended().add(building.place());
                if (picked) {
                    record.doneAt().put(today, level.getDayTime());
                }
                KingdomRevivalData.get(level).setDirty();
            }
            return true;
        }
        if (!quarter.buildings().stream().allMatch(b -> order.mended().contains(b.place()))) {
            return false;
        }
        boolean allClean = true;
        for (Mendable part : grounds.getOrDefault(quarter.id(), List.of())) {
            Sweep sweep = sweeps.computeIfAbsent(part, p -> new Sweep(p, upkeep));
            if (sweep.clean(level)) {
                return true;
            }
            allClean &= sweep.isDone();
        }
        if (allClean) {
            finish(level, quarter, order);
            KingdomRevivalData.get(level).setDirty();
        }
        return allClean;
    }

    private void hang(ServerLevel level, Quarter quarter, WorkOrder order, Commission commission) {
        List<Building> wanted = quarter.buildings().stream().filter(b -> commission.adds().containsKey(b.template())).toList();
        for (Building building : wanted) {
            if (!order.mended().contains(building.place()) && isLoaded(level, building.box())) {
                new Mending(pieces.get(building), upkeep).hang(level, commission.adds().get(building.template()));
                order.mended().add(building.place());
                KingdomRevivalData.get(level).setDirty();
            }
        }
        if (wanted.stream().allMatch(b -> order.mended().contains(b.place()))) {
            record.finish(order);
            KingdomRevivalData.get(level).setDirty();
        }
    }

    public void furnish(ServerLevel level, FolkTheme theme, BlockPos bed) {
        for (KingdomBuildingPiece building : pieces.values()) {
            if (building.getBoundingBox().isInside(bed)) {
                Site site = theme.sites().get(new ResourceLocation(building.templateName()));
                for (int i = 0; i < site.furniture().size(); i++) {
                    if (building.toWorld(site.homes().get(i).pos()).equals(bed)) {
                        new Mending(building, upkeep).hang(level, List.of(site.furniture().get(i)));
                        if (i == 0) {
                            List<Choice> choices = Belongings.choose(site.belongings(), Belongings::tagged, Belongings.seeded(building.getBoundingBox()), 1, theme.belongingsPerHome());
                            Belongings.put(level, choices, building::toWorld, building.getRotation());
                        }
                    }
                }
            }
        }
    }

    public void furnish(ServerLevel level, Hut hut) {
        List<Belonging> spots = upkeep.hut().orElseThrow().belongings();
        Belongings.put(level, Belongings.choose(spots, Belongings::tagged, Belongings.seeded(hut.box()), spots.size(), spots.size()), hut::toWorld, hut.rotation());
    }

    private static boolean isLoaded(ServerLevel level, BoundingBox box) {
        return level.hasChunksAt(box.minX(), box.minZ(), box.maxX(), box.maxZ());
    }

    private void finish(ServerLevel level, Quarter quarter, WorkOrder order) {
        record.finish(order);
        QuarterState state = record.quarter(quarter.id());
        state.setRevivalStage(KingdomRevivalData.REBUILT);
        record.incrementRevision();
        KingdomRevival.refreshLoaded(level, record);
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
