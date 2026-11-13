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

/**
 * A spawn egg of vanilla 1.7.10's creatures that had none, with 26.3's sprite: the iron and snow golems, the ender
 * dragon, the wither, and the kinds of 1.7.10's horses and skeletons that are their own creatures in 26.3 (donkey,
 * mule, skeleton and zombie horses; the wither skeleton), and of the mod's mobs. Used on a block it puts the creature
 * on it, as vanilla's; aimed at a fluid, in it; on a mob of its kind, a baby of it ({@link OnMob}, for vanilla's eggs
 * too).
 */
public class ItemModSpawnEgg extends Item {

    /** 1.7.10's entity name, and the kind of horse (1 donkey, 2 mule, 3 zombie, 4 skeleton) or skeleton (1 wither). */
    private final String entity;
    private final int type;
    /** All of the mod's eggs, for picking a mob (forEntity). */
    private static final java.util.List<ItemModSpawnEgg> ALL = new java.util.ArrayList<>();

    public ItemModSpawnEgg(String id26) {
        ALL.add(this);
        String m = id26.substring(0, id26.length() - "_spawn_egg".length());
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
            case "piglin":
            case "piglin_brute":
            case "goat":
            case "armadillo":
            case "sniffer":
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
        if (e instanceof EntityHorse && this.type > 0) {
            ((EntityHorse) e).setHorseType(this.type);
        } else if (e instanceof EntitySkeleton && this.type == 1) {
            EntitySkeleton s = (EntitySkeleton) e;
            s.setSkeletonType(1);
            s.setCurrentItemOrArmor(0, new ItemStack(Items.stone_sword));
        }
        world.spawnEntityInWorld(e);
        living.playLivingSound();
        if (stack.hasDisplayName()) {
            living.setCustomNameTag(stack.getDisplayName());
        }
        if (!player.capabilities.isCreativeMode) {
            stack.stackSize--;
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

    /**
     * Mob.getPickResult (MixinEntity): the mod's egg of a mob's very kind (a part of the dragon: the dragon's), or null
     * for vanilla's to give its own.
     */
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

    /**
     * Mob.checkAndHandleImportantInteractions: a spawn egg used on a mob of its kind makes a baby of it there
     * (SpawnEggItem.spawnOffspringFromSpawnEgg: an ageable mob's offspring of itself, else a new one made a baby;
     * none if it can't be one), named as the egg; before the mob's own interaction. On the client any spawn egg on a
     * mob is left to the server.
     */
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
