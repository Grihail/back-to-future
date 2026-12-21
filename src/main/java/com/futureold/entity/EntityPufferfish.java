package com.futureold.entity;

import java.util.List;

import net.minecraft.entity.EntityLiving;
import net.minecraft.entity.EntityLivingBase;
import net.minecraft.entity.passive.EntitySquid;
import net.minecraft.entity.player.EntityPlayer;
import net.minecraft.entity.player.EntityPlayerMP;
import net.minecraft.init.Items;
import net.minecraft.item.ItemStack;
import net.minecraft.nbt.NBTTagCompound;
import net.minecraft.network.play.server.S29PacketSoundEffect;
import net.minecraft.potion.Potion;
import net.minecraft.potion.PotionEffect;
import net.minecraft.util.DamageSource;
import net.minecraft.world.World;

import com.futureold.FutureOld;
import com.futureold.entity.ai.Goal;

import cpw.mods.fml.common.registry.EntityRegistry;

/** The pufferfish: puffs up when something scary comes near and stings with poison. */
public class EntityPufferfish extends EntityModFish {

    private static final int DATA_PUFF_STATE = 17;
    private static final float[] SCALES = { 0.5F, 0.7F, 1.0F };

    private int inflateCounter;
    private int deflateTimer;

    public EntityPufferfish(World world) {
        super(world);
        refreshDimensions();
    }

    public static void register(Object mod) {
        EntityRegistry.registerModEntity(EntityPufferfish.class, "pufferfish", 19, mod, 64, 3, true);
    }

    @Override
    protected void registerGoals() {
        super.registerGoals();
        this.ai.goalSelector.addGoal(1, new PuffGoal());
    }

    @Override
    protected void entityInit() {
        super.entityInit();
        this.dataWatcher.addObject(DATA_PUFF_STATE, 0);
    }

    public int getPuffState() {
        return Math.max(0, Math.min(2, this.dataWatcher.getWatchableObjectInt(DATA_PUFF_STATE)));
    }

    private void setPuffState(int state) {
        this.dataWatcher.updateObject(DATA_PUFF_STATE, state);
        refreshDimensions();
    }

    private void refreshDimensions() {
        float s = SCALES[getPuffState()];
        if (this.width != 0.7F * s) {
            setSize(0.7F * s, 0.7F * s);
        }
    }

    @Override
    public float getEyeHeight() {
        return 0.455F * SCALES[getPuffState()];
    }

    /** TARGETING_CONDITIONS: alive, not a creative player, not of not_scary_for_pufferfish. */
    private static boolean scary(EntityLivingBase e) {
        if (!e.isEntityAlive() || e instanceof EntityPlayer && ((EntityPlayer) e).capabilities.isCreativeMode) {
            return false;
        }
        return !(e instanceof EntityModFish || e instanceof EntitySquid || e instanceof EntityTadpole
            || e instanceof EntityDolphin || e instanceof EntityModNautilus || e instanceof EntityGuardian
            || e instanceof EntityTurtle || e instanceof EntitySulfurCube);
    }

    @SuppressWarnings("unchecked")
    private List<EntityLivingBase> around(Class<? extends EntityLivingBase> type, double inflate) {
        return (List<EntityLivingBase>) this.worldObj
            .getEntitiesWithinAABB(type, this.boundingBox.expand(inflate, inflate, inflate));
    }

