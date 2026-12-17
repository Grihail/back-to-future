package com.futureold.item;

import java.io.InputStream;
import java.io.InputStreamReader;
import java.util.Collections;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.WeakHashMap;

import net.minecraft.enchantment.Enchantment;
import net.minecraft.enchantment.EnchantmentHelper;
import net.minecraft.enchantment.EnumEnchantmentType;
import net.minecraft.entity.Entity;
import net.minecraft.entity.EntityLivingBase;
import net.minecraft.entity.SharedMonsterAttributes;
import net.minecraft.entity.ai.attributes.AttributeModifier;
import net.minecraft.entity.ai.attributes.IAttributeInstance;
import net.minecraft.entity.player.EntityPlayer;
import net.minecraft.item.ItemArmor;
import net.minecraft.item.ItemStack;
import net.minecraft.util.MathHelper;
import net.minecraftforge.event.entity.living.LivingEvent;

import com.futureold.FixedIds;
import com.futureold.FutureOld;
import com.futureold.block.ModBlocks;
import com.futureold.entity.Elytra;
import com.google.gson.Gson;

import cpw.mods.fml.common.eventhandler.SubscribeEvent;

/**
 * 26.3's Soul Speed (enchantment/soul_speed.json): boots only (enchantable/foot_armor), levels 1 to 3, weight 1,
 * costs 10 + 10 a level to 25 + 10 a level; a treasure (not from the enchanting table, nor on its books: piglins'
 * bartering gives it). What it does, of the boots' level:
 * <ul>
 * <li>location_changed (each time its block changes; gone when the boots are): not riding, while not flying and on
 * soul_speed_blocks (soul sand, soul soil) - or, once on, while off the ground - its speed is 0.0405 more (0.0105 a
 * level more) and its movement efficiency 1 (soul sand does not slow it: MixinBlockSoulSand); on the ground on them,
 * a chance of 0.04 a level that the boots take a use;</li>
 * <li>tick, every 5 ticks it walks on them on the ground (not flying): a soul particle at its feet thrown back from its
 * movement (the client's), and 35 times in 100 the soul escape sound (0.6, pitch 0.6 to 1).</li>
 * </ul>
 * Its id (FixedIds) is the first free one from 90 (1.7.10's enchantments are numbered), after the crossbow's.
 */
public final class SoulSpeed extends Enchantment {

    /** The speed modifier's id (26.3's "minecraft:enchantment.soul_speed"). */
    public static final UUID MODIFIER = UUID.fromString("87f46a96-686f-4796-b035-22e16ee9e038");

    public static Enchantment SOUL_SPEED;

    private SoulSpeed(int id) {
        super(id, 1, EnumEnchantmentType.armor_feet);
        setName(FutureOld.MOD_ID + ".soul_speed");
    }

    /** Call in pre-init after the crossbow's. */
    public static void register() {
        int id = FixedIds.enchantment("soul_speed");
        if (id >= 0) {
            SOUL_SPEED = new SoulSpeed(id);
        }
    }

    @Override
    public int getMaxLevel() {
        return 3;
    }

    @Override
    public int getMinEnchantability(int level) {
        return 10 + (level - 1) * 10;
    }

    @Override
    public int getMaxEnchantability(int level) {
        return 25 + (level - 1) * 10;
    }

    /** foot_armor: boots. */
    @Override
    public boolean canApply(ItemStack stack) {
        return stack.getItem() instanceof ItemArmor && ((ItemArmor) stack.getItem()).armorType == 3;
    }

    /** A treasure: never from the table. */
    @Override
    public boolean canApplyAtEnchantingTable(ItemStack stack) {
        return false;
    }

    @Override
    public boolean isAllowedOnBooks() {
        return false;
    }

    // ------------------------------------------------------------------ what it does

    private static final class Data {

        /** soul_speed_blocks (references). */
        List<String> blocks = Collections.emptyList();
    }

    private static Data data;

    private static Data data() {
        if (data == null) {
            try (InputStream in = SoulSpeed.class.getResourceAsStream("/assets/futureold/soul_speed.json")) {
                data = new Gson().fromJson(new InputStreamReader(in, "UTF-8"), Data.class);
            } catch (Exception e) {
                FutureOld.LOGGER.error("soul_speed.json", e);
                data = new Data();
            }
        }
        return data;
    }

    /** The level on its boots. */
    public static int level(EntityLivingBase e) {
        ItemStack boots = e.getEquipmentInSlot(1);
        return SOUL_SPEED == null || boots == null ? 0
            : EnchantmentHelper.getEnchantmentLevel(SOUL_SPEED.effectId, boots);
    }

    /** movement_affected_by soul_speed_blocks: the block 0.5 under its feet (getBlockPosBelowThatAffectsMyMovement). */
    public static boolean onSoulBlock(Entity e) {
        return ModBlocks.isAnyBlock(
            data().blocks,
            e.worldObj,
            MathHelper.floor_double(e.posX),
            MathHelper.floor_double(e.boundingBox.minY - 0.5000001D),
            MathHelper.floor_double(e.posZ));
    }

