package com.futureold.block;

import java.util.ArrayList;
import java.util.List;

import net.minecraft.block.Block;
import net.minecraft.block.ITileEntityProvider;
import net.minecraft.block.material.Material;
import net.minecraft.client.renderer.texture.IIconRegister;
import net.minecraft.enchantment.EnchantmentHelper;
import net.minecraft.entity.Entity;
import net.minecraft.entity.EntityLivingBase;
import net.minecraft.entity.item.EntityItem;
import net.minecraft.entity.player.EntityPlayer;
import net.minecraft.entity.projectile.EntityArrow;
import net.minecraft.entity.projectile.EntityEgg;
import net.minecraft.entity.projectile.EntityFireball;
import net.minecraft.entity.projectile.EntitySnowball;
import net.minecraft.entity.projectile.EntityThrowable;
import net.minecraft.inventory.Container;
import net.minecraft.inventory.IInventory;
import net.minecraft.item.ItemBlock;
import net.minecraft.item.ItemStack;
import net.minecraft.nbt.NBTTagCompound;
import net.minecraft.network.NetworkManager;
import net.minecraft.network.Packet;
import net.minecraft.network.play.server.S35PacketUpdateTileEntity;
import net.minecraft.tileentity.TileEntity;
import net.minecraft.util.EnumChatFormatting;
import net.minecraft.util.IIcon;
import net.minecraft.util.MathHelper;
import net.minecraft.util.MovingObjectPosition;
import net.minecraft.world.World;
import net.minecraftforge.event.world.BlockEvent;

import com.futureold.FutureOld;
import com.futureold.content.Spec;

import cpw.mods.fml.common.eventhandler.SubscribeEvent;
import cpw.mods.fml.relauncher.Side;
import cpw.mods.fml.relauncher.SideOnly;

/** Decorated pot: four sides of bricks or sherds, holds one stack, shatters into its parts. */
public class BlockDecoratedPot extends Block implements ITileEntityProvider {

    public static final int CRACKED = 4;
    /** Block event: the pot wobbles (EVENT_POT_WOBBLES), its data the style. */
    static final int WOBBLE = 1;
    /** WobbleStyle: POSITIVE (an item put in) lasts 7 ticks, NEGATIVE 10. */
    public static final int POSITIVE = 0, NEGATIVE = 1;
    public static final int[] WOBBLE_TICKS = { 7, 10 };
    /** Level event: an item put in, the pot's puff of dust (ParticleTypes.DUST_PLUME, 7 at 1.2 up). */
    public static final int DUST_PLUME = 3102;

    private final Variants variants;
    @SideOnly(Side.CLIENT)
    private IIcon particle;

    BlockDecoratedPot(Spec.BlockSpec spec, Material material) {
        super(material);
        this.variants = new Variants(spec);
        // Block.column(14, 0, 16)
        setBlockBounds(1.0F / 16, 0.0F, 1.0F / 16, 15.0F / 16, 1.0F, 15.0F / 16);
    }

    public static int facing(int meta) {
        return meta & 3;
    }

    @Override
    @SideOnly(Side.CLIENT)
    public void registerBlockIcons(IIconRegister register) {
        this.particle = register.registerIcon(FutureOld.MOD_ID + ":" + Variants.sprites(this.variants.get(0))[0]);
    }

    @Override
    @SideOnly(Side.CLIENT)
    public IIcon getIcon(int side, int meta) {
        return this.particle;
    }

    /** Drawn by its tile's renderer. */
    @Override
    public int getRenderType() {
        return -1;
    }

    @Override
    public boolean isOpaqueCube() {
        return false;
    }

    @Override
    public boolean renderAsNormalBlock() {
        return false;
    }

    /** PushReaction.POPPED. */
    @Override
    public int getMobilityFlag() {
        return 1;
    }

    @Override
    public TileEntity createNewTileEntity(World world, int meta) {
        return new Tile();
    }

