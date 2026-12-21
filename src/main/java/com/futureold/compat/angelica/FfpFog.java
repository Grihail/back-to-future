package com.futureold.compat.angelica;

import com.futureold.FutureOld;
import com.futureold.client.WorldFog;

/** Gives Angelica's fixed-pipeline shaders both 26.3 fogs, the environment's and the render distance's. */
public final class FfpFog {

    private static final String FFP_LINEAR = "  f = v_FogCoord * u_FogParams.x + u_FogParams.y;\n";
    private static final String GLINT_LINEAR = "float fog = v_FogCoord * u_FogParams.x + u_FogParams.y;";

    private static boolean warned;

    private FfpFog() {}

    /** A fragment shader of the emulated pipeline (FragmentShaderGenerator.generate). */
    public static String fragment(String src) {
        if (src == null || !src.contains("u_FogParams")) {
            return src;
        }
        if (src.contains(FFP_LINEAR)) {
            return src.replace(
                FFP_LINEAR,
                "  f = min(v_FogCoord * u_FogParams.x + u_FogParams.y, v_FogCoord * u_FogParams.z + u_FogParams.w);\n");
        }
        if (!src.contains("u_FogParams.x") || src.contains("u_FogParams.z + u_FogParams.w")) {
            // no linear fog in this one, or the glint's file, patched as it is read (CeleritasShaders)
            return src;
        }
        return unchanged(src);
    }

    /** combined_glint.frag.glsl, read through ShaderLoader (CeleritasShaders.patch). */
    public static String glint(String src) {
        if (!src.contains(GLINT_LINEAR)) {
            return unchanged(src);
        }
        return src.replace(
            GLINT_LINEAR,
            "float fog = min(v_FogCoord * u_FogParams.x + u_FogParams.y, v_FogCoord * u_FogParams.z + u_FogParams.w);");
    }

    /** Fills the fog uniforms for the current GL fog; true sets both fogs, false only the second. */
    public static boolean params(float start, float end, float[] out) {
        if (WorldFog.isGlFog(start, end)) {
            line(WorldFog.envStart, WorldFog.envEnd, out, 0);
            line(WorldFog.renderStart, WorldFog.renderEnd, out, 2);
            return true;
        }
        out[2] = 0.0F;
        out[3] = 1.0F;
        return false;
    }

    private static void line(float start, float end, float[] out, int at) {
        float span = end - start;
        if (span <= 0.0F) {
            // as GL: past the end fogged, before it not
            out[at] = 0.0F;
            out[at + 1] = 1.0F;
            return;
        }
        out[at] = -1.0F / span;
        out[at + 1] = end / span;
    }

    private static String unchanged(String src) {
        if (!warned) {
            warned = true;
            FutureOld.LOGGER.warn("Angelica's emulated fixed pipeline fog is not the one the mod knows: no 26.3 fog on entities");
        }
        return src;
    }
}
