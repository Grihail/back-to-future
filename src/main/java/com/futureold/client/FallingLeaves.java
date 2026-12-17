package com.futureold.client;

import java.util.HashMap;
import java.util.List;
import java.util.ArrayList;
import java.util.Map;
import java.util.Random;

import net.minecraft.block.Block;
import net.minecraft.block.material.Material;
import net.minecraft.client.Minecraft;
import net.minecraft.client.particle.EntityFX;
import net.minecraft.client.renderer.Tessellator;
import net.minecraft.entity.EntityLivingBase;
import net.minecraft.init.Blocks;
import net.minecraft.util.AxisAlignedBB;
import net.minecraft.util.MathHelper;
import net.minecraft.util.ResourceLocation;
import net.minecraft.world.World;

import org.lwjgl.opengl.GL11;

import com.futureold.FutureOld;
import com.futureold.block.CaveBlocks;

import cpw.mods.fml.common.eventhandler.SubscribeEvent;
import cpw.mods.fml.common.gameevent.TickEvent;

/**
 * 26.3's falling leaves (FallingParticlesLeavesBlock.makeFallingLeavesParticles, FallingLeavesParticle): now and then
 * a leaf drops from under leaves that have no full top face below them, by their own chance (oak, birch, jungle, acacia,
 * dark oak, mangrove, azalea 1 in 100, pale oak 2, cherry 10; spruce none), and drifts down, turning: the tinted ones
 * swirl in the leaves' color (vanilla's and the mangrove's — the biome's, the azaleas' — their own), the cherry's
 * flow away on the wind, the pale oak's and the poplars' swirl in their own sprites; the tinted ones are frosted as
 * their leaves in Bedrock's snow (client/SnowyLeaves). Vanilla's leaves:
 * MixinBlockLeavesFalling; the mod's: block/CaveBlocks.Leaves.
 * <p>
 * 26.3 looks at 667 blocks a tick within 16 of the player and at 667 within 32 (ClientLevel.animateTick), 1.7.10 at 1000
 * within 16 only (doVoidFogParticles): the petals of a cherry grove were a dense cloud around the player and none beyond
 * it. So a leaf's own display tick counts for 667 of the 1000, and the farther ones are looked at here
 * ({@link Far}).
 */
public final class FallingLeaves {

    /** 26.3's leaf particles: sprites, fall and side acceleration, swirl, flowing away, scale, start velocity. */
    public enum Kind {

        TINTED("leaf_", 0, 11, 0.07F, 10.0F, true, false, 2.0F, 0.021F),
        CHERRY("cherry_", 0, 11, 0.25F, 2.0F, false, true, 1.0F, 0.0F),
        PALE_OAK("pale_oak_", 0, 11, 0.07F, 10.0F, true, false, 2.0F, 0.021F),
        RED_POPLAR("red_poplar_", 1, 4, 0.07F, 10.0F, true, false, 2.0F, 0.021F),
        ORANGE_POPLAR("orange_poplar_", 1, 4, 0.07F, 10.0F, true, false, 2.0F, 0.021F),
        YELLOW_POPLAR("yellow_poplar_", 1, 4, 0.07F, 10.0F, true, false, 2.0F, 0.021F);

        final ResourceLocation[] sprites;
        final float fallAcceleration;
        final float sideAcceleration;
        final boolean swirl;
        final boolean flowAway;
        final float scale;
        final float startVelocity;

        Kind(String sprite, int first, int last, float fallAcceleration, float sideAcceleration, boolean swirl,
            boolean flowAway, float scale, float startVelocity) {
            this.sprites = new ResourceLocation[last - first + 1];
            for (int i = first; i <= last; i++) {
                this.sprites[i - first] = new ResourceLocation(FutureOld.MOD_ID, "textures/particle/" + sprite + i + ".png");
            }
            this.fallAcceleration = fallAcceleration;
            this.sideAcceleration = sideAcceleration;
            this.swirl = swirl;
            this.flowAway = flowAway;
            this.scale = scale;
            this.startVelocity = startVelocity;
        }
    }

    /** How the mod's leaves drop theirs (26.3's Blocks): kind, chance, own color (-1: the block's tint). */
    public static final class Spec {