    /** getStateForPlacement: facing the way the player looks; its sides from the item. */
    @Override
    public void onBlockPlacedBy(World world, int x, int y, int z, EntityLivingBase placer, ItemStack stack) {
        int f = MathHelper.floor_double(placer.rotationYaw * 4.0F / 360.0F + 0.5D) & 3;
        world.setBlockMetadataWithNotify(x, y, z, f, 2);
        TileEntity te = world.getTileEntity(x, y, z);
        if (te instanceof Tile) {
            ((Tile) te).sides = sides(stack);
            te.markDirty();
            world.markBlockForUpdate(x, y, z);
        }
    }

    // ------------------------------------------------------------------ use

    /** Puts the held item in if it fits, otherwise the pot wobbles and fails. */
    @Override
    public boolean onBlockActivated(World world, int x, int y, int z, EntityPlayer player, int side, float hx, float hy,
        float hz) {
        TileEntity te = world.getTileEntity(x, y, z);
        if (!(te instanceof Tile)) {
            return false;
        }
        if (world.isRemote) {
            return true;
        }
        Tile pot = (Tile) te;
        ItemStack held = player.getHeldItem();
        ItemStack in = pot.item;
        if (held != null && (in == null
            || in.isItemEqual(held) && ItemStack.areItemStackTagsEqual(in, held) && in.stackSize < in.getMaxStackSize())) {
            pot.wobble(POSITIVE);
            float fill;
            if (in == null) {
                ItemStack one = held.copy();
                one.stackSize = 1;
                pot.item = one;
                fill = 1.0F / one.getMaxStackSize();
            } else {
                in.stackSize++;
                fill = (float) in.stackSize / in.getMaxStackSize();
            }
            if (!player.capabilities.isCreativeMode) {
                held.stackSize--;
                if (held.stackSize <= 0) {
                    player.inventory.setInventorySlotContents(player.inventory.currentItem, null);
                }
            }
            world.playSoundEffect(
                x + 0.5D,
                y + 0.5D,
                z + 0.5D,
                FutureOld.MOD_ID + ":block.decorated_pot.insert",
                1.0F,
                0.7F + 0.5F * fill);
            world.playAuxSFX(DUST_PLUME, x, y, z, 0);
            pot.markDirty();
            return true;
        }
        world.playSoundEffect(
            x + 0.5D,
            y + 0.5D,
            z + 0.5D,
            FutureOld.MOD_ID + ":block.decorated_pot.insert_fail",
            1.0F,
            1.0F);
        pot.wobble(NEGATIVE);
        return true;
    }

    @Override
    public boolean onBlockEventReceived(World world, int x, int y, int z, int event, int data) {
        TileEntity te = world.getTileEntity(x, y, z);
        return te != null && te.receiveClientEvent(event, data);
    }

    // ------------------------------------------------------------------ breaking

    /** breaks_decorated_pots without silk touch (playerWillDestroy). */
    public static boolean shatters(EntityPlayer player) {
        return Archaeology.breaksPots(player.getHeldItem()) && !EnchantmentHelper.getSilkTouchModifier(player);
    }

    /** Cracks the pot before a shattering tool breaks it. */
    public static final class Events {

        @SubscribeEvent
        public void onBreak(BlockEvent.BreakEvent event) {
            if (event.block instanceof BlockDecoratedPot && event.getPlayer() != null && shatters(event.getPlayer())) {
                event.world.setBlockMetadataWithNotify(event.x, event.y, event.z, event.blockMetadata | CRACKED, 4);
            }
        }
    }

    /** Kept until its drops are known (they are its tile's). */
    @Override
    public boolean removedByPlayer(World world, EntityPlayer player, int x, int y, int z, boolean willHarvest) {
        if (willHarvest) {
            return true;
        }
        return super.removedByPlayer(world, player, x, y, z, willHarvest);
    }

