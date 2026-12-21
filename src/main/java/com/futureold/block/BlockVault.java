package com.futureold.block;

import java.util.List;
import java.util.Random;

import net.minecraft.block.Block;
import net.minecraft.block.material.Material;
import net.minecraft.client.renderer.texture.IIconRegister;
import net.minecraft.creativetab.CreativeTabs;
import net.minecraft.entity.EntityLivingBase;
import net.minecraft.entity.player.EntityPlayer;
import net.minecraft.item.Item;
import net.minecraft.item.ItemBlock;
import net.minecraft.item.ItemStack;
import net.minecraft.tileentity.TileEntity;
import net.minecraft.util.IIcon;
import net.minecraft.util.MathHelper;
import net.minecraft.util.StatCollector;
import net.minecraft.world.IBlockAccess;
import net.minecraft.world.World;
import net.minecraftforge.common.util.ForgeDirection;

import com.futureold.content.Spec;

import cpw.mods.fml.relauncher.Side;
import cpw.mods.fml.relauncher.SideOnly;

/** Vault: meta = facing | state << 2, ominous kept in the tile; using a key item tries to unlock it. */
public class BlockVault extends Block implements BakedModels.Holder, BakedModels.Keyed {

    private final String name;

    BlockVault(Spec.BlockSpec spec, Material material) {
        super(material);
        this.name = spec.name;
    }

    @Override
    public String modelName() {
        return this.name;
    }

    @Override
    public String[] modelKeys(IBlockAccess world, int x, int y, int z) {
        TileEntity te = world.getTileEntity(x, y, z);
        boolean ominous = te instanceof Vault && ((Vault) te).isOminous();
        return new String[] { (ominous ? "o" : "") + world.getBlockMetadata(x, y, z) };
    }

    @Override
    @SideOnly(Side.CLIENT)
    public void registerBlockIcons(IIconRegister register) {
        BakedModels.registerIcons(register);
    }

    @Override
    @SideOnly(Side.CLIENT)
    public IIcon getIcon(int side, int meta) {
        return BakedModels.particle(this.name, meta);
    }

    @Override
    public int getRenderType() {
        return BakedModels.renderType;
    }

    /** noOcclusion: its neighbours' faces are drawn. */
    @Override
    public boolean isOpaqueCube() {
        return false;
    }

    @Override
    public boolean renderAsNormalBlock() {
        return false;
    }

    @Override
    public boolean isSideSolid(IBlockAccess world, int x, int y, int z, ForgeDirection side) {
        return true;
    }

    @Override
    public boolean isNormalCube(IBlockAccess world, int x, int y, int z) {
        return true;
    }

    @Override
    public int getLightValue(IBlockAccess world, int x, int y, int z) {
        return world.getBlock(x, y, z) == this ? Vault.state(world.getBlockMetadata(x, y, z)).lightLevel
            : super.getLightValue(world, x, y, z);
    }

    @Override
    public boolean hasTileEntity(int meta) {
        return true;
    }

    @Override
    public TileEntity createTileEntity(World world, int meta) {
        return new Vault();
    }

    /** getStateForPlacement: facing the placer (the opposite of its horizontal direction), inactive. */
    @Override
    public void onBlockPlacedBy(World world, int x, int y, int z, EntityLivingBase placer, ItemStack stack) {
        int look = MathHelper.floor_double(placer.rotationYaw * 4.0F / 360.0F + 0.5D) & 3;
        world.setBlockMetadataWithNotify(x, y, z, (look + 2) & 3, 2);
        TileEntity te = world.getTileEntity(x, y, z);
        if (te instanceof Vault && stack.getItemDamage() == 1) {
            ((Vault) te).setOminous(true);
        }
    }

    /** useItemOn: an item in hand while awake goes to the vault as a key (the server's to judge). */
    @Override
    public boolean onBlockActivated(World world, int x, int y, int z, EntityPlayer player, int side, float hx, float hy,
        float hz) {
        ItemStack held = player.getCurrentEquippedItem();
        if (held == null || Vault.state(world.getBlockMetadata(x, y, z)) != Vault.State.ACTIVE) {
            return false;
        }
        if (!world.isRemote) {
            TileEntity te = world.getTileEntity(x, y, z);
            if (te instanceof Vault) {
                ((Vault) te).tryInsertKey(player, held);
                if (held.stackSize <= 0) {
                    player.inventory.setInventorySlotContents(player.inventory.currentItem, null);
                }
            }
        }
        return true;
    }

    @Override
    public Item getItemDropped(int meta, Random random, int fortune) {
        return null;
    }

    @Override
    public int quantityDropped(Random random) {
        return 0;
    }

    @Override
    public int damageDropped(int meta) {
        return 0;
    }

    /** The picked item: the ominous vault for an ominous one. */
    @Override
    public int getDamageValue(World world, int x, int y, int z) {
        TileEntity te = world.getTileEntity(x, y, z);
        return te instanceof Vault && ((Vault) te).isOminous() ? 1 : 0;
    }

    @Override
    @SideOnly(Side.CLIENT)
    @SuppressWarnings({ "unchecked", "rawtypes" })
    public void getSubBlocks(Item item, CreativeTabs tab, List list) {
        list.add(new ItemStack(item, 1, 0));
        list.add(new ItemStack(item, 1, 1));
    }

    /** The vault's item: damage 1 the ominous vault, by its own name. */
    public static class ItemVault extends ItemBlock {

        public ItemVault(Block block) {
            super(block);
            setHasSubtypes(true);
        }

        @Override
        public int getMetadata(int damage) {
            return 0;
        }

        @Override
        public String getItemStackDisplayName(ItemStack stack) {
            return stack.getItemDamage() == 1 ? StatCollector.translateToLocal("futureold.ominous_vault")
                : super.getItemStackDisplayName(stack);
        }
    }
}
