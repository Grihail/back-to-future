package com.futureold.block;

import java.util.ArrayList;
import java.util.Iterator;
import java.util.List;
import java.util.Random;

import net.minecraft.block.Block;
import net.minecraft.block.BlockContainer;
import net.minecraft.block.BlockDispenser;
import net.minecraft.block.BlockFire;
import net.minecraft.block.material.Material;
import net.minecraft.client.renderer.texture.IIconRegister;
import net.minecraft.dispenser.BehaviorDefaultDispenseItem;
import net.minecraft.dispenser.IBehaviorDispenseItem;
import net.minecraft.dispenser.IBlockSource;
import net.minecraft.enchantment.EnchantmentHelper;
import net.minecraft.entity.Entity;
import net.minecraft.entity.EntityList;
import net.minecraft.entity.EntityLivingBase;
import net.minecraft.entity.boss.EntityWither;
import net.minecraft.entity.item.EntityItem;
import net.minecraft.entity.item.EntityMinecartTNT;
import net.minecraft.entity.item.EntityTNTPrimed;
import net.minecraft.entity.monster.EntityCreeper;
import net.minecraft.entity.player.EntityPlayer;
import net.minecraft.entity.projectile.EntityWitherSkull;
import net.minecraft.init.Blocks;
import net.minecraft.init.Items;
import net.minecraft.item.Item;
import net.minecraft.item.ItemBlock;
import net.minecraft.item.ItemStack;
import net.minecraft.nbt.NBTTagCompound;
import net.minecraft.nbt.NBTTagList;
import net.minecraft.network.NetworkManager;
import net.minecraft.network.Packet;
import net.minecraft.network.play.server.S35PacketUpdateTileEntity;
import net.minecraft.stats.StatList;
import net.minecraft.tileentity.TileEntity;
import net.minecraft.tileentity.TileEntityDispenser;
import net.minecraft.util.AxisAlignedBB;
import net.minecraft.util.ChunkCoordinates;
import net.minecraft.util.EnumFacing;
import net.minecraft.util.IIcon;
import net.minecraft.util.MathHelper;
import net.minecraft.util.StatCollector;
import net.minecraft.world.Explosion;
import net.minecraft.world.World;
import net.minecraftforge.fluids.FluidRegistry;

import com.futureold.FutureOld;
import com.futureold.content.Refs;
import com.futureold.content.Spec;
import com.futureold.entity.EntityBee;
import com.futureold.waterlog.Waterlog;

import cpw.mods.fml.relauncher.Side;
import cpw.mods.fml.relauncher.SideOnly;

/** Beehive and bee nest: up to 3 bees, honey level in the tile, shears and bottles harvest when full. */
public class BlockBeehive extends BlockContainer implements BakedModels.Holder {

    public static final int FULL = 4;
    public static final int MAX_HONEY_LEVELS = 5;
    /** The bee's name in 1.7.10's EntityList. */
    public static final String BEE = FutureOld.MOD_ID + ".bee";
    /** 1.7.10's facings as steps: south, west, north, east. */
    private static final int[][] STEPS = { { 0, 1 }, { -1, 0 }, { 0, -1 }, { 1, 0 } };

    private final String name;
    /** The nest drops nothing without silk touch. */
    private final boolean nest;

    BlockBeehive(Spec.BlockSpec spec, Material material) {
        super(material);
        this.name = spec.name;
        this.nest = spec.name.equals("bee_nest");
        ALL.add(this);
    }

    private static final java.util.List<BlockBeehive> ALL = new java.util.ArrayList<>(2);

    /** Lets go of hives broken without a harvest when their world unloads, so the block keeps no world. */
    static void forgetBroken(World world) {
        for (BlockBeehive b : ALL) {
            if (b.broken != null && b.broken.getWorldObj() == world) {
                b.broken = null;
            }
        }
    }

    @Override
    public String modelName() {
        return this.name;
    }

    @Override
    @SideOnly(Side.CLIENT)
    public void registerBlockIcons(IIconRegister register) {
        BakedModels.registerIcons(register);
    }