    @Override
    public void harvestBlock(World world, EntityPlayer player, int x, int y, int z, int meta) {
        super.harvestBlock(world, player, x, y, z, world.getBlockMetadata(x, y, z));
        world.setBlockToAir(x, y, z);
    }

    /** The sherds dynamic drop (left, back, front, right) when cracked, else itself with its sides. */
    @Override
    public ArrayList<ItemStack> getDrops(World world, int x, int y, int z, int meta, int fortune) {
        ArrayList<ItemStack> out = new ArrayList<>();
        TileEntity te = world.getTileEntity(x, y, z);
        ItemStack[] sides = te instanceof Tile ? ((Tile) te).sides : bricks();
        if ((meta & CRACKED) != 0) {
            for (int i : new int[] { LEFT, BACK, FRONT, RIGHT }) {
                if (sides[i] != null) {
                    out.add(sides[i].copy());
                }
            }
        } else {
            out.add(item(sides));
        }
        return out;
    }

    /** Containers.dropContentsOnDestroy. */
    @Override
    public void breakBlock(World world, int x, int y, int z, Block block, int meta) {
        TileEntity te = world.getTileEntity(x, y, z);
        if (te instanceof Tile && ((Tile) te).item != null) {
            ItemStack s = ((Tile) te).item;
            ((Tile) te).item = null;
            while (s.stackSize > 0) {
                // Containers.dropItemStack: in parts of 10 to 30, thrown about
                int n = Math.min(s.stackSize, world.rand.nextInt(21) + 10);
                ItemStack part = s.splitStack(n);
                double ex = x + 0.5D + (world.rand.nextDouble() - 0.5D) * 0.5D;
                double ey = y + 0.5D + (world.rand.nextDouble() - 0.5D) * 0.5D;
                double ez = z + 0.5D + (world.rand.nextDouble() - 0.5D) * 0.5D;
                EntityItem e = new EntityItem(world, ex, ey, ez, part);
                e.motionX = world.rand.nextGaussian() * 0.05D;
                e.motionY = world.rand.nextGaussian() * 0.05D + 0.2D;
                e.motionZ = world.rand.nextGaussian() * 0.05D;
                world.spawnEntityInWorld(e);
            }
            world.func_147453_f(x, y, z, block);
        }
        super.breakBlock(world, x, y, z, block, meta);
    }

    /** An impact projectile shatters the pot if its owner may grief. */
    public static void projectileHit(World world, int x, int y, int z, Entity projectile) {
        if (world.isRemote || !(world.getBlock(x, y, z) instanceof BlockDecoratedPot)
            || !(projectile instanceof EntityArrow || projectile instanceof EntitySnowball
                || projectile instanceof EntityEgg
                || projectile instanceof com.futureold.entity.EntityIceBall
                || projectile instanceof EntityFireball
                || projectile instanceof com.futureold.entity.EntityModFirework)) {
            return;
        }
        Entity owner = projectile instanceof EntityArrow ? ((EntityArrow) projectile).shootingEntity
            : projectile instanceof EntityFireball ? ((EntityFireball) projectile).shootingEntity
                : projectile instanceof com.futureold.entity.EntityModFirework
                    ? ((com.futureold.entity.EntityModFirework) projectile).owner()
                    : ((EntityThrowable) projectile).getThrower();
        boolean may = owner instanceof EntityPlayer ? ((EntityPlayer) owner).capabilities.allowEdit
            : owner == null || world.getGameRules()
                .getGameRuleBooleanValue("mobGriefing");
        if (may) {
            world.setBlockMetadataWithNotify(x, y, z, world.getBlockMetadata(x, y, z) | CRACKED, 4);
            world.func_147480_a(x, y, z, true);
        }
    }

    /** An arrow that sticks in it. */
    @Override
    public void onEntityCollidedWithBlock(World world, int x, int y, int z, Entity entity) {
        if (entity instanceof EntityArrow) {
            projectileHit(world, x, y, z, entity);
        }
    }

