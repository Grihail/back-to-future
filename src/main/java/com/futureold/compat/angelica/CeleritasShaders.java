package com.futureold.compat.angelica;

import org.embeddedt.embeddium.impl.render.shader.ShaderLoader;

import com.futureold.FutureOld;

/**
 * 26.3's chunk fade and fog in Angelica's terrain program (Celeritas's blocks/block_layer_opaque, read through
 * ShaderLoader.getShaderSource — MixinCeleritasShaderLoader). Celeritas has the fade already (its sections' load times,
 * celeritas_ChunkAges), off until CHUNK_FADE_IN_DURATION_MS is defined: defined here, the fade time a uniform (the
 * slider changes it with no new program) and 26.3's clear 16 blocks around the eye (terrain.vsh) added. The fog: in
 * its linear branch, when the world's fog is 26.3's in the open (client/WorldFog), the larger of the environment's
 * spherical and the render distance's cylindrical; any other linear fog (water, lava, blindness...) linear by the
 * spherical distance, as GL's (and 26.3's) and as Angelica's emulated fixed pipeline draws the entities with: Celeritas's
 * _linearFog is a smoothstep, near the eye far thinner, and under water the entities stood out in the fog's blue
 * against the terrain. The uniforms are set by MixinCeleritasShaderInterface. If a text
 * the patch looks for is not there (another Angelica), the shader is left as it is. On old GL (GLSL 1.20, Celeritas's
 * LEGACY) no fade: its 256 ages may not fit the uniforms there, and then no terrain is drawn at all.
 * <p>
 * Two texts: up to Angelica 2.2.35 the vertex shader passes the section's age (celeritas_ChunkAges, v_ChunkAgeMs) and
 * the fade is on by CHUNK_FADE_IN_DURATION_MS; from 2.2.56 (at least) Celeritas passes its progress, age / the pass's
 * chunkFadeInDurationMs (celeritas_ChunkFade, v_ChunkFade), on by USE_CHUNK_FADE_IN, which it defines when that
 * duration is above 0: the passes are given {@link #FADE_SPAN_MS} (MixinCeleritasTerrainRenderPass), the age is the
 * progress times it. The fragment shader is patched only together with a vertex shader of the same text: else its
 * inputs futureold_Sph/Cyl would come from nowhere.
 */
public final class CeleritasShaders {

    /** The longest fade (client/ChunkFade.STEPS of 50 ms): Celeritas's progress in 2.2.56 is the age over it. */
    public static final int FADE_SPAN_MS = com.futureold.client.ChunkFade.STEPS * 50;

    private static final String VSH_AGE = "v_ChunkAgeMs = celeritas_ChunkAges[_draw_id];";
    private static final String VSH_PROGRESS = "v_ChunkFade = celeritas_ChunkFade[_draw_id];";
    private static final String FSH_AGE = "in float v_ChunkAgeMs;";
    private static final String FSH_PROGRESS = "in float v_ChunkFade;";
    private static final String VSH_POSITION = "vec3 position = _vert_position + translation;";
    private static final String MAIN = "void main() {";
    private static final String FSH_FOG = "fragColor = _linearFog(diffuseColor, fragDistance, u_FogColor, u_FogStart, u_FogEnd);";

    private static final String FADE_DEFINE = "#ifndef CHUNK_FADE_IN_DURATION_MS\n#define CHUNK_FADE_IN_DURATION_MS 1\n#endif\n";

    private static boolean warned;

    private CeleritasShaders() {}

    public static String patch(String name, String src) {
        if (src == null || name == null) {
            return src;
        }
        if (name.endsWith("blocks/block_layer_opaque.vsh")) {
            return vertex(name, src);
        }
        if (name.endsWith("blocks/block_layer_opaque.fsh")) {
            return fragment(name, src);
        }
        if (name.endsWith("combined_glint.frag.glsl")) {
            // the emulated fixed pipeline's glint: its fog as the rest of the pipeline's (FfpFog)
            return FfpFog.glint(src);
        }
        return src;
    }

