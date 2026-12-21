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

/** 26.3 effects missing in 1.7.10: slow falling, wind charged, weaving, oozing, infested, luck, freezing. */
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

    /** Luck level: +1 per luck level, -1 per bad luck level. */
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

    /** Whether clients must know this effect on a mob: levitation, slow falling or freezing. */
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

    /** Infested: a hurt mob may release silverfish. */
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
