package com.futureold.entity;

import net.minecraft.entity.Entity;
import net.minecraft.entity.EntityLivingBase;
import net.minecraft.entity.item.EntityItem;
import net.minecraft.entity.player.EntityPlayer;
import net.minecraft.entity.projectile.EntityArrow;
import net.minecraft.item.ItemArmor;
import net.minecraft.item.ItemStack;
import net.minecraft.nbt.NBTTagCompound;
import net.minecraft.nbt.NBTTagList;
import net.minecraft.util.DamageSource;
import net.minecraft.util.MathHelper;
import net.minecraft.util.MovingObjectPosition;
import net.minecraft.util.Vec3;
import net.minecraft.world.World;

import com.futureold.FutureOld;
import com.futureold.item.ModItems;

/**
 * The armor stand, as 26.3's ArmorStand with Bedrock Edition's arms and poses: it wears armor and holds items in
 * its hands (any item that is not worn goes to the hand of the half clicked, swapping what it held; an empty hand
 * takes it back from there; the player's off hand's item goes to its off hand when there is nothing to take). A sneaking use steps to its next pose, and a
 * redstone signal at its feet sets the pose of its strength when it changes (Bedrock's 13 poses,
 * entity/ArmorStandPoses). Using armor on it puts it on (swapping what it wore); an empty hand takes off the piece at the height
 * clicked (feet, legs, chest, head, else the held item). Two hits in quick succession break it, dropping it and what
 * it had; the first only shakes it. Fire wears it down; arrows and explosions break it, /kill removes it, and
 * nothing else does: it is not alive (no effects, no death by health: other mods' radiation and digamma).
 * Equipment: 0 the hand, 1 feet, 2 legs, 3 chest, 4 head.
 */
public class EntityArmorStand extends EntityLivingBase implements OffhandMob {

    private static final int DATA_POSE = 20;
    private static final int DATA_OFFHAND = 21;

    private final ItemStack[] equipment = new ItemStack[5];
    /** The redstone signal at its feet last seen (-1: not yet), to set the pose when it changes. */
    private int lastSignal = -1;
    /** World time of the last hit, for the second hit and the shake. */
    public long lastHit;
    /** What fire has left of it (26.3's health: 20, broken at 0.5); not the entity's health, which never drops. */
    private float fireHealth = 20.0F;

    public EntityArmorStand(World world) {
        super(world);
        setSize(0.5F, 1.975F);
    }

    public EntityArmorStand(World world, double x, double y, double z, float yaw) {
        this(world);
        setLocationAndAngles(x, y, z, yaw, 0.0F);
        this.renderYawOffset = this.prevRenderYawOffset = this.rotationYawHead = this.prevRotationYawHead = yaw;
    }

    @Override
    protected void entityInit() {
        super.entityInit();
        this.dataWatcher.addObject(DATA_POSE, (byte) 0);
        this.dataWatcher.addObjectByDataType(DATA_OFFHAND, 5);
    }

    /** Its off hand (26.3's OFFHAND slot; 1.7.10's entities have none), drawn in its left hand. */
    @Override
    public ItemStack getOffhand() {
        return this.dataWatcher.getWatchableObjectItemStack(DATA_OFFHAND);
    }

    @Override
    public void setOffhand(ItemStack stack) {
        this.dataWatcher.updateObject(DATA_OFFHAND, stack);
        this.dataWatcher.setObjectWatched(DATA_OFFHAND);
    }

    public int getPose() {
        return this.dataWatcher.getWatchableObjectByte(DATA_POSE);
    }

    public void setPose(int pose) {
        this.dataWatcher.updateObject(DATA_POSE, (byte) (pose % ArmorStandPoses.COUNT));
    }

    @Override
    public ItemStack getHeldItem() {
        return this.equipment[0];
    }

    @Override
    public ItemStack getEquipmentInSlot(int slot) {
        return this.equipment[slot];
    }

