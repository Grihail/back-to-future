package com.futureold.block;

import java.util.Random;

import net.minecraft.block.Block;
import net.minecraft.block.ITileEntityProvider;
import net.minecraft.block.material.Material;
import net.minecraft.client.renderer.texture.IIconRegister;
import net.minecraft.entity.Entity;
import net.minecraft.entity.EntityLivingBase;
import net.minecraft.entity.item.EntityItem;
import net.minecraft.entity.player.EntityPlayer;
import net.minecraft.entity.projectile.EntityArrow;
import net.minecraft.init.Blocks;
import net.minecraft.init.Items;
import net.minecraft.item.ItemFood;
import net.minecraft.item.ItemSpade;
import net.minecraft.item.ItemStack;
import net.minecraft.item.crafting.FurnaceRecipes;
import net.minecraft.nbt.NBTTagCompound;
import net.minecraft.network.NetworkManager;
import net.minecraft.network.Packet;
import net.minecraft.network.play.server.S35PacketUpdateTileEntity;
import net.minecraft.tileentity.TileEntity;
import net.minecraft.util.AxisAlignedBB;
import net.minecraft.util.DamageSource;
import net.minecraft.util.IIcon;
import net.minecraft.util.MathHelper;
import net.minecraft.world.IBlockAccess;
import net.minecraft.world.World;

import com.futureold.FutureOld;
import com.futureold.waterlog.Waterlog;
import com.futureold.content.Spec;

import cpw.mods.fml.relauncher.Side;
import cpw.mods.fml.relauncher.SideOnly;

/** Campfire and soul campfire: lights, burns what stands in it, cooks up to four foods; shovel or water puts it out. */
public class BlockCampfire extends Block implements BakedModels.Holder, ITileEntityProvider {

    static final int LIT = 4;
    static final int SIGNAL = 8;
    /** 26.3's campfire cooking time. */
    static final int COOK_TIME = 600;

    private final String name;
    final boolean soul;
    private final Variants variants;

    BlockCampfire(Spec.BlockSpec spec, Material material) {
        super(material);
        this.name = spec.name;
        this.soul = spec.name.startsWith("soul");
        this.variants = new Variants(spec);
        setBlockBounds(0, 0, 0, 1, 7.0F / 16, 1);
    }

    @Override
    public String modelName() {
        return this.name;
    }

    static boolean lit(int meta) {
        return (meta & LIT) != 0;
    }

    /** 26.3's CampfireBlock.isLitCampfire, at a place. */
    public static boolean isLit(IBlockAccess world, int x, int y, int z) {
        return world.getBlock(x, y, z) instanceof BlockCampfire && lit(world.getBlockMetadata(x, y, z));
    }

