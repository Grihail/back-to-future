package com.futureold.entity;

import java.util.ArrayList;
import java.util.List;

import net.minecraft.block.Block;
import net.minecraft.block.BlockCauldron;
import net.minecraft.block.BlockHopper;
import net.minecraft.block.material.Material;
import net.minecraft.entity.Entity;
import net.minecraft.entity.EntityLiving;
import net.minecraft.entity.effect.EntityLightningBolt;
import net.minecraft.entity.item.EntityItem;
import net.minecraft.entity.player.EntityPlayer;
import net.minecraft.init.Blocks;
import net.minecraft.item.ItemStack;
import net.minecraft.nbt.NBTTagCompound;
import net.minecraft.util.AxisAlignedBB;
import net.minecraft.util.DamageSource;
import net.minecraft.util.MathHelper;
import net.minecraft.util.MovingObjectPosition;
import net.minecraft.util.Vec3;
import net.minecraft.world.World;

import com.futureold.FutureOld;
import com.futureold.block.BlockComposter;
import com.futureold.compat.Height;
import com.futureold.item.ModItems;

/**
 * The cushion, as 26.3's Cushion: a pad of 1 x 0.25 resting on whatever is under it at any height (the top it was set
 * on), turned the way its placer looked in steps of 90 degrees. Using it sits on it (one at a time); sneaking gets up.
 * A hit, fire, lava or lightning breaks it, dropping it (not to a player in creative); so does being moved (a piston).
 * Every 100 ticks it checks it still rests on something and is not buried in full blocks, else it drops.
 */
public class EntityCushion extends Entity {

    /** 26.3's DyeColor names by id (1.7.10's wool meta). */
    public static final String[] COLORS = { "white", "orange", "magenta", "light_blue", "yellow", "lime", "pink",
        "gray", "light_gray", "cyan", "purple", "blue", "brown", "green", "red", "black" };
    private static final int COLOR = 2;
    private static final int NAME = 3;
    /** 26.3's BlockAttachedEntity: how often it checks it still rests. */
    private static final int CHECK_INTERVAL = 100;
    /** The breaking particles (client). */
    private static final byte BREAK = 60;
    private static final double SLICE = 0.015625D;

    private int ticksSinceCheck;
    /** Who sat on it last tick (server): the get-up sound when they leave. */
    private Entity sitter;

    public EntityCushion(World world) {
        super(world);
        setSize(1.0F, 0.25F);
    }

    public EntityCushion(World world, double x, double y, double z, float yaw, int color) {
        this(world);
        setLocationAndAngles(x, y, z, yaw, 0.0F);
        setColor(color);
    }

    @Override
    protected void entityInit() {
        this.dataWatcher.addObject(COLOR, (byte) 0);
        this.dataWatcher.addObject(NAME, "");
    }

    public int getColor() {
        return this.dataWatcher.getWatchableObjectByte(COLOR) & 15;
    }

    public void setColor(int color) {
        this.dataWatcher.updateObject(COLOR, (byte) (color & 15));
    }

    /** The item's name it was set with (shown when looked at, as 26.3's), or "". */
    public String getName() {
        return this.dataWatcher.getWatchableObjectString(NAME);
    }

    public void setName(String name) {
        this.dataWatcher.updateObject(NAME, name == null ? "" : name);
    }

    /** The cushion's box resting at a height. */
    public static AxisAlignedBB boxAt(double x, double y, double z) {
        return AxisAlignedBB.getBoundingBox(x - 0.5D, y, z - 0.5D, x + 0.5D, y + 0.25D, z + 0.5D);
    }

    // ------------------------------------------------------------------ resting

    /** 26.3's canBePlacedAt: it would rest there, and its bottom is not inside blocks all over. */
    public static boolean canBePlacedAt(World world, AxisAlignedBB box) {
        return wouldSurviveAt(world, box) && !isAnchorBuried(world, box);
    }

    public static boolean wouldSurviveAt(World world, AxisAlignedBB box) {
        return hasAnchorBelow(world, box) && !isCoveredBySuffocatingBlocks(world, box);
    }