    @Override
    public void setCurrentItemOrArmor(int slot, ItemStack stack) {
        this.equipment[slot] = stack;
    }

    @Override
    public ItemStack[] getLastActiveItems() {
        return this.equipment;
    }

    @Override
    public boolean canBePushed() {
        return false;
    }

    @Override
    protected void collideWithEntity(Entity e) {}

    @Override
    public boolean canBeCollidedWith() {
        return !this.isDead;
    }

    @Override
    public void onUpdate() {
        super.onUpdate();
        // It does not turn by itself
        this.renderYawOffset = this.prevRenderYawOffset = this.rotationYaw;
        this.rotationYawHead = this.prevRotationYawHead = this.rotationYaw;
        if (!this.worldObj.isRemote) {
            int signal = this.worldObj.getStrongestIndirectPower(
                MathHelper.floor_double(this.posX),
                MathHelper.floor_double(this.posY),
                MathHelper.floor_double(this.posZ));
            if (this.lastSignal >= 0 && signal != this.lastSignal) {
                setPose(ArmorStandPoses.forSignal(signal));
            }
            this.lastSignal = signal;
        }
    }

    @Override
    protected boolean isAIEnabled() {
        return false;
    }

    // ------------------------------------------------------------------ using it

    /** 26.3's getClickedSlot: by the height of the click on it. */
    private int slotAt(double h) {
        if (h >= 0.1D && h < 0.55D && this.equipment[1] != null) {
            return 1;
        }
        if (h >= 0.9D && h < 1.6D && this.equipment[3] != null) {
            return 3;
        }
        if (h >= 0.4D && h < 1.2D && this.equipment[2] != null) {
            return 2;
        }
        if (h >= 1.6D && this.equipment[4] != null) {
            return 4;
        }
        return 0;
    }

    /** The point on the stand the player looks at, or null. */
    private Vec3 clickedPoint(EntityPlayer player) {
        Vec3 eye = Vec3.createVectorHelper(player.posX, player.posY + player.getEyeHeight(), player.posZ);
        Vec3 look = player.getLook(1.0F);
        Vec3 end = eye.addVector(look.xCoord * 5, look.yCoord * 5, look.zCoord * 5);
        MovingObjectPosition hit = this.boundingBox.calculateIntercept(eye, end);
        return hit == null ? null : hit.hitVec;
    }

    /** The slot of a piece of armor (1 feet .. 4 head), or 0. */
    private static int armorSlot(ItemStack stack) {
        if (stack.getItem() instanceof ItemArmor) {
            return 4 - ((ItemArmor) stack.getItem()).armorType;
        }
        for (int type = 0; type < 4; type++) {
            if (stack.getItem()
                .isValidArmor(stack, type, null)) {
                return 4 - type;
            }
        }
        return 0;
    }

    @Override
    public boolean interactFirst(EntityPlayer player) {
        if (this.worldObj.isRemote) {
            return true;
        }
        if (player.isSneaking()) {
            // Bedrock: a sneaking use, the next pose
            setPose(getPose() + 1);
            return true;
        }
        ItemStack held = player.getCurrentEquippedItem();
        Vec3 hit = clickedPoint(player);
        // Its left half (its left arm's side, as it faces) is its off hand's
        boolean leftSide = hit != null && leftOf(hit);
        if (held == null) {
            int slot = slotAt(hit == null ? 1.0D : hit.yCoord - this.posY);
            if (slot == 0 && (leftSide || this.equipment[0] == null) && getOffhand() != null) {
                ItemStack off = getOffhand();
                setOffhand(null);
                player.inventory.setInventorySlotContents(player.inventory.currentItem, off);
                return true;
            }
            if (this.equipment[slot] != null) {
                player.inventory.setInventorySlotContents(player.inventory.currentItem, this.equipment[slot]);
                this.equipment[slot] = null;
                return true;
            }
            // Nothing to take: the player's off hand's item into its off hand (26.3's use with the off hand)
            ItemStack playerOff = com.grihail.modernposes.api.ModernHands.offhandEnabled()
                ? com.grihail.modernposes.api.ModernHands.getOffhand(player)
                : null;
            if (playerOff != null) {
                ItemStack[] put = put(player, getOffhand(), playerOff);
                if (put != null) {
                    setOffhand(put[0]);
                    com.grihail.modernposes.api.ModernHands.setOffhand(player, put[1]);
                    return true;
                }
            }
            return false;
        }
        int slot = armorSlot(held);
        if (slot == 0 && leftSide) {
            // Anything not worn, clicked on its left half: its off hand
            ItemStack[] put = put(player, getOffhand(), held);
            if (put == null) {
                return false;
            }
            setOffhand(put[0]);
            player.inventory.setInventorySlotContents(player.inventory.currentItem, put[1]);
            return true;
        }
        ItemStack[] put = put(player, this.equipment[slot], held);
        if (put == null) {
            return false;
        }
        this.equipment[slot] = put[0];
        player.inventory.setInventorySlotContents(player.inventory.currentItem, put[1]);
        return true;
    }

