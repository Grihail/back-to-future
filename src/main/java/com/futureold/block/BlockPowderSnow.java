package com.futureold.block;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Set;
import java.util.UUID;
import java.util.WeakHashMap;

import net.minecraft.block.Block;
import net.minecraft.block.material.MapColor;
import net.minecraft.block.material.Material;
import net.minecraft.client.renderer.texture.IIconRegister;
import net.minecraft.entity.Entity;
import net.minecraft.entity.EntityLivingBase;
import net.minecraft.entity.SharedMonsterAttributes;
import net.minecraft.entity.ai.attributes.AttributeModifier;
import net.minecraft.entity.ai.attributes.IAttributeInstance;
import net.minecraft.entity.item.EntityFallingBlock;
import net.minecraft.entity.player.EntityPlayer;
import net.minecraft.init.Items;
import net.minecraft.item.Item;
import net.minecraft.item.ItemStack;
import net.minecraft.util.AxisAlignedBB;
import net.minecraft.util.DamageSource;
import net.minecraft.util.IIcon;
import net.minecraft.util.MathHelper;
import net.minecraft.world.IBlockAccess;
import net.minecraft.world.World;
import net.minecraftforge.event.entity.PlaySoundAtEntityEvent;
import net.minecraftforge.event.entity.living.LivingEvent;

import com.futureold.FutureOld;
import com.futureold.content.Spec;
import com.futureold.entity.EntityTags;

import cpw.mods.fml.common.eventhandler.SubscribeEvent;
import cpw.mods.fml.relauncher.Side;
import cpw.mods.fml.relauncher.SideOnly;

/** Powder snow: entities sink in and freeze, leather boots walk on it, burning things melt it. */
public class BlockPowderSnow extends Block {

    /** Not opaque, so that what is in it does not suffocate; blocks the view like snow. */
    static final Material MATERIAL = new Material(MapColor.snowColor) {

        @Override
        public boolean isOpaque() {
            return false;
        }
    };

    public static final int TICKS_TO_FREEZE = 140;
    private static final String FROZEN = FutureOld.MOD_ID + ":TicksFrozen";
    private static final UUID SLOW = UUID.fromString("1eaf83ff-7207-4596-b37a-d7a07b3ec4ce");
    public static final DamageSource FREEZE = new DamageSource("freeze").setDamageBypassesArmor();

    /** Entities in powder snow during the last tick (one set per side, the entities are the side's own). */
    private static final Set<Entity> IN = Collections.newSetFromMap(new WeakHashMap<>());
    /** Those of them that were in it the tick before (26.3's wasInPowderSnow, for the AI). */
    private static final Set<Entity> WAS = Collections.newSetFromMap(new WeakHashMap<>());

    private final String texture;

    BlockPowderSnow(Spec.BlockSpec spec) {
        super(MATERIAL);
        this.texture = Variants.sprites(spec.variants.get(0))[0];
    }

    @Override
    @SideOnly(Side.CLIENT)
    public void registerBlockIcons(IIconRegister register) {
        this.blockIcon = register.registerIcon(FutureOld.MOD_ID + ":" + this.texture);
    }

    @Override
    @SideOnly(Side.CLIENT)
    public IIcon getIcon(int side, int meta) {
        return this.blockIcon;
    }

    @Override
    public boolean isOpaqueCube() {
        return false;
    }

    /** Its outer faces seen from inside too (BlockRenderers.Inside): from within it one does not see out. */
    public static int renderType = 0;

    @Override
    public int getRenderType() {
        return renderType;
    }

    @Override
    @SideOnly(Side.CLIENT)
    public boolean shouldSideBeRendered(IBlockAccess world, int x, int y, int z, int side) {
        return world.getBlock(x, y, z) != this && super.shouldSideBeRendered(world, x, y, z, side);
    }

    @Override
    public ArrayList<ItemStack> getDrops(World world, int x, int y, int z, int meta, int fortune) {
        return new ArrayList<>();
    }

    @Override
    @SideOnly(Side.CLIENT)
    public Item getItem(World world, int x, int y, int z) {
        return (Item) Item.itemRegistry.getObject(FutureOld.MOD_ID + ":powder_snow_bucket");
    }

