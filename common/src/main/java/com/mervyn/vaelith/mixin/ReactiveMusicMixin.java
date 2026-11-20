package com.mervyn.vaelith.mixin;

import circuitlord.reactivemusic.MusicPackResource;
import circuitlord.reactivemusic.SongpackEntry;
import circuitlord.reactivemusic.SongpackZip;
import com.mervyn.vaelith.client.KingdomMusic;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Pseudo;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

import java.nio.file.Path;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;

// Reactive Music plays one song pack at a time, so the kingdom entries go on top of whichever one is loading
@Pseudo
@Mixin(targets = "circuitlord.reactivemusic.RMSongpackLoader", remap = false)
public class ReactiveMusicMixin {
    @Inject(method = "verifySongpackZip", at = @At("HEAD"))
    private static void vaelith$addKingdoms(SongpackZip songpack, CallbackInfo ci) {
        if (songpack.config == null || songpack.config.entries == null) return;
        List<SongpackEntry> entries = new ArrayList<>();
        for (var kingdom : KingdomMusic.TRACKS.entrySet()) {
            SongpackEntry entry = new SongpackEntry();
            entry.events = new String[]{"BIOME=" + kingdom.getKey()};
            entry.songs = kingdom.getValue().toArray(String[]::new);
            entry.forceStopMusicOnChanged = true;
            entry.forceStartMusicOnValid = true;
            entries.add(entry);
        }
        entries.addAll(Arrays.asList(songpack.config.entries));
        songpack.config.entries = entries.toArray(SongpackEntry[]::new);
    }

    @Inject(method = "getInputStream", at = @At("HEAD"), cancellable = true)
    private static void vaelith$bundledTrack(Path dirPath, String fileName, boolean embedded, CallbackInfoReturnable<MusicPackResource> cir) {
        if (!fileName.startsWith("music/vaelith_")) return;
        MusicPackResource resource = new MusicPackResource();
        resource.inputStream = KingdomMusic.class.getResourceAsStream("/assets/vaelith/" + fileName);
        cir.setReturnValue(resource);
    }
}
