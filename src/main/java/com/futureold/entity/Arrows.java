package com.futureold.entity;

import java.util.ArrayList;
import java.util.List;

import net.minecraft.block.BlockDispenser;
import net.minecraft.dispenser.BehaviorProjectileDispense;
import net.minecraft.dispenser.IBlockSource;
import net.minecraft.dispenser.IPosition;
import net.minecraft.entity.Entity;
import net.minecraft.entity.EntityLivingBase;
import net.minecraft.entity.IProjectile;
import net.minecraft.entity.player.EntityPlayer;
import net.minecraft.entity.projectile.EntityArrow;
import net.minecraft.init.Items;
import net.minecraft.item.Item;
import net.minecraft.item.ItemStack;
import net.minecraft.nbt.NBTTagCompound;
import net.minecraft.nbt.NBTTagList;
import net.minecraft.potion.Potion;
import net.minecraft.potion.PotionEffect;
import net.minecraft.util.MathHelper;
import net.minecraft.world.World;

import com.futureold.item.ItemTippedArrow;
import com.futureold.item.ModItems;
import com.grihail.modernposes.api.ModernHands;

/** 26.3 arrows on EntityArrow: pickup item, potion effects, colored particles, bow ammo search. */
public final class Arrows {

    /** Items.TIPPED_ARROW's POTION_DURATION_SCALE. */
    public static final float TIPPED_DURATION_SCALE = 0.125F;
    /** Arrow.EXPOSED_POTION_DECAY_TIME. */
    public static final int EXPOSED_POTION_DECAY_TIME = 600;
    /** Arrow.EVENT_POTION_PUFF. */
    public static final byte EVENT_POTION_PUFF = 0;
    /** The arrow's effect color in its watcher (1.7.10's arrow has 16). */
    public static final int COLOR_WATCHER = 17;

    private Arrows() {}

    /** What MixinEntityArrow gives every arrow. */
    public interface Tippable {

        ItemStack futureold$pickup();

        void futureold$setPickup(ItemStack stack);

        int futureold$color();

        boolean futureold$inGround();

        /** AbstractArrow.setSoundEvent: its hit sound (null: 1.7.10's random.bowhit). */
        void futureold$setHitSound(String sound);

        /** AbstractArrow.setPierceLevel (synced: the client lets it through too). */
        void futureold$setPierceLevel(int level);

        int futureold$pierceLevel();

        /** AbstractArrow.firedFromWeapon: the crossbow it was shot from (killed_by_arrow; not saved). */
        void futureold$setWeapon(ItemStack weapon);
    }

    /** The arrow's pierce level in its watcher. */
    public static final int PIERCE_WATCHER = 18;

    // ------------------------------------------------------------------ the potion contents

    /** ArrowItem/SpectralArrowItem: an arrow item (the tag arrows). */
    public static boolean isArrow(ItemStack s) {
        if (s == null) {
            return false;
        }
        Item i = s.getItem();
        return i == Items.arrow || i instanceof ItemTippedArrow || ModItems.is(s, "spectral_arrow");
    }

    /** getDefaultPickupItem: the spectral arrow's own, 1.7.10's arrow for the rest. */
    public static ItemStack defaultPickup(EntityArrow arrow) {
        if (arrow instanceof EntitySpectralArrow) {
            ItemStack s = ModItems.stack("spectral_arrow", 1);
            if (s != null) {
                return s;
            }
        }
        return new ItemStack(Items.arrow);
    }

    /** Whether an item has potion contents (PotionContents is not EMPTY): a tipped arrow, or custom effects. */
    public static boolean hasContents(ItemStack s) {
        return s != null && (s.getItem() instanceof ItemTippedArrow || s.hasTagCompound() && s.getTagCompound()
            .hasKey("CustomPotionEffects", 9));
    }

    /** POTION_DURATION_SCALE of an item: the tipped arrow's eighth, 1 for the rest. */
    public static float durationScale(ItemStack s) {
        return s != null && s.getItem() instanceof ItemTippedArrow ? TIPPED_DURATION_SCALE : 1.0F;
    }

    /** PotionContents.getAllEffects: the potion's (a tipped arrow's damage), then the custom ones. */
    @SuppressWarnings("unchecked")
    public static List<PotionEffect> effects(ItemStack s) {
        List<PotionEffect> out = new ArrayList<>();
        if (s == null) {
            return out;
        }
        if (s.getItem() instanceof ItemTippedArrow) {
            List<PotionEffect> base = Items.potionitem.getEffects(s.getItemDamage());
            if (base != null) {
                out.addAll(base);
            }
        }
        if (s.hasTagCompound() && s.getTagCompound()
            .hasKey("CustomPotionEffects", 9)) {
            NBTTagList list = s.getTagCompound()
                .getTagList("CustomPotionEffects", 10);
            for (int i = 0; i < list.tagCount(); i++) {
                PotionEffect e = PotionEffect.readCustomPotionEffectFromNBT(list.getCompoundTagAt(i));
                if (e != null) {
                    out.add(e);
                }
            }
        }
        return out;
    }

