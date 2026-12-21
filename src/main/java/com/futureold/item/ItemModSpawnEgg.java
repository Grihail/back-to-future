package com.futureold.item;

import net.minecraft.block.BlockLiquid;
import net.minecraft.entity.Entity;
import net.minecraft.entity.EntityAgeable;
import net.minecraft.entity.EntityList;
import net.minecraft.entity.EntityLiving;
import net.minecraft.entity.monster.EntitySkeleton;
import net.minecraft.entity.monster.EntityZombie;
import net.minecraft.entity.passive.EntityHorse;
import net.minecraft.entity.player.EntityPlayer;
import net.minecraft.init.Items;
import net.minecraft.item.Item;
import net.minecraft.item.ItemStack;
import net.minecraft.util.Facing;
import net.minecraft.util.MathHelper;
import net.minecraft.util.MovingObjectPosition;
import net.minecraft.world.World;
import net.minecraftforge.event.entity.player.EntityInteractEvent;

import cpw.mods.fml.common.eventhandler.SubscribeEvent;

/** Spawn eggs for vanilla mobs that had none and for the mod's mobs. */
public class ItemModSpawnEgg extends Item {

    /** 1.7.10's entity name, and the kind of horse (1 donkey, 2 mule, 3 zombie, 4 skeleton) or skeleton (1 wither). */
    private final String entity;
    private final int type;
    /** 26.3's entity id's path of its mob. */
    private final String mob;
    /** All of the mod's eggs, for picking a mob (forEntity). */
    private static final java.util.List<ItemModSpawnEgg> ALL = new java.util.ArrayList<>();

    public ItemModSpawnEgg(String id26) {
        ALL.add(this);
        String m = id26.substring(0, id26.length() - "_spawn_egg".length());
        this.mob = m;
        switch (m) {
            case "bee":
                this.entity = com.futureold.FutureOld.MOD_ID + ".bee";
                this.type = 0;
                break;
            case "cat":
                this.entity = com.futureold.FutureOld.MOD_ID + ".cat";
                this.type = 0;
                break;
            case "rabbit":
                this.entity = com.futureold.FutureOld.MOD_ID + ".rabbit";
                this.type = 0;
                break;
            case "fox":
                this.entity = com.futureold.FutureOld.MOD_ID + ".fox";
                this.type = 0;
                break;
            case "polar_bear":
                this.entity = com.futureold.FutureOld.MOD_ID + ".polar_bear";
                this.type = 0;
                break;
            case "parrot":
                this.entity = com.futureold.FutureOld.MOD_ID + ".parrot";
                this.type = 0;
                break;
            case "panda":
                this.entity = com.futureold.FutureOld.MOD_ID + ".panda";
                this.type = 0;
                break;
            case "sulfur_cube":
                this.entity = com.futureold.FutureOld.MOD_ID + ".sulfur_cube";
                this.type = 0;
                break;
            case "frog":
                this.entity = com.futureold.FutureOld.MOD_ID + ".frog";
                this.type = 0;
                break;
            case "tadpole":
            case "cod":
            case "salmon":
            case "tropical_fish":
            case "pufferfish":
            case "warden":
            case "endermite":
            case "phantom":
            case "llama":
            case "trader_llama":
            case "nautilus":
            case "zombie_nautilus":
            case "dolphin":
            case "hoglin":
            case "zoglin":
            case "husk":
            case "parched":
            case "creaking":
            case "happy_ghast":
            case "axolotl":
            case "guardian":
            case "elder_guardian":
            case "breeze":
            case "camel":
            case "camel_husk":
            case "stray":
            case "bogged":
            case "drowned":
            case "frostbite":
            case "piglin":
            case "piglin_brute":
            case "goat":
            case "armadillo":
            case "sniffer":
            case "glow_squid":
            case "pillager":
            case "vindicator":
            case "evoker":
            case "vex":
            case "ravager":
            case "copper_golem":
            case "allay":
            case "turtle":
            case "strider":
            case "wandering_trader":
            case "zombie_villager":
                this.entity = com.futureold.FutureOld.MOD_ID + "." + m;
                this.type = 0;
                break;
            case "shulker":
                this.entity = com.futureold.FutureOld.MOD_ID + ".shulker";
                this.type = 0;
                break;
            case "iron_golem":
                this.entity = "VillagerGolem";
                this.type = 0;
                break;
            case "snow_golem":
                this.entity = "SnowMan";
                this.type = 0;
                break;
            case "ender_dragon":
                this.entity = "EnderDragon";
                this.type = 0;
                break;
            case "wither":
                this.entity = "WitherBoss";
                this.type = 0;
                break;
            case "donkey":
                this.entity = "EntityHorse";
                this.type = 1;
                break;
            case "mule":
                this.entity = "EntityHorse";
                this.type = 2;
                break;
            case "zombie_horse":
                this.entity = "EntityHorse";
                this.type = 3;
                break;
            case "skeleton_horse":
                this.entity = "EntityHorse";
                this.type = 4;
                break;
            default:
                this.entity = "Skeleton";
                this.type = 1;
                break;
        }
    }