    /**
     * Some block's shape (its selection box, 26.3's outline) reaches up to within 1/64 under the bottom, looking down
     * to
     * 1/8 more. Liquids have no shape.
     */
    private static boolean hasAnchorBelow(World world, AxisAlignedBB box) {
        AxisAlignedBB anchor = AxisAlignedBB.getBoundingBox(
            box.minX,
            box.minY - SLICE,
            box.minZ,
            Math.nextDown(box.maxX),
            box.minY,
            Math.nextDown(box.maxZ));
        for (int x = floor(anchor.minX); x <= floor(anchor.maxX); x++) {
            for (int z = floor(anchor.minZ); z <= floor(anchor.maxZ); z++) {
                for (int y = floor(anchor.minY - 0.125D); y <= floor(anchor.maxY); y++) {
                    Block b = world.getBlock(x, y, z);
                    if (b.getMaterial() == Material.air || b.getMaterial()
                        .isLiquid()) {
                        continue;
                    }
                    b.setBlockBoundsBasedOnState(world, x, y, z);
                    // Block.getSelectedBoundingBoxFromPool is client-only: its box
                    AxisAlignedBB shape = AxisAlignedBB.getBoundingBox(
                        x + b.getBlockBoundsMinX(),
                        y + b.getBlockBoundsMinY(),
                        z + b.getBlockBoundsMinZ(),
                        x + b.getBlockBoundsMaxX(),
                        y + b.getBlockBoundsMaxY(),
                        z + b.getBlockBoundsMaxZ());
                    if (shape != null && shape.intersectsWith(anchor)) {
                        return true;
                    }
                }
            }
        }
        return false;
    }

    /** The bottom slice (1/64 high) is inside the blocks' collision boxes all over. */
    private static boolean isAnchorBuried(World world, AxisAlignedBB box) {
        AxisAlignedBB slice = AxisAlignedBB
            .getBoundingBox(box.minX, box.minY, box.minZ, box.maxX, box.minY + SLICE, box.maxZ)
            .contract(1.0E-7D, 1.0E-7D, 1.0E-7D);
        List<AxisAlignedBB> boxes = collisions(world, slice);
        if (boxes.isEmpty()) {
            return false;
        }
        // Covered if every cell between the boxes' faces is inside one
        double[] xs = cuts(slice.minX, slice.maxX, boxes, 0);
        double[] ys = cuts(slice.minY, slice.maxY, boxes, 1);
        double[] zs = cuts(slice.minZ, slice.maxZ, boxes, 2);
        for (int i = 0; i + 1 < xs.length; i++) {
            for (int j = 0; j + 1 < ys.length; j++) {
                for (int k = 0; k + 1 < zs.length; k++) {
                    double cx = (xs[i] + xs[i + 1]) / 2, cy = (ys[j] + ys[j + 1]) / 2, cz = (zs[k] + zs[k + 1]) / 2;
                    boolean in = false;
                    for (AxisAlignedBB b : boxes) {
                        if (cx > b.minX && cx < b.maxX && cy > b.minY && cy < b.maxY && cz > b.minZ && cz < b.maxZ) {
                            in = true;
                            break;
                        }
                    }
                    if (!in) {
                        return false;
                    }
                }
            }
        }
        return true;
    }

    private static List<AxisAlignedBB> collisions(World world, AxisAlignedBB area) {
        List<AxisAlignedBB> list = new ArrayList<>();
        for (int x = floor(area.minX); x <= floor(area.maxX); x++) {
            for (int z = floor(area.minZ); z <= floor(area.maxZ); z++) {
                for (int y = floor(area.minY) - 1; y <= floor(area.maxY); y++) {
                    world.getBlock(x, y, z)
                        .addCollisionBoxesToList(world, x, y, z, area, list, null);
                }
            }
        }
        return list;
    }

    /** The faces of the boxes along an axis (0 x, 1 y, 2 z) inside a range, with its ends, in order. */
    private static double[] cuts(double min, double max, List<AxisAlignedBB> boxes, int axis) {
        java.util.TreeSet<Double> set = new java.util.TreeSet<>();
        set.add(min);
        set.add(max);
        for (AxisAlignedBB b : boxes) {
            double lo = axis == 0 ? b.minX : axis == 1 ? b.minY : b.minZ;
            double hi = axis == 0 ? b.maxX : axis == 1 ? b.maxY : b.maxZ;
            if (lo > min && lo < max) {
                set.add(lo);
            }
            if (hi > min && hi < max) {
                set.add(hi);
            }
        }
        double[] out = new double[set.size()];
        int i = 0;
        for (double d : set) {
            out[i++] = d;
        }
        return out;
    }

    /** Every block it is in suffocates (a full, solid one). */
    private static boolean isCoveredBySuffocatingBlocks(World world, AxisAlignedBB box) {
        AxisAlignedBB in = box.contract(1.0E-7D, 1.0E-7D, 1.0E-7D);
        for (int x = floor(in.minX); x <= floor(in.maxX); x++) {
            for (int y = floor(in.minY); y <= floor(in.maxY); y++) {
                for (int z = floor(in.minZ); z <= floor(in.maxZ); z++) {
                    if (!world.getBlock(x, y, z)
                        .isNormalCube(world, x, y, z)) {
                        return false;
                    }
                }
            }
        }
        return true;
    }

