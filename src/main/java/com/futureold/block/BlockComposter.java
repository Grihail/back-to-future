package com.futureold.block;

import java.io.InputStream;
import java.io.InputStreamReader;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Random;

import net.minecraft.block.BlockContainer;
import net.minecraft.block.material.Material;
import net.minecraft.client.renderer.texture.IIconRegister;
import net.minecraft.entity.Entity;
import net.minecraft.entity.item.EntityItem;
import net.minecraft.entity.player.EntityPlayer;
import net.minecraft.init.Items;
import net.minecraft.inventory.ISidedInventory;
import net.minecraft.item.Item;
import net.minecraft.item.ItemStack;
import net.minecraft.tileentity.TileEntity;
import net.minecraft.util.AxisAlignedBB;
import net.minecraft.util.IIcon;
import net.minecraft.world.World;

import com.futureold.FutureOld;
import com.futureold.content.Refs;
import com.futureold.content.Spec;
import com.google.gson.Gson;
import com.google.gson.reflect.TypeToken;

import cpw.mods.fml.relauncher.Side;
import cpw.mods.fml.relauncher.SideOnly;

/** Composter: compostables add layers by their 26.3 chance, a full one gives bone meal; meta is the level 0-8. */
public class BlockComposter extends BlockContainer implements BakedModels.Holder {

    private static Map<String, Integer> chances;

    private final String name;

    BlockComposter(Spec.BlockSpec spec, Material material) {
        super(material);
        this.name = spec.name;
    }

    /** The chance in percent that an item adds a layer, 0 when it cannot be composted. */
    static synchronized int chance(ItemStack s) {
        if (chances == null) {
            chances = new HashMap<>();
            try (InputStream in = BlockComposter.class.getResourceAsStream("/assets/futureold/compost.json")) {
                Map<String, Integer> refs = new Gson()
                    .fromJson(new InputStreamReader(in, "UTF-8"), new TypeToken<Map<String, Integer>>() {}.getType());
                for (Map.Entry<String, Integer> e : refs.entrySet()) {
                    ItemStack r = Refs.stack(e.getKey(), 1);
                    if (r != null) {
                        chances.put(key(r.getItem(), r.getItemDamage()), e.getValue());
                    }
                }
            } catch (Exception e) {
                FutureOld.LOGGER.error("compost.json", e);
            }
        }
        if (s == null) {
            return 0;
        }
        Integer c = chances.get(key(s.getItem(), s.getItemDamage()));
        return c == null ? 0 : c;
    }

