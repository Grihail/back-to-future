package com.futureold.client;

import net.minecraft.client.renderer.Tessellator;
import net.minecraft.entity.Entity;
import net.minecraft.entity.EntityLeashKnot;
import net.minecraft.entity.EntityLiving;
import net.minecraft.entity.monster.EntityIronGolem;
import net.minecraft.entity.monster.EntitySnowman;
import net.minecraft.entity.passive.EntityChicken;
import net.minecraft.entity.passive.EntityCow;
import net.minecraft.entity.passive.EntityHorse;
import net.minecraft.entity.passive.EntityOcelot;
import net.minecraft.entity.passive.EntityPig;
import net.minecraft.entity.passive.EntitySheep;
import net.minecraft.entity.passive.EntitySquid;
import net.minecraft.entity.passive.EntityWolf;
import net.minecraft.entity.player.EntityPlayer;

import org.lwjgl.opengl.GL11;

import com.futureold.entity.EntityBee;
import com.futureold.entity.EntityRabbit;

/**
 * 26.3's leash (EntityRenderer's LeashState, LeashFeatureRenderer): from the mob's leash offset (Leashable
 * getLeashOffset: its eyes' height and 0.4 of its width ahead, turned with its body; some mobs lower) to the holder's
 * rope hold position (a player's hand, a knot's top, else 0.7 of the eyes' height), 24 steps sagging with slack, a
 * band 0.05 wide lit by the light at its two ends. 1.7.10's own mobs take 26.3's sizes.
 */
public final class LeashRender {

    private LeashRender() {}

    private static double lerp(float p, double a, double b) {
        return a + (b - a) * p;
    }

    /** {eyeHeight, width} of 26.3's EntityTypes for 1.7.10's leashable mobs (halved for babies), else the mob's. */
    private static float[] size(EntityLiving e) {
        float[] s;
        if (e instanceof EntityChicken) {
            s = new float[] { 0.644F, 0.4F };
        } else if (e instanceof EntityCow) {
            s = new float[] { 1.3F, 0.9F };
        } else if (e instanceof EntityPig) {
            s = new float[] { 0.765F, 0.9F };
        } else if (e instanceof EntitySheep) {
            s = new float[] { 1.235F, 0.9F };
        } else if (e instanceof EntityWolf) {
            s = new float[] { 0.68F, 0.6F };
        } else if (e instanceof EntityOcelot) {
            s = new float[] { 0.595F, 0.6F };
        } else if (e instanceof EntityHorse) {
            s = new float[] { ((EntityHorse) e).getHorseType() == 1 ? 1.425F : 1.52F, 1.3964844F };
        } else if (e instanceof EntityIronGolem) {
            s = new float[] { 2.295F, 1.4F };
        } else if (e instanceof EntitySnowman) {
            s = new float[] { 1.7F, 0.7F };
        } else if (e instanceof EntitySquid) {
            s = new float[] { 0.4F, 0.8F };
        } else {
            return new float[] { e.getEyeHeight(), e.width };
        }
        if (e.isChild()) {
            s[0] *= 0.5F;
            s[1] *= 0.5F;
        }
        return s;
    }

    /** getLeashOffset: {y, z} before the body's turn. */
    static double[] leashOffset(EntityLiving e) {
        float[] s = size(e);
        float y = 1.0F;
        float z = 0.4F;
        if (e instanceof EntityPig || e instanceof EntityWolf) {
            y = 0.6F;
        } else if (e instanceof EntityOcelot) {
            y = 0.5F;
        } else if (e instanceof EntityIronGolem) {
            y = 0.875F;
        } else if (e instanceof EntitySnowman) {
            y = 0.75F;
        } else if (e instanceof EntityBee) {
            y = 0.5F;
            z = 0.2F;
        } else if (e instanceof EntityRabbit) {
            y = 0.6F;
        } else if (e instanceof com.futureold.entity.EntityLlama) {
            y = 0.75F;
            z = 0.5F;
        } else if (e instanceof com.futureold.entity.EntityHappyGhast) {
            // HappyGhast.getLeashOffset: Vec3.ZERO
            return new double[] { 0.0D, 0.0D };
        }
        return new double[] { y * s[0], z * s[1] };
    }

