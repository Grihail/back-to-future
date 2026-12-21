package com.futureold.entity;

import net.minecraft.entity.SharedMonsterAttributes;
import net.minecraft.entity.player.EntityPlayerMP;
import net.minecraft.potion.Potion;
import net.minecraft.potion.PotionEffect;
import net.minecraft.util.MathHelper;
import net.minecraft.world.World;

import com.futureold.FutureOld;
import com.futureold.network.SignNet;

import cpw.mods.fml.common.registry.EntityRegistry;

/** Elder guardian: bigger, never despawns, curses nearby players with mining fatigue every minute. */
public class EntityElderGuardian extends EntityGuardian {

    public static final float ELDER_SIZE_SCALE = 1.9975F / 0.85F;
    private static final int EFFECT_INTERVAL = 1200;
    private static final int EFFECT_RADIUS = 50;
    private static final int EFFECT_DURATION = 6000;
    private static final int EFFECT_AMPLIFIER = 2;
    private static final int EFFECT_DISPLAY_LIMIT = 1200;

    public EntityElderGuardian(World world) {
        super(world);
        setSize(1.9975F, 1.9975F);
        func_110163_bv();
        if (this.randomStrollGoal != null) {
            this.randomStrollGoal.setInterval(400);
        }
    }

    /** 26.3's client tracking range: 10 chunks. */
    public static void register(Object mod) {
        EntityRegistry.registerModEntity(EntityElderGuardian.class, "elder_guardian", 40, mod, 160, 3, true);
    }

    /** createAttributes: a guardian's, speed 0.3, attack 8, health 80. */
    @Override
    protected void applyEntityAttributes() {
        super.applyEntityAttributes();
        getEntityAttribute(SharedMonsterAttributes.movementSpeed).setBaseValue(0.3F);
        getEntityAttribute(SharedMonsterAttributes.attackDamage).setBaseValue(8.0D);
        getEntityAttribute(SharedMonsterAttributes.maxHealth).setBaseValue(80.0D);
    }

    @Override
    public float getEyeHeight() {
        return 0.99875F;
    }

    @Override
    public int getAttackDuration() {
        return 60;
    }

    @Override
    protected String sound(String name) {
        return FutureOld.MOD_ID + ":entity.elder_guardian." + name;
    }

    /** customServerAiStep: the curse once in 1200 ticks; a home where it is if it has none. */
    @Override
    protected void customServerAiStep() {
        super.customServerAiStep();
        if ((this.ticksExisted + getEntityId()) % EFFECT_INTERVAL == 0) {
            // MobEffectUtil.addEffectToPlayersAround
            for (Object o : this.worldObj.playerEntities) {
                if (!(o instanceof EntityPlayerMP)) {
                    continue;
                }
                EntityPlayerMP player = (EntityPlayerMP) o;
                PotionEffect has = player.getActivePotionEffect(Potion.digSlowdown);
                net.minecraft.world.WorldSettings.GameType mode = player.theItemInWorldManager.getGameType();
                // GameType.isSurvivalOrAdventure() is client-only
                if ((mode == net.minecraft.world.WorldSettings.GameType.SURVIVAL
                    || mode == net.minecraft.world.WorldSettings.GameType.ADVENTURE) && !com.futureold.spectator.Spectators.is(player)
                    && !isOnSameTeam(player)
                    && getDistanceSq(player.posX, player.posY, player.posZ) < EFFECT_RADIUS * EFFECT_RADIUS
                    && (has == null || has.getAmplifier() < EFFECT_AMPLIFIER
                        || has.getDuration() <= EFFECT_DISPLAY_LIMIT - 1)) {
                    player.addPotionEffect(new PotionEffect(Potion.digSlowdown.id, EFFECT_DURATION, EFFECT_AMPLIFIER));
                    SignNet.sendElderCurse(player, true);
                }
            }
        }
        if (!hasHome()) {
            setHomeArea(
                MathHelper.floor_double(this.posX),
                MathHelper.floor_double(this.posY),
                MathHelper.floor_double(this.posZ),
                16);
        }
    }

    /** loot_table/entities/elder_guardian. */
    @Override
    protected void dropFewItems(boolean recentlyHit, int looting) {
        dropLoot(recentlyHit, looting, 3);
        if (recentlyHit) {
            drop(Data.get().wet_sponge, 1);
        }
        if (this.rand.nextInt(5) == 0) {
            drop(Data.get().tide_armor_trim_smithing_template, 1);
        }
    }
}