    @Override
    @SideOnly(Side.CLIENT)
    public IIcon getIcon(int side, int meta) {
        return BakedModels.particle(this.name);
    }

    @Override
    public int getRenderType() {
        return BakedModels.renderType;
    }

    @Override
    public TileEntity createNewTileEntity(World world, int meta) {
        return new Tile();
    }

    static Tile tile(World world, int x, int y, int z) {
        TileEntity te = world.getTileEntity(x, y, z);
        return te instanceof Tile ? (Tile) te : null;
    }

    /** Facing back at the placer; an item's bees and honey go into it. */
    @Override
    public void onBlockPlacedBy(World world, int x, int y, int z, EntityLivingBase placer, ItemStack stack) {
        int look = MathHelper.floor_double(placer.rotationYaw * 4.0F / 360.0F + 0.5D) & 3;
        world.setBlockMetadataWithNotify(x, y, z, (look + 2) & 3, 2);
        Tile t = tile(world, x, y, z);
        if (t != null && stack.hasTagCompound()) {
            NBTTagCompound tag = stack.getTagCompound();
            if (tag.hasKey("bees")) {
                t.readBees(tag.getTagList("bees", 10));
            }
            if (tag.hasKey("honey_level")) {
                t.setHoneyLevel(tag.getInteger("honey_level"));
            }
        }
    }

    // ------------------------------------------------------------------ honey

    public static int getHoneyLevel(World world, int x, int y, int z) {
        Tile t = tile(world, x, y, z);
        return t == null ? 0 : t.honey;
    }

    @Override
    public boolean hasComparatorInputOverride() {
        return true;
    }

    @Override
    public int getComparatorInputOverride(World world, int x, int y, int z, int side) {
        return getHoneyLevel(world, x, y, z);
    }

    /** A dispenser's shears harvest a full hive in front of it; returns whether they did. */
    public static boolean shearFromDispenser(World world, int x, int y, int z) {
        Tile t = world.getBlock(x, y, z) instanceof BlockBeehive ? ((BlockBeehive) world.getBlock(x, y, z)).tile(world, x, y, z)
            : null;
        if (t == null || t.honey < MAX_HONEY_LEVELS) {
            return false;
        }
        world.playSoundEffect(x + 0.5D, y + 0.5D, z + 0.5D, FutureOld.MOD_ID + ":block.beehive.shear", 1.0F, 1.0F);
        ItemStack combs = Refs.stack(EntityBee.data().honeycomb, 3);
        if (combs != null) {
            ((BlockBeehive) world.getBlock(x, y, z)).dropBlockAsItem(world, x, y, z, combs);
        }
        t.setHoneyLevel(0);
        t.emptyAllLivingFromHive(null, false);
        Vibrations.emit(world, x + 0.5D, y + 0.5D, z + 0.5D, 6, null);
        return true;
    }

    /** FillBottleDispenseBehavior: a dispenser's glass bottle takes honey from a full hive, else water; else what it did before. */
    public static void registerDispensing() {
        IBehaviorDispenseItem old = (IBehaviorDispenseItem) BlockDispenser.dispenseBehaviorRegistry
            .getObject(Items.glass_bottle);
        BlockDispenser.dispenseBehaviorRegistry.putObject(Items.glass_bottle, new FillBottle(old));
    }

    private static final class FillBottle implements IBehaviorDispenseItem {

        private final IBehaviorDispenseItem fallback;

        FillBottle(IBehaviorDispenseItem fallback) {
            this.fallback = fallback != null ? fallback : new BehaviorDefaultDispenseItem();
        }