    /**
     * Leashable.createQuadLeashOffsets of an entity of 26.3's width and height: its four corners {x, y, z} (left
     * front, left back, right back, right front) before the body's turn.
     */
    private static double[][] quadOffsets(double width, double height, double frontOffset, double frontBack,
        double leftRight, double h) {
        double fo = frontOffset * width;
        double fb = frontBack * width;
        double lr = leftRight * width;
        double y = h * height;
        return new double[][] { { -lr, y, fb + fo }, { -lr, y, -fb + fo }, { lr, y, -fb + fo }, { lr, y, fb + fo } };
    }

    /**
     * getQuadLeashOffsets of a horse (AbstractHorse; a donkey, a mule and a zombie horse as AbstractChestedHorse and
     * ZombieHorse), of 26.3's sizes (halved for a foal).
     */
    private static double[][] horseQuadOffsets(EntityHorse h) {
        int type = h.getHorseType();
        double k = h.isChild() ? 0.5D : 1.0D;
        double width = 1.3964844D * k;
        double height = (type == 1 ? 1.5D : 1.6D) * k;
        return type == 1 || type == 2 || type == 3 ? quadOffsets(width, height, 0.04D, 0.41D, 0.18D, 0.73D)
            : quadOffsets(width, height, 0.04D, 0.52D, 0.23D, 0.87D);
    }

    /** Camel.getQuadLeashOffsets (its size by its pose and age). */
    private static double[][] camelQuadOffsets(com.futureold.entity.EntityCamel c) {
        return quadOffsets(c.width, c.height, 0.02D, 0.48D, 0.25D, 0.82D);
    }

    /** Sniffer.getQuadLeashOffsets (its size by its state and age). */
    private static double[][] snifferQuadOffsets(com.futureold.entity.EntitySniffer s) {
        return quadOffsets(s.width, s.height, -0.01D, 0.63D, 0.38D, 1.15D);
    }

    /** HappyGhast.getQuadLeashHolderOffsets. */
    private static double[][] ghastHolderOffsets(com.futureold.entity.EntityHappyGhast g) {
        return quadOffsets(g.width, g.height, -0.03125D, 0.4375D, 0.46875D, 0.03125D);
    }

    /** getRopeHoldPosition, in the world. */
    private static double[] ropeHoldPosition(Entity holder, float partial) {
        double x = lerp(partial, holder.prevPosX, holder.posX);
        double y = lerp(partial, holder.prevPosY, holder.posY) - holder.yOffset;
        double z = lerp(partial, holder.prevPosZ, holder.posZ);
        if (holder instanceof EntityPlayer) {
            EntityPlayer p = (EntityPlayer) holder;
            // The right arm; standing (the box less 1) or crouching (1.5 high)
            double xOff = -0.22D;
            double yOff = p.isSneaking() ? 0.5D : 0.8D;
            double zOff = p.isSneaking() ? -0.2D : 0.07D;
            double a = lerp(partial, p.prevRenderYawOffset, p.renderYawOffset) * Math.PI / 180.0D;
            return new double[] { x + xOff * Math.cos(a) - zOff * Math.sin(a), y + yOff,
                z + zOff * Math.cos(a) + xOff * Math.sin(a) };
        }
        if (holder instanceof EntityLeashKnot) {
            EntityLeashKnot k = (EntityLeashKnot) holder;
            return new double[] { k.field_146063_b + 0.5D, k.field_146064_c + 0.375D + 0.2D, k.field_146062_d + 0.5D };
        }
        return new double[] { x, y + holder.getEyeHeight() * 0.7D, z };
    }