    /**
     * 26.3's cushion_uses_collision_shape: cauldrons, hoppers and composters, where a cushion rests on the collision
     * (inside them) rather than on the block's outline.
     */
    public static boolean usesCollision(Block b) {
        return b instanceof BlockCauldron || b instanceof BlockHopper || b instanceof BlockComposter;
    }

    /**
     * Where a look along a direction, from a point just before the click, meets the block's collision boxes first, or
     * null (26.3's recalculateContextForSpecialCollisionShapes).
     */
    public static MovingObjectPosition hitCollision(World world, int x, int y, int z, Vec3 click, Vec3 look) {
        Vec3 from = click.addVector(-look.xCoord * 0.01D, -look.yCoord * 0.01D, -look.zCoord * 0.01D);
        Vec3 to = click.addVector(look.xCoord * 2.0D, look.yCoord * 2.0D, look.zCoord * 2.0D);
        List<AxisAlignedBB> boxes = new ArrayList<>();
        world.getBlock(x, y, z)
            .addCollisionBoxesToList(
                world,
                x,
                y,
                z,
                AxisAlignedBB.getBoundingBox(x, y, z, x + 1, y + 1, z + 1),
                boxes,
                null);
        MovingObjectPosition best = null;
        double bestDist = Double.MAX_VALUE;
        for (AxisAlignedBB b : boxes) {
            MovingObjectPosition hit = b.calculateIntercept(from, to);
            if (hit != null) {
                double d = hit.hitVec.squareDistanceTo(from);
                if (d < bestDist) {
                    bestDist = d;
                    best = hit;
                }
            }
        }
        return best;
    }

    private static int floor(double d) {
        return MathHelper.floor_double(d);
    }

    // ------------------------------------------------------------------ ticking

    @Override
    public void onUpdate() {
        // As 26.3's BlockAttachedEntity: none of an entity's usual ticking (water, lava, motion)
        this.prevPosX = this.posX;
        this.prevPosY = this.posY;
        this.prevPosZ = this.posZ;
        if (this.worldObj.isRemote) {
            return;
        }
        if (this.posY < Height.minY(this.worldObj) - 64.0D) {
            setDead();
            return;
        }
        if (this.sitter != null && this.riddenByEntity == null) {
            playSound(FutureOld.MOD_ID + ":entity.cushion.get_up", 1.0F, 1.0F);
        }
        this.sitter = this.riddenByEntity;
        if (this.ticksSinceCheck++ >= CHECK_INTERVAL) {
            this.ticksSinceCheck = 0;
            burnIfInLava();
            burnIfInFire();
            if (!this.isDead && !wouldSurviveAt(this.worldObj, this.boundingBox)) {
                breakAndDrop(null);
            }
        }
    }

    /** 26.3's destroyIfInFire: fire inside its box breaks it. */
    public void burnIfInFire() {
        if (this.isDead) {
            return;
        }
        AxisAlignedBB in = this.boundingBox.contract(1.0E-7D, 1.0E-7D, 1.0E-7D);
        for (int x = floor(in.minX); x <= floor(in.maxX); x++) {
            for (int y = floor(in.minY); y <= floor(in.maxY); y++) {
                for (int z = floor(in.minZ); z <= floor(in.maxZ); z++) {
                    if (this.worldObj.getBlock(x, y, z)
                        .getMaterial() == Material.fire) {
                        attackEntityFrom(DamageSource.inFire, 1.0F);
                        return;
                    }
                }
            }
        }
    }

    /** Lava where it is hurts it, as 26.3's fluid does at its check. */
    private void burnIfInLava() {
        int x = floor(this.posX), y = floor(this.posY), z = floor(this.posZ);
        if (this.worldObj.getBlock(x, y, z)
            .getMaterial() == Material.lava) {
            attackEntityFrom(DamageSource.lava, 4.0F);
        }
    }

    // ------------------------------------------------------------------ sitting

    @Override
    public boolean interactFirst(EntityPlayer player) {
        if (player.isSneaking() || this.riddenByEntity != null) {
            return false;
        }
        if (!this.worldObj.isRemote && player.ridingEntity != this) {
            player.mountEntity(this);
            playSound(FutureOld.MOD_ID + ":entity.cushion.sit", 1.0F, 1.0F);
        }
        return true;
    }

