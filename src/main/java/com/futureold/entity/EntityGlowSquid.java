package com.futureold.entity;

import net.minecraft.entity.passive.EntitySquid;
import net.minecraft.nbt.NBTTagCompound;
import net.minecraft.util.DamageSource;
import net.minecraft.world.World;

import com.futureold.FutureOld;

import cpw.mods.fml.common.registry.EntityRegistry;
import cpw.mods.fml.relauncher.Side;
import cpw.mods.fml.relauncher.SideOnly;

/** Glow squid: a squid that glows, dims when hurt, with its own ink and loot. */
public class EntityGlowSquid extends EntitySquid {

    /** DATA_DARK_TICKS_REMAINING (the squid's 16 and 17: Squids). */
    private static final int DATA_DARK_TICKS = 18;

    public EntityGlowSquid(World world) {
        super(world);
    }

    /** 26.3's client tracking range: 10 chunks. */
    public static void register(Object mod) {
        EntityRegistry.registerModEntity(EntityGlowSquid.class, "glow_squid", 55, mod, 160, 3, true);
    }

    @Override
    protected void entityInit() {
        super.entityInit();
        this.dataWatcher.addObject(DATA_DARK_TICKS, 0);
    }

    public int getDarkTicksRemaining() {
        return this.dataWatcher.getWatchableObjectInt(DATA_DARK_TICKS);
    }

    private void setDarkTicks(int ticks) {
        this.dataWatcher.updateObject(DATA_DARK_TICKS, ticks);
    }

    /** aiStep: the dark ticks run out (on both sides, as 26.3's), a glow particle about it every tick (client). */
    @Override
    public void onLivingUpdate() {
        super.onLivingUpdate();
        int dark = getDarkTicksRemaining();
        if (dark > 0) {
            setDarkTicks(dark - 1);
        }
        if (this.worldObj.isRemote) {
            // getRandomX(0.6), getRandomY(), getRandomZ(0.6)
            FutureOld.proxy.glowSquidGlow(
                this.worldObj,
                this.posX + (2.0D * this.rand.nextDouble() - 1.0D) * this.width * 0.6D,
                this.boundingBox.minY + this.height * this.rand.nextDouble(),
                this.posZ + (2.0D * this.rand.nextDouble() - 1.0D) * this.width * 0.6D);
        }
    }

    /** hurtServer: hurt, it goes dark for 100 ticks. */
    @Override
    public boolean attackEntityFrom(DamageSource source, float amount) {
        boolean hurt = super.attackEntityFrom(source, amount);
        if (hurt && !this.worldObj.isRemote) {
            setDarkTicks(100);
        }
        return hurt;
    }

    /** Render brightness from the dark ticks, or the place's light if brighter. */
    @Override
    @SideOnly(Side.CLIENT)
    public int getBrightnessForRender(float partial) {
        int light = super.getBrightnessForRender(partial);
        float t = Math.max(0.0F, Math.min(1.0F, 1.0F - getDarkTicksRemaining() / 10.0F));
        int glow = (int) (t * 15.0F);
        int block = light >> 4 & 15;
        block = glow == 15 ? 15 : Math.max(glow, block);
        return light & 0xFFFF0000 | block << 4;
    }

    @Override
    public void writeEntityToNBT(NBTTagCompound tag) {
        super.writeEntityToNBT(tag);
        tag.setInteger("DarkTicksRemaining", getDarkTicksRemaining());
    }

    @Override
    public void readEntityFromNBT(NBTTagCompound tag) {
        super.readEntityFromNBT(tag);
        setDarkTicks(tag.getInteger("DarkTicksRemaining"));
    }
}
