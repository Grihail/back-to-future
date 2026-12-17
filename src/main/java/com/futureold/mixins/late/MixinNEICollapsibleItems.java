package com.futureold.mixins.late;

import java.util.ArrayList;
import java.util.List;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.ModifyVariable;

/**
 * NEI's groups of its item panel (collapsibleitems.cfg, its own or the player's): the group of vanilla's discs
 * ("minecraft:record_") and that of its spawn eggs take the mod's too - NEI names them by vanilla's item names. A line
 * written otherwise is left as it is.
 */
@Mixin(targets = "codechicken.nei.CollapsibleItems")
public abstract class MixinNEICollapsibleItems {

    @ModifyVariable(method = "parseFile", at = @At("HEAD"), argsOnly = true, remap = false)
    private static List<String> futureold$groups(List<String> lines) {
        List<String> out = new ArrayList<>(lines.size());
        for (String line : lines) {
            switch (line.trim()) {
                case "minecraft:record_":
                    out.add(line + " | futureold:music_disc_");
                    break;
                case "minecraft:spawn_egg":
                    out.add(line + " | r/^futureold:.*_spawn_egg$/");
                    break;
                default:
                    out.add(line);
                    break;
            }
        }
        return out;
    }
}