        public final Kind kind;
        public final float chance;
        public final int color;

        Spec(Kind kind, float chance, int color) {
            this.kind = kind;
            this.chance = chance;
            this.color = color;
        }
    }

    private static final Map<String, Spec> MOD_LEAVES = new HashMap<>();

    static {
        MOD_LEAVES.put("cherry_leaves", new Spec(Kind.CHERRY, 0.1F, 0xFFFFFF));
        MOD_LEAVES.put("pale_oak_leaves", new Spec(Kind.PALE_OAK, 0.02F, 0xFFFFFF));
        MOD_LEAVES.put("mangrove_leaves", new Spec(Kind.TINTED, 0.01F, -1));
        // ColorParticleOption.create(TINTED_LEAVES, -9399763)
        MOD_LEAVES.put("azalea_leaves", new Spec(Kind.TINTED, 0.01F, 0x70922D));
        MOD_LEAVES.put("flowering_azalea_leaves", new Spec(Kind.TINTED, 0.01F, 0x70922D));
        MOD_LEAVES.put("red_poplar_leaves", new Spec(Kind.RED_POPLAR, 0.01F, 0xFFFFFF));
        MOD_LEAVES.put("orange_poplar_leaves", new Spec(Kind.ORANGE_POPLAR, 0.01F, 0xFFFFFF));
        MOD_LEAVES.put("yellow_poplar_leaves", new Spec(Kind.YELLOW_POPLAR, 0.01F, 0xFFFFFF));
    }

    /** Vanilla's tinted leaves (all but spruce's): 1 in 100. */
    private static final Spec VANILLA = new Spec(Kind.TINTED, 0.01F, -1);

    /** The blocks 26.3 looks at a tick, in each of its two ranges. */
    private static final int LOOKS = 667;
    /** Of 1.7.10's 1000 blocks a tick within 16. */
    private static final float NEAR = LOOKS / 1000.0F;
    private static final int FAR_RANGE = 32;

    /** The falling leaves of the leaves at a place, or null: vanilla's (spruce's none; other mods' none), the mod's. */
    private static Spec at(World world, Block block, int x, int y, int z) {
        String name = CaveBlocks.leavesName(block);
        if (name != null) {
            return MOD_LEAVES.get(name);
        }
        return block == Blocks.leaves2 || block == Blocks.leaves && (world.getBlockMetadata(x, y, z) & 3) != 1 ? VANILLA : null;
    }

    private FallingLeaves() {}

    /** The display tick of leaves (1.7.10's, within 16 of the player). */
    public static void tick(World world, int x, int y, int z, Random random) {
        tick(world, world.getBlock(x, y, z), x, y, z, random, NEAR);
    }

    /** 26.3's blocks looked at within 32 of the player, for their falling leaves. */
    public static final class Far {

        @SubscribeEvent
        public void onTick(TickEvent.ClientTickEvent event) {
            Minecraft mc = Minecraft.getMinecraft();
            if (event.phase != TickEvent.Phase.END || mc.isGamePaused() || mc.theWorld == null || mc.thePlayer == null
                || mc.gameSettings.particleSetting == 2) {
                return;
            }
            World world = mc.theWorld;
            Random random = world.rand;
            int px = MathHelper.floor_double(mc.thePlayer.posX);
            int py = MathHelper.floor_double(mc.thePlayer.posY);
            int pz = MathHelper.floor_double(mc.thePlayer.posZ);
            for (int i = 0; i < LOOKS; i++) {
                int x = px + random.nextInt(FAR_RANGE) - random.nextInt(FAR_RANGE);
                int y = py + random.nextInt(FAR_RANGE) - random.nextInt(FAR_RANGE);
                int z = pz + random.nextInt(FAR_RANGE) - random.nextInt(FAR_RANGE);
                Block block = world.getBlock(x, y, z);
                if (block.getMaterial() == Material.leaves) {
                    tick(world, block, x, y, z, random, 1.0F);
                }
            }
        }
    }