        @Override
        public ItemStack dispense(IBlockSource source, ItemStack stack) {
            EnumFacing facing = BlockDispenser.func_149937_b(source.getBlockMetadata());
            World world = source.getWorld();
            int x = source.getXInt() + facing.getFrontOffsetX();
            int y = source.getYInt() + facing.getFrontOffsetY();
            int z = source.getZInt() + facing.getFrontOffsetZ();
            Block block = world.getBlock(x, y, z);
            Tile t = block instanceof BlockBeehive ? tile(world, x, y, z) : null;
            ItemStack filled = null;
            if (t != null && t.honey >= MAX_HONEY_LEVELS) {
                filled = Refs.stack(EntityBee.data().honey_bottle, 1);
                if (filled != null) {
                    t.setHoneyLevel(0);
                    t.emptyAllLivingFromHive(null, false);
                }
            } else if (block == Blocks.water || block == Blocks.flowing_water
                || Waterlog.getFluid(world, x, y, z) == FluidRegistry.WATER) {
                filled = new ItemStack(Items.potionitem, 1, 0);
            }
            if (filled == null) {
                return this.fallback.dispense(source, stack);
            }
            Vibrations.emit(world, source.getXInt() + 0.5D, source.getYInt() + 0.5D, source.getZInt() + 0.5D, 12, null);
            world.playSoundEffect(
                source.getX() + facing.getFrontOffsetX() * 0.5D,
                source.getY() + facing.getFrontOffsetY() * 0.5D,
                source.getZ() + facing.getFrontOffsetZ() * 0.5D,
                FutureOld.MOD_ID + ":item.bottle.fill",
                1.0F,
                1.0F);
            world.playAuxSFX(
                2000,
                source.getXInt(),
                source.getYInt(),
                source.getZInt(),
                facing.getFrontOffsetX() + 1 + (facing.getFrontOffsetZ() + 1) * 3);
            // consumeWithRemainder: the filled bottle takes the empty one's place, or goes into the dispenser, or out
            if (--stack.stackSize <= 0) {
                return filled;
            }
            if (((TileEntityDispenser) source.getBlockTileEntity()).func_146019_a(filled) < 0) {
                new BehaviorDefaultDispenseItem().dispense(source, filled);
            }
            return stack;
        }
    }

    /** useItemOn: full, shears take honeycomb, a bottle honey; bees not calmed by smoke come out angry. */
    @Override
    public boolean onBlockActivated(World world, int x, int y, int z, EntityPlayer player, int side, float hx, float hy,
        float hz) {
        Tile t = tile(world, x, y, z);
        ItemStack held = player.getCurrentEquippedItem();
        if (t == null || held == null || t.honey < MAX_HONEY_LEVELS) {
            return false;
        }
        boolean hiveEmptied = false;
        if (held.getItem() == Items.shears) {
            if (!world.isRemote) {
                ItemStack combs = Refs.stack(EntityBee.data().honeycomb, 3);
                if (combs != null) {
                    dropBlockAsItem(world, x, y, z, combs);
                }
                world.playSoundEffect(
                    player.posX,
                    player.posY,
                    player.posZ,
                    FutureOld.MOD_ID + ":block.beehive.shear",
                    1.0F,
                    1.0F);
                held.damageItem(1, player);
                Vibrations.emit(world, x + 0.5D, y + 0.5D, z + 0.5D, 6, player);
            }
            hiveEmptied = true;
        } else if (held.getItem() == Items.glass_bottle) {
            if (!world.isRemote) {
                ItemStack honey = Refs.stack(EntityBee.data().honey_bottle, 1);
                if (!player.capabilities.isCreativeMode) {
                    held.stackSize--;
                }
                world.playSoundEffect(
                    player.posX,
                    player.posY,
                    player.posZ,
                    FutureOld.MOD_ID + ":item.bottle.fill",
                    1.0F,
                    1.0F);
                if (held.stackSize <= 0) {
                    player.inventory.setInventorySlotContents(player.inventory.currentItem, honey);
                } else if (!player.inventory.addItemStackToInventory(honey)) {
                    player.dropPlayerItemWithRandomChoice(honey, false);
                }
                Vibrations.emit(world, x + 0.5D, y + 0.5D, z + 0.5D, 12, player);
            }
            hiveEmptied = true;
        }
        if (!hiveEmptied) {
            return false;
        }
        if (!world.isRemote) {
            player.addStat(StatList.objectUseStats[Item.getIdFromItem(held.getItem())], 1);
            if (!BlockCampfire.isSmokeyPos(world, x, y, z)) {
                if (!t.isEmpty()) {
                    angerNearbyBees(world, x, y, z);
                }
                t.setHoneyLevel(0);
                t.emptyAllLivingFromHive(player, true);
            } else {
                t.setHoneyLevel(0);
            }
        }
        return true;
    }

