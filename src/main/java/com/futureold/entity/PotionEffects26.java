package com.futureold.entity;

import java.util.HashSet;
import java.util.List;
import java.util.Random;
import java.util.Set;

import net.minecraft.entity.EntityLivingBase;
import net.minecraft.entity.monster.EntityMagmaCube;
import net.minecraft.entity.monster.EntitySilverfish;
import net.minecraft.entity.monster.EntitySlime;
import net.minecraft.entity.player.EntityPlayer;
import net.minecraft.init.Blocks;
import net.minecraft.nbt.NBTTagCompound;
import net.minecraft.potion.Potion;
import net.minecraft.potion.PotionEffect;
import net.minecraft.util.MathHelper;
import net.minecraft.util.Vec3;
import net.minecraft.world.World;
import net.minecraftforge.common.util.ForgeDirection;
import net.minecraftforge.event.entity.living.LivingHurtEvent;

import com.futureold.FixedIds;
import com.futureold.FutureOld;

import cpw.mods.fml.common.eventhandler.EventPriority;
import cpw.mods.fml.common.eventhandler.SubscribeEvent;
import cpw.mods.fml.relauncher.Side;
import cpw.mods.fml.relauncher.SideOnly;

/**
 * 26.3's effects of the potions 1.7.10 lacks (MobEffects; item/ModPotions makes the potions), each with the first free (FixedIds)
 * id from 26 and its 26.3 sprite:
 * <ul>
 * <li>slow falling (beneficial, 15978425): falling (the vertical speed not above 0), the travel's gravity is at most
 * 0.01 (LivingEntity.getEffectiveGravity: {@link #gravity}, with levitation's hook — MixinEntityLivingBase and the
 * bee's and frog's own travel), and the fall distance is kept at 0 (LivingEntity.aiStep); a mob's is sent to the
 * clients that see it, which move it too (as levitation's);</li>
 * <li>wind charged (harmful, 12438015): killed, the mob bursts as a breeze's wind charge of 3 to 5 at half its height
 * (WindChargedMobEffect: WindCharges.burstOfMob);</li>
 * <li>weaving (harmful, 7891290): killed (a player, or a mob when mobs may grief), 2 to 3 cobwebs where 15 tries in
 * the cube of 1 about it find a replaceable block on a sturdy top (WeavingMobEffect, with ANIMATION_SPAWN_COBWEB:
 * client/EffectParticles);</li>
 * <li>oozing (harmful, 10092451): killed, 2 slimes of size 2 half a block over it, fewer if with the slimes within 2
 * there would be over 24 (1.7.10 has no maxEntityCramming: 26.3's default) (OozingMobEffect);</li>
 * <li>infested (harmful, 9214860): hurt, one in 10 it lets out 1 to 2 silverfish at half its height, thrown its way
 * of looking (InfestedMobEffect).</li>
 * <li>luck (beneficial, 5882118) and bad luck (harmful, 12624973): the luck attribute 1 up or down a level, which only
 * fishing's loot asks ({@link #luck}); the potion of luck has no brewing (as in 26.3).</li>
 * <li>freezing (harmful, 10415854; 26.4's FreezingMobEffect): each tick the mob freezes a tick more, as in powder
 * snow, and frozen it takes 1.5 a hurt (entity/Freezing, block/BlockPowderSnow); its particle is 26.4's freezing
 * (client/FreezingParticle), not a swirl: a mob's is sent to the clients that see it.</li>
 * </ul>
 * 26.3 runs onMobRemoved when the killed mob is removed: in 1.7.10 that is the end of its dying (onDeathUpdate's
 * setDead, MixinEntityLivingBase). 26.3's particles of each effect (INFESTED, ITEM_SLIME, ITEM_COBWEB, SMALL_GUST) are
 * 1.7.10's swirls of the effect's color: 1.7.10's clients know only the mixed color of a mob's effects.
 */
public final class PotionEffects26 extends Potion {

    public static Potion SLOW_FALLING;
    public static Potion WIND_CHARGED;
    public static Potion WEAVING;
    public static Potion OOZING;
    public static Potion INFESTED;
    public static Potion LUCK;
    public static Potion UNLUCK;
    public static Potion FREEZING;

    /** OozingMobEffect: maxEntityCramming's default. */
    private static final int MAX_ENTITY_CRAMMING = 24;
    /** LevelEvent.ANIMATION_SPAWN_COBWEB. */
    public static final int ANIMATION_SPAWN_COBWEB = 3018;

    private final String sprite;

    private PotionEffects26(int id, boolean bad, int color, String name) {
        super(id, bad, color);
        this.sprite = name;
        setPotionName("potion." + FutureOld.MOD_ID + "." + name);
    }

    private static Potion make(boolean bad, int color, String name) {
        int id = FixedIds.potion(name);
        return id < 0 ? null : FixedIds.made(name, new PotionEffects26(id, bad, color, name));
    }

