package com.futureold.entity;

import net.minecraft.entity.EntityLivingBase;
import net.minecraft.entity.player.EntityPlayer;
import net.minecraft.entity.player.EntityPlayerMP;
import net.minecraft.nbt.NBTTagCompound;
import net.minecraft.potion.Potion;
import net.minecraft.potion.PotionEffect;
import net.minecraft.util.MathHelper;
import net.minecraft.world.EnumDifficulty;
import net.minecraft.world.World;

import com.futureold.FixedIds;
import com.futureold.FutureOld;

import cpw.mods.fml.common.eventhandler.SubscribeEvent;
import cpw.mods.fml.common.gameevent.TickEvent;
import cpw.mods.fml.relauncher.Side;
import cpw.mods.fml.relauncher.SideOnly;

/**
 * 26.3's bad omen, raid omen and trial omen (MobEffects.BAD_OMEN, RAID_OMEN, TRIAL_OMEN: neutral, colors 0x0B6138,
 * 0xDE4058 and 0x16A6A6, each with its sound when added - event.mob_effect.*), which 1.7.10 lacks; a trial spawner
 * turns bad omen into trial omen (block/TrialSpawner); the ominous bottle gives bad omen (item/
 * ItemOminousBottle). BadOmenMobEffect: a player (not in peaceful) with it in a village (entity/Raids.isVillage) where
 * no raid is, or one below level 5, has it turned into 30 s of raid omen of its level, the place kept
 * ("raid_omen_position" in the player's data). RaidOmenMobEffect: at its last tick it starts (or extends) the raid
 * there (entity/Raids.createOrExtendRaid) and forgets the place.
 * <p>
 * Their ids (FixedIds) are the first free ones after the glowing's; their icons 26.3's sprites. 1.7.10 has no effects without
 * particles (26.3's bottle hides bad omen's) nor raid and trial omens' own sprites: all show the effect's colored
 * swirls.
 */
public final class Omens {

    private static final String RAID_OMEN_POSITION = "raid_omen_position";

    public static Potion BAD_OMEN;
    public static Potion RAID_OMEN;
    /** 26.3's trial omen (MobEffects.TRIAL_OMEN: neutral, 0x16A6A6): a trial spawner in its sight turns ominous. */
    public static Potion TRIAL_OMEN;

    private Omens() {}

    /** One of the two effects, its icon 26.3's sprite. */
    private static class Effect extends Potion {

        private final String name;

        Effect(int id, int color, String name) {
            super(id, false, color);
            this.name = name;
            setPotionName("potion." + FutureOld.MOD_ID + "." + name);
        }

        @Override
        public boolean hasStatusIcon() {
            return false;
        }

        @Override
        @SideOnly(Side.CLIENT)
        public void renderInventoryEffect(int x, int y, PotionEffect effect, net.minecraft.client.Minecraft mc) {
            mc.getTextureManager()
                .bindTexture(
                    new net.minecraft.util.ResourceLocation(
                        FutureOld.MOD_ID,
                        "textures/mob_effect/" + this.name + ".png"));
            org.lwjgl.opengl.GL11.glColor4f(1.0F, 1.0F, 1.0F, 1.0F);
            net.minecraft.client.gui.Gui.func_146110_a(x + 6, y + 7, 0.0F, 0.0F, 18, 18, 18.0F, 18.0F);
        }
    }

    /** RaidOmenMobEffect: its tick is the last one (shouldApplyEffectTickThisTick: 1 left). */
    private static final class RaidOmen extends Effect {

        RaidOmen(int id) {
            super(id, 14565464, "raid_omen");
        }

        @Override
        public boolean isReady(int duration, int amplifier) {
            return duration == 1;
        }

        /** applyEffectTick: the raid at the kept place started or extended, the place forgotten. */
        @Override
        public void performEffect(EntityLivingBase e, int amplifier) {
            if (e instanceof EntityPlayerMP && e.getEntityData()
                .hasKey(RAID_OMEN_POSITION)) {
                int[] pos = e.getEntityData()
                    .getIntArray(RAID_OMEN_POSITION);
                if (pos.length == 3 && !e.worldObj.isRemote) {
                    Raids.get(e.worldObj)
                        .createOrExtendRaid((EntityPlayerMP) e, pos[0], pos[1], pos[2]);
                }
                e.getEntityData()
                    .removeTag(RAID_OMEN_POSITION);
            }
        }
    }