    @Override
    public ItemStack getPickBlock(MovingObjectPosition target, World world, int x, int y, int z, EntityPlayer player) {
        TileEntity te = world.getTileEntity(x, y, z);
        return item(te instanceof Tile ? ((Tile) te).sides : bricks());
    }

    @Override
    public boolean hasComparatorInputOverride() {
        return true;
    }

    @Override
    public int getComparatorInputOverride(World world, int x, int y, int z, int side) {
        TileEntity te = world.getTileEntity(x, y, z);
        return te instanceof IInventory ? Container.calcRedstoneFromInventory((IInventory) te) : 0;
    }

    // ------------------------------------------------------------------ sides

    /** PotDecorations' order: back, left, right, front. */
    public static final int BACK = 0, LEFT = 1, RIGHT = 2, FRONT = 3;
    private static final String[] SIDE_KEYS = { "back", "left", "right", "front" };

    /** PotDecorations.allBrick: an item's sides when it has none of its own (the item's default). */
    static ItemStack[] bricks() {
        ItemStack[] out = new ItemStack[4];
        for (int i = 0; i < 4; i++) {
            out[i] = Archaeology.brick();
        }
        return out;
    }

    /** The pot item with these sides; all bricks means no tag, so it stacks. */
    public static ItemStack item(ItemStack[] sides) {
        ItemStack out = com.futureold.content.Refs.stack(Archaeology.data().pot, 1);
        boolean bricks = true;
        for (ItemStack s : sides) {
            bricks &= s != null && s.isItemEqual(Archaeology.brick());
        }
        if (!bricks) {
            NBTTagCompound tag = new NBTTagCompound();
            tag.setTag("sherds", writeSides(sides));
            out.setTagCompound(tag);
        }
        return out;
    }

    /** An item's sides: its "sherds", else all bricks. */
    public static ItemStack[] sides(ItemStack stack) {
        if (stack != null && stack.hasTagCompound()
            && stack.getTagCompound()
                .hasKey("sherds")) {
            return readSides(
                stack.getTagCompound()
                    .getCompoundTag("sherds"));
        }
        return bricks();
    }

    static NBTTagCompound writeSides(ItemStack[] sides) {
        NBTTagCompound tag = new NBTTagCompound();
        for (int i = 0; i < 4; i++) {
            if (sides[i] != null) {
                tag.setTag(SIDE_KEYS[i], sides[i].writeToNBT(new NBTTagCompound()));
            }
        }
        return tag;
    }

    static ItemStack[] readSides(NBTTagCompound tag) {
        ItemStack[] out = new ItemStack[4];
        for (int i = 0; i < 4; i++) {
            if (tag.hasKey(SIDE_KEYS[i])) {
                out[i] = ItemStack.loadItemStackFromNBT(tag.getCompoundTag(SIDE_KEYS[i]));
            }
        }
        return out;
    }

    /** PotDecorations.addToTooltip: unless it has no sides, a blank line and their names (front, left, right, back). */
    @SuppressWarnings({ "rawtypes", "unchecked" })
    static void tooltip(ItemStack stack, List lines) {
        ItemStack[] s = sides(stack);
        if (s[0] == null && s[1] == null && s[2] == null && s[3] == null) {
            return;
        }
        lines.add("");
        for (int i : new int[] { FRONT, LEFT, RIGHT, BACK }) {
            if (s[i] != null) {
                lines.add(EnumChatFormatting.GRAY + s[i].getDisplayName());
            }
        }
    }

    /** The pot's item: placed with its sides, which its tooltip lists. */
    public static class ItemDecoratedPot extends ItemBlock {

        public ItemDecoratedPot(Block block) {
            super(block);
        }

        @Override
        @SideOnly(Side.CLIENT)
        @SuppressWarnings({ "rawtypes" })
        public void addInformation(ItemStack stack, EntityPlayer player, List lines, boolean advanced) {
            tooltip(stack, lines);
        }
    }

    // ------------------------------------------------------------------ the tile