    /**
     * The leash of a mob drawn at (x, y, z), its feet relative to the view; a horse's, camel's or sniffer's to a happy
     * ghast four straight ropes, from its corners to the ghast's (EntityRenderer's quadConnection).
     */
    public static void render(EntityLiving e, double x, double y, double z, float partial) {
        Entity holder = e.getLeashedToEntity();
        if (holder == null) {
            return;
        }
        if (holder instanceof com.futureold.entity.EntityHappyGhast && com.futureold.entity.Leashes.supportQuadLeash(e)) {
            com.futureold.entity.EntityHappyGhast g = (com.futureold.entity.EntityHappyGhast) holder;
            double[][] mine = e instanceof EntityHorse ? horseQuadOffsets((EntityHorse) e)
                : e instanceof com.futureold.entity.EntitySniffer
                    ? snifferQuadOffsets((com.futureold.entity.EntitySniffer) e)
                    : camelQuadOffsets((com.futureold.entity.EntityCamel) e);
            double[][] its = ghastHolderOffsets(g);
            double a = lerp(partial, e.prevRenderYawOffset, e.renderYawOffset) * Math.PI / 180.0D;
            double ga = lerp(partial, g.prevRenderYawOffset, g.renderYawOffset) * Math.PI / 180.0D;
            double ex = lerp(partial, e.prevPosX, e.posX);
            double ey = lerp(partial, e.prevPosY, e.posY) - e.yOffset;
            double ez = lerp(partial, e.prevPosZ, e.posZ);
            double gx = lerp(partial, g.prevPosX, g.posX);
            double gy = lerp(partial, g.prevPosY, g.posY) - g.yOffset;
            double gz = lerp(partial, g.prevPosZ, g.posZ);
            for (int i = 0; i < 4; i++) {
                double[] o = yRot(mine[i], -a);
                double[] h = yRot(its[i], -ga);
                double[] end = { gx + h[0], gy + h[1], gz + h[2] };
                rope(x + o[0], y + o[1], z + o[2], ex + o[0], ey + o[1], ez + o[2], end,
                    e.getBrightnessForRender(partial), g.getBrightnessForRender(partial), false);
            }
            return;
        }
        double[] off = e instanceof com.futureold.entity.EntityCamel
            ? ((com.futureold.entity.EntityCamel) e).leashOffset(partial)
            : leashOffset(e);
        double a = lerp(partial, e.prevRenderYawOffset, e.renderYawOffset) * Math.PI / 180.0D;
        double ox = -off[1] * Math.sin(a);
        double oy = off[0];
        double oz = off[1] * Math.cos(a);
        double sx = lerp(partial, e.prevPosX, e.posX) + ox;
        double sy = lerp(partial, e.prevPosY, e.posY) - e.yOffset + oy;
        double sz = lerp(partial, e.prevPosZ, e.posZ) + oz;
        double[] end = ropeHoldPosition(holder, partial);
        rope(x + ox, y + oy, z + oz, sx, sy, sz, end, e.getBrightnessForRender(partial),
            holder.getBrightnessForRender(partial), true);
    }

    /** Vec3.yRot. */
    private static double[] yRot(double[] v, double angle) {
        double cos = Math.cos(angle);
        double sin = Math.sin(angle);
        return new double[] { v[0] * cos + v[2] * sin, v[1], v[2] * cos - v[0] * sin };
    }

    /** The knot's rope hold position of a fence (its top, 0.375 + 0.2 up). */
    private static double[] knotHold(int[] p) {
        return new double[] { p[0] + 0.5D, p[1] + 0.375D + 0.2D, p[2] + 0.5D };
    }

    /** A lead between fences (entity/EntityFenceRope), or from a fence to the hand holding it. */
    public static final class RopeRender extends net.minecraft.client.renderer.entity.Render {

