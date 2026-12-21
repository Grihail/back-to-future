package com.futureold.compat;

import java.lang.invoke.MethodHandle;
import java.lang.invoke.MethodHandles;
import java.lang.invoke.MethodType;

import net.minecraft.client.model.ModelBase;
import net.minecraft.client.renderer.entity.RendererLivingEntity;
import net.minecraft.entity.Entity;

/** Calls through Customizable Player Models' armor render hook without compiling against it. */
public final class Cpm {

    public static final String HOOKS = "com/tom/cpmcore/CPMASMClientHooks";

    private static MethodHandle renderPass;

    private Cpm() {}

    public static void renderPass(ModelBase model, Entity e, float a, float b, float c, float d, float f, float g,
        RendererLivingEntity renderer, int pass) {
        try {
            if (renderPass == null) {
                renderPass = MethodHandles.publicLookup()
                    .findStatic(
                        Class.forName(HOOKS.replace('/', '.')),
                        "renderPass",
                        MethodType.methodType(
                            void.class,
                            ModelBase.class,
                            Entity.class,
                            float.class,
                            float.class,
                            float.class,
                            float.class,
                            float.class,
                            float.class,
                            RendererLivingEntity.class,
                            int.class));
            }
            renderPass.invokeExact(model, e, a, b, c, d, f, g, renderer, pass);
        } catch (RuntimeException | Error x) {
            throw x;
        } catch (Throwable x) {
            throw new RuntimeException(x);
        }
    }
}