    /** Whether a point on it is on its left (its left arm's side as it faces: yaw 0 faces south, its left east). */
    private boolean leftOf(Vec3 p) {
        float yaw = this.rotationYaw * (float) Math.PI / 180.0F;
        double dx = p.xCoord - this.posX;
        double dz = p.zCoord - this.posZ;
        return dx * MathHelper.cos(yaw) + dz * MathHelper.sin(yaw) > 0.0D;
    }

    /**
     * 26.3's swapItem: what a slot holding {@code worn} gets of the player's {@code stack}, and what the player's hand
     * keeps then; null if nothing changes (more than one in hand while the slot holds something). In creative mode
     * an empty slot takes a copy of one.
     */
    private static ItemStack[] put(EntityPlayer player, ItemStack worn, ItemStack stack) {
        if (player.capabilities.isCreativeMode && worn == null) {
            ItemStack one = stack.copy();
            one.stackSize = 1;
            return new ItemStack[] { one, stack };
        }
        if (stack.stackSize <= 1) {
            return new ItemStack[] { stack, worn };
        }
        if (worn != null) {
            return null;
        }
        ItemStack one = stack.splitStack(1);
        return new ItemStack[] { one, stack };
    }

    // ------------------------------------------------------------------ breaking it

    @Override
    public boolean attackEntityFrom(DamageSource source, float amount) {
        if (this.worldObj.isRemote || this.isDead || isEntityInvulnerable()) {
            return false;
        }
        if (source == DamageSource.outOfWorld) {
            setDead();
            return false;
        }
        if (source.isExplosion()) {
            breakAndDrop();
            return false;
        }
        if (source.isFireDamage()) {
            // Fire wears it down a little at a time (26.3's causeDamage on its health)
            float health = this.fireHealth - (isBurning() ? 0.15F : 4.0F);
            if (health <= 0.5F) {
                breakAndDrop();
            } else {
                this.fireHealth = health;
            }
            return false;
        }
        Entity by = source.getEntity();
        if (source.getSourceOfDamage() instanceof EntityArrow) {
            breakAndDrop();
            return false;
        }
        if (!(by instanceof EntityPlayer)) {
            return false;
        }
        if (((EntityPlayer) by).capabilities.isCreativeMode) {
            playBreakSound();
            setDead();
            return false;
        }
        long now = this.worldObj.getTotalWorldTime();
        if (now - this.lastHit > 5L) {
            this.lastHit = now;
            this.worldObj.setEntityState(this, (byte) 32);
            this.worldObj.playSoundAtEntity(this, FutureOld.MOD_ID + ":entity.armor_stand.hit", 1.0F, 1.0F);
        } else {
            breakAndDrop();
        }
        return true;
    }