    /**
     * 26.3: the rider's feet 0.6 under the top (a player's vehicle attachment); 1.7.10 puts a player's feet 0.5 under
     * this.
     */
    @Override
    public double getMountedYOffset() {
        return 0.15D;
    }

    // ------------------------------------------------------------------ breaking

    @Override
    public boolean canBeCollidedWith() {
        return !this.isDead;
    }

    /** Picked by its box exactly, as 26.3's (no border). */
    @Override
    public float getCollisionBorderSize() {
        return 0.0F;
    }

    @Override
    public boolean attackEntityFrom(DamageSource source, float amount) {
        if (isEntityInvulnerable()) {
            return false;
        }
        Entity by = source.getEntity();
        if (by instanceof EntityPlayer) {
            EntityPlayer player = (EntityPlayer) by;
            if (!player.capabilities.allowEdit
                || !this.worldObj.canMineBlock(player, floor(this.posX), floor(this.posY), floor(this.posZ))) {
                return false;
            }
        }
        if (this.worldObj.isRemote) {
            return true;
        }
        if (by instanceof EntityLiving && !this.worldObj.getGameRules()
            .getGameRuleBooleanValue("mobGriefing")) {
            return false;
        }
        if (!this.isDead) {
            breakAndDrop(by);
        }
        return true;
    }

    @Override
    public void onStruckByLightning(EntityLightningBolt bolt) {
        if (!this.worldObj.isRemote && !this.isDead) {
            breakAndDrop(bolt);
        }
    }

    /** A piston's push (or anything moving it) breaks it, as 26.3's BlockAttachedEntity. */
    @Override
    public void moveEntity(double dx, double dy, double dz) {
        if (!this.worldObj.isRemote && !this.isDead && dx * dx + dy * dy + dz * dz > 0.0D) {
            breakAndDrop(null);
        }
    }

    @Override
    public void addVelocity(double dx, double dy, double dz) {
        if (!this.worldObj.isRemote && !this.isDead && dx * dx + dy * dy + dz * dz > 0.0D) {
            breakAndDrop(null);
        }
    }

    private void breakAndDrop(Entity by) {
        setDead();
        playSound(FutureOld.MOD_ID + ":entity.cushion.break", 1.0F, 1.0F);
        this.worldObj.setEntityState(this, BREAK);
        if (!this.worldObj.getGameRules()
            .getGameRuleBooleanValue("doEntityDrops")
            || by instanceof EntityPlayer && ((EntityPlayer) by).capabilities.isCreativeMode) {
            return;
        }
        ItemStack stack = item();
        if (stack != null) {
            EntityItem item = new EntityItem(this.worldObj, this.posX, this.posY, this.posZ, stack);
            item.delayBeforeCanPickup = 10;
            this.worldObj.spawnEntityInWorld(item);
        }
    }

    /** The wool's particles of its color (26.3's showBreakingParticles: 10, spread by a quarter of its size). */
    @Override
    public void handleHealthUpdate(byte id) {
        if (id != BREAK) {
            return;
        }
        String particle = "blockcrack_" + Block.getIdFromBlock(Blocks.wool) + "_" + getColor();
        for (int i = 0; i < 10; i++) {
            this.worldObj.spawnParticle(
                particle,
                this.posX + this.rand.nextGaussian() * this.width / 4.0D,
                this.posY + this.height * 2.0D / 3.0D + this.rand.nextGaussian() * this.height / 4.0D,
                this.posZ + this.rand.nextGaussian() * this.width / 4.0D,
                this.rand.nextGaussian() * 0.05D,
                this.rand.nextGaussian() * 0.05D,
                this.rand.nextGaussian() * 0.05D);
        }
    }

    /** Its item, with the name it was set with. */
    private ItemStack item() {
        ItemStack stack = ModItems.stack(COLORS[getColor()] + "_cushion", 1);
        if (stack != null && !getName().isEmpty()) {
            stack.setStackDisplayName(getName());
        }
        return stack;
    }

    @Override
    public ItemStack getPickedResult(MovingObjectPosition target) {
        return ModItems.stack(COLORS[getColor()] + "_cushion", 1);
    }

    // ------------------------------------------------------------------ saving

    @Override
    protected void writeEntityToNBT(NBTTagCompound tag) {
        tag.setString("color", COLORS[getColor()]);
        if (!getName().isEmpty()) {
            tag.setString("CustomName", getName());
        }
    }

    @Override
    protected void readEntityFromNBT(NBTTagCompound tag) {
        // White by default, as 26.3's
        setColor(
            Math.max(
                0,
                java.util.Arrays.asList(COLORS)
                    .indexOf(tag.getString("color"))));
        setName(tag.getString("CustomName"));
    }

}