    /** PotionContents.withEffectAdded on an item: one more custom effect. */
    public static void addEffect(ItemStack s, PotionEffect effect) {
        if (!s.hasTagCompound()) {
            s.setTagCompound(new NBTTagCompound());
        }
        NBTTagCompound tag = s.getTagCompound();
        NBTTagList list = tag.hasKey("CustomPotionEffects", 9) ? tag.getTagList("CustomPotionEffects", 10)
            : new NBTTagList();
        list.appendTag(effect.writeCustomPotionEffectToNBT(new NBTTagCompound()));
        tag.setTag("CustomPotionEffects", list);
    }

    /** Arrow.addEffect: an effect added to an arrow's contents (its color too). */
    public static void addEffect(EntityArrow arrow, PotionEffect effect) {
        Tippable t = (Tippable) arrow;
        ItemStack pickup = t.futureold$pickup()
            .copy();
        addEffect(pickup, effect);
        t.futureold$setPickup(pickup);
    }

    /** Arrow particle color from its potion effects, or -1 without any. */
    public static int color(ItemStack s) {
        if (!hasContents(s)) {
            return -1;
        }
        return 0xFF000000 | mixedColor(effects(s), Potions.WATER_COLOR);
    }

    /** PotionContents.getColorOptional (the visible effects; 1.7.10's are all), or the default. */
    public static int mixedColor(List<PotionEffect> effects, int otherwise) {
        int r = 0;
        int g = 0;
        int b = 0;
        int total = 0;
        for (PotionEffect e : effects) {
            Potion p = Potion.potionTypes[e.getPotionID()];
            if (p == null) {
                continue;
            }
            int c = p.getLiquidColor();
            int w = e.getAmplifier() + 1;
            r += w * (c >> 16 & 0xFF);
            g += w * (c >> 8 & 0xFF);
            b += w * (c & 0xFF);
            total += w;
        }
        return total == 0 ? otherwise & 0xFFFFFF : (r / total) << 16 | (g / total) << 8 | b / total;
    }

    /** Applies the arrow's effects to the target at their scaled duration. */
    public static void postHurt(EntityArrow arrow, EntityLivingBase target) {
        ItemStack pickup = ((Tippable) arrow).futureold$pickup();
        float scale = durationScale(pickup);
        Entity source = arrow.shootingEntity != null ? arrow.shootingEntity : arrow;
        for (PotionEffect e : effects(pickup)) {
            Potion p = Potion.potionTypes[e.getPotionID()];
            if (p == null) {
                continue;
            }
            if (p.isInstant()) {
                p.affectEntity(
                    source instanceof EntityLivingBase ? (EntityLivingBase) source : null,
                    target,
                    e.getAmplifier(),
                    1.0D);
            } else {
                int duration = Math.max(MathHelper.floor_float(e.getDuration() * scale), 1);
                target.addPotionEffect(new PotionEffect(e.getPotionID(), duration, e.getAmplifier(), e.getIsAmbient()));
            }
        }
        if (arrow instanceof EntitySpectralArrow) {
            ((EntitySpectralArrow) arrow).glow(target);
        }
    }

    /** Arrow.tick (client): its color's particles, 1 every 5 ticks in the ground, 2 a tick flying. */
    public static void particles(EntityArrow arrow, boolean inGround, int inGroundTime) {
        int color = ((Tippable) arrow).futureold$color();
        if (color == -1) {
            return;
        }
        int amount = inGround ? inGroundTime % 5 == 0 ? 1 : 0 : 2;
        for (int i = 0; i < amount; i++) {
            spawnColored(arrow, color);
        }
    }

    /** Arrow.handleEntityEvent(0): 20 particles of its color. */
    public static void puff(EntityArrow arrow) {
        int color = ((Tippable) arrow).futureold$color();
        if (color != -1) {
            for (int i = 0; i < 20; i++) {
                spawnColored(arrow, color);
            }
        }
    }

    /** ENTITY_EFFECT of a color at getRandomX(0.5), getRandomY(), getRandomZ(0.5): 1.7.10's mobSpell. */
    private static void spawnColored(EntityArrow a, int color) {
        World w = a.worldObj;
        double x = a.posX + a.width * (2.0D * w.rand.nextDouble() - 1.0D) * 0.5D;
        double y = a.boundingBox.minY + a.height * w.rand.nextDouble();
        double z = a.posZ + a.width * (2.0D * w.rand.nextDouble() - 1.0D) * 0.5D;
        w.spawnParticle(
            "mobSpell",
            x,
            y,
            z,
            (color >> 16 & 0xFF) / 255.0D,
            (color >> 8 & 0xFF) / 255.0D,
            (color & 0xFF) / 255.0D);
    }