    /** The bees within 8 (6 up and down) without a target go for a random player there. */
    private static void angerNearbyBees(World world, int x, int y, int z) {
        AxisAlignedBB area = AxisAlignedBB.getBoundingBox(x, y, z, x + 1, y + 1, z + 1)
            .expand(8.0D, 6.0D, 8.0D);
        List<?> bees = world.getEntitiesWithinAABB(EntityBee.class, area);
        if (bees.isEmpty()) {
            return;
        }
        List<?> players = world.getEntitiesWithinAABB(EntityPlayer.class, area);
        if (players.isEmpty()) {
            return;
        }
        for (Object o : bees) {
            EntityBee bee = (EntityBee) o;
            if (bee.ai()
                .getTarget() == null) {
                bee.ai()
                    .setTarget((EntityPlayer) players.get(world.rand.nextInt(players.size())));
            }
        }
    }

    @Override
    @SideOnly(Side.CLIENT)
    public void randomDisplayTick(World world, int x, int y, int z, Random random) {
        if ((world.getBlockMetadata(x, y, z) & FULL) == 0) {
            return;
        }
        // trySpawnDripParticles: under a full block, where what is below lets a drop through
        if (world.rand.nextFloat() < 0.3F) {
            return;
        }
        Block below = world.getBlock(x, y - 1, z);
        AxisAlignedBB box = below.getCollisionBoundingBoxFromPool(world, x, y - 1, z);
        boolean full = box != null && box.minX <= x
            && box.minZ <= z
            && box.maxX >= x + 1
            && box.maxZ >= z + 1
            && box.minY <= y - 1
            && box.maxY >= y;
        if ((box == null || box.maxY < y || !full) && !below.getMaterial()
            .isLiquid()) {
            FutureOld.proxy.honeyDrip(world, x + world.rand.nextDouble(), y - 0.05D, z + world.rand.nextDouble());
        }
    }

    // ------------------------------------------------------------------ fire, breaking, blasts

    /** updateShape: fire next to it drives the bees out; 1.7.10 passes the old block, so the neighbours are looked at. */
    @Override
    public void onNeighborBlockChange(World world, int x, int y, int z, Block neighbor) {
        if (world.isRemote) {
            return;
        }
        if (isFire(world.getBlock(x - 1, y, z)) || isFire(world.getBlock(x + 1, y, z))
            || isFire(world.getBlock(x, y - 1, z))
            || isFire(world.getBlock(x, y + 1, z))
            || isFire(world.getBlock(x, y, z - 1))
            || isFire(world.getBlock(x, y, z + 1))) {
            Tile t = tile(world, x, y, z);
            if (t != null) {
                t.emptyAllLivingFromHive(null, true);
            }
        }
    }

    /** 26.3's FireBlock: plain fire, not soul fire. */
    static boolean isFire(Block block) {
        return block instanceof BlockFire && !(block instanceof BlockSoulFire);
    }

    /** The hive's bees and honey, between its breaking and its drops. */
    private Tile broken;

    /** In creative it drops itself with bees and honey; otherwise without silk touch the bees come out angry. */
    @Override
    public void onBlockHarvested(World world, int x, int y, int z, int meta, EntityPlayer player) {
        Tile t = tile(world, x, y, z);
        if (world.isRemote || t == null) {
            return;
        }
        if (player.capabilities.isCreativeMode) {
            if (world.getGameRules()
                .getGameRuleBooleanValue("doTileDrops") && (!t.isEmpty() || t.honey > 0)) {
                EntityItem item = new EntityItem(world, x, y, z, t.toStack(this));
                item.delayBeforeCanPickup = 10;
                world.spawnEntityInWorld(item);
            }
            return;
        }
        if (!EnchantmentHelper.getSilkTouchModifier(player)) {
            t.emptyAllLivingFromHive(player, true);
            angerNearbyBees(world, x, y, z);
        }
    }