    /** DecoratedPotBlockEntity: its sides, its one stack, its wobble. */
    public static class Tile extends TileEntity implements IInventory {

        ItemStack[] sides = bricks();
        ItemStack item;
        /** The world's tick its wobble started and its style (-1 none), on the client. */
        public long wobbleStartedAtTick;
        public int wobbleStyle = -1;

        public ItemStack[] sides() {
            return this.sides;
        }

        public int facing() {
            return BlockDecoratedPot.facing(getBlockMetadata());
        }

        void wobble(int style) {
            this.worldObj.addBlockEvent(this.xCoord, this.yCoord, this.zCoord, getBlockType(), WOBBLE, style);
        }

        @Override
        public boolean receiveClientEvent(int event, int data) {
            if (event == WOBBLE && data >= 0 && data < WOBBLE_TICKS.length) {
                this.wobbleStartedAtTick = this.worldObj.getTotalWorldTime();
                this.wobbleStyle = data;
                return true;
            }
            return super.receiveClientEvent(event, data);
        }

        @Override
        public boolean canUpdate() {
            return false;
        }

        @Override
        public void writeToNBT(NBTTagCompound tag) {
            super.writeToNBT(tag);
            writeCustom(tag);
            if (this.item != null) {
                tag.setTag("item", this.item.writeToNBT(new NBTTagCompound()));
            }
        }

        private void writeCustom(NBTTagCompound tag) {
            if (this.sides[0] != null || this.sides[1] != null || this.sides[2] != null || this.sides[3] != null) {
                tag.setTag("sherds", writeSides(this.sides));
            }
        }

        @Override
        public void readFromNBT(NBTTagCompound tag) {
            super.readFromNBT(tag);
            this.sides = tag.hasKey("sherds") ? readSides(tag.getCompoundTag("sherds")) : new ItemStack[4];
            this.item = tag.hasKey("item") ? ItemStack.loadItemStackFromNBT(tag.getCompoundTag("item")) : null;
        }

        /** getUpdateTag: its sides, for the renderer. */
        @Override
        public Packet getDescriptionPacket() {
            NBTTagCompound tag = new NBTTagCompound();
            writeCustom(tag);
            return new S35PacketUpdateTileEntity(this.xCoord, this.yCoord, this.zCoord, 0, tag);
        }

        @Override
        public void onDataPacket(NetworkManager net, S35PacketUpdateTileEntity packet) {
            NBTTagCompound tag = packet.func_148857_g();
            this.sides = tag.hasKey("sherds") ? readSides(tag.getCompoundTag("sherds")) : new ItemStack[4];
        }

        // ContainerSingleItem: one slot, open to every side

        @Override
        public int getSizeInventory() {
            return 1;
        }

        @Override
        public ItemStack getStackInSlot(int slot) {
            return slot == 0 ? this.item : null;
        }

        @Override
        public ItemStack decrStackSize(int slot, int count) {
            if (slot != 0 || this.item == null) {
                return null;
            }
            ItemStack out = this.item.splitStack(count);
            if (this.item.stackSize <= 0) {
                this.item = null;
            }
            markDirty();
            return out;
        }

        @Override
        public ItemStack getStackInSlotOnClosing(int slot) {
            return null;
        }

        @Override
        public void setInventorySlotContents(int slot, ItemStack stack) {
            if (slot == 0) {
                this.item = stack;
                markDirty();
            }
        }

        @Override
        public String getInventoryName() {
            return "container.decorated_pot";
        }

        @Override
        public boolean hasCustomInventoryName() {
            return false;
        }

        @Override
        public int getInventoryStackLimit() {
            return 64;
        }

        @Override
        public boolean isUseableByPlayer(EntityPlayer player) {
            return false;
        }

        @Override
        public void openInventory() {}

        @Override
        public void closeInventory() {}

        @Override
        public boolean isItemValidForSlot(int slot, ItemStack stack) {
            return true;
        }
    }
}
