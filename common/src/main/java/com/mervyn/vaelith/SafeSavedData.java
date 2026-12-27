package com.mervyn.vaelith;

import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.NbtIo;
import net.minecraft.nbt.NbtUtils;
import net.minecraft.world.level.saveddata.SavedData;

import java.io.File;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;

// 1.20.1 writes straight over the old file, so a crash halfway loses both
public abstract class SafeSavedData extends SavedData {

    @Override
    public void save(File file) {
        if (!isDirty()) {
            return;
        }
        CompoundTag whole = new CompoundTag();
        whole.put("data", save(new CompoundTag()));
        NbtUtils.addCurrentDataVersion(whole);
        Path fresh = file.toPath().resolveSibling(file.getName() + ".new");
        try {
            NbtIo.writeCompressed(whole, fresh.toFile());
            Files.move(fresh, file.toPath(), StandardCopyOption.REPLACE_EXISTING);
            setDirty(false);
        } catch (IOException e) {
            Constants.LOG.error("Couldn't save {}", file, e);
        }
    }
}
