package com.futureold.compat.angelica;

import com.futureold.FutureOld;
import com.futureold.client.WorldFog;

/**
 * 26.3's fog in the open (client/WorldFog) in Angelica's emulated fixed pipeline, which draws everything but the
 * terrain: mobs, block entities and other mods' models, particles. Its linear fog is one line, visibility =
 * d * u_FogParams.x + u_FogParams.y by GL's fog (z and w are the exp fogs' densities, unused then), so only one of
 * 26.3's two fogs reached it — the render distance's in clear weather: no environment haze, and everything stood out
 * against the terrain's. Here, in the linear fog, the shaders take the lesser visibility of two lines, x/y and z/w
 * (FragmentShaderGenerator's text and combined_glint's, patched), and the uniforms (Uniforms.stageFragment —
 * MixinAngelicaFfpFog) hold the environment's fog in x/y and the render distance's in z/w while GL's fog is
 * WorldFog's, otherwise GL's in x/y and a z/w that never fogs. The distance is the eye's, spherical: the render
 * distance's fog is 26.3's cylindrical one only on the terrain (the difference is in the last tenth of the distance,
 * diagonally up or down). If a text the patch looks for is not there (another Angelica), the shader is left as it is.
 */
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

    /**
     * The linear fog's uniforms for GL's fog now (its start and end), {x, y, z, w}; true — all four, 26.3's two fogs,
     * false — z and w only (a line that never fogs), x and y staying GL's as Angelica put them. The lines' scale and
     * bias as Angelica's: visibility = (end - d) / (end - start).
     */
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
