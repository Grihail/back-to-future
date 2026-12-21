package com.futureold.compat;

import java.util.List;
import java.util.Set;

import org.spongepowered.asm.lib.tree.ClassNode;
import org.spongepowered.asm.mixin.extensibility.IMixinConfigPlugin;
import org.spongepowered.asm.mixin.extensibility.IMixinInfo;

/** Mixin plugin: skips mixins that clash with ExtendedHeight or Dynamic Surroundings. */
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
        // Dynamic Surroundings overwrites these rain methods, and our lower-priority injectors would crash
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
