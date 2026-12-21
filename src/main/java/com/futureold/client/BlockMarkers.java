package com.futureold.client;

import net.minecraft.block.Block;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.WorldClient;
import net.minecraft.client.particle.EntityFX;
import net.minecraft.item.ItemBlock;
import net.minecraft.item.ItemStack;
import net.minecraft.util.IIcon;
import net.minecraft.util.MathHelper;
import net.minecraft.world.World;

import com.futureold.block.BlockBarrier;

import cpw.mods.fml.common.eventhandler.SubscribeEvent;
import cpw.mods.fml.common.gameevent.TickEvent;

/** Shows barrier markers around a creative player holding a barrier, once per client tick. */
public final class BlockMarkers {

    @SubscribeEvent
    public void onTick(TickEvent.ClientTickEvent event) {
        Minecraft mc = Minecraft.getMinecraft();
        if (event.phase != TickEvent.Phase.END || mc.isGamePaused() || mc.theWorld == null || mc.thePlayer == null) {
            return;
        }
        animateTick(
            mc.theWorld,
            MathHelper.floor_double(mc.thePlayer.posX),
            MathHelper.floor_double(mc.thePlayer.posY),
            MathHelper.floor_double(mc.thePlayer.posZ));
    }

    static void animateTick(WorldClient world, int x, int y, int z) {
        Minecraft mc = Minecraft.getMinecraft();
        if (mc.playerController == null || !mc.playerController.isInCreativeMode()) {
            return;
        }
        ItemStack held = mc.thePlayer.getHeldItem();
        if (held == null || !(held.getItem() instanceof ItemBlock)) {
            return;
        }
        Block target = Block.getBlockFromItem(held.getItem());
        if (!(target instanceof BlockBarrier)) {
            return;
        }
        for (int i = 0; i < 667; i++) {
            tick(world, x, y, z, 16, target);
            tick(world, x, y, z, 32, target);
        }
    }

    /** doAnimateTick's marker: a random block within r. */
    private static void tick(WorldClient world, int x, int y, int z, int r, Block target) {
        int bx = x + world.rand.nextInt(r) - world.rand.nextInt(r);
        int by = y + world.rand.nextInt(r) - world.rand.nextInt(r);
        int bz = z + world.rand.nextInt(r) - world.rand.nextInt(r);
        if (world.getBlock(bx, by, bz) == target) {
            Minecraft.getMinecraft().effectRenderer.addEffect(
                new Marker(world, bx + 0.5D, by + 0.5D, bz + 0.5D, target.getIcon(0, world.getBlockMetadata(bx, by, bz))));
        }
    }

    /** BlockMarker: the block's sprite, half a block across, still, for 80 ticks. */
    static final class Marker extends EntityFX {

        Marker(World world, double x, double y, double z, IIcon icon) {
            super(world, x, y, z);
            setParticleIcon(icon);
            this.motionX = this.motionY = this.motionZ = 0.0D;
            this.particleGravity = 0.0F;
            this.particleMaxAge = 80;
            this.noClip = true;
            this.particleRed = this.particleGreen = this.particleBlue = 1.0F;
            // getQuadSize 0.5: 1.7.10 draws 0.1 * particleScale either side
            this.particleScale = 5.0F;
        }

        @Override
        public int getFXLayer() {
            return 1;
        }
    }
}
