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

/**
 * 26.3's ElderGuardian: a guardian 2.35 times as big (1.9975 by 1.9975, eyes at the middle), health 80, speed 0.3,
 * attack 8, its beam 3 s (60 ticks) and 2 more by magic; it never despawns, strolls 5 times as seldom (one in 400),
 * keeps after its target close by too, and makes its home where it first thinks (16 about). Once a minute (by its
 * age and id) the players in survival or adventure within 50 that are not of its team and have no mining fatigue
 * III with more than a minute left get it for 5 minutes and see its ghost (with its curse's sound; the game event
 * GUARDIAN_ELDER_EFFECT, here a packet of the mod's). It cannot be pushed onto boats (cannot_be_pushed_onto_boats).
 * <p>
 * Drops (loot_table/entities/elder_guardian): a guardian's, with the cod weighing 3; killed by a player a wet sponge;
 * one in 5 a tide armor trim smithing template.
 * <p>
 * 1.7.10's ways: there are no ocean monuments (26.3 puts three in each), so it comes from its egg only. Mining
 * fatigue's strength is 26.3's ({@link MiningFatigue}), its slower attacks are not (1.7.10 has no attack speed).
 */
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
