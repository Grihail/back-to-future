package com.futureold.compat;

import java.util.List;
import java.util.Set;

import org.spongepowered.asm.lib.tree.ClassNode;
import org.spongepowered.asm.mixin.extensibility.IMixinConfigPlugin;
import org.spongepowered.asm.mixin.extensibility.IMixinInfo;

/** Mixin plugin: skips mixins that clash with ExtendedHeight or Dynamic Surroundings, and tells lwjgl3ify our enums. */
public final class MixinPlugin implements IMixinConfigPlugin {

    @Override
    public void onLoad(String mixinPackage) {
        makeExtensible("net.minecraft.client.settings.GameSettings$Options");
    }

    /** Lets lwjgl3ify extend the enum before it loads: the video settings add chunk fade and snowy leaves to it. */
    private static void makeExtensible(String enumClassName) {
        try {
            Class.forName("me.eigenraven.lwjgl3ify.core.Config")
                .getMethod("addExtensibleEnum", String.class)
                .invoke(null, enumClassName);
        } catch (ReflectiveOperationException | LinkageError e) {
            // No lwjgl3ify (Java 8): Forge extends any enum itself.
        }
    }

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
