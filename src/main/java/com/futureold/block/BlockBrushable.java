package com.futureold.block;

import java.util.ArrayList;
import java.util.Random;

import net.minecraft.block.Block;
import net.minecraft.block.BlockFalling;
import net.minecraft.block.ITileEntityProvider;
import net.minecraft.block.material.Material;
import net.minecraft.client.renderer.texture.IIconRegister;
import net.minecraft.entity.EntityLivingBase;
import net.minecraft.entity.item.EntityItem;
import net.minecraft.init.Blocks;
import net.minecraft.item.ItemStack;
import net.minecraft.nbt.NBTTagCompound;
import net.minecraft.network.NetworkManager;
import net.minecraft.network.Packet;
import net.minecraft.network.play.server.S35PacketUpdateTileEntity;
import net.minecraft.tileentity.TileEntity;
import net.minecraft.util.Facing;
import net.minecraft.util.IIcon;
import net.minecraft.world.World;

import com.futureold.FutureOld;
import com.futureold.compat.BreakData;
import com.futureold.compat.Height;
import com.futureold.content.Spec;
import com.futureold.entity.EntityFallingSpike;

import cpw.mods.fml.relauncher.Side;
import cpw.mods.fml.relauncher.SideOnly;

/** Suspicious sand and gravel: a brush uncovers its loot over ten strokes. */
public class BlockBrushable extends Block implements ITileEntityProvider {

    /** BrushableBlock.TICK_DELAY. */
    static final int TICK_DELAY = 2;
    /** Level event: the brushing is done (26.3's 3008): the completion sound and the breaking's pieces. */
    public static final int BRUSHING_DONE = 3008;

    private final Variants variants;
    private final boolean sand;
    @SideOnly(Side.CLIENT)
    private IIcon[] icons;

    BlockBrushable(Spec.BlockSpec spec, Material material) {
        super(material);
        this.variants = new Variants(spec);
        this.sand = spec.name.equals("suspicious_sand");
    }

    /** BrushableBlock.getBrushSound (its completed sound is the same in 26.3). */
    public String brushSound() {
        return FutureOld.MOD_ID + ":item.brush.brushing." + (this.sand ? "sand" : "gravel");
    }

    /** BrushableBlock.getTurnsInto. */
    Block turnsInto() {
        return this.sand ? Blocks.sand : Blocks.gravel;
    }

    @Override
    @SideOnly(Side.CLIENT)
    public void registerBlockIcons(IIconRegister register) {
        String[] tex = Variants.sprites(this.variants.get(0));
        this.icons = new IIcon[tex.length];
        for (int i = 0; i < tex.length; i++) {
            this.icons[i] = register.registerIcon(FutureOld.MOD_ID + ":" + tex[i]);
        }
    }

    @Override
    @SideOnly(Side.CLIENT)
    public IIcon getIcon(int side, int meta) {
        return this.icons[Math.min(meta & 3, this.icons.length - 1)];
    }

    @Override
    public int tickRate(World world) {
        return TICK_DELAY;
    }

    @Override
    public void onBlockAdded(World world, int x, int y, int z) {
        world.scheduleBlockUpdate(x, y, z, this, TICK_DELAY);
    }

    @Override
    public void onNeighborBlockChange(World world, int x, int y, int z, Block neighbor) {
        world.scheduleBlockUpdate(x, y, z, this, TICK_DELAY);
    }

    /** BrushableBlock.tick: the brushing goes back; with nothing under it, it falls (and breaks where it lands). */
    @Override
    public void updateTick(World world, int x, int y, int z, Random random) {
        if (world.isRemote) {
            return;
        }
        TileEntity te = world.getTileEntity(x, y, z);
        if (te instanceof Tile) {
            ((Tile) te).checkReset();
        }
        if (BlockFalling.func_149831_e(world, x, y - 1, z) && y >= Height.minY(world)) {
            EntityFallingSpike falling = new EntityFallingSpike(world, x, y, z, this, world.getBlockMetadata(x, y, z));
            falling.disableDrop();
            world.setBlockToAir(x, y, z);
            world.spawnEntityInWorld(falling);
        }
    }

    @Override
    public ArrayList<ItemStack> getDrops(World world, int x, int y, int z, int meta, int fortune) {
        return new ArrayList<>();
    }

    @Override
    protected boolean canSilkHarvest() {
        return false;
    }

    @Override
    public int damageDropped(int meta) {
        return 0;
    }

