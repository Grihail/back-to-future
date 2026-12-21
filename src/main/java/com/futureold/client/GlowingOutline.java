package com.futureold.client;

import java.util.ArrayList;
import java.util.List;

import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.OpenGlHelper;
import net.minecraft.client.renderer.culling.Frustrum;
import net.minecraft.client.renderer.entity.Render;
import net.minecraft.client.renderer.entity.RenderManager;
import net.minecraft.client.shader.Framebuffer;
import net.minecraft.entity.Entity;
import net.minecraftforge.client.event.RenderWorldLastEvent;

import org.lwjgl.opengl.GL11;
import org.lwjgl.opengl.GL14;
import org.lwjgl.opengl.GL20;

import com.futureold.FutureOld;
import com.futureold.entity.Glowing;

import cpw.mods.fml.common.eventhandler.SubscribeEvent;

/** Outline of glowing entities drawn through walls with 26.3's outline shaders; none without shader support. */
public final class GlowingOutline {

    private static final String SCREEN_VSH = "#version 120\nvarying vec2 texCoord;\nvoid main(){\n"
        + "    texCoord = gl_Vertex.xy;\n    gl_Position = vec4(gl_Vertex.xy * 2.0 - 1.0, 0.0, 1.0);\n}\n";
    /** Fills an entity's silhouette with its team color where the texture isn't transparent. */
    private static final String SILHOUETTE_FSH = "#version 120\nuniform sampler2D InSampler;\nuniform vec3 Color;\n"
        + "varying vec2 texCoord;\nvoid main(){\n    vec4 color = texture2D(InSampler, texCoord);\n"
        + "    if (color.a == 0.0) {\n        discard;\n    }\n    gl_FragColor = vec4(Color, 1.0);\n}\n";
    /** post/entity_sobel.fsh. */
    private static final String SOBEL_FSH = "#version 120\nuniform sampler2D InSampler;\nuniform vec2 InSize;\n"
        + "varying vec2 texCoord;\nvoid main(){\n    vec2 oneTexel = 1.0 / InSize;\n"
        + "    vec4 center = texture2D(InSampler, texCoord);\n"
        + "    vec4 left = texture2D(InSampler, texCoord - vec2(oneTexel.x, 0.0));\n"
        + "    vec4 right = texture2D(InSampler, texCoord + vec2(oneTexel.x, 0.0));\n"
        + "    vec4 up = texture2D(InSampler, texCoord - vec2(0.0, oneTexel.y));\n"
        + "    vec4 down = texture2D(InSampler, texCoord + vec2(0.0, oneTexel.y));\n"
        + "    float leftDiff  = abs(center.a - left.a);\n    float rightDiff = abs(center.a - right.a);\n"
        + "    float upDiff    = abs(center.a - up.a);\n    float downDiff  = abs(center.a - down.a);\n"
        + "    float total = clamp(leftDiff + rightDiff + upDiff + downDiff, 0.0, 1.0);\n"
        + "    vec3 outColor = center.rgb * center.a + left.rgb * left.a + right.rgb * right.a"
        + " + up.rgb * up.a + down.rgb * down.a;\n    gl_FragColor = vec4(outColor * 0.2, total);\n}\n";
    /** post/entity_outline_box_blur.fsh. */
    private static final String BLUR_FSH = "#version 120\nuniform sampler2D InSampler;\nuniform vec2 InSize;\n"
        + "uniform vec2 BlurDir;\nvarying vec2 texCoord;\nvoid main(){\n    vec2 oneTexel = 1.0 / InSize;\n"
        + "    vec2 sampleStep = oneTexel * BlurDir;\n    vec4 blurred = vec4(0.0);\n    float radius = 2.0;\n"
        + "    for (float a = -radius + 0.5; a <= radius; a += 2.0) {\n"
        + "        blurred += texture2D(InSampler, texCoord + sampleStep * a);\n    }\n"
        + "    blurred += texture2D(InSampler, texCoord + sampleStep * radius) / 2.0;\n"
        + "    gl_FragColor = vec4((blurred / (radius + 0.5)).rgb, blurred.a);\n}\n";