    /** Whether smoke from a lit campfire up to 5 blocks below reaches this spot. */
    public static boolean isSmokeyPos(World world, int x, int y, int z) {
        for (int i = 1; i <= 5; i++) {
            if (isLit(world, x, y - i, z)) {
                return true;
            }
            java.util.List<AxisAlignedBB> boxes = new java.util.ArrayList<>();
            AxisAlignedBB post = AxisAlignedBB
                .getBoundingBox(x + 0.375D, y - i, z + 0.375D, x + 0.625D, y - i + 1, z + 0.625D);
            world.getBlock(x, y - i, z)
                .addCollisionBoxesToList(world, x, y - i, z, post, boxes, null);
            if (!boxes.isEmpty()) {
                return isLit(world, x, y - i - 1, z);
            }
        }
        return false;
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

    /** The item is flat, as 26.3's. */
    @Override
    @SideOnly(Side.CLIENT)
    public String getItemIconName() {
        return FutureOld.MOD_ID + ":" + this.variants.get(0).item;
    }

    @Override
    public int getRenderType() {
        return BakedModels.renderType;
    }

    @Override
    public boolean isOpaqueCube() {
        return false;
    }

    @Override
    public boolean renderAsNormalBlock() {
        return false;
    }

    @Override
    public int getLightValue(IBlockAccess world, int x, int y, int z) {
        return world.getBlock(x, y, z) == this && lit(world.getBlockMetadata(x, y, z)) ? this.soul ? 10 : 15 : 0;
    }

    @Override
    public AxisAlignedBB getCollisionBoundingBoxFromPool(World world, int x, int y, int z) {
        return AxisAlignedBB.getBoundingBox(x, y, z, x + 1, y + 7.0D / 16, z + 1);
    }

    // ------------------------------------------------------------------ placing: lit, facing away, the signal

    @Override
    public void onBlockPlacedBy(World world, int x, int y, int z, EntityLivingBase placer, ItemStack stack) {
        int look = MathHelper.floor_double(placer.rotationYaw * 4.0F / 360.0F + 0.5D) & 3;
        world.setBlockMetadataWithNotify(x, y, z, look | LIT | signal(world, x, y, z), 3);
        // Put in water: out (once the water is known to be in it)
        world.scheduleBlockUpdate(x, y, z, this, 1);
    }

    private static int signal(World world, int x, int y, int z) {
        return world.getBlock(x, y - 1, z) == Blocks.hay_block ? SIGNAL : 0;
    }

    @Override
    public void onNeighborBlockChange(World world, int x, int y, int z, Block neighbor) {
        if (world.isRemote) {
            return;
        }
        int meta = world.getBlockMetadata(x, y, z);
        int now = meta & ~SIGNAL | signal(world, x, y, z);
        if (now != meta) {
            world.setBlockMetadataWithNotify(x, y, z, now, 3);
        }
        douseIfWet(world, x, y, z);
    }

    @Override
    public void updateTick(World world, int x, int y, int z, Random random) {
        douseIfWet(world, x, y, z);
    }

    private void douseIfWet(World world, int x, int y, int z) {
        if (lit(world.getBlockMetadata(x, y, z)) && Waterlog.isWaterlogged(world, x, y, z)) {
            douse(world, x, y, z, null);
        }
    }

    /** CampfireBlock.douse of a lit one at a place (a thrown water potion's): whether it was lit. */
    public static boolean douseAt(World world, int x, int y, int z, Entity by) {
        if (!isLit(world, x, y, z)) {
            return false;
        }
        ((BlockCampfire) world.getBlock(x, y, z)).douse(world, x, y, z, by);
        return true;
    }

    /** Put out: its sound and a puff of smoke. */
    void douse(World world, int x, int y, int z, Entity by) {
        int meta = world.getBlockMetadata(x, y, z);
        world.setBlockMetadataWithNotify(x, y, z, meta & ~LIT, 3);
        world.func_147451_t(x, y, z);
        world.playSoundEffect(
            x + 0.5D,
            y + 0.5D,
            z + 0.5D,
            FutureOld.MOD_ID + ":entity.generic.extinguish_fire",
            1.0F,
            1.0F);
        world.addBlockEvent(x, y, z, this, 1, 0);
    }

    private void light(World world, int x, int y, int z) {
        int meta = world.getBlockMetadata(x, y, z);
        world.setBlockMetadataWithNotify(x, y, z, meta | LIT, 3);
        world.func_147451_t(x, y, z);
    }

    @Override
    public boolean onBlockEventReceived(World world, int x, int y, int z, int id, int data) {
        if (id == 1) {
            if (world.isRemote) {
                for (int i = 0; i < 20; i++) {
                    FutureOld.proxy.campfireSmoke(world, x, y, z, false, true);
                }
            }
            return true;
        }
        return super.onBlockEventReceived(world, x, y, z, id, data);
    }

    // ------------------------------------------------------------------ hands

    @Override
    public boolean onBlockActivated(World world, int x, int y, int z, EntityPlayer player, int side, float hx, float hy,
        float hz) {
        ItemStack held = player.getCurrentEquippedItem();
        if (held == null) {
            return false;
        }
        int meta = world.getBlockMetadata(x, y, z);
        boolean wet = Waterlog.isWaterlogged(world, x, y, z);
        if (lit(meta) && (held.getItem() instanceof ItemSpade || held.getItem()
            .getToolClasses(held)
            .contains("shovel"))) {
            if (!world.isRemote) {
                douse(world, x, y, z, player);
                held.damageItem(1, player);
            }
            return true;
        }
        if (!lit(meta) && !wet && (held.getItem() == Items.flint_and_steel || held.getItem() == Items.fire_charge)) {
            if (!world.isRemote) {
                light(world, x, y, z);
                if (held.getItem() == Items.flint_and_steel) {
                    world.playSoundEffect(
                        x + 0.5D,
                        y + 0.5D,
                        z + 0.5D,
                        "fire.ignite",
                        1.0F,
                        world.rand.nextFloat() * 0.4F + 0.8F);
                    held.damageItem(1, player);
                } else {
                    world.playSoundEffect(
                        x + 0.5D,
                        y + 0.5D,
                        z + 0.5D,
                        FutureOld.MOD_ID + ":item.firecharge.use",
                        1.0F,
                        (world.rand.nextFloat() - world.rand.nextFloat()) * 0.2F + 1.0F);
                    if (!player.capabilities.isCreativeMode) {
                        held.stackSize--;
                    }
                }
            }
            return true;
        }
        TileEntity te = world.getTileEntity(x, y, z);
        if (te instanceof Tile && cooked(held) != null) {
            if (!world.isRemote && ((Tile) te).put(held, player.capabilities.isCreativeMode)) {
                return true;
            }
            return true;
        }
        return false;
    }

    /** What a food cooks into here (what a furnace makes of it, if that is food), or null. */
    public static ItemStack cooked(ItemStack raw) {
        if (raw == null) {
            return null;
        }
        ItemStack out = FurnaceRecipes.smelting()
            .getSmeltingResult(raw);
        return out != null && out.getItem() instanceof ItemFood ? out : null;
    }

    // ------------------------------------------------------------------ burning

    /** Campfire damage, separate from fire so Frost Walker can block it. */
    public static final DamageSource CAMPFIRE = new DamageSource("inFire").setFireDamage();

    @Override
    public void onEntityCollidedWithBlock(World world, int x, int y, int z, Entity e) {
        int meta = world.getBlockMetadata(x, y, z);
        if (world.isRemote) {
            return;
        }
        if (e instanceof EntityArrow && e.isBurning() && !lit(meta) && !Waterlog.isWaterlogged(world, x, y, z)) {
            light(world, x, y, z);
            return;
        }
        if (lit(meta) && e instanceof EntityLivingBase) {
            // not 26.3: a lit campfire takes the freezing effect off (entity/Freezing)
            com.futureold.entity.Freezing.touchedFire((EntityLivingBase) e);
        }
        if (lit(meta) && e instanceof EntityLivingBase && !e.isImmuneToFire()) {
            e.attackEntityFrom(CAMPFIRE, this.soul ? 2.0F : 1.0F);
        }
    }

    @Override
    @SideOnly(Side.CLIENT)
    public void randomDisplayTick(World world, int x, int y, int z, Random random) {
        if (!lit(world.getBlockMetadata(x, y, z))) {
            return;
        }
        if (random.nextInt(10) == 0) {
            world.playSound(
                x + 0.5D,
                y + 0.5D,
                z + 0.5D,
                FutureOld.MOD_ID + ":block.campfire.crackle",
                0.5F + random.nextFloat(),
                random.nextFloat() * 0.7F + 0.6F,
                false);
        }
        if (!this.soul && random.nextInt(5) == 0) {
            for (int i = 0; i < random.nextInt(1) + 1; i++) {
                world.spawnParticle(
                    "lava",
                    x + 0.5D,
                    y + 0.5D,
                    z + 0.5D,
                    random.nextFloat() / 2.0F,
                    5.0E-5D,
                    random.nextFloat() / 2.0F);
            }
        }
    }

    // ------------------------------------------------------------------ drops

    @Override
    public void breakBlock(World world, int x, int y, int z, Block block, int meta) {
        TileEntity te = world.getTileEntity(x, y, z);
        if (te instanceof Tile) {
            for (ItemStack s : ((Tile) te).items) {
                if (s != null) {
                    dropBlockAsItem(world, x, y, z, s);
                }
            }
        }
        super.breakBlock(world, x, y, z, block, meta);
        world.removeTileEntity(x, y, z);
    }

    @Override
    public java.util.ArrayList<ItemStack> getDrops(World world, int x, int y, int z, int meta, int fortune) {
        return this.variants.drops(this, 0, fortune, world.rand);
    }

    @Override
    public boolean canSilkHarvest(World world, EntityPlayer player, int x, int y, int z, int meta) {
        return true;
    }

    @Override
    protected ItemStack createStackedBlock(int meta) {
        return new ItemStack(this);
    }

    @Override
    public int getDamageValue(World world, int x, int y, int z) {
        return 0;
    }

    @Override
    public TileEntity createNewTileEntity(World world, int meta) {
        return new Tile();
    }

    /** The four foods on it, each with its cooking time. */
    public static class Tile extends TileEntity {

        public final ItemStack[] items = new ItemStack[4];
        final int[] progress = new int[4];

        /** One of a food into a free place; false when all are taken. */
        boolean put(ItemStack held, boolean creative) {
            for (int i = 0; i < 4; i++) {
                if (this.items[i] == null) {
                    this.items[i] = new ItemStack(held.getItem(), 1, held.getItemDamage());
                    this.progress[i] = 0;
                    if (!creative) {
                        held.stackSize--;
                    }
                    sync();
                    return true;
                }
            }
            return false;
        }

        private void sync() {
            markDirty();
            this.worldObj.markBlockForUpdate(this.xCoord, this.yCoord, this.zCoord);
        }

        @Override
        public void updateEntity() {
            int meta = getBlockMetadata();
            boolean lit = lit(meta);
            if (this.worldObj.isRemote) {
                // 26.3's particleTick: smoke now and then, 2 or 3 puffs
                if (lit && this.worldObj.rand.nextFloat() < 0.11F) {
                    for (int i = 0; i < this.worldObj.rand.nextInt(2) + 2; i++) {
                        FutureOld.proxy.campfireSmoke(
                            this.worldObj,
                            this.xCoord,
                            this.yCoord,
                            this.zCoord,
                            (meta & SIGNAL) != 0,
                            false);
                    }
                }
                return;
            }
            boolean changed = false;
            for (int i = 0; i < 4; i++) {
                if (this.items[i] == null) {
                    continue;
                }
                if (!lit) {
                    // 26.3: an unlit fire loses the cooking, two ticks a tick
                    this.progress[i] = Math.max(0, this.progress[i] - 2);
                    continue;
                }
                if (++this.progress[i] >= COOK_TIME) {
                    ItemStack out = cooked(this.items[i]);
                    this.items[i] = null;
                    this.progress[i] = 0;
                    if (out != null) {
                        EntityItem drop = new EntityItem(
                            this.worldObj,
                            this.xCoord + 0.5D,
                            this.yCoord + 0.5D,
                            this.zCoord + 0.5D,
                            out.copy());
                        drop.motionX = drop.motionY = drop.motionZ = 0.0D;
                        this.worldObj.spawnEntityInWorld(drop);
                    }
                    changed = true;
                }
            }
            if (changed) {
                sync();
            }
        }

        @Override
        public void writeToNBT(NBTTagCompound tag) {
            super.writeToNBT(tag);
            for (int i = 0; i < 4; i++) {
                if (this.items[i] != null) {
                    tag.setTag("Item" + i, this.items[i].writeToNBT(new NBTTagCompound()));
                }
            }
            tag.setIntArray("CookingTimes", this.progress);
        }

        @Override
        public void readFromNBT(NBTTagCompound tag) {
            super.readFromNBT(tag);
            for (int i = 0; i < 4; i++) {
                this.items[i] = tag.hasKey("Item" + i) ? ItemStack.loadItemStackFromNBT(tag.getCompoundTag("Item" + i))
                    : null;
            }
            int[] p = tag.getIntArray("CookingTimes");
            for (int i = 0; i < 4 && i < p.length; i++) {
                this.progress[i] = p[i];
            }
        }

        @Override
        public Packet getDescriptionPacket() {
            NBTTagCompound tag = new NBTTagCompound();
            writeToNBT(tag);
            return new S35PacketUpdateTileEntity(this.xCoord, this.yCoord, this.zCoord, 0, tag);
        }

        @Override
        public void onDataPacket(NetworkManager net, S35PacketUpdateTileEntity packet) {
            readFromNBT(packet.func_148857_g());
        }
    }

}
