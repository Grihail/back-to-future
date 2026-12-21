package com.futureold.client;

import net.minecraft.client.Minecraft;
import net.minecraft.client.audio.PositionedSoundRecord;
import net.minecraft.client.gui.Gui;
import net.minecraft.client.gui.ScaledResolution;
import net.minecraft.client.renderer.Tessellator;
import net.minecraft.entity.EntityLivingBase;
import net.minecraft.entity.player.EntityPlayer;
import net.minecraft.item.ItemStack;
import net.minecraft.util.ResourceLocation;
import net.minecraftforge.client.event.FOVUpdateEvent;
import net.minecraftforge.client.event.MouseEvent;
import net.minecraftforge.client.event.RenderGameOverlayEvent;

import org.lwjgl.opengl.GL11;

import com.futureold.FutureOld;
import com.futureold.ModConfig;
import com.futureold.item.ItemSpyglass;
import com.grihail.modernposes.api.HeldModel;

import cpw.mods.fml.common.eventhandler.SubscribeEvent;

/** Spyglass on the client: zoom, slower mouse, scope overlay; the wheel changes zoom from 2x to 50x. */
public final class SpyglassClient implements HeldModel {

    private static final ResourceLocation SCOPE = new ResourceLocation(
        FutureOld.MOD_ID,
        "textures/misc/spyglass_scope.png");
    private static final ResourceLocation MODEL = new ResourceLocation(
        FutureOld.MOD_ID,
        "textures/items/spyglass_model.png");

    /** 26.3's zoom: the view narrowed to a tenth. */
    private static final float DEFAULT_ZOOM = 10.0F;
    private static final float MIN_ZOOM = 2.0F, MAX_ZOOM = 50.0F;
    /** A wheel step's factor. */
    private static final float STEP = 1.25F;

    private static final ResourceLocation ZOOM_IN = new ResourceLocation(FutureOld.MOD_ID, "item.spyglass.use");
    private static final ResourceLocation ZOOM_OUT = new ResourceLocation(FutureOld.MOD_ID, "item.spyglass.stop_using");

    /** How many times nearer the spyglass looks. */
    private static float zoom = DEFAULT_ZOOM;

    private float scopeScale = 0.5F;
    private long lastFrame;
    private long lastClick;

    /** The own player looks through a spyglass in the first person (Player.isScoping and the camera). */
    public static boolean scoping() {
        Minecraft mc = Minecraft.getMinecraft();
        EntityPlayer p = mc.thePlayer;
        return p != null && mc.gameSettings.thirdPersonView == 0
            && p.isUsingItem()
            && p.getItemInUse()
                .getItem() instanceof ItemSpyglass;
    }

    private static float zoom() {
        return ModConfig.spyglassScrollZoom ? zoom : DEFAULT_ZOOM;
    }

    /** Mouse speed factor while scoping, scaled with the current zoom. */
    public static float mouseFactor(float vanilla) {
        return scoping() && !Minecraft.getMinecraft().gameSettings.smoothCamera
            ? Math.min(vanilla, DEFAULT_ZOOM / zoom())
            : vanilla;
    }

    @SubscribeEvent
    public void onFov(FOVUpdateEvent event) {
        if (scoping()) {
            event.newfov = 1.0F / zoom(); // EntityRenderer eases the view toward it
        }
    }

    /** The wheel while scoping: the zoom, not the hotbar (Minecraft.runTick skips a cancelled event). */
    @SubscribeEvent
    public void onMouse(MouseEvent event) {
        if (event.dwheel == 0 || !ModConfig.spyglassScrollZoom
            || !scoping()
            || Minecraft.getMinecraft().currentScreen != null) {
            return;
        }
        event.setCanceled(true);
        boolean in = event.dwheel > 0;
        float next = Math.max(MIN_ZOOM, Math.min(MAX_ZOOM, in ? zoom * STEP : zoom / STEP));
        if (Math.abs(next - zoom) < 1.0E-3F) {
            return; // at the end of the range: no step, no sound
        }
        zoom = next;
        long now = System.currentTimeMillis();
        if (now - this.lastClick < 60L) {
            return; // a fast spin: not a sound on every step
        }
        this.lastClick = now;
        Minecraft mc = Minecraft.getMinecraft();
        EntityPlayer p = mc.thePlayer;
        float t = (float) (Math.log(zoom / MIN_ZOOM) / Math.log(MAX_ZOOM / MIN_ZOOM));
        mc.getSoundHandler()
            .playSound(
                new PositionedSoundRecord(
                    in ? ZOOM_IN : ZOOM_OUT,
                    0.6F,
                    0.75F + 0.5F * t,
                    (float) p.posX,
                    (float) p.posY,
                    (float) p.posZ));
    }