    @Override
    public boolean onItemUse(ItemStack stack, EntityPlayer player, World world, int x, int y, int z, int side, float hx,
        float hy, float hz) {
        if (world.isRemote) {
            return true;
        }
        x += Facing.offsetsXForSide[side];
        y += Facing.offsetsYForSide[side];
        z += Facing.offsetsZForSide[side];
        double dy = side == 1 && world.getBlock(x, y - 1, z)
            .getRenderType() == 11 ? 0.5D : 0.0D;
        spawn(stack, player, world, x + 0.5D, y + dy, z + 0.5D);
        return true;
    }

    /** SpawnEggItem.use: aimed at a fluid's block (its source), the creature in it. */
    @Override
    public ItemStack onItemRightClick(ItemStack stack, World world, EntityPlayer player) {
        if (world.isRemote) {
            return stack;
        }
        MovingObjectPosition hit = getMovingObjectPositionFromPlayer(world, player, true);
        if (hit == null || hit.typeOfHit != MovingObjectPosition.MovingObjectType.BLOCK) {
            return stack;
        }
        int x = hit.blockX;
        int y = hit.blockY;
        int z = hit.blockZ;
        if (!(world.getBlock(x, y, z) instanceof BlockLiquid) || !world.canMineBlock(player, x, y, z)
            || !player.canPlayerEdit(x, y, z, hit.sideHit, stack)) {
            return stack;
        }
        spawn(stack, player, world, x + 0.5D, y, z + 0.5D);
        return stack;
    }

    private void spawn(ItemStack stack, EntityPlayer player, World world, double x, double y, double z) {
        Entity e = EntityList.createEntityByName(this.entity, world);
        if (!(e instanceof EntityLiving)) {
            return;
        }
        EntityLiving living = (EntityLiving) e;
        e.setLocationAndAngles(x, y, z, MathHelper.wrapAngleTo180_float(world.rand.nextFloat() * 360.0F), 0.0F);
        living.rotationYawHead = living.rotationYaw;
        living.renderYawOffset = living.rotationYaw;
        living.onSpawnWithEgg(null);
        finishSpawn(e);
        world.spawnEntityInWorld(e);
        living.playLivingSound();
        if (stack.hasDisplayName()) {
            living.setCustomNameTag(stack.getDisplayName());
        }
        if (!player.capabilities.isCreativeMode) {
            stack.stackSize--;
        }
    }

    /** 26.3's entity id's path of the mob it makes. */
    public String mob() {
        return this.mob;
    }

    /** 1.7.10's entity name of the mob it makes (EntityList). */
    public String entityName() {
        return this.entity;
    }

    /** The mod's egg of a mob by 26.3's entity id's path, or null. */
    public static ItemModSpawnEgg ofMob(String path) {
        for (ItemModSpawnEgg egg : ALL) {
            if (egg.mob.equals(path)) {
                return egg;
            }
        }
        return null;
    }

    /** A new creature of the egg's very kind (a horse's or skeleton's kind set), not yet in the world; or null. */
    public Entity create(World world) {
        Entity e = EntityList.createEntityByName(this.entity, world);
        if (e instanceof EntityHorse && this.type > 0) {
            ((EntityHorse) e).setHorseType(this.type);
        } else if (e instanceof EntitySkeleton && this.type == 1) {
            ((EntitySkeleton) e).setSkeletonType(1);
        }
        return e;
    }

    /** Sets the egg's kind again after spawning, and gives a wither skeleton its stone sword. */
    public void finishSpawn(Entity e) {
        if (e instanceof EntityHorse && this.type > 0) {
            ((EntityHorse) e).setHorseType(this.type);
        } else if (e instanceof EntitySkeleton && this.type == 1) {
            EntitySkeleton s = (EntitySkeleton) e;
            s.setSkeletonType(1);
            s.setCurrentItemOrArmor(0, new ItemStack(Items.stone_sword));
        }
    }

    /** SpawnEggItem.spawnsEntity: the egg makes this very kind (of horse and skeleton too). */
    public boolean spawnsEntity(Entity e) {
        if (!this.entity.equals(EntityList.getEntityString(e))) {
            return false;
        }
        if (e instanceof EntityHorse) {
            return ((EntityHorse) e).getHorseType() == this.type;
        }
        return !(e instanceof EntitySkeleton) || ((EntitySkeleton) e).getSkeletonType() == this.type;
    }

