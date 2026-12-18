package com.futureold.client.menu;

import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.OpenGlHelper;
import net.minecraft.client.shader.Framebuffer;

import org.lwjgl.opengl.GL11;
import org.lwjgl.opengl.GL20;

import com.futureold.FutureOld;

/**
 * 26.4's menu background blur (Screen.extractBlurredBackground, post_effect/blur.json): what is drawn so far — the
 * panorama — blurred by post/box_blur across and down, three times, from the frame into a target of its own and back,
 * with the radius of 26.4's default menuBackgroundBlurriness (5). The shader is 26.4's in GLSL 1.20. Without
 * framebuffers or shaders (1.7.10's OpenGlHelper) the panorama stays sharp.
 */
public final class MenuBlur {

    /** Options.menuBackgroundBlurriness's default. */
    private static final float RADIUS = 5.0F;
    private static final String VSH = "#version 120\nvarying vec2 texCoord;\nvoid main(){\n"
        + "    texCoord = gl_Vertex.xy;\n    gl_Position = vec4(gl_Vertex.xy * 2.0 - 1.0, 0.0, 1.0);\n}\n";
    /** post/box_blur.fsh (its MenuBlurRadius is the radius given). */
    private static final String FSH = "#version 120\nuniform sampler2D InSampler;\nuniform vec2 InSize;\n"
        + "uniform vec2 BlurDir;\nuniform float Radius;\nvarying vec2 texCoord;\nvoid main(){\n"
        + "    vec2 oneTexel = 1.0 / InSize;\n    vec2 sampleStep = oneTexel * BlurDir;\n"
        + "    vec4 blurred = vec4(0.0);\n    float actualRadius = floor(Radius + 0.5);\n"
        + "    for (float a = -actualRadius + 0.5; a <= actualRadius; a += 2.0) {\n"
        + "        blurred += texture2D(InSampler, texCoord + sampleStep * a);\n    }\n"
        + "    blurred += texture2D(InSampler, texCoord + sampleStep * actualRadius) / 2.0;\n"
        + "    gl_FragColor = blurred / (actualRadius + 0.5);\n}\n";

    private static Framebuffer swap;
    private static int program;
    private static boolean failed;

    private MenuBlur() {}

    public static void blur() {
        Minecraft mc = Minecraft.getMinecraft();
        if (failed || !OpenGlHelper.isFramebufferEnabled() || !OpenGlHelper.shadersSupported) {
            return;
        }
        if (program == 0) {
            program = program(VSH, FSH);
            if (program == 0) {
                failed = true;
                return;
            }
        }
        Framebuffer main = mc.getFramebuffer();
        if (swap == null) {
            swap = new Framebuffer(main.framebufferWidth, main.framebufferHeight, false);
            swap.setFramebufferFilter(GL11.GL_LINEAR);
        } else if (swap.framebufferWidth != main.framebufferWidth || swap.framebufferHeight != main.framebufferHeight) {
            swap.createBindFramebuffer(main.framebufferWidth, main.framebufferHeight);
            swap.setFramebufferFilter(GL11.GL_LINEAR);
        }
        GL11.glPushAttrib(GL11.GL_ENABLE_BIT | GL11.GL_COLOR_BUFFER_BIT | GL11.GL_VIEWPORT_BIT);
        GL11.glMatrixMode(GL11.GL_PROJECTION);
        GL11.glPushMatrix();
        GL11.glLoadIdentity();
        GL11.glMatrixMode(GL11.GL_MODELVIEW);
        GL11.glPushMatrix();
        GL11.glLoadIdentity();
        GL11.glDisable(GL11.GL_BLEND);
        GL11.glDisable(GL11.GL_ALPHA_TEST);
        GL11.glDisable(GL11.GL_DEPTH_TEST);
        GL11.glDisable(GL11.GL_CULL_FACE);
        GL11.glColor4f(1.0F, 1.0F, 1.0F, 1.0F);
        for (int i = 0; i < 3; i++) {
            // minecraft:main -> swap across, swap -> minecraft:main down (bilinear inputs)
            swap.bindFramebuffer(true);
            pass(main.framebufferTexture, main.framebufferTextureWidth, main.framebufferTextureHeight, 1.0F, 0.0F);
            main.bindFramebuffer(true);
            pass(swap.framebufferTexture, swap.framebufferTextureWidth, swap.framebufferTextureHeight, 0.0F, 1.0F);
        }
        GL20.glUseProgram(0);
        GL11.glMatrixMode(GL11.GL_PROJECTION);
        GL11.glPopMatrix();
        GL11.glMatrixMode(GL11.GL_MODELVIEW);
        GL11.glPopMatrix();
        GL11.glPopAttrib();
        main.bindFramebuffer(true);
    }

