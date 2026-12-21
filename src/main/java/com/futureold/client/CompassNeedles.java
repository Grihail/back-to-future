package com.futureold.client;

import java.awt.image.BufferedImage;
import java.io.InputStream;
import java.util.Random;

import javax.imageio.ImageIO;

import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.texture.TextureAtlasSprite;
import net.minecraft.client.resources.IResourceManager;
import net.minecraft.entity.EntityLivingBase;
import net.minecraft.entity.item.EntityItemFrame;
import net.minecraft.item.ItemStack;
import net.minecraft.util.IIcon;
import net.minecraft.util.ResourceLocation;
import net.minecraftforge.client.event.TextureStitchEvent;

import com.futureold.FutureOld;
import com.futureold.entity.DeathLocations;
import com.futureold.item.Compasses;

import cpw.mods.fml.common.eventhandler.SubscribeEvent;
import cpw.mods.fml.relauncher.Side;
import cpw.mods.fml.relauncher.SideOnly;

/** 26.3 wobbling needle for lodestone and recovery compasses, picking one of 32 sprites. */
@SideOnly(Side.CLIENT)
public final class CompassNeedles {

    public static final CompassNeedles LODESTONE = new CompassNeedles(false);
    public static final CompassNeedles RECOVERY = new CompassNeedles(true);

    /** The frame whose item is being drawn (MixinRenderItemFrame), else null. */
    public static EntityItemFrame frame;

    private static final IIcon[] LODESTONE_SPRITES = new IIcon[32];

    private final boolean recovery;
    private final Wobbler wobbler = new Wobbler();
    private final Wobbler noTargetWobbler = new Wobbler();
    private final Random random = new Random();

    private CompassNeedles(boolean recovery) {
        this.recovery = recovery;
    }

    /** The lodestone compass's sprite. */
    public static IIcon lodestone(ItemStack stack, EntityLivingBase holder) {
        return LODESTONE_SPRITES[LODESTONE.frame(stack, holder)];
    }

    /** The sprite (0-31) of the needle of a stack held by holder (null: a frame being drawn, else the local player). */
    public int frame(ItemStack stack, EntityLivingBase holder) {
        float v = angle(stack, holder);
        return (16 + (int) Math.floor(v * 32.0F + 0.5F)) % 32;
    }

    /** NeedleDirectionHelper.get and CompassAngleState.calculate: 0-1. */
    private float angle(ItemStack stack, EntityLivingBase holder) {
        Minecraft mc = Minecraft.getMinecraft();
        if (mc.theWorld == null) {
            return 0.0F;
        }
        double x, y, z;
        float yaw;
        int dimension, seed;
        boolean local = false;
        EntityLivingBase living = null;
        if (holder == null && frame != null) {
            x = frame.posX;
            y = frame.posY;
            z = frame.posZ;
            // ItemFrame.getVisualRotationYInDegrees
            yaw = 180 + frame.hangingDirection * 90 + frame.getRotation() * 90;
            dimension = frame.worldObj.provider.dimensionId;
            seed = frame.getEntityId();
        } else {
            living = holder != null ? holder : mc.thePlayer;
            if (living == null) {
                return 0.0F;
            }
            local = living == mc.thePlayer;
            x = living.posX;
            y = living.boundingBox.minY;
            z = living.posZ;
            // LocalPlayer: its view; any other living: its body
            yaw = local ? living.rotationYaw : living.renderYawOffset;
            dimension = living.worldObj.provider.dimensionId;
            // a slot's stack of its own, a holder's by its id
            seed = holder != null ? holder.getEntityId() : System.identityHashCode(stack);
        }
        int[] target;
        if (this.recovery) {
            // CompassTarget.RECOVERY: a player's last death location (only the local one's is known)
            target = living != null && local ? DeathLocations.client : null;
        } else {
            target = Compasses.target(stack);
        }
        long gameTime = mc.theWorld.getTotalWorldTime();
        if (!isValid(target, dimension, x, y, z)) {
            if (this.noTargetWobbler.shouldUpdate(gameTime)) {
                this.noTargetWobbler.update(gameTime, this.random.nextFloat());
            }
            return positiveModulo(this.noTargetWobbler.rotation + seed * 1327217883 / 2.1474836E9F);
        }
        float angleToTarget = (float) (Math.atan2(target[3] + 0.5D - z, target[1] + 0.5D - x) / (Math.PI * 2));
        float ownerY = positiveModulo(yaw / 360.0F);
        float rotation;
        if (local) {
            if (this.wobbler.shouldUpdate(gameTime)) {
                this.wobbler.update(gameTime, 0.5F - (ownerY - 0.25F));
            }
            rotation = angleToTarget + this.wobbler.rotation;
        } else {
            rotation = 0.5F - (ownerY - 0.25F - angleToTarget);
        }
        return positiveModulo(rotation);
    }

