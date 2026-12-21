package com.futureold.entity;

import net.minecraft.block.material.Material;
import net.minecraft.entity.Entity;
import net.minecraft.entity.EntityLivingBase;
import net.minecraft.entity.boss.EntityDragon;
import net.minecraft.entity.item.EntityItem;
import net.minecraft.entity.monster.EntityCaveSpider;
import net.minecraft.entity.monster.EntityIronGolem;
import net.minecraft.entity.monster.EntityMagmaCube;
import net.minecraft.entity.monster.EntitySkeleton;
import net.minecraft.entity.monster.EntitySlime;
import net.minecraft.entity.monster.EntitySnowman;
import net.minecraft.entity.monster.EntitySpider;
import net.minecraft.entity.monster.EntityWitch;
import net.minecraft.entity.passive.EntityHorse;
import net.minecraft.entity.passive.EntityMooshroom;
import net.minecraft.entity.passive.EntityPig;
import net.minecraft.entity.passive.EntitySheep;
import net.minecraft.entity.player.EntityPlayer;
import net.minecraft.init.Items;
import net.minecraft.item.ItemStack;
import net.minecraft.util.AxisAlignedBB;
import net.minecraft.util.DamageSource;
import net.minecraft.util.MathHelper;
import net.minecraftforge.event.entity.PlaySoundAtEntityEvent;
import net.minecraftforge.event.entity.player.EntityInteractEvent;

import com.futureold.FutureOld;
import com.futureold.block.BlockSweetBerryBush;

import cpw.mods.fml.common.eventhandler.SubscribeEvent;

/** 26.3 sounds for vanilla mobs where 1.7.10 plays a different or no sound. */
public final class VanillaSounds {

    /** 26.3's level events the mod plays itself (1.7.10 takes 1004 and 1022 for others): client/EffectParticles. */
    public static final int FIREWORK_SHOOT = 1055, WITHER_BREAK_BLOCK = 1056;

    private VanillaSounds() {}

    private static String mod(String event) {
        return FutureOld.MOD_ID + ":" + event;
    }

    // ------------------------------------------------------------------ ambient, hurt, death

    /** getAmbientSound; null keeps 1.7.10's. */
    private static String ambient(EntityLivingBase e) {
        Class<?> c = e.getClass();
        if (c == EntityWitch.class) {
            return mod("entity.witch.ambient");
        }
        if (c == EntityDragon.class) {
            return mod("entity.ender_dragon.ambient");
        }
        if (c == EntitySkeleton.class && ((EntitySkeleton) e).getSkeletonType() == 1) {
            return mod("entity.wither_skeleton.ambient");
        }
        if (c == EntityHorse.class) {
            EntityHorse h = (EntityHorse) e;
            switch (h.getHorseType()) {
                case 0:
                    return h.isChild() ? mod("entity.baby_horse.ambient") : null;
                case 2:
                    return mod("entity.mule.ambient");
                case 4:
                    // SkeletonHorse: its eyes in water
                    return h.isInsideOfMaterial(Material.water) ? mod("entity.skeleton_horse.ambient_water") : null;
                default:
                    return null;
            }
        }
        return null;
    }

    /** getHurtSound: the damage is known on the server only (null on the client). */
    private static String hurt(EntityLivingBase e, DamageSource source) {
        if (e instanceof EntityPlayer) {
            return playerHurt((EntityPlayer) e, source);
        }
        Class<?> c = e.getClass();
        if (c == EntitySheep.class) {
            return mod("entity.sheep.hurt");
        }
        if (c == EntitySpider.class || c == EntityCaveSpider.class) {
            return mod("entity.spider.hurt");
        }
        if (c == EntitySnowman.class) {
            return mod("entity.snow_golem.hurt");
        }
        return mobSound(e, "hurt");
    }

    /** getDeathSound. */
    private static String death(EntityLivingBase e) {
        Class<?> c = e.getClass();
        if (c == EntitySheep.class) {
            return mod("entity.sheep.death");
        }
        if (c == EntitySnowman.class) {
            return mod("entity.snow_golem.death");
        }
        return mobSound(e, "death");
    }

    /** The hurt or death of a witch, a wither skeleton, a slime or magma cube (small when tiny), a foal or a mule. */
    private static String mobSound(EntityLivingBase e, String event) {
        Class<?> c = e.getClass();
        if (c == EntityWitch.class) {
            return mod("entity.witch." + event);
        }
        if (c == EntitySkeleton.class && ((EntitySkeleton) e).getSkeletonType() == 1) {
            return mod("entity.wither_skeleton." + event);
        }
        if (c == EntitySlime.class || c == EntityMagmaCube.class) {
            return mod("entity." + (c == EntitySlime.class ? "slime." : "magma_cube.") + event
                + (((EntitySlime) e).getSlimeSize() <= 1 ? "_small" : ""));
        }
        if (c == EntityHorse.class) {
            EntityHorse h = (EntityHorse) e;
            if (h.getHorseType() == 0 && h.isChild()) {
                return mod("entity.baby_horse." + event);
            }
            if (h.getHorseType() == 2) {
                return mod("entity.mule." + event);
            }
        }
        return null;
    }