    /**
     * 26.3's makeFallingLeavesParticles: by the chance, if what is below has no full top face; color -1 is the
     * block's tint there (getClientLeafTintColor).
     */
    private static void tick(World world, Block block, int x, int y, int z, Random random, float share) {
        Spec spec = at(world, block, x, y, z);
        if (spec == null || random.nextFloat() >= spec.chance * share || fullTop(world, x, y - 1, z)) {
            return;
        }
        Minecraft mc = Minecraft.getMinecraft();
        // LevelRenderer.addParticleInternal: none farther than 32 blocks from the camera
        EntityLivingBase camera = mc.renderViewEntity;
        if (camera != null && camera.getDistanceSq(x + 0.5D, y, z + 0.5D) > 1024.0D) {
            return;
        }
        // As 1.7.10's other particles (RenderGlobal.doSpawnParticle): none at "minimal", 2 in 3 at "decreased"
        int setting = mc.gameSettings.particleSetting;
        if (setting == 2 || setting == 1 && world.rand.nextInt(3) == 0) {
            return;
        }
        // Bedrock's snowy leaves: the tinted ones' leaves as white as they are (client/SnowyLeaves)
        int rgb = spec.color == -1 ? SnowyLeaves.tint(world, block, x, y, z, block.colorMultiplier(world, x, y, z))
            : spec.color;
        // ParticleUtils.spawnParticleBelow
        mc.effectRenderer.addEffect(
            new Leaf(world, x + random.nextDouble(), y - 0.05D, z + random.nextDouble(), spec.kind, rgb));
    }

    /** 26.3's isFaceFull(collision shape, UP): one of the block's boxes covers its whole top. */
    private static boolean fullTop(World world, int x, int y, int z) {
        Block block = world.getBlock(x, y, z);
        List<AxisAlignedBB> boxes = new ArrayList<>();
        AxisAlignedBB top = AxisAlignedBB.getBoundingBox(x, y + 0.999D, z, x + 1, y + 1, z + 1);
        block.addCollisionBoxesToList(world, x, y, z, top, boxes, null);
        for (AxisAlignedBB b : boxes) {
            if (b.minX <= x && b.maxX >= x + 1 && b.minZ <= z && b.maxZ >= z + 1 && b.maxY >= y + 1) {
                return true;
            }
        }
        return false;
    }

    /** 26.3's FallingParticle (opaque, alpha-cut): 300 ticks at most, gone when it lands or hits a wall. */
    private static final class Leaf extends EntityFX {

        private static final int LIFETIME = 300;

        private final ResourceLocation sprite;
        private final float fall;
        private final float windBig;
        private final boolean swirl;
        private final boolean flowAway;
        private final double xaFlowScale;
        private final double zaFlowScale;
        private final double swirlPeriod;
        private final float spinAcceleration;
        private final float quadSize;
        private float rotSpeed;
        private float roll;
        private float oRoll;
        private int lifetime = LIFETIME;

        Leaf(World world, double x, double y, double z, Kind kind, int rgb) {
            super(world, x, y, z, 0.0D, 0.0D, 0.0D);
            this.rotSpeed = (float) Math.toRadians(this.rand.nextBoolean() ? -30.0D : 30.0D);
            this.spinAcceleration = (float) Math.toRadians(this.rand.nextBoolean() ? -5.0D : 5.0D);
            this.sprite = kind.sprites[this.rand.nextInt(kind.sprites.length)];
            this.windBig = kind.sideAcceleration;
            this.swirl = kind.swirl;
            this.flowAway = kind.flowAway;
            this.fall = kind.fallAcceleration * 1.2F * 0.0025F;
            float size = kind.scale * (this.rand.nextBoolean() ? 0.05F : 0.075F);
            this.quadSize = size;
            // its box around the point and under it: setSize alone leaves the corner of EntityFX's box of 0.2, and the
            // first move put the leaf a tenth of a block aside (into the leaves beside it, where it was gone)
            setSize(size, size);
            this.yOffset = size;
            setPosition(x, y, z);
            this.prevPosX = x;
            this.prevPosY = y;
            this.prevPosZ = z;
            this.motionX = 0.0D;
            this.motionZ = 0.0D;
            this.motionY = -kind.startVelocity;
            float particleRandom = this.rand.nextFloat();
            this.xaFlowScale = Math.cos(Math.toRadians(particleRandom * 60.0F)) * this.windBig;
            this.zaFlowScale = Math.sin(Math.toRadians(particleRandom * 60.0F)) * this.windBig;
            this.swirlPeriod = Math.toRadians(1000.0F + particleRandom * 3000.0F);
            this.particleRed = (rgb >> 16 & 255) / 255.0F;
            this.particleGreen = (rgb >> 8 & 255) / 255.0F;
            this.particleBlue = (rgb & 255) / 255.0F;
            this.particleAlpha = 1.0F;
            this.particleMaxAge = LIFETIME;
        }