    private static String key(Item item, int meta) {
        return Item.getIdFromItem(item) + ":" + meta;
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
    public boolean isOpaqueCube() {
        return false;
    }

    @Override
    public boolean renderAsNormalBlock() {
        return false;
    }

    /** 26.3's: a floor and four walls 2 pixels thick, open inside. */
    @Override
    @SuppressWarnings({ "rawtypes", "unchecked" })
    public void addCollisionBoxesToList(World world, int x, int y, int z, AxisAlignedBB mask, List list,
        Entity entity) {
        double p = 2.0D / 16;
        double[][] boxes = { { 0, 0, 0, 1, p, 1 }, { 0, 0, 0, p, 1, 1 }, { 1 - p, 0, 0, 1, 1, 1 }, { 0, 0, 0, 1, 1, p },
            { 0, 0, 1 - p, 1, 1, 1 } };
        for (double[] b : boxes) {
            AxisAlignedBB box = AxisAlignedBB
                .getBoundingBox(x + b[0], y + b[1], z + b[2], x + b[3], y + b[4], z + b[5]);
            if (mask.intersectsWith(box)) {
                list.add(box);
            }
        }
    }

    @Override
    public boolean onBlockActivated(World world, int x, int y, int z, EntityPlayer player, int side, float hx, float hy,
        float hz) {
        int level = world.getBlockMetadata(x, y, z);
        ItemStack held = player.getHeldItem();
        if (level == 8) {
            if (!world.isRemote) {
                EntityItem drop = new EntityItem(world, x + 0.5D, y + 1.01D, z + 0.5D, new ItemStack(Items.dye, 1, 15));
                drop.motionX = drop.motionY = drop.motionZ = 0;
                drop.delayBeforeCanPickup = 10;
                world.spawnEntityInWorld(drop);
                empty(world, x, y, z);
            }
            return true;
        }
        if (level < 7 && chance(held) > 0) {
            if (!world.isRemote) {
                add(world, x, y, z, held);
                if (!player.capabilities.isCreativeMode) {
                    held.stackSize--;
                }
            }
            return true;
        }
        return false;
    }

    /** 26.3's addItem: a layer by the item's chance (always into an empty one), with its sound; false if none. */
    static boolean add(World world, int x, int y, int z, ItemStack item) {
        int level = world.getBlockMetadata(x, y, z);
        boolean layer = level == 0 || world.rand.nextInt(100) < chance(item);
        if (layer) {
            world.setBlockMetadataWithNotify(x, y, z, level + 1, 3);
            if (level + 1 == 7) {
                world.scheduleBlockUpdate(x, y, z, world.getBlock(x, y, z), 20);
            }
        }
        world.playSoundEffect(
            x + 0.5D,
            y + 0.5D,
            z + 0.5D,
            FutureOld.MOD_ID + (layer ? ":block.composter.fill_success" : ":block.composter.fill"),
            1.0F,
            1.0F);
        // 26.3's composter particles: green specks over the contents
        world.playAuxSFX(2005, x, y, z, 0);
        return layer;
    }

    /** ComposterBlock.insertItem of a villager: a layer by the item's chance, its sound and particles left out. */
    public static boolean addQuietly(World world, int x, int y, int z, ItemStack item) {
        int level = world.getBlockMetadata(x, y, z);
        if (level >= 7 || chance(item) <= 0) {
            return false;
        }
        boolean layer = level == 0 || world.rand.nextInt(100) < chance(item);
        if (layer) {
            world.setBlockMetadataWithNotify(x, y, z, level + 1, 3);
            if (level + 1 == 7) {
                world.scheduleBlockUpdate(x, y, z, world.getBlock(x, y, z), 20);
            }
        }
        return layer;
    }

    /** Level event 1500: the fill's sound (success if a layer was added) and particles. */
    public static void fillEffects(World world, int x, int y, int z, boolean success) {
        world.playSoundEffect(
            x + 0.5D,
            y + 0.5D,
            z + 0.5D,
            FutureOld.MOD_ID + (success ? ":block.composter.fill_success" : ":block.composter.fill"),
            1.0F,
            1.0F);
        world.playAuxSFX(2005, x, y, z, 0);
    }

    public static void empty(World world, int x, int y, int z) {
        world.setBlockMetadataWithNotify(x, y, z, 0, 3);
        world.playSoundEffect(x + 0.5D, y + 0.5D, z + 0.5D, FutureOld.MOD_ID + ":block.composter.empty", 1.0F, 1.0F);
    }

    /** At 7: ripe, with its sound. */
    @Override
    public void updateTick(World world, int x, int y, int z, Random r) {
        if (world.getBlockMetadata(x, y, z) == 7) {
            world.setBlockMetadataWithNotify(x, y, z, 8, 3);
            world
                .playSoundEffect(x + 0.5D, y + 0.5D, z + 0.5D, FutureOld.MOD_ID + ":block.composter.ready", 1.0F, 1.0F);
        }
    }

    @Override
    public boolean hasComparatorInputOverride() {
        return true;
    }

    @Override
    public int getComparatorInputOverride(World world, int x, int y, int z, int side) {
        return world.getBlockMetadata(x, y, z);
    }

    @Override
    public int damageDropped(int meta) {
        return 0;
    }

    @Override
    public int getDamageValue(World world, int x, int y, int z) {
        return 0;
    }

    @Override
    public TileEntity createNewTileEntity(World world, int meta) {
        return new Tile();
    }

    /** Hopper side of the composter: slot 0 from above composts, slot 1 below holds the bone meal. */
    public static class Tile extends TileEntity implements ISidedInventory {

        @Override
        public boolean canUpdate() {
            return false;
        }

        private int level() {
            return this.worldObj == null ? 0 : this.worldObj.getBlockMetadata(this.xCoord, this.yCoord, this.zCoord);
        }

        @Override
        public int[] getAccessibleSlotsFromSide(int side) {
            return side == 0 ? new int[] { 1 } : side == 1 ? new int[] { 0 } : new int[0];
        }

        @Override
        public boolean canInsertItem(int slot, ItemStack stack, int side) {
            return slot == 0 && side == 1 && level() < 7 && chance(stack) > 0;
        }

        @Override
        public boolean canExtractItem(int slot, ItemStack stack, int side) {
            return slot == 1 && side == 0 && level() == 8;
        }

        @Override
        public int getSizeInventory() {
            return 2;
        }

        @Override
        public ItemStack getStackInSlot(int slot) {
            return slot == 1 && level() == 8 ? new ItemStack(Items.dye, 1, 15) : null;
        }

        @Override
        public ItemStack decrStackSize(int slot, int n) {
            if (slot == 1 && level() == 8 && !this.worldObj.isRemote) {
                empty(this.worldObj, this.xCoord, this.yCoord, this.zCoord);
                return new ItemStack(Items.dye, 1, 15);
            }
            return null;
        }

        @Override
        public ItemStack getStackInSlotOnClosing(int slot) {
            return null;
        }

        @Override
        public void setInventorySlotContents(int slot, ItemStack stack) {
            if (slot == 0 && stack != null && level() < 7 && !this.worldObj.isRemote) {
                add(this.worldObj, this.xCoord, this.yCoord, this.zCoord, stack);
            }
        }

        @Override
        public String getInventoryName() {
            return "container.composter";
        }

        @Override
        public boolean hasCustomInventoryName() {
            return false;
        }

        @Override
        public int getInventoryStackLimit() {
            return 1;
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
            return slot == 0 && chance(stack) > 0;
        }
    }

}
