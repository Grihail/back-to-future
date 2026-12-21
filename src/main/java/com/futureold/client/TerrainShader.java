package com.futureold.client;

import java.nio.FloatBuffer;
import java.nio.IntBuffer;

import net.minecraft.client.renderer.OpenGlHelper;

import org.lwjgl.BufferUtils;
import org.lwjgl.opengl.GL11;
import org.lwjgl.opengl.GL20;

import com.futureold.FutureOld;

/** Terrain shader for the vanilla chunk renderer: 26.3 fog and chunk fade; falls back to 1.7.10 without GLSL. */
public final class TerrainShader {

    private static final String VSH = "#version 120\n"
        + "uniform mat3 InvView;\nuniform float Now;\nuniform float FadeMs;\nuniform float Built;\n"
        + "varying vec4 color;\nvarying vec2 tex;\nvarying vec2 light;\n"
        + "varying float sph;\nvarying float cyl;\nvarying float vis;\n"
        + "void main() {\n"
        + "    gl_Position = ftransform();\n"
        + "    vec3 rel = InvView * (gl_ModelViewMatrix * gl_Vertex).xyz;\n"
        + "    sph = length(rel);\n"
        + "    cyl = max(length(rel.xz), abs(rel.y));\n"
        + "    color = gl_Color;\n"
        + "    tex = (gl_TextureMatrix[0] * gl_MultiTexCoord0).xy;\n"
        + "    light = (gl_TextureMatrix[1] * gl_MultiTexCoord1).xy;\n"
        + "    float v = FadeMs > 0.0 && Built > 0.0 ? clamp((Now - Built) / FadeMs, 0.0, 1.0) : 1.0;\n"
        // 26.3: fully visible within 16 blocks, the fade coming in over the next 16
        + "    vis = mix(1.0, v, clamp((sph - 16.0) / 16.0, 0.0, 1.0));\n"
        + "}\n";

    private static final String FSH = "#version 120\n"
        + "uniform sampler2D Tex;\nuniform sampler2D Light;\nuniform int FogMode;\nuniform vec4 Fog;\n"
        + "varying vec4 color;\nvarying vec2 tex;\nvarying vec2 light;\n"
        + "varying float sph;\nvarying float cyl;\nvarying float vis;\n"
        + "float linearFog(float d, float s, float e) { return d <= s ? 0.0 : (d >= e ? 1.0 : (d - s) / (e - s)); }\n"
        + "void main() {\n"
        + "    vec4 c = texture2D(Tex, tex) * texture2D(Light, light) * color;\n"
        + "    vec3 fogColor = gl_Fog.color.rgb;\n"
        + "    c.rgb = mix(fogColor, c.rgb, vis);\n"
        + "    float f = 0.0;\n"
        + "    if (FogMode == 1) {\n"
        + "        f = max(linearFog(cyl, Fog.z, Fog.w), linearFog(sph, Fog.x, Fog.y));\n"
        + "    } else if (FogMode == 2) {\n"
        + "        f = 1.0 - clamp((gl_Fog.end - sph) * gl_Fog.scale, 0.0, 1.0);\n"
        + "    } else if (FogMode == 3) {\n"
        + "        f = 1.0 - clamp(exp(-gl_Fog.density * sph), 0.0, 1.0);\n"
        + "    } else if (FogMode == 4) {\n"
        + "        float d = gl_Fog.density * sph;\n"
        + "        f = 1.0 - clamp(exp(-d * d), 0.0, 1.0);\n"
        + "    }\n"
        + "    gl_FragColor = vec4(mix(c.rgb, fogColor, f), c.a);\n"
        + "}\n";

    /** -1: not made yet; 0: none (no GLSL, failed, or Angelica draws the terrain). */
    private static int program = -1;
    private static int uInvView, uNow, uFade, uFogMode, uFog, uBuilt;
    private static boolean bound;
    private static final FloatBuffer MODELVIEW = BufferUtils.createFloatBuffer(16);
    private static final FloatBuffer ROTATION = BufferUtils.createFloatBuffer(9);

    private TerrainShader() {}

    /** The program, made the first time the terrain is drawn; the log says whether it draws the terrain. */
    private static boolean active() {
        if (program < 0) {
            if (ChunkFade.angelica()) {
                program = 0;
                FutureOld.LOGGER.info("26.3 fog and chunk fade: Angelica draws the terrain, its patched shader does them");
            } else if (!OpenGlHelper.shadersSupported) {
                program = 0;
                FutureOld.LOGGER.warn("26.3 fog and chunk fade: off, no GLSL (OpenGlHelper.shadersSupported is false)");
            } else {
                program = make();
                if (program > 0) {
                    FutureOld.LOGGER.info("26.3 fog and chunk fade: the terrain is drawn by the mod's program");
                }
            }
        }
        return program > 0;
    }