        @Override
        public void onUpdate() {
            this.prevPosX = this.posX;
            this.prevPosY = this.posY;
            this.prevPosZ = this.posZ;
            if (this.lifetime-- <= 0) {
                setDead();
                return;
            }
            float relativeAge = Math.min((LIFETIME - this.lifetime) / (float) LIFETIME, 1.0F);
            double xa = 0.0D;
            double za = 0.0D;
            if (this.flowAway) {
                xa += this.xaFlowScale * Math.pow(relativeAge, 1.25D);
                za += this.zaFlowScale * Math.pow(relativeAge, 1.25D);
            }
            if (this.swirl) {
                xa += relativeAge * Math.cos(relativeAge * this.swirlPeriod) * this.windBig;
                za += relativeAge * Math.sin(relativeAge * this.swirlPeriod) * this.windBig;
            }
            this.motionX += xa * 0.0025F;
            this.motionZ += za * 0.0025F;
            this.motionY -= this.fall;
            this.rotSpeed += this.spinAcceleration / 20.0F;
            this.oRoll = this.roll;
            this.roll += this.rotSpeed / 20.0F;
            moveEntity(this.motionX, this.motionY, this.motionZ);
            if (this.onGround || this.lifetime < LIFETIME - 1 && (this.motionX == 0.0D || this.motionZ == 0.0D)) {
                setDead();
            }
        }

        @Override
        public int getFXLayer() {
            return 3;
        }

        @Override
        public void renderParticle(Tessellator t, float partial, float rx, float rxz, float rz, float ryz, float rxy) {
            Minecraft.getMinecraft()
                .getTextureManager()
                .bindTexture(this.sprite);
            GL11.glAlphaFunc(GL11.GL_GREATER, 0.1F);
            boolean lighting = GL11.glIsEnabled(GL11.GL_LIGHTING);
            boolean blend = GL11.glIsEnabled(GL11.GL_BLEND);
            GL11.glDisable(GL11.GL_LIGHTING);
            GL11.glDisable(GL11.GL_BLEND);
            float s = this.quadSize;
            float x = (float) (this.prevPosX + (this.posX - this.prevPosX) * partial - interpPosX);
            float y = (float) (this.prevPosY + (this.posY - this.prevPosY) * partial - interpPosY);
            float z = (float) (this.prevPosZ + (this.posZ - this.prevPosZ) * partial - interpPosZ);
            // The billboard's right (rx, 0, rz) and up (ryz, rxz, rxy), turned by the roll about the view
            float angle = this.oRoll + (this.roll - this.oRoll) * partial;
            float cos = (float) Math.cos(angle);
            float sin = (float) Math.sin(angle);
            float ax = (rx * cos + ryz * sin) * s;
            float ay = (rxz * sin) * s;
            float az = (rz * cos + rxy * sin) * s;
            float bx = (-rx * sin + ryz * cos) * s;
            float by = (rxz * cos) * s;
            float bz = (-rz * sin + rxy * cos) * s;
            t.startDrawingQuads();
            t.setBrightness(getBrightnessForRender(partial));
            t.setColorRGBA_F(this.particleRed, this.particleGreen, this.particleBlue, this.particleAlpha);
            t.addVertexWithUV(x - ax - bx, y - ay - by, z - az - bz, 1, 1);
            t.addVertexWithUV(x - ax + bx, y - ay + by, z - az + bz, 1, 0);
            t.addVertexWithUV(x + ax + bx, y + ay + by, z + az + bz, 0, 0);
            t.addVertexWithUV(x + ax - bx, y + ay - by, z + az - bz, 0, 1);
            t.draw();
            if (lighting) {
                GL11.glEnable(GL11.GL_LIGHTING);
            }
            if (blend) {
                GL11.glEnable(GL11.GL_BLEND);
            }
        }
    }
}