    /** Arrow.tick (server): in the ground long enough, its effects are gone (the puff), the pickup a plain arrow. */
    public static void decay(EntityArrow arrow, boolean inGround, int inGroundTime) {
        Tippable t = (Tippable) arrow;
        if (inGround && inGroundTime != 0 && hasContents(t.futureold$pickup()) && inGroundTime >= EXPOSED_POTION_DECAY_TIME) {
            arrow.worldObj.setEntityState(arrow, EVENT_POTION_PUFF);
            t.futureold$setPickup(new ItemStack(Items.arrow));
        }
    }

    // ------------------------------------------------------------------ the bow's ammunition

    /** Where an arrow to shoot is: the off hand, an inventory slot, or none (creative's own). */
    public static final class Ammo {

        public static final int OFFHAND = -1;
        public static final int CREATIVE = -2;

        public final ItemStack stack;
        public final int slot;

        Ammo(ItemStack stack, int slot) {
            this.stack = stack;
            this.slot = slot;
        }
    }

    /** Bow ammo: off hand, then inventory, then a plain arrow in creative. */
    public static Ammo findAmmo(EntityPlayer player) {
        ItemStack off = ModernHands.offhandEnabled() ? ModernHands.getOffhand(player) : null;
        if (isArrow(off)) {
            return new Ammo(off, Ammo.OFFHAND);
        }
        ItemStack[] inv = player.inventory.mainInventory;
        for (int i = 0; i < inv.length; i++) {
            if (isArrow(inv[i])) {
                return new Ammo(inv[i], i);
            }
        }
        return player.capabilities.isCreativeMode ? new Ammo(new ItemStack(Items.arrow), Ammo.CREATIVE) : null;
    }

    /** ProjectileWeaponItem.useAmmo: one of it taken from where it is. */
    public static void consume(EntityPlayer player, Ammo ammo) {
        if (ammo == null || ammo.slot == Ammo.CREATIVE) {
            return;
        }
        ammo.stack.stackSize--;
        if (ammo.stack.stackSize <= 0) {
            if (ammo.slot == Ammo.OFFHAND) {
                ModernHands.setOffhand(player, null);
            } else {
                player.inventory.mainInventory[ammo.slot] = null;
            }
        }
    }

    /** Whether the ammunition is spared (BowItem: creative, or infinity on a plain arrow). */
    public static boolean spared(EntityPlayer player, boolean infinity, Ammo ammo) {
        return player.capabilities.isCreativeMode || infinity && ammo != null && ammo.stack.getItem() == Items.arrow;
    }

    /** ArrowItem.createArrow: the arrow of the ammunition (a spectral one of its kind), its item one of it. */
    public static EntityArrow create(World world, EntityLivingBase shooter, float velocity, ItemStack ammo) {
        EntityArrow arrow = ModItems.is(ammo, "spectral_arrow") ? new EntitySpectralArrow(world, shooter, velocity)
            : new EntityArrow(world, shooter, velocity);
        if (ammo != null) {
            ItemStack one = ammo.copy();
            one.stackSize = 1;
            ((Tippable) arrow).futureold$setPickup(one);
        }
        return arrow;
    }

    // ------------------------------------------------------------------ dispensers

    /** ArrowItem/SpectralArrowItem.asProjectile from a dispenser: picked up as the item (ALLOWED). */
    public static void registerDispensing() {
        Behavior behavior = new Behavior();
        ItemStack spectral = ModItems.stack("spectral_arrow", 1);
        ItemStack tipped = ModItems.stack("tipped_arrow", 1);
        if (spectral != null) {
            BlockDispenser.dispenseBehaviorRegistry.putObject(spectral.getItem(), behavior);
        }
        if (tipped != null) {
            BlockDispenser.dispenseBehaviorRegistry.putObject(tipped.getItem(), behavior);
        }
    }

    /** 1.7.10's arrow dispensing (power 1.1, uncertainty 6), with the dispensed item. */
    private static final class Behavior extends BehaviorProjectileDispense {

        private ItemStack dispensing;

        @Override
        public ItemStack dispenseStack(IBlockSource source, ItemStack stack) {
            this.dispensing = stack;
            try {
                return super.dispenseStack(source, stack);
            } finally {
                this.dispensing = null;
            }
        }

        @Override
        protected IProjectile getProjectileEntity(World world, IPosition pos) {
            EntityArrow arrow = ModItems.is(this.dispensing, "spectral_arrow")
                ? new EntitySpectralArrow(world, pos.getX(), pos.getY(), pos.getZ())
                : new EntityArrow(world, pos.getX(), pos.getY(), pos.getZ());
            arrow.canBePickedUp = 1;
            if (this.dispensing != null) {
                ItemStack one = this.dispensing.copy();
                one.stackSize = 1;
                ((Tippable) arrow).futureold$setPickup(one);
            }
            return arrow;
        }
    }
}