    /** tick: puffing up and going down (with the blow sounds), on the server. */
    @Override
    public void onUpdate() {
        if (!this.worldObj.isRemote && isEntityAlive()) {
            if (this.inflateCounter > 0) {
                if (getPuffState() == 0) {
                    playSound(FutureOld.MOD_ID + ":entity.puffer_fish.blow_up", getSoundVolume(), getSoundPitch());
                    setPuffState(1);
                } else if (this.inflateCounter > 40 && getPuffState() == 1) {
                    playSound(FutureOld.MOD_ID + ":entity.puffer_fish.blow_up", getSoundVolume(), getSoundPitch());
                    setPuffState(2);
                }
                this.inflateCounter++;
            } else if (getPuffState() != 0) {
                if (this.deflateTimer > 60 && getPuffState() == 2) {
                    playSound(FutureOld.MOD_ID + ":entity.puffer_fish.blow_out", getSoundVolume(), getSoundPitch());
                    setPuffState(1);
                } else if (this.deflateTimer > 100 && getPuffState() == 1) {
                    playSound(FutureOld.MOD_ID + ":entity.puffer_fish.blow_out", getSoundVolume(), getSoundPitch());
                    setPuffState(0);
                }
                this.deflateTimer++;
            }
        }
        refreshDimensions();
        super.onUpdate();
    }

    /** aiStep: puffed, it stings the mobs it touches. */
    @Override
    public void onLivingUpdate() {
        super.onLivingUpdate();
        if (!this.worldObj.isRemote && isEntityAlive() && getPuffState() > 0) {
            for (EntityLivingBase e : around(EntityLiving.class, 0.3D)) {
                if (e != this && scary(e)) {
                    int puff = getPuffState();
                    if (e.attackEntityFrom(DamageSource.causeMobDamage(this), 1 + puff)) {
                        e.addPotionEffect(new PotionEffect(Potion.poison.id, 60 * puff, 0));
                        playSound(FutureOld.MOD_ID + ":entity.puffer_fish.sting", 1.0F, 1.0F);
                    }
                }
            }
        }
    }

    /** playerTouch: puffed, it stings the player (whose client alone hears it: PUFFER_FISH_STING). */
    @Override
    public void onCollideWithPlayer(EntityPlayer player) {
        int puff = getPuffState();
        if (player instanceof EntityPlayerMP && puff > 0
            && player.attackEntityFrom(DamageSource.causeMobDamage(this), 1 + puff)) {
            ((EntityPlayerMP) player).playerNetServerHandler.sendPacket(
                new S29PacketSoundEffect(
                    FutureOld.MOD_ID + ":entity.puffer_fish.sting",
                    player.posX,
                    player.posY,
                    player.posZ,
                    1.0F,
                    1.0F));
            player.addPotionEffect(new PotionEffect(Potion.poison.id, 60 * puff, 0));
        }
    }

    @Override
    protected String flopSound() {
        return FutureOld.MOD_ID + ":entity.puffer_fish.flop";
    }

    @Override
    protected String getHurtSound() {
        return FutureOld.MOD_ID + ":entity.puffer_fish.hurt";
    }

    @Override
    protected String getDeathSound() {
        return FutureOld.MOD_ID + ":entity.puffer_fish.death";
    }

    @Override
    protected String bucket() {
        return "pufferfish_bucket";
    }

    /** Its loot table: one pufferfish, never cooked. */
    @Override
    protected void dropFish(boolean burning) {
        entityDropItem(new ItemStack(Items.fish, 1, 3), 0.0F);
    }

    @Override
    public void writeEntityToNBT(NBTTagCompound tag) {
        super.writeEntityToNBT(tag);
        tag.setInteger("PuffState", getPuffState());
    }

    @Override
    public void readEntityFromNBT(NBTTagCompound tag) {
        super.readEntityFromNBT(tag);
        setPuffState(Math.min(tag.getInteger("PuffState"), 2));
    }

    /** PufferfishPuffGoal: something scary within 2 starts it puffing; when there is none it stops. */
    private final class PuffGoal extends Goal {

        @Override
        public boolean canUse() {
            for (EntityLivingBase e : around(EntityLivingBase.class, 2.0D)) {
                if (e != EntityPufferfish.this && scary(e)) {
                    return true;
                }
            }
            return false;
        }

        @Override
        public void start() {
            EntityPufferfish.this.inflateCounter = 1;
            EntityPufferfish.this.deflateTimer = 0;
        }

        @Override
        public void stop() {
            EntityPufferfish.this.inflateCounter = 0;
        }
    }
}