    private static String vertex(String name, String src) {
        boolean progress = src.contains(VSH_PROGRESS);
        if (!src.startsWith("#version") || !(progress || src.contains(VSH_AGE)) || !src.contains(VSH_POSITION)
            || !src.contains(MAIN)) {
            return unchanged(name, src);
        }
        String out = progress ? src : withFade(src);
        out = out.replace(
            MAIN,
            "uniform float futureold_FadeMs;\nout float futureold_Sph;\nout float futureold_Cyl;\n" + MAIN);
        out = out.replace(
            VSH_POSITION,
            VSH_POSITION + "\n    futureold_Sph = length(position);\n"
                + "    futureold_Cyl = max(length(position.xz), abs(position.y));");
        String near = "clamp((length(position) - 16.0) / 16.0, 0.0, 1.0)";
        if (progress) {
            // The fragment shader mixes by the visibility itself
            return out.replace(
                VSH_PROGRESS,
                "v_ChunkFade = mix(1.0, futureold_FadeMs > 0.0 ? clamp(celeritas_ChunkFade[_draw_id] * "
                    + FADE_SPAN_MS + ".0 / futureold_FadeMs, 0.0, 1.0) : 1.0, " + near + ");");
        }
        // The fragment shader mixes by age / duration: the age given as 26.3's visibility times the duration
        out = out.replace(
            VSH_AGE,
            "v_ChunkAgeMs = mix(1.0, futureold_FadeMs > 0.0 ? clamp(celeritas_ChunkAges[_draw_id] / futureold_FadeMs, "
                + "0.0, 1.0) : 1.0, " + near + ") "
                + "* float(CHUNK_FADE_IN_DURATION_MS);");
        return out;
    }

    private static String fragment(String name, String src) {
        boolean progress = src.contains(FSH_PROGRESS);
        if (!src.startsWith("#version") || !(progress || src.contains(FSH_AGE)) || !src.contains(FSH_FOG)
            || !src.contains(MAIN)) {
            return unchanged(name, src);
        }
        String out = (progress ? src : withFade(src)).replace(
            MAIN,
            "uniform float futureold_Atmos;\nuniform vec4 futureold_Fog;\nin float futureold_Sph;\nin float futureold_Cyl;\n"
                + "float futureoldLinear(float d, float s, float e) {\n"
                + "    return d <= s ? 0.0 : (d >= e ? 1.0 : (d - s) / (e - s));\n}\n"
                + MAIN);
        out = out.replace(
            FSH_FOG,
            "if (futureold_Atmos > 0.5) {\n"
                + "        float futureoldFog = max(futureoldLinear(futureold_Cyl, futureold_Fog.z, futureold_Fog.w), "
                + "futureoldLinear(futureold_Sph, futureold_Fog.x, futureold_Fog.y));\n"
                + "        fragColor = vec4(mix(diffuseColor.rgb, u_FogColor.rgb, futureoldFog * u_FogColor.a), diffuseColor.a);\n"
                + "    } else {\n"
                + "        fragColor = vec4(mix(diffuseColor.rgb, u_FogColor.rgb, "
                + "futureoldLinear(futureold_Sph, u_FogStart, u_FogEnd) * u_FogColor.a), diffuseColor.a);\n"
                + "    }");
        return out;
    }

    /** Celeritas's fade switched on (in both shaders: both ask for it), after #version. */
    private static String withFade(String src) {
        int version = src.indexOf('\n');
        if (version < 0 || ShaderLoader.useLegacyGlsl()) {
            return src;
        }
        return src.substring(0, version + 1) + FADE_DEFINE + src.substring(version + 1);
    }

    private static String unchanged(String name, String src) {
        if (!warned) {
            warned = true;
            FutureOld.LOGGER.warn("Angelica's terrain shader {} is not the one the mod knows: no 26.3 fog and chunk fade", name);
        }
        return src;
    }
}