    /** PushReaction.POPPED: a piston destroys it. */
    @Override
    public int getMobilityFlag() {
        return 1;
    }

    /** The item's BlockEntityTag goes to the placed block. */
    @Override
    public void onBlockPlacedBy(World world, int x, int y, int z, EntityLivingBase placer, ItemStack stack) {
        TileEntity te = world.getTileEntity(x, y, z);
        if (!world.isRemote && te instanceof Tile
            && stack.hasTagCompound()
            && stack.getTagCompound()
                .hasKey("BlockEntityTag")) {
            NBTTagCompound tag = new NBTTagCompound();
            te.writeToNBT(tag);
            NBTTagCompound data = stack.getTagCompound()
                .getCompoundTag("BlockEntityTag");
            for (Object k : data.func_150296_c()) {
                tag.setTag((String) k, data.getTag((String) k).copy());
            }
            tag.setInteger("x", x);
            tag.setInteger("y", y);
            tag.setInteger("z", z);
            te.readFromNBT(tag);
            te.markDirty();
        }
    }

    @Override
    public TileEntity createNewTileEntity(World world, int meta) {
        return new Tile();
    }

    @Override
    public boolean onBlockEventReceived(World world, int x, int y, int z, int event, int data) {
        TileEntity te = world.getTileEntity(x, y, z);
        return te != null && te.receiveClientEvent(event, data);
    }

    /** 26.3's BrushableBlockEntity. */
    public static class Tile extends TileEntity {

        /** BRUSH_COOLDOWN_TICKS, BRUSH_RESET_TICKS, REQUIRED_BRUSHES_TO_BREAK. */
        private static final int COOLDOWN = 10, RESET = 40, BRUSHES = 10;

        private int brushCount;
        private long brushCountResetsAtTick;
        private long coolDownEndsAtTick;
        private ItemStack item;
        /** 26.3's LootTable (minecraft:archaeology/<name>) and LootTableSeed, until the first stroke. */
        private String lootTable;
        private long lootTableSeed;
        /** The face brushed first (1.7.10's side numbers are 26.3's Direction ids), -1 none. */
        private int hitDirection = -1;

        /** setLootTable, for the world's generator. */
        public void setLootTable(String table, long seed) {
            this.lootTable = table;
            this.lootTableSeed = seed;
            markDirty();
        }

        public ItemStack item() {
            return this.item;
        }

        public int hitDirection() {
            return this.hitDirection;
        }

        /** brush: a stroke; true when it is the last (the brush wears then). */
        public boolean brush(long gameTime, EntityLivingBase user, int side) {
            if (this.hitDirection < 0) {
                this.hitDirection = side;
            }
            this.brushCountResetsAtTick = gameTime + RESET;
            if (gameTime < this.coolDownEndsAtTick) {
                return false;
            }
            this.coolDownEndsAtTick = gameTime + COOLDOWN;
            unpackLootTable(user);
            int before = completionState();
            if (++this.brushCount >= BRUSHES) {
                brushingCompleted();
                return true;
            }
            this.worldObj.scheduleBlockUpdate(this.xCoord, this.yCoord, this.zCoord, getBlockType(), TICK_DELAY);
            int after = completionState();
            if (before != after) {
                this.worldObj.setBlockMetadataWithNotify(this.xCoord, this.yCoord, this.zCoord, after, 3);
            }
            return false;
        }

        /** Rolls the loot table once; the brushing player gets the loot trigger. */
        private void unpackLootTable(EntityLivingBase user) {
            if (this.lootTable == null) {
                return;
            }
            if (user instanceof net.minecraft.entity.player.EntityPlayer && !this.worldObj.isRemote) {
                com.futureold.advancement.Triggers
                    .containerLoot((net.minecraft.entity.player.EntityPlayer) user, this.lootTable);
            }
            Random random = this.lootTableSeed == 0L ? this.worldObj.rand : new Random(this.lootTableSeed);
            this.item = Archaeology.roll(this.lootTable, random);
            this.lootTable = null;
            markDirty();
        }

        private void brushingCompleted() {
            dropContent();
            Block block = getBlockType();
            this.worldObj.playAuxSFX(
                BRUSHING_DONE,
                this.xCoord,
                this.yCoord,
                this.zCoord,
                BreakData.of(block, getBlockMetadata()));
            Block into = block instanceof BlockBrushable ? ((BlockBrushable) block).turnsInto() : Blocks.air;
            this.worldObj.setBlock(this.xCoord, this.yCoord, this.zCoord, into, 0, 3);
        }