    /** CompassAngleState.isValidCompassTargetPos. */
    private static boolean isValid(int[] target, int dimension, double x, double y, double z) {
        if (target == null || target[0] != dimension) {
            return false;
        }
        double dx = target[1] + 0.5D - x, dy = target[2] + 0.5D - y, dz = target[3] + 0.5D - z;
        return !(dx * dx + dy * dy + dz * dz < 1.0E-5F);
    }

    private static float positiveModulo(float v) {
        float m = v % 1.0F;
        return m < 0.0F ? m + 1.0F : m;
    }

    /** NeedleDirectionHelper.standardWobbler(0.8). */
    private static final class Wobbler {

        float rotation;
        private float deltaRotation;
        private long lastUpdateTick;

        boolean shouldUpdate(long tick) {
            return this.lastUpdateTick != tick;
        }

        void update(long tick, float targetRotation) {
            this.lastUpdateTick = tick;
            float delta = positiveModulo(targetRotation - this.rotation + 0.5F) - 0.5F;
            this.deltaRotation += delta * 0.1F;
            this.deltaRotation *= 0.8F;
            this.rotation = positiveModulo(this.rotation + this.deltaRotation);
        }
    }

    // ------------------------------------------------------------------ the lodestone compass's sprites

    /** Adds the lodestone compass's 32 sprites to the items' atlas (registered by ClientProxy). */
    public static final class Sprites {

        @SubscribeEvent
        public void onStitch(TextureStitchEvent.Pre event) {
            if (event.map.getTextureType() != 1) {
                return;
            }
            for (int i = 0; i < 32; i++) {
                String name = String.format("%s:lodestone_compass_%02d", FutureOld.MOD_ID, i);
                event.map.setTextureEntry(name, new CompassFrame(name, i));
                LODESTONE_SPRITES[i] = event.map.getTextureExtry(name);
            }
        }
    }

    /** One frame of 1.7.10's compass sprite (its frames are square, one under another). */
    private static final class CompassFrame extends TextureAtlasSprite {

        private static final ResourceLocation COMPASS = new ResourceLocation("textures/items/compass.png");

        private final int index;

        CompassFrame(String name, int index) {
            super(name);
            this.index = index;
        }

        @Override
        public boolean hasCustomLoader(IResourceManager manager, ResourceLocation location) {
            return true;
        }

        /** False: loaded, to be stitched. */
        @Override
        public boolean load(IResourceManager manager, ResourceLocation location) {
            BufferedImage strip;
            try (InputStream in = manager.getResource(COMPASS)
                .getInputStream()) {
                strip = ImageIO.read(in);
            } catch (Exception e) {
                FutureOld.LOGGER.warn("No compass sprite for the lodestone compass", e);
                return true;
            }
            int w = strip.getWidth();
            int frames = Math.max(1, strip.getHeight() / w);
            int f = this.index * frames / 32;
            BufferedImage[] images = new BufferedImage[1 + Minecraft.getMinecraft().gameSettings.mipmapLevels];
            images[0] = strip.getSubimage(0, f * w, w, w);
            loadSprite(images, null, Minecraft.getMinecraft().gameSettings.anisotropicFiltering > 1);
            return false;
        }
    }
}