    /** Registers the effects (pre-init: before what is saved in a world is read). */
    public static void register() {
        SLOW_FALLING = make(false, 15978425, "slow_falling");
        WIND_CHARGED = make(true, 12438015, "wind_charged");
        WEAVING = make(true, 7891290, "weaving");
        OOZING = make(true, 10092451, "oozing");
        INFESTED = make(true, 9214860, "infested");
        // after the others: ids are saved with the effects
        LUCK = make(false, 5882118, "luck");
        UNLUCK = make(true, 12624973, "unluck");
        FREEZING = make(true, 10415854, "freezing");
    }

    /** One of these by 26.3's name (or the mod's other effects'), or null. */
    public static Potion byName(String name) {
        switch (name) {
            case "slow_falling":
                return SLOW_FALLING;
            case "wind_charged":
                return WIND_CHARGED;
            case "weaving":
                return WEAVING;
            case "oozing":
                return OOZING;
            case "infested":
                return INFESTED;
            case "luck":
                return LUCK;
            case "unluck":
                return UNLUCK;
            case "freezing":
                return FREEZING;
            case "levitation":
                return Levitation.LEVITATION;
            case "hero_of_the_village":
                return HeroOfTheVillage.HERO;
            default:
                return null;
        }
    }

    /**
     * Player.getLuck: Attributes.LUCK, 1 a level of luck and -1 a level of bad luck (MobEffects' modifiers). Only
     * fishing asks it (the one loot table of 26.3 with quality: MixinEntityFishHook).
     */
    public static int luck(net.minecraft.entity.EntityLivingBase e) {
        int luck = 0;
        if (LUCK != null && e.isPotionActive(LUCK)) {
            luck += e.getActivePotionEffect(LUCK)
                .getAmplifier() + 1;
        }
        if (UNLUCK != null && e.isPotionActive(UNLUCK)) {
            luck -= e.getActivePotionEffect(UNLUCK)
                .getAmplifier() + 1;
        }
        return luck;
    }

    /** A potion's name without long_ or strong_ (26.3's names of potions are by their base: Potion.name). */
    public static String basePotion(String potion) {
        if (potion.startsWith("long_")) {
            return potion.substring(5);
        }
        if (potion.startsWith("strong_")) {
            return potion.substring(7);
        }
        return potion;
    }

    private static boolean has(EntityLivingBase e, Potion p) {
        return p != null && e.isPotionActive(p);
    }

    public static boolean slowFalling(EntityLivingBase e) {
        return has(e, SLOW_FALLING);
    }

    /** LivingEntity.getEffectiveGravity: falling under slow falling, at most 0.01. */
    public static double gravity(EntityLivingBase e, double gravity) {
        return e.motionY <= 0.0D && slowFalling(e) ? Math.min(gravity, 0.01D) : gravity;
    }

    /**
     * Whether an effect is one a mob's clients must know (sent by Levitation.sync): one they move it by (levitation's,
     * slow falling's), or freezing, by which they freeze it and show its particles (entity/Freezing).
     */
    public static boolean moves(int id) {
        return SLOW_FALLING != null && id == SLOW_FALLING.id || FREEZING != null && id == FREEZING.id;
    }

    // ------------------------------------------------------------------ killed

    /** triggerOnDeathMobEffects(KILLED) on the server: the effects' onMobRemoved. */
    public static void onKilled(EntityLivingBase mob) {
        World world = mob.worldObj;
        if (world.isRemote) {
            return;
        }
        Random random = mob.getRNG();
        if (has(mob, WIND_CHARGED)) {
            float strength = 3.0F + random.nextFloat() * 2.0F;
            WindCharges.burstOfMob(mob, mob.posX, mob.boundingBox.minY + mob.height / 2.0F, mob.posZ, strength);
        }
        if (has(mob, WEAVING) && (mob instanceof EntityPlayer || world.getGameRules()
            .getGameRuleBooleanValue("mobGriefing"))) {
            spawnCobwebsRandomlyAround(
                world,
                random,
                MathHelper.floor_double(mob.posX),
                MathHelper.floor_double(mob.posY),
                MathHelper.floor_double(mob.posZ));
        }
        if (has(mob, OOZING)) {
            int requested = 2;
            int count = Math.min(Math.max(0, MAX_ENTITY_CRAMMING - nearbySlimes(mob, MAX_ENTITY_CRAMMING)), requested);
            for (int i = 0; i < count; i++) {
                spawnSlimeOffspring(world, mob.posX, mob.boundingBox.minY + 0.5D, mob.posZ);
            }
        }
    }