        /** dropContent: out of the brushed face (up if none), still, in the middle of the block next to it. */
        private void dropContent() {
            unpackLootTable(null);
            if (this.item == null) {
                return;
            }
            int side = this.hitDirection < 0 ? 1 : this.hitDirection;
            double x = this.xCoord + Facing.offsetsXForSide[side] + 0.5D;
            double y = this.yCoord + Facing.offsetsYForSide[side] + 0.5D + 0.125D;
            double z = this.zCoord + Facing.offsetsZForSide[side] + 0.5D;
            ItemStack drop = this.item.splitStack(Math.min(this.item.stackSize, this.worldObj.rand.nextInt(21) + 10));
            EntityItem entity = new EntityItem(this.worldObj, x, y, z, drop);
            entity.motionX = entity.motionY = entity.motionZ = 0.0D;
            this.worldObj.spawnEntityInWorld(entity);
            this.item = null;
        }

        /** checkReset: 40 ticks after the last stroke, two strokes go back every 4 ticks. */
        void checkReset() {
            long now = this.worldObj.getTotalWorldTime();
            if (this.brushCount != 0 && now >= this.brushCountResetsAtTick) {
                int before = completionState();
                this.brushCount = Math.max(0, this.brushCount - 2);
                int after = completionState();
                if (before != after) {
                    this.worldObj.setBlockMetadataWithNotify(this.xCoord, this.yCoord, this.zCoord, after, 3);
                }
                this.brushCountResetsAtTick = now + 4L;
            }
            if (this.brushCount == 0) {
                if (this.hitDirection >= 0) {
                    this.hitDirection = -1;
                    this.worldObj.markBlockForUpdate(this.xCoord, this.yCoord, this.zCoord);
                }
                this.brushCountResetsAtTick = 0L;
                this.coolDownEndsAtTick = 0L;
            } else {
                this.worldObj.scheduleBlockUpdate(this.xCoord, this.yCoord, this.zCoord, getBlockType(), TICK_DELAY);
            }
        }

        private int completionState() {
            if (this.brushCount == 0) {
                return 0;
            }
            if (this.brushCount < 3) {
                return 1;
            }
            return this.brushCount < 6 ? 2 : 3;
        }

        @Override
        public boolean canUpdate() {
            return false;
        }

        @Override
        public void writeToNBT(NBTTagCompound tag) {
            super.writeToNBT(tag);
            if (this.lootTable != null) {
                tag.setString("LootTable", this.lootTable);
                if (this.lootTableSeed != 0L) {
                    tag.setLong("LootTableSeed", this.lootTableSeed);
                }
            } else if (this.item != null) {
                tag.setTag("item", this.item.writeToNBT(new NBTTagCompound()));
            }
            if (this.hitDirection >= 0) {
                tag.setInteger("hit_direction", this.hitDirection);
            }
        }

        @Override
        public void readFromNBT(NBTTagCompound tag) {
            super.readFromNBT(tag);
            if (tag.hasKey("LootTable")) {
                this.lootTable = tag.getString("LootTable");
                this.lootTableSeed = tag.getLong("LootTableSeed");
                this.item = null;
            } else {
                this.lootTable = null;
                this.item = tag.hasKey("item") ? ItemStack.loadItemStackFromNBT(tag.getCompoundTag("item")) : null;
            }
            this.hitDirection = tag.hasKey("hit_direction") ? tag.getInteger("hit_direction") : -1;
        }

        /** getUpdateTag: the face brushed and the item, for the renderer. */
        @Override
        public Packet getDescriptionPacket() {
            NBTTagCompound tag = new NBTTagCompound();
            tag.setInteger("hit_direction", this.hitDirection);
            if (this.item != null) {
                tag.setTag("item", this.item.writeToNBT(new NBTTagCompound()));
            }
            return new S35PacketUpdateTileEntity(this.xCoord, this.yCoord, this.zCoord, 0, tag);
        }

        @Override
        public void onDataPacket(NetworkManager net, S35PacketUpdateTileEntity packet) {
            NBTTagCompound tag = packet.func_148857_g();
            this.hitDirection = tag.getInteger("hit_direction");
            this.item = tag.hasKey("item") ? ItemStack.loadItemStackFromNBT(tag.getCompoundTag("item")) : null;
        }
    }
}