    /** The mod's spawn egg for a mob's kind, or null for vanilla's. */
    public static ItemStack forEntity(Entity e) {
        if (e instanceof net.minecraft.entity.boss.EntityDragonPart
            && ((net.minecraft.entity.boss.EntityDragonPart) e).entityDragonObj instanceof Entity) {
            e = (Entity) ((net.minecraft.entity.boss.EntityDragonPart) e).entityDragonObj;
        }
        for (ItemModSpawnEgg egg : ALL) {
            if (egg.spawnsEntity(e)) {
                return new ItemStack(egg);
            }
        }
        return null;
    }

    /** Whether a spawn egg (vanilla's, by the entity id, or the mod's) makes the mob's very kind. */
    static boolean spawnsEntity(ItemStack egg, Entity e) {
        if (egg.getItem() instanceof ItemModSpawnEgg) {
            return ((ItemModSpawnEgg) egg.getItem()).spawnsEntity(e);
        }
        if (EntityList.getEntityID(e) != egg.getItemDamage()) {
            return false;
        }
        // 26.3's horse and skeleton (other kinds have eggs of their own)
        if (e instanceof EntityHorse) {
            return ((EntityHorse) e).getHorseType() == 0;
        }
        return !(e instanceof EntitySkeleton) || ((EntitySkeleton) e).getSkeletonType() == 0;
    }

    /** A spawn egg used on a mob of its kind makes a baby. */
    public static final class OnMob {

        @SubscribeEvent
        public void onInteract(EntityInteractEvent event) {
            ItemStack stack = event.entityPlayer.getCurrentEquippedItem();
            if (stack == null || !(event.target instanceof EntityLiving)
                || !(stack.getItem() instanceof ItemModSpawnEgg || stack.getItem() == Items.spawn_egg)) {
                return;
            }
            EntityLiving parent = (EntityLiving) event.target;
            World world = parent.worldObj;
            if (world.isRemote) {
                event.setCanceled(true);
                return;
            }
            if (!spawnsEntity(stack, parent)) {
                return;
            }
            Entity e = parent instanceof EntityAgeable ? ((EntityAgeable) parent).createChild((EntityAgeable) parent)
                : EntityList.createEntityByName(EntityList.getEntityString(parent), world);
            if (!(e instanceof EntityLiving)) {
                return;
            }
            EntityLiving offspring = (EntityLiving) e;
            if (offspring instanceof EntityAgeable) {
                // AgeableMob.setBaby: its getBabyStartAge (the sniffer's -48000)
                ((EntityAgeable) offspring).setGrowingAge(
                    offspring instanceof com.futureold.entity.EntitySniffer
                        ? com.futureold.entity.EntitySniffer.BABY_START_AGE
                        : -24000);
            } else if (offspring instanceof com.futureold.entity.Squids.Squid) {
                // Squid's getBreedOffspring of its kind, AgeableMob.setBaby
                ((com.futureold.entity.Squids.Squid) offspring)
                    .futureold$setAge(com.futureold.entity.Squids.BABY_START_AGE);
            } else if (offspring instanceof EntityZombie) {
                ((EntityZombie) offspring).setChild(true);
            } else if (offspring instanceof com.futureold.entity.EntityPiglin) {
                ((com.futureold.entity.EntityPiglin) offspring).setBaby(true);
            } else if (offspring instanceof com.futureold.entity.EntityZoglin) {
                ((com.futureold.entity.EntityZoglin) offspring).setBaby(true);
            } else if (offspring instanceof com.futureold.entity.EntityModZombie) {
                // Zombie.onOffspringSpawnedFromEgg: its chance to pick up items
                ((com.futureold.entity.EntityModZombie) offspring).setBaby(true);
                offspring.setCanPickUpLoot(
                    world.rand.nextFloat() < 0.55F
                        * com.futureold.entity.Monsters.specialMultiplier(world, parent.posX, parent.posZ));
            }
            if (!offspring.isChild()) {
                return;
            }
            if (offspring instanceof com.futureold.entity.EntityFox) {
                // Fox.onOffspringSpawnedFromEgg: it trusts the player
                ((com.futureold.entity.EntityFox) offspring).addTrustedEntity(event.entityPlayer);
            }
            offspring.setLocationAndAngles(parent.posX, parent.posY, parent.posZ, 0.0F, 0.0F);
            if (stack.hasDisplayName()) {
                offspring.setCustomNameTag(stack.getDisplayName());
            }
            world.spawnEntityInWorld(offspring);
            if (!event.entityPlayer.capabilities.isCreativeMode && --stack.stackSize <= 0) {
                event.entityPlayer.destroyCurrentEquippedItem();
            }
            event.setCanceled(true);
        }
    }
}