    @Override
    public void breakBlock(World world, int x, int y, int z, Block block, int meta) {
        this.broken = tile(world, x, y, z);
        super.breakBlock(world, x, y, z, block, meta);
    }

    @Override
    public boolean canSilkHarvest(World world, EntityPlayer player, int x, int y, int z, int meta) {
        return true;
    }

    /** The loot tables: with silk touch itself with its bees and honey, else the beehive itself, the nest nothing. */
    @Override
    public void harvestBlock(World world, EntityPlayer player, int x, int y, int z, int meta) {
        player.addStat(StatList.mineBlockStatArray[getIdFromBlock(this)], 1);
        player.addExhaustion(0.025F);
        Tile t = this.broken;
        this.broken = null;
        if (!world.isRemote) {
            com.futureold.advancement.Triggers.beeNestDestroyed(
                player, world, x, y, z, player.getCurrentEquippedItem(), t == null ? 0 : t.stored.size());
        }
        if (EnchantmentHelper.getSilkTouchModifier(player)) {
            dropBlockAsItem(world, x, y, z, t == null ? new ItemStack(this) : t.toStack(this));
        } else if (!this.nest) {
            dropBlockAsItem(world, x, y, z, new ItemStack(this));
        }
    }

    @Override
    public ArrayList<ItemStack> getDrops(World world, int x, int y, int z, int meta, int fortune) {
        ArrayList<ItemStack> out = new ArrayList<>();
        if (!this.nest) {
            out.add(new ItemStack(this));
        }
        return out;
    }

    @Override
    public int damageDropped(int meta) {
        return 0;
    }

    /** getDrops in a blast of TNT, a creeper or a wither: the bees come out; onExplosionHit: those about get angry. */
    @Override
    public void onBlockExploded(World world, int x, int y, int z, Explosion explosion) {
        if (!world.isRemote) {
            Entity source = explosion.exploder;
            Tile t = tile(world, x, y, z);
            if (t != null && (source instanceof EntityTNTPrimed || source instanceof EntityCreeper
                || source instanceof EntityWitherSkull
                || source instanceof EntityWither
                || source instanceof EntityMinecartTNT)) {
                t.emptyAllLivingFromHive(null, true);
            }
            angerNearbyBees(world, x, y, z);
        }
        super.onBlockExploded(world, x, y, z, explosion);
    }

    // ------------------------------------------------------------------ the tile

    /** 26.3's BeehiveBlockEntity: its bees (their data, time inside, least time inside), a flower, the honey. */
    public static class Tile extends TileEntity {

        /** Of a bee's data, what the hive does not keep (26.3's IGNORED_BEE_TAGS, by 1.7.10's names). */
        private static final String[] IGNORED_BEE_TAGS = { "Air", "DropChances", "Equipment", "CanPickUpLoot",
            "DeathTime", "FallDistance", "Fire", "HurtTime", "Motion", "NoGravity", "OnGround", "PortalCooldown", "Pos",
            "Rotation", "CannotEnterHiveTicks", "TicksSincePollination", "CropsGrownSincePollination", "hive_pos",
            "Riding", "Leashed", "Leash", "UUIDMost", "UUIDLeast", "Dimension", "AttackTime" };
        public static final int MAX_OCCUPANTS = 3;

        private final List<Occupant> stored = new ArrayList<>();
        private ChunkCoordinates savedFlowerPos;
        int honey;

        private static final class Occupant {

            final NBTTagCompound entityData;
            int ticksInHive;
            final int minTicksInHive;

            Occupant(NBTTagCompound entityData, int ticksInHive, int minTicksInHive) {
                this.entityData = entityData;
                this.ticksInHive = ticksInHive;
                this.minTicksInHive = minTicksInHive;
            }