    /** The program is drawing the terrain now (RenderList.callLists draws its lists one by one then). */
    public static boolean drawing() {
        return bound;
    }

    /** A pass's lists, each with its section's first build time (in place of RenderList.callLists' glCallLists). */
    public static void callLists(IntBuffer lists) {
        for (int i = lists.position(); i < lists.limit(); i++) {
            int list = lists.get(i);
            GL20.glUniform1f(uBuilt, ChunkFade.builtOfList(list));
            GL11.glCallList(list);
        }
    }

    /** Before 1.7.10 draws the sections' display lists of a pass (RenderGlobal.renderAllRenderLists). */
    public static void begin() {
        if (!active()) {
            return;
        }
        // The camera's turn: the modelview now, before each list's own translation
        MODELVIEW.clear();
        GL11.glGetFloat(GL11.GL_MODELVIEW_MATRIX, MODELVIEW);
        ROTATION.clear();
        for (int column = 0; column < 3; column++) {
            for (int row = 0; row < 3; row++) {
                ROTATION.put(MODELVIEW.get(column * 4 + row));
            }
        }
        ROTATION.flip();
        int mode = 0;
        if (GL11.glIsEnabled(GL11.GL_FOG)) {
            if (WorldFog.atmospheric) {
                mode = 1;
            } else {
                int gl = GL11.glGetInteger(GL11.GL_FOG_MODE);
                mode = gl == GL11.GL_LINEAR ? 2 : gl == GL11.GL_EXP ? 3 : gl == GL11.GL_EXP2 ? 4 : 0;
            }
        }
        GL20.glUseProgram(program);
        bound = true;
        // The inverse of the turn (its transpose) gives the eye's offsets along the world's axes
        GL20.glUniformMatrix3(uInvView, true, ROTATION);
        GL20.glUniform1f(uNow, ChunkFade.now());
        GL20.glUniform1f(uFade, ChunkFade.fadeMs());
        GL20.glUniform1f(uBuilt, 0.0F);
        GL20.glUniform1i(uFogMode, mode);
        GL20.glUniform4f(uFog, WorldFog.envStart, WorldFog.envEnd, WorldFog.renderStart, WorldFog.renderEnd);
    }

    public static void end() {
        if (bound) {
            GL20.glUseProgram(0);
            bound = false;
        }
    }

    private static int make() {
        int v = shader(GL20.GL_VERTEX_SHADER, VSH);
        int f = shader(GL20.GL_FRAGMENT_SHADER, FSH);
        if (v == 0 || f == 0) {
            return 0;
        }
        int p = GL20.glCreateProgram();
        GL20.glAttachShader(p, v);
        GL20.glAttachShader(p, f);
        GL20.glLinkProgram(p);
        GL20.glDeleteShader(v);
        GL20.glDeleteShader(f);
        if (GL20.glGetProgrami(p, GL20.GL_LINK_STATUS) == GL11.GL_FALSE) {
            FutureOld.LOGGER.error("26.3 fog and chunk fade: off, the terrain program did not link: {}",
                GL20.glGetProgramInfoLog(p, 4096));
            GL20.glDeleteProgram(p);
            return 0;
        }
        GL20.glUseProgram(p);
        GL20.glUniform1i(GL20.glGetUniformLocation(p, "Tex"), 0);
        GL20.glUniform1i(GL20.glGetUniformLocation(p, "Light"), 1);
        GL20.glUseProgram(0);
        uInvView = GL20.glGetUniformLocation(p, "InvView");
        uNow = GL20.glGetUniformLocation(p, "Now");
        uFade = GL20.glGetUniformLocation(p, "FadeMs");
        uFogMode = GL20.glGetUniformLocation(p, "FogMode");
        uFog = GL20.glGetUniformLocation(p, "Fog");
        uBuilt = GL20.glGetUniformLocation(p, "Built");
        return p;
    }

    private static int shader(int type, String src) {
        int s = GL20.glCreateShader(type);
        GL20.glShaderSource(s, src);
        GL20.glCompileShader(s);
        if (GL20.glGetShaderi(s, GL20.GL_COMPILE_STATUS) == GL11.GL_FALSE) {
            FutureOld.LOGGER.error("26.3 fog and chunk fade: off, the terrain shader did not compile: {}",
                GL20.glGetShaderInfoLog(s, 4096));
            GL20.glDeleteShader(s);
            return 0;
        }
        return s;
    }
}