    /** Leather boots, or a mob of powder_snow_walkable_mobs (EntityTags: the silverfish, the rabbit). */
    public static boolean canWalkOn(Entity e) {
        if (EntityTags.is(e, "powder_snow_walkable_mobs")) {
            return true;
        }
        if (e instanceof EntityLivingBase) {
            ItemStack feet = ((EntityLivingBase) e).getEquipmentInSlot(1);
            return feet != null && feet.getItem() == Items.leather_boots;
        }
        return false;
    }

    /** In powder snow the tick before (26.3's wasInPowderSnow). */
    public static boolean wasIn(Entity e) {
        return WAS.contains(e);
    }

    /** 26.3's getCollisionShape: a lower box for falling things; full for walkers above it; else nothing. */
    @Override
    public void addCollisionBoxesToList(World world, int x, int y, int z, AxisAlignedBB mask, List<AxisAlignedBB> list,
        Entity e) {
        if (e == null) {
            return;
        }
        AxisAlignedBB box = null;
        if (e.fallDistance > 2.5F) {
            box = AxisAlignedBB.getBoundingBox(x, y, z, x + 1, y + 0.9D, z + 1);
        } else if (e instanceof EntityFallingBlock
            || canWalkOn(e) && e.boundingBox.minY > y + 1 - 1.0E-5D && !e.isSneaking()) {
                box = AxisAlignedBB.getBoundingBox(x, y, z, x + 1, y + 1, z + 1);
            }
        if (box != null && mask.intersectsWith(box)) {
            list.add(box);
        }
    }

    @Override
    public AxisAlignedBB getCollisionBoundingBoxFromPool(World world, int x, int y, int z) {
        return null;
    }

    @Override
    public void onEntityCollidedWithBlock(World world, int x, int y, int z, Entity e) {
        // 1.7.10's particles are entities that touch blocks too: the snow's own would make more without end
        if (FutureOld.proxy.isParticle(e)) {
            return;
        }
        int fx = MathHelper.floor_double(e.posX);
        int fy = MathHelper.floor_double(e.boundingBox.minY);
        int fz = MathHelper.floor_double(e.posZ);
        // the frostbite is not stuck in it (Frostbite.makeStuckInBlock)
        if ((!(e instanceof EntityLivingBase) || world.getBlock(fx, fy, fz) == this)
            && !(e instanceof com.futureold.entity.EntityFrostbite)) {
            ((Stuck) e).futureold$stick(0.9D, 1.5D, 0.9D);
            e.fallDistance = 0.0F;
        }
        IN.add(e);
        if (world.isRemote) {
            if ((e.prevPosX != e.posX || e.prevPosZ != e.posZ) && world.rand.nextBoolean()) {
                world.spawnParticle(
                    "snowshovel",
                    e.posX,
                    y + 1,
                    e.posZ,
                    (world.rand.nextFloat() * 2 - 1) / 12.0F,
                    0.05D,
                    (world.rand.nextFloat() * 2 - 1) / 12.0F);
            }
        } else if (e.isBurning()) {
            if (world.getGameRules()
                .getGameRuleBooleanValue("mobGriefing") || e instanceof EntityPlayer) {
                world.func_147480_a(x, y, z, false);
            }
            e.extinguish();
        }
    }

    /** 26.3's fallOn: no damage, only the sound of the fall. */
    @Override
    public void onFallenUpon(World world, int x, int y, int z, Entity e, float distance) {
        if (distance >= 4.0F && e instanceof EntityLivingBase) {
            e.playSound(distance < 7.0F ? "game.neutral.hurt.fall.small" : "game.neutral.hurt.fall.big", 1.0F, 1.0F);
        }
        e.fallDistance = 0.0F;
    }

    // ------------------------------------------------------------------ freezing

    public static int ticksFrozen(Entity e) {
        return e.getEntityData()
            .getInteger(FROZEN);
    }

    public static float percentFrozen(Entity e) {
        return Math.min(ticksFrozen(e), TICKS_TO_FREEZE) / (float) TICKS_TO_FREEZE;
    }

    public static boolean fullyFrozen(Entity e) {
        return ticksFrozen(e) >= TICKS_TO_FREEZE;
    }

    /** Whether an entity can freeze: not a spectator, not immune, not burning, no leather armor. */
    static boolean canFreeze(EntityLivingBase e) {
        if (com.futureold.entity.Freezing.immune(e) || e.isBurning()
            || com.futureold.entity.VanillaConversions.cannotFreeze(e)
            || e instanceof com.futureold.entity.EntitySulfurCube
                && ((com.futureold.entity.EntitySulfurCube) e).hasBodyItem()) {
            return false;
        }
        // LivingEntity.canFreeze: not a spectator; in creative one freezes too (the frost on the screen), unhurt
        if (com.futureold.spectator.Spectators.is(e)) {
            return false;
        }
        return !wearsFreezeImmune(e);
    }

