package com.futureold.client;

import java.lang.reflect.Field;
import java.lang.reflect.Method;

import net.minecraft.client.renderer.Tessellator;

/** Marks the mod's baked model quads so Angelica's smooth lighting lights them like vanilla blocks. */
final class AngelicaLight {

    private static boolean looked;
    private static Method setAppliedAo;
    private static Method options;
    private static Field quality;
    private static Field smooth;

    private AngelicaLight() {}

    private static synchronized void look() {
        if (looked) {
            return;
        }
        looked = true;
        try {
            setAppliedAo = Tessellator.class.getMethod("angelica$setAppliedAo", boolean.class);
            Class<?> proxy = Class.forName("com.gtnewhorizons.angelica.proxy.ClientProxy");
            options = proxy.getMethod("options");
            quality = options.getReturnType()
                .getField("quality");
            smooth = quality.getType()
                .getField("useCeleritasSmoothLighting");
        } catch (ReflectiveOperationException | LinkageError e) {
            setAppliedAo = null;
        }
    }

    /** Angelica will light the quads marked by mark(). */
    static boolean active() {
        look();
        if (setAppliedAo == null) {
            return false;
        }
        try {
            Object o = options.invoke(null);
            return o != null && smooth.getBoolean(quality.get(o));
        } catch (ReflectiveOperationException e) {
            return false;
        }
    }

    /** The quads added from now on are lit by Angelica (or not). */
    static void mark(Tessellator t, boolean lit) {
        try {
            setAppliedAo.invoke(t, lit);
        } catch (ReflectiveOperationException e) {
            // Angelica changed: its own state stays as it is
        }
    }

}