    /**
     * Not alive: only what breaks it above (and /kill) removes it. Other mods that kill by setting the health to 0
     * and calling onDeath, or cut the max health by an attribute (NTM's radiation over 1000 and digamma), do nothing
     * to it: its health stays at its max, it does not die, and it is "alive" while it is in the world.
     */
    @Override
    public void setHealth(float health) {
        super.setHealth(getMaxHealth());
    }

    @Override
    public void onDeath(DamageSource source) {}

    @Override
    protected void onDeathUpdate() {
        this.deathTime = 0;
        super.setHealth(getMaxHealth());
    }

    @Override
    public boolean isEntityAlive() {
        return !this.isDead;
    }

    /** 26.3's ArmorStand.isAffectedByPotions: no effects. */
    @Override
    public boolean isPotionApplicable(net.minecraft.potion.PotionEffect effect) {
        return false;
    }

    @Override
    public void handleHealthUpdate(byte id) {
        if (id == 32) {
            this.lastHit = this.worldObj.getTotalWorldTime();
        } else {
            super.handleHealthUpdate(id);
        }
    }

    private void playBreakSound() {
        this.worldObj.playSoundAtEntity(this, FutureOld.MOD_ID + ":entity.armor_stand.break", 1.0F, 1.0F);
    }

    /** The middle click: the stand itself, as 26.3's getPickResult. */
    @Override
    public ItemStack getPickedResult(MovingObjectPosition target) {
        return ModItems.stack("armor_stand", 1);
    }

    private void breakAndDrop() {
        playBreakSound();
        drop(ModItems.stack("armor_stand", 1));
        for (int i = 0; i < this.equipment.length; i++) {
            drop(this.equipment[i]);
            this.equipment[i] = null;
        }
        drop(getOffhand());
        setOffhand(null);
        setDead();
    }

    private void drop(ItemStack stack) {
        if (stack != null) {
            EntityItem item = new EntityItem(this.worldObj, this.posX, this.posY + 0.5D, this.posZ, stack);
            item.delayBeforeCanPickup = 10;
            this.worldObj.spawnEntityInWorld(item);
        }
    }

    @Override
    protected String getHurtSound() {
        return null;
    }

    @Override
    protected String getDeathSound() {
        return null;
    }

    @Override
    protected void fall(float distance) {}

    // ------------------------------------------------------------------ saving

    @Override
    public void writeEntityToNBT(NBTTagCompound tag) {
        super.writeEntityToNBT(tag);
        NBTTagList list = new NBTTagList();
        for (ItemStack s : this.equipment) {
            NBTTagCompound c = new NBTTagCompound();
            if (s != null) {
                s.writeToNBT(c);
            }
            list.appendTag(c);
        }
        tag.setTag("Equipment", list);
        tag.setInteger("Pose", getPose());
        if (getOffhand() != null) {
            tag.setTag("Offhand", getOffhand().writeToNBT(new NBTTagCompound()));
        }
        tag.setInteger("LastSignal", this.lastSignal);
        tag.setFloat("FireHealth", this.fireHealth);
    }

    @Override
    public void readEntityFromNBT(NBTTagCompound tag) {
        // Saved before FireHealth: fire wore down the entity's health
        this.fireHealth = tag.hasKey("FireHealth") ? tag.getFloat("FireHealth")
            : tag.hasKey("HealF") ? Math.max(0.6F, tag.getFloat("HealF")) : 20.0F;
        super.readEntityFromNBT(tag);
        NBTTagList list = tag.getTagList("Equipment", 10);
        for (int i = 0; i < this.equipment.length && i < list.tagCount(); i++) {
            this.equipment[i] = ItemStack.loadItemStackFromNBT(list.getCompoundTagAt(i));
        }
        setPose(tag.getInteger("Pose"));
        if (tag.hasKey("Offhand", 10)) {
            setOffhand(ItemStack.loadItemStackFromNBT(tag.getCompoundTag("Offhand")));
        }
        this.lastSignal = tag.hasKey("LastSignal") ? tag.getInteger("LastSignal") : -1;
    }

}