    /** WeavingMobEffect.spawnCobwebsRandomlyAround: BlockPos.randomInCube(random, 15, pos, 1). */
    private static void spawnCobwebsRandomlyAround(World world, Random random, int x, int y, int z) {
        Set<Long> chosen = new HashSet<>();
        List<int[]> places = new java.util.ArrayList<>();
        int max = 2 + random.nextInt(2);
        for (int i = 0; i < 15; i++) {
            int bx = x + random.nextInt(3) - 1;
            int by = y + random.nextInt(3) - 1;
            int bz = z + random.nextInt(3) - 1;
            long key = ((long) bx & 0x3FFFFFF) << 38 | ((long) by & 0xFFF) << 26 | (long) bz & 0x3FFFFFF;
            if (!chosen.contains(key) && world.getBlock(bx, by, bz)
                .isReplaceable(world, bx, by, bz) && world.isSideSolid(bx, by - 1, bz, ForgeDirection.UP)) {
                chosen.add(key);
                places.add(new int[] { bx, by, bz });
                if (places.size() >= max) {
                    break;
                }
            }
        }
        for (int[] p : places) {
            world.setBlock(p[0], p[1], p[2], Blocks.web);
            world.playAuxSFX(ANIMATION_SPAWN_COBWEB, p[0], p[1], p[2], 0);
        }
    }

    /** OozingMobEffect.NearbySlimes.closeTo: the slimes (not magma cubes) within 2 of its box, up to the most. */
    private static int nearbySlimes(EntityLivingBase mob, int max) {
        int n = 0;
        for (Object o : mob.worldObj.getEntitiesWithinAABB(EntitySlime.class, mob.boundingBox.expand(2.0D, 2.0D,
            2.0D))) {
            if (o != mob && !(o instanceof EntityMagmaCube) && ++n >= max) {
                break;
            }
        }
        return n;
    }

    /** spawnSlimeOffspring: a slime of size 2 (1.7.10's setSlimeSize is protected: by its save's "Size"). */
    private static void spawnSlimeOffspring(World world, double x, double y, double z) {
        EntitySlime slime = new EntitySlime(world);
        NBTTagCompound tag = new NBTTagCompound();
        slime.writeEntityToNBT(tag);
        tag.setInteger("Size", 1);
        slime.readEntityFromNBT(tag);
        slime.setLocationAndAngles(x, y, z, world.rand.nextFloat() * 360.0F, 0.0F);
        world.spawnEntityInWorld(slime);
    }

    // ------------------------------------------------------------------ hurt

    /**
     * InfestedMobEffect.onMobHurt: a hurt (hurtServer's success) of a mob with the effect lets out silverfish; 1.7.10's
     * hurt that gets through invulnerability is LivingHurtEvent's, before armor.
     */
    public static final class Hurt {

        @SubscribeEvent(priority = EventPriority.LOWEST)
        public void onHurt(LivingHurtEvent event) {
            EntityLivingBase mob = event.entityLiving;
            if (mob.worldObj.isRemote || !has(mob, INFESTED)) {
                return;
            }
            Random random = mob.getRNG();
            if (random.nextFloat() <= 0.1F) {
                int count = 1 + random.nextInt(2);
                for (int i = 0; i < count; i++) {
                    spawnSilverfish(mob, mob.posX, mob.boundingBox.minY + mob.height / 2.0D, mob.posZ);
                }
            }
        }
    }

    /** spawnSilverfish: thrown 0.3 its way of looking (1.5 up), turned by up to a quarter turn each side. */
    private static void spawnSilverfish(EntityLivingBase mob, double x, double y, double z) {
        World world = mob.worldObj;
        Random random = mob.getRNG();
        EntitySilverfish silverfish = new EntitySilverfish(world);
        float randomAngle = (float) (-Math.PI / 2) + random.nextFloat() * (float) Math.PI;
        Vec3 look = mob.getLookVec();
        double vx = look.xCoord * 0.3D;
        double vy = look.yCoord * 0.3D * 1.5D;
        double vz = look.zCoord * 0.3D;
        // Vector3f.rotateY
        double cos = Math.cos(randomAngle), sin = Math.sin(randomAngle);
        double rx = vx * cos + vz * sin;
        double rz = -vx * sin + vz * cos;
        silverfish.setLocationAndAngles(x, y, z, world.rand.nextFloat() * 360.0F, 0.0F);
        silverfish.motionX = rx;
        silverfish.motionY = vy;
        silverfish.motionZ = rz;
        world.spawnEntityInWorld(silverfish);
        silverfish.playSound("mob.silverfish.hit", 1.0F, 1.0F);
    }

    // ------------------------------------------------------------------ looks

    @Override
    public boolean hasStatusIcon() {
        return false;
    }

    @Override
    @SideOnly(Side.CLIENT)
    public void renderInventoryEffect(int x, int y, PotionEffect effect, net.minecraft.client.Minecraft mc) {
        mc.getTextureManager()
            .bindTexture(
                new net.minecraft.util.ResourceLocation(FutureOld.MOD_ID, "textures/mob_effect/" + this.sprite + ".png"));
        org.lwjgl.opengl.GL11.glColor4f(1.0F, 1.0F, 1.0F, 1.0F);
        net.minecraft.client.gui.Gui.func_146110_a(x + 6, y + 7, 0.0F, 0.0F, 18, 18, 18.0F, 18.0F);
    }
}
