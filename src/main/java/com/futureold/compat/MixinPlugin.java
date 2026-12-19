package com.futureold.compat;

import java.util.List;
import java.util.Set;

import org.spongepowered.asm.lib.tree.ClassNode;
import org.spongepowered.asm.mixin.extensibility.IMixinConfigPlugin;
import org.spongepowered.asm.mixin.extensibility.IMixinInfo;

/**
 * mixins.futureold.json's plugin: the mixins of the package "pointbiome" (vanilla code reads 26.4's biome at a point)
 * only without ExtendedHeight, which has the same ones; the rain's sound and biome at a point (in addRainParticles and
 * renderRainSnow) only without Dynamic Surroundings, which overwrites both. Asked before mods are known: by their
 * classes.
 */
public final class MixinPlugin implements IMixinConfigPlugin {

    @Override
    public void onLoad(String mixinPackage) {}

    @Override
    public String getRefMapperConfig() {
        return null;
    }

    @Override
    public boolean shouldApplyMixin(String targetClassName, String mixinClassName) {
        if (mixinClassName.contains(".pointbiome.") && has("io/github/extendedheight/api/ExtendedHeight.class")) {
            return false;
        }
        // Dynamic Surroundings overwrites addRainParticles and renderRainSnow (its own rain, splashes and sound) at
        // priority 1001, and an injector of a lower priority into a method so merged stops the game
        return !mixinClassName.endsWith(".MixinEntityRendererRainSound") && !mixinClassName.endsWith(".MixinRainBiomeAt")
            || !has("org/blockartistry/mod/DynSurround/mixins/early/MixinEntityRenderer.class");
    }

    private static boolean has(String resource) {
        return MixinPlugin.class.getClassLoader().getResource(resource) != null;
    }

    @Override
    public void acceptTargets(Set<String> myTargets, Set<String> otherTargets) {}

    @Override
    public List<String> getMixins() {
        return null;
    }

    @Override
    public void preApply(String targetClassName, ClassNode targetClass, String mixinClassName, IMixinInfo mixinInfo) {}

    @Override
    public void postApply(String targetClassName, ClassNode targetClass, String mixinClassName, IMixinInfo mixinInfo) {}
}