    /** post/blit.fsh (ColorModulate 1): the outline as it is, whatever 1.7.10's fixed lighting and lightmap. */
    private static final String BLIT_FSH = "#version 120\nuniform sampler2D InSampler;\nvarying vec2 texCoord;\n"
        + "void main(){\n    gl_FragColor = texture2D(InSampler, texCoord);\n}\n";

    private int blit;
    private Framebuffer outline;
    /** One entity drawn as 1.7.10 draws it (whatever programs or lighting other mods put on it). */
    private Framebuffer single;
    private Framebuffer swap;
    private int silhouette;
    private int sobel;
    private int blur;
    private boolean failed;

    @SubscribeEvent
    public void onRenderLast(RenderWorldLastEvent event) {
        Minecraft mc = Minecraft.getMinecraft();
        if (this.failed || Glowing.GLOWING == null || mc.theWorld == null
            || !OpenGlHelper.isFramebufferEnabled()
            || !OpenGlHelper.shadersSupported) {
            return;
        }
        List<Entity> glowing = visibleGlowing(mc, event.partialTicks);
        if (glowing.isEmpty()) {
            return;
        }
        if (!setUp(mc)) {
            return;
        }
        render(mc, glowing, event.partialTicks);
    }

    /** The glowing entities in view (not the camera's own in first person). */
    @SuppressWarnings("unchecked")
    private static List<Entity> visibleGlowing(Minecraft mc, float partial) {
        List<Entity> out = new ArrayList<>();
        Entity view = mc.renderViewEntity;
        Frustrum frustum = new Frustrum();
        frustum.setPosition(RenderManager.renderPosX, RenderManager.renderPosY, RenderManager.renderPosZ);
        for (Entity e : (List<Entity>) mc.theWorld.loadedEntityList) {
            if (!Glowing.isGlowing(e) || e == view && mc.gameSettings.thirdPersonView == 0) {
                continue;
            }
            if (!e.isInRangeToRender3d(RenderManager.renderPosX, RenderManager.renderPosY, RenderManager.renderPosZ)
                || !(e.ignoreFrustumCheck || frustum.isBoundingBoxInFrustum(e.boundingBox))) {
                continue;
            }
            out.add(e);
        }
        return out;
    }

    private boolean setUp(Minecraft mc) {
        int w = mc.displayWidth;
        int h = mc.displayHeight;
        if (this.outline == null || this.outline.framebufferWidth != w || this.outline.framebufferHeight != h) {
            if (this.outline != null) {
                this.outline.deleteFramebuffer();
                this.swap.deleteFramebuffer();
                this.single.deleteFramebuffer();
            }
            this.outline = new Framebuffer(w, h, false);
            this.swap = new Framebuffer(w, h, false);
            this.single = new Framebuffer(w, h, false);
            this.single.setFramebufferColor(0.0F, 0.0F, 0.0F, 0.0F);
            this.single.setFramebufferFilter(GL11.GL_NEAREST);
            this.outline.setFramebufferColor(0.0F, 0.0F, 0.0F, 0.0F);
            this.swap.setFramebufferColor(0.0F, 0.0F, 0.0F, 0.0F);
            // the blur passes read with bilinear filtering
            this.outline.setFramebufferFilter(GL11.GL_LINEAR);
            this.swap.setFramebufferFilter(GL11.GL_LINEAR);
        }
        if (this.silhouette == 0) {
            this.silhouette = program(SCREEN_VSH, SILHOUETTE_FSH);
            this.sobel = program(SCREEN_VSH, SOBEL_FSH);
            this.blur = program(SCREEN_VSH, BLUR_FSH);
            this.blit = program(SCREEN_VSH, BLIT_FSH);
            if (this.silhouette == 0 || this.sobel == 0 || this.blur == 0 || this.blit == 0) {
                this.failed = true;
                return false;
            }
        }
        return true;
    }