    /** Registers the effects (pre-init, after the glowing). */
    public static void register() {
        int id = FixedIds.potion("bad_omen");
        if (id >= 0) {
            BAD_OMEN = FixedIds.made("bad_omen", new Effect(id, 745784, "bad_omen"));
        }
        id = FixedIds.potion("raid_omen");
        if (id >= 0) {
            RAID_OMEN = FixedIds.made("raid_omen", new RaidOmen(id));
        }
        id = FixedIds.potion("trial_omen");
        if (id >= 0) {
            TRIAL_OMEN = FixedIds.made("trial_omen", new Effect(id, 1484454, "trial_omen"));
        }
    }

    /** OminousBottleAmplifier.onConsume: bad omen of this level for 100 minutes. */
    public static void giveBadOmen(EntityLivingBase e, int amplifier) {
        if (BAD_OMEN != null) {
            e.addPotionEffect(new PotionEffect(BAD_OMEN.id, 120000, amplifier));
        }
    }

    /** MobEffect.onEffectAdded: the effect's sound (withSoundOnAdded) where it was added (server). */
    public static void onAdded(EntityLivingBase e, PotionEffect effect) {
        if (e.worldObj.isRemote) {
            return;
        }
        String sound = BAD_OMEN != null && effect.getPotionID() == BAD_OMEN.id ? "bad_omen"
            : RAID_OMEN != null && effect.getPotionID() == RAID_OMEN.id ? "raid_omen"
                : TRIAL_OMEN != null && effect.getPotionID() == TRIAL_OMEN.id ? "trial_omen"
                    // 26.4's freezing (withSoundOnAdded: APPLY_EFFECT_FREEZING)
                    : PotionEffects26.FREEZING != null && effect.getPotionID() == PotionEffects26.FREEZING.id
                        ? "freezing"
                        : null;
        if (sound != null) {
            e.worldObj
                .playSoundEffect(e.posX, e.posY, e.posZ, FutureOld.MOD_ID + ":event.mob_effect." + sound, 1.0F, 1.0F);
        }
    }

    /** ServerLevel.isVillage (entity/Raids). */
    public static boolean isVillage(World world, int x, int y, int z) {
        return Raids.isVillage(world, x, y, z);
    }

    /**
     * BadOmenMobEffect.applyEffectTick each tick of a player's (after its effects' ticks: the effects are not changed
     * while 1.7.10 goes over them): in a village, not in peaceful, bad omen becomes raid omen.
     */
    public static final class Ticks {

        @SubscribeEvent
        public void onTick(TickEvent.PlayerTickEvent event) {
            if (event.phase != TickEvent.Phase.END || BAD_OMEN == null || RAID_OMEN == null) {
                return;
            }
            EntityPlayer p = event.player;
            if (!(p instanceof EntityPlayerMP) || p.worldObj.difficultySetting == EnumDifficulty.PEACEFUL
                || com.futureold.spectator.Spectators.is(p)) {
                return;
            }
            PotionEffect bad = p.getActivePotionEffect(BAD_OMEN);
            if (bad == null) {
                return;
            }
            int x = MathHelper.floor_double(p.posX);
            int y = MathHelper.floor_double(p.posY);
            int z = MathHelper.floor_double(p.posZ);
            if (!isVillage(p.worldObj, x, y, z)) {
                return;
            }
            Raid raid = Raids.getRaidAt(p.worldObj, x, y, z);
            if (raid != null && raid.getRaidOmenLevel() >= raid.getMaxRaidOmenLevel()) {
                return;
            }
            // raid omen, the place kept, bad omen gone
            int amplifier = bad.getAmplifier();
            p.removePotionEffect(BAD_OMEN.id);
            p.addPotionEffect(new PotionEffect(RAID_OMEN.id, 600, amplifier));
            NBTTagCompound data = p.getEntityData();
            data.setIntArray(RAID_OMEN_POSITION, new int[] { x, y, z });
        }
    }
}