            NBTTagCompound save() {
                NBTTagCompound tag = new NBTTagCompound();
                tag.setTag("entity_data", this.entityData);
                tag.setInteger("ticks_in_hive", this.ticksInHive);
                tag.setInteger("min_ticks_in_hive", this.minTicksInHive);
                return tag;
            }

            static Occupant load(NBTTagCompound tag) {
                return new Occupant(
                    tag.getCompoundTag("entity_data"),
                    tag.getInteger("ticks_in_hive"),
                    tag.getInteger("min_ticks_in_hive"));
            }
        }

        /** A bee the world puts in (BeehiveDecorator): no data but its kind. */
        public void storeNewBee(int ticksInHive) {
            NBTTagCompound tag = new NBTTagCompound();
            tag.setString("id", BEE);
            this.stored.add(new Occupant(tag, ticksInHive, 600));
        }

        public boolean isEmpty() {
            return this.stored.isEmpty();
        }

        public boolean isFull() {
            return this.stored.size() == MAX_OCCUPANTS;
        }

        public int getOccupantCount() {
            return this.stored.size();
        }

        public boolean isSedated() {
            return BlockCampfire.isSmokeyPos(this.worldObj, this.xCoord, this.yCoord, this.zCoord);
        }

        /** Fire (not soul fire) within 1 about it. */
        public boolean isFireNearby() {
            if (this.worldObj == null) {
                return false;
            }
            for (int dx = -1; dx <= 1; dx++) {
                for (int dy = -1; dy <= 1; dy++) {
                    for (int dz = -1; dz <= 1; dz++) {
                        if (isFire(this.worldObj.getBlock(this.xCoord + dx, this.yCoord + dy, this.zCoord + dz))) {
                            return true;
                        }
                    }
                }
            }
            return false;
        }

        /** setChanged: with fire near, the bees flee. */
        @Override
        public void markDirty() {
            if (isFireNearby()) {
                emptyAllLivingFromHive(null, true);
            }
            super.markDirty();
        }

        void setHoneyLevel(int level) {
            this.honey = level;
            int meta = this.worldObj.getBlockMetadata(this.xCoord, this.yCoord, this.zCoord);
            int now = meta & 3 | (level >= MAX_HONEY_LEVELS ? FULL : 0);
            if (now != meta) {
                this.worldObj.setBlockMetadataWithNotify(this.xCoord, this.yCoord, this.zCoord, now, 3);
            }
            this.worldObj.func_147453_f(this.xCoord, this.yCoord, this.zCoord, getBlockType());
            super.markDirty();
        }

        /** The bees come out (an emergency: whatever the hour or what is in front); near the player, at it. */
        public void emptyAllLivingFromHive(EntityPlayer player, boolean emergency) {
            List<EntityBee> released = new ArrayList<>();
            Iterator<Occupant> it = this.stored.iterator();
            while (it.hasNext()) {
                if (releaseOccupant(it.next(), released, emergency ? Release.EMERGENCY : Release.BEE_RELEASED)) {
                    it.remove();
                }
            }
            if (!released.isEmpty()) {
                super.markDirty();
            }
            if (player != null) {
                for (EntityBee bee : released) {
                    if (player.getDistanceSqToEntity(bee) <= 16.0D) {
                        if (!isSedated()) {
                            bee.ai()
                                .setTarget(player);
                        } else {
                            bee.setStayOutOfHiveCountdown(400);
                        }
                    }
                }
            }
        }