    @SubscribeEvent
    public void onOverlay(RenderGameOverlayEvent.Pre event) {
        if (event.type != RenderGameOverlayEvent.ElementType.HELMET) {
            return;
        }
        long now = System.nanoTime();
        float deltaTicks = this.lastFrame == 0 ? 0.0F : (now - this.lastFrame) / 50_000_000.0F;
        this.lastFrame = now;
        if (!scoping()) {
            this.scopeScale = 0.5F;
            return;
        }
        this.scopeScale += Math.min(1.0F, 0.5F * deltaTicks) * (1.125F - this.scopeScale);
        ScaledResolution res = event.resolution;
        int w = res.getScaledWidth(), h = res.getScaledHeight();
        float src = Math.min(w, h);
        int size = (int) Math.floor(src * Math.min(w / src, h / src) * this.scopeScale);
        int left = (w - size) / 2, top = (h - size) / 2, right = left + size, bottom = top + size;
        GL11.glEnable(GL11.GL_BLEND);
        GL11.glDisable(GL11.GL_ALPHA_TEST);
        GL11.glColor4f(1.0F, 1.0F, 1.0F, 1.0F);
        Minecraft.getMinecraft()
            .getTextureManager()
            .bindTexture(SCOPE);
        Tessellator t = Tessellator.instance;
        t.startDrawingQuads();
        t.addVertexWithUV(left, bottom, -90.0D, 0.0D, 1.0D);
        t.addVertexWithUV(right, bottom, -90.0D, 1.0D, 1.0D);
        t.addVertexWithUV(right, top, -90.0D, 1.0D, 0.0D);
        t.addVertexWithUV(left, top, -90.0D, 0.0D, 0.0D);
        t.draw();
        int black = 0xFF000000;
        Gui.drawRect(0, bottom, w, h, black);
        Gui.drawRect(0, 0, w, top, black);
        Gui.drawRect(0, top, left, bottom, black);
        Gui.drawRect(right, top, w, bottom, black);
        GL11.glEnable(GL11.GL_ALPHA_TEST);
        GL11.glColor4f(1.0F, 1.0F, 1.0F, 1.0F);
    }

    // ------------------------------------------------------------------ spyglass_in_hand.json

    @Override
    public void render(ItemStack stack, EntityLivingBase holder, boolean left, boolean firstPerson, boolean using,
        float partial) {
        GL11.glPushMatrix();
        if (!firstPerson) {
            GL11.glTranslatef(0.0F, -2.0F / 16.0F, 0.0F); // thirdperson_righthand (the left copies it)
        }
        GL11.glTranslatef(-0.5F, -0.5F, -0.5F);
        model();
        GL11.glPopMatrix();
    }

    /** The head display: turned 90 degrees, a block back, at 1.6. */
    @Override
    public void renderAtEye(ItemStack stack, EntityLivingBase holder, boolean left, float partial) {
        GL11.glPushMatrix();
        GL11.glTranslatef(0.0F, 0.0F, -1.0F);
        GL11.glRotatef(90.0F, 1.0F, 0.0F, 0.0F);
        GL11.glScalef(1.6F, 1.6F, 1.6F);
        GL11.glTranslatef(-0.5F, -0.5F, -0.5F);
        model();
        GL11.glPopMatrix();
    }

    /** The two elements: the eyepiece and the tube, on spyglass_model (pixels, y up). */
    private static void model() {
        Minecraft.getMinecraft()
            .getTextureManager()
            .bindTexture(MODEL);
        GL11.glColor4f(1.0F, 1.0F, 1.0F, 1.0F);
        Tessellator t = Tessellator.instance;
        t.startDrawingQuads();
        box(t, 7, 8.5F, 7, 9, 13.5F, 9, new float[] { 0, 2, 2, 7 }, new float[] { 0, 0, 2, 2 }, null);
        box(
            t,
            6.9F,
            2.4F,
            6.9F,
            9.1F,
            8.6F,
            9.1F,
            new float[] { 0, 7, 2, 13 },
            new float[] { 0, 5, 2, 7 },
            new float[] { 0, 13, 2, 15 });
        t.draw();
    }

    /** A box of an item model: its four sides with one uv, its top and bottom (null: none); uvs in pixels of 16. */
    private static void box(Tessellator t, float x0, float y0, float z0, float x1, float y1, float z1, float[] side,
        float[] up, float[] down) {
        float s = 1.0F / 16.0F;
        x0 *= s;
        y0 *= s;
        z0 *= s;
        x1 *= s;
        y1 *= s;
        z1 *= s;
        double u0 = side[0] * s, v0 = side[1] * s, u1 = side[2] * s, v1 = side[3] * s;
        t.setNormal(0, 0, -1); // north
        t.addVertexWithUV(x1, y1, z0, u0, v0);
        t.addVertexWithUV(x1, y0, z0, u0, v1);
        t.addVertexWithUV(x0, y0, z0, u1, v1);
        t.addVertexWithUV(x0, y1, z0, u1, v0);
        t.setNormal(0, 0, 1); // south
        t.addVertexWithUV(x0, y1, z1, u0, v0);
        t.addVertexWithUV(x0, y0, z1, u0, v1);
        t.addVertexWithUV(x1, y0, z1, u1, v1);
        t.addVertexWithUV(x1, y1, z1, u1, v0);
        t.setNormal(-1, 0, 0); // west
        t.addVertexWithUV(x0, y1, z0, u0, v0);
        t.addVertexWithUV(x0, y0, z0, u0, v1);
        t.addVertexWithUV(x0, y0, z1, u1, v1);
        t.addVertexWithUV(x0, y1, z1, u1, v0);
        t.setNormal(1, 0, 0); // east
        t.addVertexWithUV(x1, y1, z1, u0, v0);
        t.addVertexWithUV(x1, y0, z1, u0, v1);
        t.addVertexWithUV(x1, y0, z0, u1, v1);
        t.addVertexWithUV(x1, y1, z0, u1, v0);
        t.setNormal(0, 1, 0); // up
        t.addVertexWithUV(x0, y1, z0, up[0] * s, up[1] * s);
        t.addVertexWithUV(x0, y1, z1, up[0] * s, up[3] * s);
        t.addVertexWithUV(x1, y1, z1, up[2] * s, up[3] * s);
        t.addVertexWithUV(x1, y1, z0, up[2] * s, up[1] * s);
        if (down != null) {
            t.setNormal(0, -1, 0);
            t.addVertexWithUV(x0, y0, z1, down[0] * s, down[1] * s);
            t.addVertexWithUV(x0, y0, z0, down[0] * s, down[3] * s);
            t.addVertexWithUV(x1, y0, z0, down[2] * s, down[3] * s);
            t.addVertexWithUV(x1, y0, z1, down[2] * s, down[1] * s);
        }
    }
}
