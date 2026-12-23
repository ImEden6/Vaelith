package com.mervyn.vaelith.folk;

import com.mervyn.vaelith.folk.Streets.Stop;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.nbt.CompoundTag;

import java.util.Arrays;

public final class Resident {

    private final String house;
    private final Stop home;
    private String name;
    private String job;
    private int look;
    private long awayUntilDay;
    private boolean bedLaid;
    private int[] uses = {};
    private long tradedOn;

    public Resident(String house, Stop home, String name, String job, int look) {
        this.house = house;
        this.home = home;
        this.name = name;
        this.job = job;
        this.look = look;
    }

    public String house() {
        return house;
    }

    public Stop home() {
        return home;
    }

    public String name() {
        return name;
    }

    public String fullName() {
        return house.isEmpty() ? name : name + " " + house;
    }

    public String job() {
        return job;
    }

    public void takeJob(String job) {
        this.job = job;
    }

    public int look() {
        return look;
    }

    public boolean isAway() {
        return awayUntilDay != 0;
    }

    public long awayUntilDay() {
        return awayUntilDay;
    }

    public void leaveUntil(long day) {
        awayUntilDay = day;
    }

    public void moveIn(String name, int look) {
        this.name = name;
        this.look = look;
        this.awayUntilDay = 0;
        this.uses = new int[0];
    }

    public boolean bedLaid() {
        return bedLaid;
    }

    public void setBedLaid() {
        bedLaid = true;
    }

    public int used(int offer, long day) {
        return day == tradedOn && offer < uses.length ? uses[offer] : 0;
    }

    public void use(int offer, long day) {
        if (day != tradedOn) {
            uses = new int[0];
            tradedOn = day;
        }
        if (offer >= uses.length) {
            uses = Arrays.copyOf(uses, offer + 1);
        }
        uses[offer]++;
    }

    public CompoundTag save() {
        CompoundTag tag = new CompoundTag();
        tag.putString("House", house);
        tag.putLong("Home", home.spot().asLong());
        tag.putLong("Door", home.door().asLong());
        tag.putInt("Facing", home.facing().get2DDataValue());
        tag.putString("Name", name);
        tag.putString("Job", job);
        tag.putInt("Look", look);
        tag.putLong("AwayUntilDay", awayUntilDay);
        tag.putBoolean("BedLaid", bedLaid);
        tag.putIntArray("Uses", uses);
        tag.putLong("TradedOn", tradedOn);
        return tag;
    }

    public static Resident load(CompoundTag tag) {
        Stop home = new Stop(BlockPos.of(tag.getLong("Home")), BlockPos.of(tag.getLong("Door")), Direction.from2DDataValue(tag.getInt("Facing")));
        Resident resident = new Resident(tag.getString("House"), home, tag.getString("Name"), tag.getString("Job"), tag.getInt("Look"));
        resident.awayUntilDay = tag.getLong("AwayUntilDay");
        resident.bedLaid = tag.getBoolean("BedLaid");
        resident.uses = tag.getIntArray("Uses");
        resident.tradedOn = tag.getLong("TradedOn");
        return resident;
    }
}