    private void render(Minecraft mc, List<Entity> glowing, float partial) {
        GL11.glPushAttrib(GL11.GL_ALL_ATTRIB_BITS);
        // the silhouettes: each entity drawn alone (no depth test, no fog), then its shape in its team's color
        this.outline.framebufferClear();
        boolean hideGui = mc.gameSettings.hideGUI;
        mc.gameSettings.hideGUI = true;
        try {
            for (Entity e : glowing) {
                this.single.framebufferClear();
                this.single.bindFramebuffer(true);
                GL11.glDisable(GL11.GL_DEPTH_TEST);
                GL11.glDepthMask(false);
                GL11.glDisable(GL11.GL_FOG);
                GL11.glDisable(GL11.GL_BLEND);
                GL11.glColor4f(1.0F, 1.0F, 1.0F, 1.0F);
                drawModel(e, partial);
                this.outline.bindFramebuffer(true);
                GL11.glDisable(GL11.GL_BLEND);
                GL11.glDisable(GL11.GL_ALPHA_TEST);
                GL11.glDisable(GL11.GL_DEPTH_TEST);
                GL11.glDisable(GL11.GL_CULL_FACE);
                GL20.glUseProgram(this.silhouette);
                OpenGlHelper.setActiveTexture(OpenGlHelper.defaultTexUnit);
                GL11.glEnable(GL11.GL_TEXTURE_2D);
                this.single.bindFramebufferTexture();
                GL20.glUniform1i(GL20.glGetUniformLocation(this.silhouette, "InSampler"), 0);
                int c = Glowing.teamColor(e);
                GL20.glUniform3f(
                    GL20.glGetUniformLocation(this.silhouette, "Color"),
                    (c >> 16 & 0xFF) / 255.0F,
                    (c >> 8 & 0xFF) / 255.0F,
                    (c & 0xFF) / 255.0F);
                GL11.glBegin(GL11.GL_QUADS);
                GL11.glVertex2f(0.0F, 0.0F);
                GL11.glVertex2f(1.0F, 0.0F);
                GL11.glVertex2f(1.0F, 1.0F);
                GL11.glVertex2f(0.0F, 1.0F);
                GL11.glEnd();
                this.single.unbindFramebufferTexture();
                GL20.glUseProgram(0);
            }
        } finally {
            mc.gameSettings.hideGUI = hideGui;
            GL20.glUseProgram(0);
        }
        // entity_sobel into swap, the blur across into the outline, the blur down into swap
        GL11.glMatrixMode(GL11.GL_PROJECTION);
        GL11.glPushMatrix();
        GL11.glLoadIdentity();
        GL11.glMatrixMode(GL11.GL_MODELVIEW);
        GL11.glPushMatrix();
        GL11.glLoadIdentity();
        GL11.glDisable(GL11.GL_CULL_FACE);
        pass(this.sobel, this.outline, this.swap, 0.0F, 0.0F);
        pass(this.blur, this.swap, this.outline, 1.0F, 0.0F);
        pass(this.blur, this.outline, this.swap, 0.0F, 1.0F);
        // blended over the frame (blitAndBlendToTexture)
        mc.getFramebuffer()
            .bindFramebuffer(true);
        GL11.glEnable(GL11.GL_BLEND);
        GL14.glBlendFuncSeparate(GL11.GL_SRC_ALPHA, GL11.GL_ONE_MINUS_SRC_ALPHA, GL11.GL_ZERO, GL11.GL_ONE);
        GL20.glUseProgram(this.blit);
        OpenGlHelper.setActiveTexture(OpenGlHelper.defaultTexUnit);
        GL11.glEnable(GL11.GL_TEXTURE_2D);
        this.swap.bindFramebufferTexture();
        GL20.glUniform1i(GL20.glGetUniformLocation(this.blit, "InSampler"), 0);
        GL11.glBegin(GL11.GL_QUADS);
        GL11.glVertex2f(0.0F, 0.0F);
        GL11.glVertex2f(1.0F, 0.0F);
        GL11.glVertex2f(1.0F, 1.0F);
        GL11.glVertex2f(0.0F, 1.0F);
        GL11.glEnd();
        this.swap.unbindFramebufferTexture();
        GL20.glUseProgram(0);
        GL11.glMatrixMode(GL11.GL_PROJECTION);
        GL11.glPopMatrix();
        GL11.glMatrixMode(GL11.GL_MODELVIEW);
        GL11.glPopMatrix();
        GL11.glPopAttrib();
        OpenGlHelper.glBlendFunc(GL11.GL_SRC_ALPHA, GL11.GL_ONE_MINUS_SRC_ALPHA, GL11.GL_ONE, GL11.GL_ZERO);
    }