    /** Whether the entity wears any leather armor piece that keeps the cold out. */
    public static boolean wearsFreezeImmune(EntityLivingBase e) {
        for (int slot = 1; slot <= 4; slot++) {
            ItemStack s = e.getEquipmentInSlot(slot);
            if (s != null && (s.getItem() == Items.leather_boots || s.getItem() == Items.leather_leggings
                || s.getItem() == Items.leather_chestplate
                || s.getItem() == Items.leather_helmet)) {
                return true;
            }
        }
        return false;
    }

    /** The entity taking freeze damage on the server just now. */
    private static Entity hurting;

    /** Plays the freezing hurt sound for players: on server for freeze damage, on client while fully frozen. */
    @SubscribeEvent
    public void onSound(PlaySoundAtEntityEvent event) {
        if (!"game.player.hurt".equals(event.name) || event.entity == null) {
            return;
        }
        if (event.entity == hurting || event.entity.worldObj.isRemote && fullyFrozen(event.entity)) {
            event.name = FutureOld.MOD_ID + ":entity.player.hurt_freeze";
        }
    }

    /** Per-tick freezing: frost up in snow or under the effect, down out of both, plus slowness and damage. */
    private static java.lang.reflect.Field jumpingField;

    /** EntityLivingBase.isJumping (protected), the jump key of a player or a mob's will to jump. */
    public static boolean jumping(EntityLivingBase e) {
        try {
            if (jumpingField == null) {
                jumpingField = cpw.mods.fml.relauncher.ReflectionHelper
                    .findField(EntityLivingBase.class, "isJumping", "field_70703_bu");
            }
            return jumpingField.getBoolean(e);
        } catch (Exception ex) {
            return false;
        }
    }

    @SubscribeEvent
    public void onLivingUpdate(LivingEvent.LivingUpdateEvent event) {
        EntityLivingBase e = event.entityLiving;
        boolean in = IN.remove(e);
        if (in) {
            WAS.add(e);
        } else {
            WAS.remove(e);
        }
        // leather boots climb powder snow when jumping or against a wall; sneaking goes down
        if (in && canWalkOn(e) && (e.isCollidedHorizontally || jumping(e))) {
            e.motionY = 0.2D;
            e.fallDistance = 0.0F;
        }
        boolean can = canFreeze(e);
        // the freezing effect and the snow each add a tick; out of both it thaws by 2
        boolean effect = com.futureold.entity.Freezing.has(e);
        int was = ticksFrozen(e);
        int now = was;
        if (can) {
            now = Math.min(TICKS_TO_FREEZE, now + (in ? 1 : 0) + (effect ? 1 : 0));
        }
        if (!can || !in && !effect) {
            now = Math.max(0, now - 2);
        }
        // Entity.igniteForTicks: catching fire clears the frost (and burning it cannot freeze)
        if (e.isBurning()) {
            now = 0;
        }
        if (now != was) {
            e.getEntityData()
                .setInteger(FROZEN, now);
        }
        IAttributeInstance speed = e.getEntityAttribute(SharedMonsterAttributes.movementSpeed);
        if (speed != null) {
            AttributeModifier old = speed.getModifier(SLOW);
            if (old != null) {
                speed.removeModifier(old);
            }
            if (now > 0) {
                speed.applyModifier(
                    new AttributeModifier(SLOW, "Powder snow slow", -0.05D * now / TICKS_TO_FREEZE, 0).setSaved(false));
            }
        }
        if (!e.worldObj.isRemote && e.ticksExisted % 40 == 0 && now >= TICKS_TO_FREEZE && can) {
            boolean extra = com.futureold.entity.EntityTags.is(e, "freeze_hurts_extra_types");
            // 26.4: 1.5 under the freezing effect (FreezingMobEffect.DAMAGE_VALUE), times 5 for the extra types
            float damage = effect ? 1.5F : 1.0F;
            hurting = e;
            e.attackEntityFrom(FREEZE, extra ? damage * 5.0F : damage);
            hurting = null;
        }
    }

}