    /** Player hurt sound by damage type: burning, drowning, poking, freezing. */
    private static String playerHurt(EntityPlayer p, DamageSource source) {
        if (source != null) {
            switch (source.getDamageType()) {
                case "inFire":
                case "onFire":
                case "lava":
                case "hotFloor":
                case "sulfurCubeHot":
                case "fireball":
                    return mod("entity.player.hurt_on_fire");
                case "drown":
                    return mod("entity.player.hurt_drown");
                case "sweetBerryBush":
                    return mod("entity.player.hurt_sweet_berry_bush");
                default:
                    return null;
            }
        }
        if (p.isInsideOfMaterial(Material.water) && p.getAir() <= 0) {
            return mod("entity.player.hurt_drown");
        }
        if (p.isBurning()) {
            return mod("entity.player.hurt_on_fire");
        }
        return inBush(p) ? mod("entity.player.hurt_sweet_berry_bush") : null;
    }

    /** Whether a sweet berry bush is in the player's box (the bush hurts what moves in it). */
    private static boolean inBush(EntityPlayer p) {
        AxisAlignedBB bb = p.boundingBox;
        for (int x = MathHelper.floor_double(bb.minX); x <= MathHelper.floor_double(bb.maxX); x++) {
            for (int y = MathHelper.floor_double(bb.minY); y <= MathHelper.floor_double(bb.maxY); y++) {
                for (int z = MathHelper.floor_double(bb.minZ); z <= MathHelper.floor_double(bb.maxZ); z++) {
                    if (p.worldObj.getBlock(x, y, z) instanceof BlockSweetBerryBush) {
                        return true;
                    }
                }
            }
        }
        return false;
    }

    /** EntityLiving.playLivingSound's getLivingSound. */
    public static String ambient(EntityLivingBase e, String original) {
        String s = ambient(e);
        return s != null ? s : original;
    }

    /** EntityLivingBase.attackEntityFrom's (server) and handleHealthUpdate's (client, no damage) getHurtSound. */
    public static String hurt(EntityLivingBase e, String original, DamageSource source) {
        String s = hurt(e, source);
        return s != null ? s : original;
    }

    /** Their getDeathSound. */
    public static String death(EntityLivingBase e, String original) {
        String s = death(e);
        return s != null ? s : original;
    }

    // ------------------------------------------------------------------ horses

    /** The gallop counter of a horse (EntityHorse.field_110285_bP): MixinEntityHorseSounds. */
    public interface Gallop {

        int futureold$gallop();

        void futureold$setGallop(int n);
    }

    /** getAngrySound: a foal's, the mule's, the zombie horse's (none in 1.7.10). */
    public static String horseAngry(EntityHorse h, String original) {
        switch (h.getHorseType()) {
            case 0:
                return h.isChild() ? mod("entity.baby_horse.angry") : original;
            case 2:
                return mod("entity.mule.angry");
            case 3:
                return mod("entity.zombie_horse.angry");
            default:
                return original;
        }
    }

    /** The named sounds of a horse's own code: its landing, steps, chest, jump. */
    public static String horseSound(EntityHorse h, String name) {
        int type = h.getHorseType();
        switch (name) {
            case "mob.horse.land":
                return h.isChild() ? mod("entity.baby_horse.land") : name;
            case "mob.horse.soft":
                return h.isChild() ? mod("entity.baby_horse.step") : name;
            case "mob.horse.breathe":
                return h.isChild() ? mod("entity.baby_horse.breathe") : name;
            case "mob.chickenplop":
                // AbstractChestedHorse.playChestEquipsSound
                return type == 2 ? mod("entity.mule.chest") : mod("entity.donkey.chest");
            case "mob.horse.jump":
                if (type == 1) {
                    return mod("entity.donkey.jump");
                }
                if (type == 2) {
                    return mod("entity.mule.jump");
                }
                return type == 4 && h.isInWater() ? mod("entity.skeleton_horse.jump_water") : name;
            default:
                return name;
        }
    }

