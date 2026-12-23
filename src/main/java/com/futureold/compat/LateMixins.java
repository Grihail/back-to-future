package com.futureold.compat;

import java.util.ArrayList;
import java.util.List;
import java.util.Set;

import com.gtnewhorizon.gtnhmixins.ILateMixinLoader;
import com.gtnewhorizon.gtnhmixins.LateMixin;

import cpw.mods.fml.relauncher.FMLLaunchHandler;

/** Mixins into other mods (NEI, Xaero's maps, AE2), applied once mods are known. */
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
        if (loadedMods.contains("CodeChickenCore")) {
            out.add("late.MixinCodeChickenChests");
        }
        if (loadedMods.contains("appliedenergistics2")) {
            out.add("late.MixinAppliedEnergisticsChests");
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