        public void addOccupant(EntityBee bee) {
            if (this.stored.size() >= MAX_OCCUPANTS) {
                return;
            }
            bee.mountEntity(null);
            if (bee.riddenByEntity != null) {
                bee.riddenByEntity.mountEntity(null);
            }
            bee.clearLeashed(true, true);
            NBTTagCompound tag = new NBTTagCompound();
            bee.writeToNBT(tag);
            tag.setString("id", EntityList.getEntityString(bee));
            for (String k : IGNORED_BEE_TAGS) {
                tag.removeTag(k);
            }
            this.stored.add(new Occupant(tag, 0, tag.getBoolean("HasNectar") ? 2400 : 600));
            if (bee.hasSavedFlowerPos() && (this.savedFlowerPos == null || this.worldObj.rand.nextBoolean())) {
                this.savedFlowerPos = bee.getSavedFlowerPos();
            }
            this.worldObj.playSoundEffect(
                this.xCoord,
                this.yCoord,
                this.zCoord,
                FutureOld.MOD_ID + ":block.beehive.enter",
                1.0F,
                1.0F);
            Vibrations.emit(this.worldObj, this.xCoord + 0.5D, this.yCoord + 0.5D, this.zCoord + 0.5D, 11, bee);
            bee.setDead();
            super.markDirty();
        }

        private enum Release {
            HONEY_DELIVERED,
            BEE_RELEASED,
            EMERGENCY
        }

        private boolean releaseOccupant(Occupant o, List<EntityBee> spawned, Release status) {
            World world = this.worldObj;
            int x = this.xCoord;
            int y = this.yCoord;
            int z = this.zCoord;
            if (EntityBee.beesStayInHive(world) && status != Release.EMERGENCY) {
                return false;
            }
            int facing = world.getBlockMetadata(x, y, z) & 3;
            int fx = x + STEPS[facing][0];
            int fz = z + STEPS[facing][1];
            boolean frontBlocked = world.getBlock(fx, y, fz)
                .getCollisionBoundingBoxFromPool(world, fx, y, fz) != null;
            if (frontBlocked && status != Release.EMERGENCY) {
                return false;
            }
            NBTTagCompound tag = (NBTTagCompound) o.entityData.copy();
            for (String k : IGNORED_BEE_TAGS) {
                tag.removeTag(k);
            }
            // setBeeReleaseData: the time inside counts toward its growing up (not locked) and against its love
            int age = tag.getBoolean("AgeLocked") ? 0 : tag.getInteger("Age");
            if (age < 0) {
                tag.setInteger("Age", Math.min(0, age + o.ticksInHive));
            } else if (age > 0) {
                tag.setInteger("Age", Math.max(0, age - o.ticksInHive));
            }
            tag.setInteger("InLove", Math.max(0, tag.getInteger("InLove") - o.ticksInHive));
            Entity entity = EntityList.createEntityFromNBT(tag, world);
            if (!(entity instanceof EntityBee)) {
                return false;
            }
            EntityBee bee = (EntityBee) entity;
            bee.ai().noGravity = true;
            bee.setHivePos(new ChunkCoordinates(x, y, z));
            if (this.savedFlowerPos != null && !bee.hasSavedFlowerPos() && world.rand.nextFloat() < 0.9F) {
                bee.setSavedFlowerPos(this.savedFlowerPos);
            }
            if (status == Release.HONEY_DELIVERED) {
                bee.dropOffNectar();
                if (this.honey < MAX_HONEY_LEVELS) {
                    int increase = world.rand.nextInt(100) == 0 ? 2 : 1;
                    if (this.honey + increase > MAX_HONEY_LEVELS) {
                        increase--;
                    }
                    setHoneyLevel(this.honey + increase);
                }
            }
            if (spawned != null) {
                spawned.add(bee);
            }
            double delta = frontBlocked ? 0.0D : 0.55D + bee.width / 2.0F;
            bee.setLocationAndAngles(
                x + 0.5D + delta * STEPS[facing][0],
                y + 0.5D - bee.height / 2.0F,
                z + 0.5D + delta * STEPS[facing][1],
                bee.rotationYaw,
                bee.rotationPitch);
            world.playSoundEffect(x + 0.5D, y + 0.5D, z + 0.5D, FutureOld.MOD_ID + ":block.beehive.exit", 1.0F, 1.0F);
            Vibrations.emit(world, x + 0.5D, y + 0.5D, z + 0.5D, 11, bee);
            return world.spawnEntityInWorld(bee);
        }

