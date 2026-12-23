package com.mervyn.vaelith.client;

import com.google.gson.JsonParser;
import com.mervyn.vaelith.Constants;
import com.mervyn.vaelith.client.Wardrobe.Look;
import com.mojang.blaze3d.platform.NativeImage;
import com.mojang.serialization.JsonOps;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.texture.DynamicTexture;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.packs.resources.ResourceManager;
import net.minecraft.util.FastColor;

import java.io.IOException;
import java.io.InputStream;
import java.io.Reader;
import java.util.Arrays;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

public final class FolkTextures {

    private static final int SIZE = 128;
    private static final Map<Integer, ResourceLocation> UPLOADED = new HashMap<>();

    private final ResourceManager resources;
    private final Map<String, Wardrobe> wardrobes = new HashMap<>();
    private final Map<String, int[]> images = new HashMap<>();
    private final Map<Integer, Look> looks = new HashMap<>();

    public FolkTextures(ResourceManager resources) {
        this.resources = resources;
        resources.listResources("kingdom_folk", id -> id.getNamespace().equals(Constants.MOD_ID) && id.getPath().endsWith(".json")).forEach((id, file) -> {
            try (Reader reader = file.openAsReader()) {
                Wardrobe wardrobe = Wardrobe.CODEC.parse(JsonOps.INSTANCE, JsonParser.parseReader(reader)).getOrThrow();
                wardrobe.jobs().keySet().forEach(job -> wardrobes.put(job, wardrobe));
            } catch (IOException e) {
                throw new IllegalStateException("kingdom folk have nothing to wear", e);
            }
        });
        UPLOADED.values().forEach(Minecraft.getInstance().getTextureManager()::release);
        UPLOADED.clear();
    }

    public Look look(String job, int house, int seed) {
        return looks.computeIfAbsent(key(job, house, seed), k -> wardrobes.getOrDefault(job, wardrobes.get("householder")).pick(job, house, seed));
    }

    public ResourceLocation texture(String job, int house, int seed) {
        int key = key(job, house, seed);
        ResourceLocation uploaded = UPLOADED.get(key);
        if (uploaded == null) {
            uploaded = ResourceLocation.fromNamespaceAndPath(Constants.MOD_ID, "kingdom_folk/" + Integer.toHexString(key));
            Minecraft.getInstance().getTextureManager().register(uploaded, new DynamicTexture(merge(look(job, house, seed))));
            UPLOADED.put(key, uploaded);
        }
        return uploaded;
    }

    private static int key(String job, int house, int seed) {
        return (job.hashCode() * 31 + house) * 31 + seed;
    }

    private NativeImage merge(Look look) {
        int[] key = image("palette/key", 16);
        Map<Integer, Integer> dyes = new HashMap<>();
        List<String> palettes = List.of("skin/" + look.skin(), "hair/" + look.hair(), "cloth/" + look.cloth(), "trim/" + look.trim());
        for (int row = 0; row < palettes.size(); row++) {
            int[] shades = image("palette/" + palettes.get(row), 4);
            for (int i = 0; i < shades.length; i++) {
                dyes.put(key[row * 4 + i], shades[i]);
            }
        }
        NativeImage merged = new NativeImage(SIZE, SIZE, true);
        for (String layer : look.layers()) {
            int[] pixels = image(layer, SIZE * SIZE);
            for (int i = 0; i < pixels.length; i++) {
                if (FastColor.ABGR32.alpha(pixels[i]) != 0) {
                    merged.setPixelRGBA(i % SIZE, i / SIZE, dyes.getOrDefault(pixels[i], pixels[i]));
                }
            }
        }
        return merged;
    }

    private int[] image(String name, int size) {
        return images.computeIfAbsent(name, n -> {
            ResourceLocation file = ResourceLocation.fromNamespaceAndPath(Constants.MOD_ID, "textures/entity/kingdom_folk/" + n + ".png");
            try (InputStream in = resources.open(file); NativeImage image = NativeImage.read(in)) {
                return Arrays.copyOf(image.getPixelsRGBA(), size);
            } catch (IOException e) {
                Constants.LOG.warn("missing kingdom folk picture {}", file);
                return new int[size];
            }
        });
    }
}
