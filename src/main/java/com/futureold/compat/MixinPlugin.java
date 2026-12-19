package com.futureold.compat;

import java.util.List;
import java.util.Set;

import org.spongepowered.asm.lib.tree.ClassNode;
import org.spongepowered.asm.mixin.extensibility.IMixinConfigPlugin;
import org.spongepowered.asm.mixin.extensibility.IMixinInfo;

/**
 * mixins.futureold.json's plugin: the mixins of the package "pointbiome" (vanilla code reads 26.4's biome at a point)
 * only without ExtendedHeight, which has the same ones. Asked before mods are known: by its classes.
 *
 * <p>Loaded before Minecraft's classes, it also tells lwjgl3ify (modern Java) that GameSettings.Options gets new
 * values: the video settings' options of ChunkFade and SnowyLeaves. lwjgl3ify refuses EnumHelper.addEnum for an
 * enum it was not told of before the enum's class is loaded.
 */
public final class MixinPlugin implements IMixinConfigPlugin {

    @Override
    public void onLoad(String mixinPackage) {
        makeExtensible("net.minecraft.client.settings.GameSettings$Options");
    }

    /** lwjgl3ify's Config.addExtensibleEnum, as its api.ConfigUtils calls it; nothing without lwjgl3ify (Java 8). */
    private static void makeExtensible(String enumClassName) {
        try {
            Class.forName("me.eigenraven.lwjgl3ify.core.Config")
                .getMethod("addExtensibleEnum", String.class)
                .invoke(null, enumClassName);
        } catch (ReflectiveOperationException | LinkageError e) {
            // No lwjgl3ify: Forge's own EnumHelper extends any enum.
        }
    }

    @Override
    public String getRefMapperConfig() {
        return null;
    }

    @Override
    public boolean shouldApplyMixin(String targetClassName, String mixinClassName) {
        return !mixinClassName.contains(".pointbiome.") || MixinPlugin.class.getClassLoader()
            .getResource("io/github/extendedheight/api/ExtendedHeight.class") == null;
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