        @Override
        public void updateEntity() {
            if (this.worldObj.isRemote) {
                return;
            }
            boolean changed = false;
            Iterator<Occupant> it = this.stored.iterator();
            while (it.hasNext()) {
                Occupant o = it.next();
                if (o.ticksInHive++ > o.minTicksInHive) {
                    Release status = o.entityData.getBoolean("HasNectar") ? Release.HONEY_DELIVERED
                        : Release.BEE_RELEASED;
                    if (releaseOccupant(o, null, status)) {
                        changed = true;
                        it.remove();
                    }
                }
            }
            if (changed) {
                markDirty();
            }
            if (!this.stored.isEmpty() && this.worldObj.rand.nextDouble() < 0.005D) {
                this.worldObj.playSoundEffect(
                    this.xCoord + 0.5D,
                    this.yCoord,
                    this.zCoord + 0.5D,
                    FutureOld.MOD_ID + ":block.beehive.work",
                    1.0F,
                    1.0F);
            }
        }

        NBTTagList writeBees() {
            NBTTagList list = new NBTTagList();
            for (Occupant o : this.stored) {
                list.appendTag(o.save());
            }
            return list;
        }

        void readBees(NBTTagList list) {
            this.stored.clear();
            for (int i = 0; i < list.tagCount(); i++) {
                this.stored.add(Occupant.load(list.getCompoundTagAt(i)));
            }
        }

        /** The item with its bees and honey (26.3's bees component and honey_level state). */
        ItemStack toStack(Block block) {
            ItemStack stack = new ItemStack(block);
            NBTTagCompound tag = new NBTTagCompound();
            tag.setTag("bees", writeBees());
            tag.setInteger("honey_level", this.honey);
            stack.setTagCompound(tag);
            return stack;
        }

        @Override
        public void readFromNBT(NBTTagCompound tag) {
            super.readFromNBT(tag);
            readBees(tag.getTagList("bees", 10));
            int[] f = tag.getIntArray("flower_pos");
            this.savedFlowerPos = f.length == 3 ? new ChunkCoordinates(f[0], f[1], f[2]) : null;
            this.honey = tag.getInteger("honey_level");
        }

        @Override
        public void writeToNBT(NBTTagCompound tag) {
            super.writeToNBT(tag);
            tag.setTag("bees", writeBees());
            if (this.savedFlowerPos != null) {
                tag.setIntArray(
                    "flower_pos",
                    new int[] { this.savedFlowerPos.posX, this.savedFlowerPos.posY, this.savedFlowerPos.posZ });
            }
            tag.setInteger("honey_level", this.honey);
        }

        @Override
        public Packet getDescriptionPacket() {
            NBTTagCompound tag = new NBTTagCompound();
            tag.setInteger("honey_level", this.honey);
            return new S35PacketUpdateTileEntity(this.xCoord, this.yCoord, this.zCoord, 0, tag);
        }

        @Override
        public void onDataPacket(NetworkManager net, S35PacketUpdateTileEntity packet) {
            this.honey = packet.func_148857_g()
                .getInteger("honey_level");
        }
    }

    /** The item: its tooltip tells the bees and honey it holds. */
    public static class ItemBeehive extends ItemBlock {

        public ItemBeehive(Block block) {
            super(block);
        }

        @Override
        @SideOnly(Side.CLIENT)
        public void addInformation(ItemStack stack, EntityPlayer player, List list, boolean advanced) {
            if (!stack.hasTagCompound()) {
                return;
            }
            NBTTagCompound tag = stack.getTagCompound();
            if (tag.hasKey("bees")) {
                list.add(
                    "§7" + StatCollector.translateToLocalFormatted(
                        "container.beehive.bees",
                        tag.getTagList("bees", 10)
                            .tagCount(),
                        Tile.MAX_OCCUPANTS));
            }
            if (tag.hasKey("honey_level")) {
                list.add(
                    "§7" + StatCollector.translateToLocalFormatted(
                        "container.beehive.honey",
                        tag.getInteger("honey_level"),
                        MAX_HONEY_LEVELS));
            }
        }
    }
}
