package com.futureold.entity;

import java.io.InputStream;
import java.io.InputStreamReader;
import java.util.Collections;
import java.util.List;

import net.minecraft.entity.SharedMonsterAttributes;
import net.minecraft.entity.player.EntityPlayer;
import net.minecraft.entity.projectile.EntityArrow;
import net.minecraft.init.Items;
import net.minecraft.item.ItemStack;
import net.minecraft.nbt.NBTTagCompound;
import net.minecraft.potion.Potion;
import net.minecraft.potion.PotionEffect;
import net.minecraft.world.World;

import com.futureold.FutureOld;
import com.futureold.content.Refs;
import com.futureold.block.Vibrations;
import com.google.gson.Gson;
import com.google.gson.reflect.TypeToken;

import cpw.mods.fml.common.registry.EntityRegistry;

/** Bogged: a swamp skeleton with poison arrows, can be sheared for mushrooms. */
public class EntityBogged extends EntityModSkeleton {

    private static final int DATA_SHEARED = 17;
    /** 1.7.10's damage of the splash potion of poison (the tipped arrow's potion, as the lingering potion's). */
    private static final int POISON_SPLASH = 16388;

    /** bogged_shear.json: the shearing's entries (a game reference and its weight). */
    private static final class Drop {

        String item;
        int weight;
    }

    private static List<Drop> shearDrops;

    public EntityBogged(World world) {
        super(world);
    }

    /** 26.3's client tracking range: 8 chunks. */
    public static void register(Object mod) {
        EntityRegistry.registerModEntity(EntityBogged.class, "bogged", 48, mod, 128, 3, true);
    }

    @Override
    protected void entityInit() {
        super.entityInit();
        this.dataWatcher.addObject(DATA_SHEARED, (byte) 0);
    }

    /** createAttributes: AbstractSkeleton's, health 16. */
    @Override
    protected void applyEntityAttributes() {
        super.applyEntityAttributes();
        getEntityAttribute(SharedMonsterAttributes.maxHealth).setBaseValue(16.0D);
    }

    @Override
    protected boolean burnsInDaylight() {
        return true;
    }

    /** checkMonsterSpawnRules: no sky needed. */
    @Override
    protected boolean needsSkyToSpawn() {
        return false;
    }

    @Override
    protected int getHardAttackInterval() {
        return 50;
    }

    @Override
    protected int getAttackInterval() {
        return 70;
    }

    /** getArrow: poison for 100 ticks. */
    @Override
    protected void modifyArrow(EntityArrow arrow) {
        Arrows.addEffect(arrow, new PotionEffect(Potion.poison.id, 100));
    }

    // ------------------------------------------------------------------ shearing

    public boolean isSheared() {
        return this.dataWatcher.getWatchableObjectByte(DATA_SHEARED) != 0;
    }

    public void setSheared(boolean sheared) {
        this.dataWatcher.updateObject(DATA_SHEARED, (byte) (sheared ? 1 : 0));
    }

    public boolean readyForShearing() {
        return !isSheared();
    }

    /** mobInteract: shears on one ready shear it (the server), a vibration and a use. */
    @Override
    protected boolean interact(EntityPlayer player) {
        ItemStack held = player.getCurrentEquippedItem();
        if (held != null && held.getItem() == Items.shears && readyForShearing()) {
            if (!this.worldObj.isRemote) {
                shear();
                Vibrations.emit(this.worldObj, this.posX, this.posY, this.posZ, 6, player);
                held.damageItem(1, player);
            }
            return true;
        }
        return super.interact(player);
    }

    /** shear: its sound, its mushrooms at its height, sheared. */
    public void shear() {
        this.worldObj.playSoundAtEntity(this, FutureOld.MOD_ID + ":entity.bogged.shear", 1.0F, 1.0F);
        List<Drop> drops = shearDrops();
        int total = 0;
        for (Drop d : drops) {
            total += d.weight;
        }
        for (int roll = 0; roll < 2 && total > 0; roll++) {
            int pick = this.rand.nextInt(total);
            for (Drop d : drops) {
                pick -= d.weight;
                if (pick < 0) {
                    ItemStack s = Refs.stack(d.item, 1);
                    if (s != null) {
                        entityDropItem(s, this.height);
                    }
                    break;
                }
            }
        }
        setSheared(true);
    }

    private static List<Drop> shearDrops() {
        if (shearDrops == null) {
            try (InputStream in = EntityBogged.class.getResourceAsStream("/assets/futureold/bogged_shear.json")) {
                shearDrops = new Gson()
                    .fromJson(new InputStreamReader(in, "UTF-8"), new TypeToken<List<Drop>>() {}.getType());
            } catch (Exception e) {
                FutureOld.LOGGER.error("bogged_shear.json", e);
                shearDrops = Collections.emptyList();
            }
        }
        return shearDrops;
    }

    /** loot_table/entities/bogged: with an arrow of poison. */
    @Override
    protected void dropFewItems(boolean recentlyHit, int looting) {
        dropSkeletonLoot(recentlyHit, looting, POISON_SPLASH);
    }

    @Override
    public void writeEntityToNBT(NBTTagCompound tag) {
        super.writeEntityToNBT(tag);
        tag.setBoolean("sheared", isSheared());
    }

    @Override
    public void readEntityFromNBT(NBTTagCompound tag) {
        super.readEntityFromNBT(tag);
        setSheared(tag.getBoolean("sheared"));
    }

    // ------------------------------------------------------------------ sounds

    @Override
    protected String getLivingSound() {
        return FutureOld.MOD_ID + ":entity.bogged.ambient";
    }

    @Override
    protected String getHurtSound() {
        return FutureOld.MOD_ID + ":entity.bogged.hurt";
    }

    @Override
    protected String getDeathSound() {
        return FutureOld.MOD_ID + ":entity.bogged.death";
    }

    @Override
    protected String getStepSound() {
        return FutureOld.MOD_ID + ":entity.bogged.step";
    }
}