    /** getEatingSound (AbstractHorse.eating); a skeleton horse has none. */
    public static String horseEat(EntityHorse h) {
        switch (h.getHorseType()) {
            case 0:
                return mod(h.isChild() ? "entity.baby_horse.eat" : "entity.horse.eat");
            case 1:
                return mod("entity.donkey.eat");
            case 2:
                return mod("entity.mule.eat");
            case 3:
                return mod("entity.zombie_horse.eat");
            default:
                return null;
        }
    }

    /** SkeletonHorse.playSwimSound's volume: 0.3 on the bottom, else at most 0.1; else the one given. */
    public static float swimVolume(Entity e, String sound, float volume) {
        if (!sound.startsWith(mod("entity.skeleton_horse."))) {
            return volume;
        }
        return e.onGround ? 0.3F : Math.min(0.1F, volume * 25.0F);
    }

    /** SkeletonHorse.getSwimSound: steps and gallops on the bottom, else its swimming; null keeps the entity's. */
    public static String swim(Entity e) {
        if (e.getClass() != EntityHorse.class || ((EntityHorse) e).getHorseType() != 4) {
            return null;
        }
        if (e.onGround) {
            if (e.riddenByEntity == null) {
                return mod("entity.skeleton_horse.step_water");
            }
            Gallop g = (Gallop) e;
            int n = g.futureold$gallop() + 1;
            g.futureold$setGallop(n);
            if (n > 5 && n % 3 == 0) {
                return mod("entity.skeleton_horse.gallop_water");
            }
            if (n <= 5) {
                return mod("entity.skeleton_horse.step_water");
            }
        }
        return mod("entity.skeleton_horse.swim");
    }

    // ------------------------------------------------------------------ iron golem

    /** The crack level of a golem's health (Crackiness.GOLEM): 0 none to 3 high. */
    private static int crackiness(EntityIronGolem g) {
        float f = g.getHealth() / g.getMaxHealth();
        return f < 0.25F ? 3 : f < 0.5F ? 2 : f < 0.75F ? 1 : 0;
    }

    /** IronGolem.hurtServer: a hurt that cracks it more or less is heard. */
    public static void golemHurt(EntityIronGolem g, float healthBefore) {
        float now = g.getHealth();
        g.setHealth(healthBefore);
        int before = crackiness(g);
        g.setHealth(now);
        if (crackiness(g) != before) {
            g.playSound(mod("entity.iron_golem.damage"), 1.0F, 1.0F);
        }
    }

    // ------------------------------------------------------------------ events

    public static final class Events {

        /** Named sounds of vanilla mobs, as they play. */
        @SubscribeEvent
        public void onSound(PlaySoundAtEntityEvent event) {
            Entity e = event.entity;
            if (e == null || event.name == null) {
                return;
            }
            Class<?> c = e.getClass();
            String name = event.name;
            if (c == EntityMooshroom.class && "mob.sheep.shear".equals(name)) {
                // MushroomCow.shear
                event.name = mod("entity.mooshroom.shear");
            } else if (c == EntityPig.class && "mob.horse.leather".equals(name)) {
                // Pig's equip sound for the saddle
                event.name = mod("entity.pig.saddle");
            } else if (c == EntitySkeleton.class && "random.bow".equals(name)) {
                // AbstractSkeleton.performRangedAttack
                event.name = mod("entity.skeleton.shoot");
            } else if (c == EntitySkeleton.class && "mob.skeleton.step".equals(name)
                && ((EntitySkeleton) e).getSkeletonType() == 1) {
                event.name = mod("entity.wither_skeleton.step");
            } else if (e instanceof EntityItem && "random.fizz".equals(name) && event.volume == 0.4F) {
                // an item in lava: Entity.lavaHurt's burn (1.7.10's fizz has its volume and pitch)
                event.name = mod("entity.generic.burn");
            }
        }

        /** IronGolem.mobInteract: an iron ingot heals it by 25 if it is hurt. */
        @SubscribeEvent
        public void onInteract(EntityInteractEvent event) {
            if (event.target.getClass() != EntityIronGolem.class) {
                return;
            }
            EntityIronGolem g = (EntityIronGolem) event.target;
            EntityPlayer p = event.entityPlayer;
            ItemStack held = p.getCurrentEquippedItem();
            if (held == null || held.getItem() != Items.iron_ingot || g.getHealth() >= g.getMaxHealth()) {
                return;
            }
            event.setCanceled(true);
            p.swingItem();
            if (g.worldObj.isRemote) {
                return;
            }
            g.heal(25.0F);
            g.playSound(mod("entity.iron_golem.repair"), 1.0F, 1.0F + (g.getRNG()
                .nextFloat()
                - g.getRNG()
                    .nextFloat())
                * 0.2F);
            if (!p.capabilities.isCreativeMode && --held.stackSize <= 0) {
                p.destroyCurrentEquippedItem();
            }
        }
    }
}