    /** is_flying: a creative player flying, or gliding. */
    private static boolean flying(EntityLivingBase e) {
        return e instanceof EntityPlayer && ((EntityPlayer) e).capabilities.isFlying || Elytra.isFlying(e);
    }

    /** Its movement efficiency is 1 (the speed modifier is on): soul sand does not slow it. */
    public static boolean efficient(Entity e) {
        if (!(e instanceof EntityLivingBase)) {
            return false;
        }
        IAttributeInstance speed = ((EntityLivingBase) e).getEntityAttribute(SharedMonsterAttributes.movementSpeed);
        return speed != null && speed.getModifier(MODIFIER) != null;
    }

    /** The block each entity was last in (onChangedBlock's), as a packed key. */
    private static final Map<EntityLivingBase, Long> LAST_BLOCK = new WeakHashMap<>();

    /** Soul Speed's effects each tick of a living entity. */
    public static final class Events {

        @SubscribeEvent
        public void onLivingUpdate(LivingEvent.LivingUpdateEvent event) {
            EntityLivingBase e = event.entityLiving;
            int lvl = level(e);
            if (e.worldObj.isRemote) {
                if (lvl > 0) {
                    clientTick(e);
                }
                return;
            }
            IAttributeInstance speed = e.getEntityAttribute(SharedMonsterAttributes.movementSpeed);
            if (speed == null) {
                return;
            }
            AttributeModifier on = speed.getModifier(MODIFIER);
            if (lvl <= 0) {
                if (on != null) {
                    speed.removeModifier(on);
                }
                LAST_BLOCK.remove(e);
                return;
            }
            long block = pack(
                MathHelper.floor_double(e.posX),
                MathHelper.floor_double(e.boundingBox.minY),
                MathHelper.floor_double(e.posZ));
            Long last = LAST_BLOCK.put(e, block);
            boolean soul = onSoulBlock(e);
            if (last == null || last != block) {
                locationChanged(e, speed, on, lvl, soul);
            }
            if (e.ticksExisted % 5 == 0 && e.onGround && !flying(e) && soul && moving(e)
                && e.getRNG()
                    .nextFloat() < 0.35F) {
                e.worldObj.playSoundEffect(
                    e.posX,
                    e.boundingBox.minY,
                    e.posZ,
                    FutureOld.MOD_ID + ":particle.soul_escape",
                    0.6F,
                    0.6F + e.getRNG()
                        .nextFloat() * 0.4F);
            }
        }
    }

    /**
     * location_changed: the speed on (or kept) when its terms hold, else off; on the ground on soul blocks a chance of
     * 0.04 a level that the boots take a use.
     */
    private static void locationChanged(EntityLivingBase e, IAttributeInstance speed, AttributeModifier on, int lvl,
        boolean soul) {
        boolean active = on != null;
        boolean apply = e.ridingEntity == null && !flying(e) && (active ? soul || !e.onGround : soul);
        if (apply && !active) {
            speed.applyModifier(new AttributeModifier(MODIFIER, "enchantment.soul_speed", 0.0405D + 0.0105D * (lvl - 1), 0));
        } else if (!apply && active) {
            speed.removeModifier(on);
        }
        if (e.onGround && soul && e.getRNG()
            .nextFloat() < 0.04F * lvl) {
            ItemStack boots = e.getEquipmentInSlot(1);
            boots.damageItem(1, e);
            if (boots.stackSize <= 0) {
                e.setCurrentItemOrArmor(1, null);
            }
        }
    }

    private static long pack(int x, int y, int z) {
        return ((long) x & 0x3FFFFFFL) << 38 | ((long) z & 0x3FFFFFFL) << 12 | (long) y & 0xFFFL;
    }

    /** horizontal_speed above 0 (a step of its known movement). */
    private static boolean moving(Entity e) {
        double dx = e.posX - e.prevPosX;
        double dz = e.posZ - e.prevPosZ;
        return Math.sqrt(dx * dx + dz * dz) * 20.0D >= 9.999999747378752E-6D;
    }

    /**
     * The tick's particle (26.3's server sends it; here each client makes it): every 5 ticks on the ground on soul
     * blocks while moving, not flying - a soul (EmissiveRisingParticle) in its box sideways, 0.1 over its feet, thrown
     * back at 0.2 of its movement and up at 0.1.
     */
    private static void clientTick(EntityLivingBase e) {
        if (e.ticksExisted % 5 != 0 || !e.onGround || flying(e) || !moving(e) || !onSoulBlock(e)) {
            return;
        }
        java.util.Random r = e.getRNG();
        double x = e.posX + (r.nextDouble() - 0.5D) * e.width;
        double z = e.posZ + (r.nextDouble() - 0.5D) * e.width;
        double y = e.boundingBox.minY + 0.1D;
        FutureOld.proxy.soulParticle(e.worldObj, x, y, z, (e.posX - e.prevPosX) * -0.2D, 0.1D, (e.posZ - e.prevPosZ) * -0.2D);
    }
}
