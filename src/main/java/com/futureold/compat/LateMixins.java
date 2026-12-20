package com.futureold.compat;

import java.util.ArrayList;
import java.util.List;
import java.util.Set;

import com.gtnewhorizon.gtnhmixins.ILateMixinLoader;
import com.gtnewhorizon.gtnhmixins.LateMixin;

import cpw.mods.fml.relauncher.FMLLaunchHandler;

/**
 * The mixins into other mods' classes (mixins.futureold.late.json, applied once mods are known): NEI's spawner item
 * as 26.3's empty spawner when NEI is there; Xaero's Minimap and World Map with 26.3's y (coordinates shown, the y of
 * its teleport) and the World Map's grass, leaves and water tinted as the game's (mixins/late).
 */
@LateMixin
public class LateMixins implements ILateMixinLoader {

    @Override
    public String getMixinConfig() {
        return "mixins.futureold.late.json";
    }

    @Override
    public List<String> getMixins(Set<String> loadedMods) {
        List<String> out = new ArrayList<>();
        if (loadedMods.contains("NotEnoughItems")) {
            out.add("late.MixinNEIItemMobSpawner");
            if (FMLLaunchHandler.side()
                .isClient()) {
                out.add("late.MixinNEIItemMobSpawnerClient");
                out.add("late.MixinNEISpawnerRenderer");
                out.add("late.MixinNEICollapsibleItems");
            }
        }
        if (loadedMods.contains("XaeroMinimap") && FMLLaunchHandler.side()
            .isClient()) {
            out.add("late.MixinXaeroMinimapCoords");
            out.add("late.MixinXaeroWaypointTeleport");
        }
        if (loadedMods.contains("XaeroWorldMap") && FMLLaunchHandler.side()
            .isClient()) {
            out.add("late.MixinXaeroWorldMapColors");
            out.add("late.MixinXaeroMapBiomes");
            out.add("late.MixinXaeroWorldMapCoords");
            out.add("late.MixinXaeroBlockTints");
        }
        return out;
    }
}