    private static void pass(int texture, int texW, int texH, float dirX, float dirY) {
        GL20.glUseProgram(program);
        OpenGlHelper.setActiveTexture(OpenGlHelper.defaultTexUnit);
        GL11.glEnable(GL11.GL_TEXTURE_2D);
        GL11.glBindTexture(GL11.GL_TEXTURE_2D, texture);
        GL11.glTexParameteri(GL11.GL_TEXTURE_2D, GL11.GL_TEXTURE_MIN_FILTER, GL11.GL_LINEAR);
        GL11.glTexParameteri(GL11.GL_TEXTURE_2D, GL11.GL_TEXTURE_MAG_FILTER, GL11.GL_LINEAR);
        GL20.glUniform1i(GL20.glGetUniformLocation(program, "InSampler"), 0);
        GL20.glUniform2f(GL20.glGetUniformLocation(program, "InSize"), texW, texH);
        GL20.glUniform2f(GL20.glGetUniformLocation(program, "BlurDir"), dirX, dirY);
        GL20.glUniform1f(GL20.glGetUniformLocation(program, "Radius"), RADIUS);
        GL11.glBegin(GL11.GL_QUADS);
        GL11.glVertex2f(0.0F, 0.0F);
        GL11.glVertex2f(1.0F, 0.0F);
        GL11.glVertex2f(1.0F, 1.0F);
        GL11.glVertex2f(0.0F, 1.0F);
        GL11.glEnd();
        // the frame's own texture back to 1.7.10's nearest
        GL11.glTexParameteri(GL11.GL_TEXTURE_2D, GL11.GL_TEXTURE_MIN_FILTER, GL11.GL_NEAREST);
        GL11.glTexParameteri(GL11.GL_TEXTURE_2D, GL11.GL_TEXTURE_MAG_FILTER, GL11.GL_NEAREST);
        GL11.glBindTexture(GL11.GL_TEXTURE_2D, 0);
    }

    private static int program(String vsh, String fsh) {
        int v = shader(GL20.GL_VERTEX_SHADER, vsh);
        int f = shader(GL20.GL_FRAGMENT_SHADER, fsh);
        if (v == 0 || f == 0) {
            return 0;
        }
        int p = GL20.glCreateProgram();
        GL20.glAttachShader(p, v);
        GL20.glAttachShader(p, f);
        GL20.glLinkProgram(p);
        if (GL20.glGetProgrami(p, GL20.GL_LINK_STATUS) == GL11.GL_FALSE) {
            FutureOld.LOGGER.error("Menu blur shader did not link: {}", GL20.glGetProgramInfoLog(p, 4096));
            return 0;
        }
        return p;
    }

    private static int shader(int type, String src) {
        int s = GL20.glCreateShader(type);
        GL20.glShaderSource(s, src);
        GL20.glCompileShader(s);
        if (GL20.glGetShaderi(s, GL20.GL_COMPILE_STATUS) == GL11.GL_FALSE) {
            FutureOld.LOGGER.error("Menu blur shader did not compile: {}", GL20.glGetShaderInfoLog(s, 4096));
            return 0;
        }
        return s;
    }
}