        @Override
        public void doRender(Entity entity, double x, double y, double z, float yaw, float partial) {
            com.futureold.entity.EntityFenceRope rope = (com.futureold.entity.EntityFenceRope) entity;
            double[] start = knotHold(rope.posA());
            double[] end;
            int endLight;
            if (rope.isTied()) {
                int[] b = rope.posB();
                end = knotHold(b);
                endLight = entity.worldObj.getLightBrightnessForSkyBlocks(b[0], b[1], b[2], 0);
            } else {
                EntityPlayer holder = rope.holder();
                if (holder == null) {
                    return;
                }
                end = ropeHoldPosition(holder, partial);
                endLight = holder.getBrightnessForRender(partial);
            }
            int[] a = rope.posA();
            double ex = lerp(partial, entity.prevPosX, entity.posX);
            double ey = lerp(partial, entity.prevPosY, entity.posY);
            double ez = lerp(partial, entity.prevPosZ, entity.posZ);
            // (x, y, z) is the entity's place in view: its start is that much off it
            rope(x + start[0] - ex, y + start[1] - ey, z + start[2] - ez, start[0], start[1], start[2], end,
                entity.worldObj.getLightBrightnessForSkyBlocks(a[0], a[1], a[2], 0), endLight, true);
        }

        @Override
        protected net.minecraft.util.ResourceLocation getEntityTexture(Entity entity) {
            return null;
        }
    }

    /** A rope from (sx, sy, sz) in the world, drawn from (vx, vy, vz) in view, to an end in the world; sagging or not. */
    private static void rope(double vx, double vy, double vz, double sx, double sy, double sz, double[] end,
        int startLight, int endLight, boolean slack) {
        float dx = (float) (end[0] - sx);
        float dy = (float) (end[1] - sy);
        float dz = (float) (end[2] - sz);
        float h = dx * dx + dz * dz;
        float offsetFactor = h > 0.0F ? (float) (1.0D / Math.sqrt(h)) * 0.05F / 2.0F : 0.0F;
        float dxOff = dz * offsetFactor;
        float dzOff = dx * offsetFactor;
        GL11.glPushMatrix();
        GL11.glTranslated(vx, vy, vz);
        GL11.glDisable(GL11.GL_TEXTURE_2D);
        GL11.glDisable(GL11.GL_LIGHTING);
        GL11.glDisable(GL11.GL_CULL_FACE);
        Tessellator t = Tessellator.instance;
        t.startDrawing(GL11.GL_TRIANGLE_STRIP);
        for (int k = 0; k <= 24; k++) {
            addVertexPair(t, dx, dy, dz, 0.05F, dxOff, dzOff, k, false, startLight, endLight, slack);
        }
        for (int k = 24; k >= 0; k--) {
            addVertexPair(t, dx, dy, dz, 0.0F, dxOff, dzOff, k, true, startLight, endLight, slack);
        }
        t.draw();
        GL11.glEnable(GL11.GL_LIGHTING);
        GL11.glEnable(GL11.GL_TEXTURE_2D);
        GL11.glEnable(GL11.GL_CULL_FACE);
        GL11.glPopMatrix();
    }

    private static void addVertexPair(Tessellator t, float dx, float dy, float dz, float fudge, float dxOff,
        float dzOff, int k, boolean backwards, int startLight, int endLight, boolean slack) {
        float progress = k / 24.0F;
        int block = (int) lerp(progress, startLight >> 4 & 15, endLight >> 4 & 15);
        int sky = (int) lerp(progress, startLight >> 20 & 15, endLight >> 20 & 15);
        t.setBrightness(sky << 20 | block << 4);
        float colorModifier = k % 2 == (backwards ? 1 : 0) ? 0.7F : 1.0F;
        t.setColorRGBA_F(0.5F * colorModifier, 0.4F * colorModifier, 0.3F * colorModifier, 1.0F);
        float x = dx * progress;
        float y = !slack ? dy * progress
            : dy > 0.0F ? dy * progress * progress : dy - dy * (1.0F - progress) * (1.0F - progress);
        float z = dz * progress;
        t.addVertex(x - dxOff, y + fudge, z + dzOff);
        t.addVertex(x + dxOff, y + 0.05F - fudge, z - dzOff);
    }
}
