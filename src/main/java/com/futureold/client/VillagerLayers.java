package com.futureold.client;

import java.util.HashMap;
import java.util.Map;

import net.minecraft.util.ResourceLocation;

import com.futureold.FutureOld;
import com.futureold.entity.Villagers;

/** Villager type, profession and level layers, with the hat rules. */
final class VillagerLayers {

    private static final String[] LEVELS = { "stone", "iron", "gold", "emerald", "diamond" };
    private static final Map<String, ResourceLocation> TEXTURES = new HashMap<>();

    /** A layer to draw: its texture, and whether by the model without its head. */
    static final class Layer {

        final ResourceLocation texture;
        final boolean noHat;

        Layer(ResourceLocation texture, boolean noHat) {
            this.texture = texture;
            this.noHat = noHat;
        }
    }

    private VillagerLayers() {}

    private static ResourceLocation texture(String path) {
        return TEXTURES.computeIfAbsent(path,
            p -> new ResourceLocation(FutureOld.MOD_ID, "textures/entity/" + p + ".png"));
    }

    private static String hat(String key) {
        String h = Villagers.data().hats.get(key);
        return h == null ? "none" : h;
    }

    /** The layers of a villager-like mob of the path ("villager", "zombie_villager"). */
    static Layer[] of(String path, String type, String profession, int level, boolean baby) {
        String typeHat = hat(path + "/type/" + type);
        String professionHat = hat(path + "/profession/" + profession);
        boolean typeHatVisible = "none".equals(professionHat)
            || "partial".equals(professionHat) && !"full".equals(typeHat);
        Layer typeLayer = new Layer(texture(path + "/" + (baby ? "baby" : "type") + "/" + type), !typeHatVisible);
        if ("none".equals(profession) || baby) {
            return new Layer[] { typeLayer };
        }
        Layer professionLayer = new Layer(texture(path + "/profession/" + profession), false);
        if ("nitwit".equals(profession)) {
            return new Layer[] { typeLayer, professionLayer };
        }
        String badge = LEVELS[Math.max(1, Math.min(level, LEVELS.length)) - 1];
        return new Layer[] { typeLayer, professionLayer,
            new Layer(texture(path + "/profession_level/" + badge), false) };
    }
}