    /** The entity's model where RenderManager.renderEntitySimple puts it, without its shadow and fire. */
    private static void drawModel(Entity e, float partial) {
        Render r = RenderManager.instance.getEntityRenderObject(e);
        if (r == null) {
            return;
        }
        double x = e.lastTickPosX + (e.posX - e.lastTickPosX) * partial - RenderManager.renderPosX;
        double y = e.lastTickPosY + (e.posY - e.lastTickPosY) * partial - RenderManager.renderPosY;
        double z = e.lastTickPosZ + (e.posZ - e.lastTickPosZ) * partial - RenderManager.renderPosZ;
        float yaw = e.prevRotationYaw + (e.rotationYaw - e.prevRotationYaw) * partial;
        boolean invisible = e.isInvisible();
        if (invisible) {
            e.setInvisible(false);
        }
        try {
            r.doRender(e, x, y, z, yaw, partial);
        } catch (RuntimeException ex) {
            // a renderer that cannot draw here only loses its outline
        } finally {
            if (invisible) {
                e.setInvisible(true);
            }
        }
    }

    /** One post pass: a screen quad of the program, reading from one target into the other. */
    private static void pass(int program, Framebuffer in, Framebuffer out, float dirX, float dirY) {
        out.framebufferClear();
        out.bindFramebuffer(true);
        GL20.glUseProgram(program);
        OpenGlHelper.setActiveTexture(OpenGlHelper.defaultTexUnit);
        GL11.glEnable(GL11.GL_TEXTURE_2D);
        in.bindFramebufferTexture();
        GL20.glUniform1i(GL20.glGetUniformLocation(program, "InSampler"), 0);
        GL20.glUniform2f(
            GL20.glGetUniformLocation(program, "InSize"),
            (float) in.framebufferTextureWidth,
            (float) in.framebufferTextureHeight);
        int dir = GL20.glGetUniformLocation(program, "BlurDir");
        if (dir >= 0) {
            GL20.glUniform2f(dir, dirX, dirY);
        }
        GL11.glBegin(GL11.GL_QUADS);
        GL11.glVertex2f(0.0F, 0.0F);
        GL11.glVertex2f(1.0F, 0.0F);
        GL11.glVertex2f(1.0F, 1.0F);
        GL11.glVertex2f(0.0F, 1.0F);
        GL11.glEnd();
        in.unbindFramebufferTexture();
        GL20.glUseProgram(0);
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
            FutureOld.LOGGER.error("Glowing outline shader did not link: {}", GL20.glGetProgramInfoLog(p, 4096));
            return 0;
        }
        return p;
    }

    private static int shader(int type, String src) {
        int s = GL20.glCreateShader(type);
        GL20.glShaderSource(s, src);
        GL20.glCompileShader(s);
        if (GL20.glGetShaderi(s, GL20.GL_COMPILE_STATUS) == GL11.GL_FALSE) {
            FutureOld.LOGGER.error("Glowing outline shader did not compile: {}", GL20.glGetShaderInfoLog(s, 4096));
            return 0;
        }
        return s;
    }
}
