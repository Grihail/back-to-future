package com.futureold.block;

import java.util.Map;

import net.minecraft.block.Block;
import net.minecraft.block.material.Material;
import net.minecraft.client.renderer.texture.IIconRegister;
import net.minecraft.enchantment.Enchantment;
import net.minecraft.enchantment.EnchantmentHelper;
import net.minecraft.entity.EntityLivingBase;
import net.minecraft.entity.item.EntityXPOrb;
import net.minecraft.entity.player.EntityPlayer;
import net.minecraft.entity.player.InventoryPlayer;
import net.minecraft.init.Items;
import net.minecraft.inventory.Container;
import net.minecraft.inventory.IInventory;
import net.minecraft.inventory.InventoryBasic;
import net.minecraft.inventory.InventoryCraftResult;
import net.minecraft.inventory.Slot;
import net.minecraft.item.ItemStack;
import net.minecraft.util.IIcon;
import net.minecraft.util.MathHelper;
import net.minecraft.world.IBlockAccess;
import net.minecraft.world.World;

import com.futureold.FutureOld;
import com.futureold.content.Spec;

import cpw.mods.fml.relauncher.Side;
import cpw.mods.fml.relauncher.SideOnly;

/** Grindstone: strips enchantments for some experience, or merges two damaged items; on floor, wall or ceiling. */
public class BlockGrindstone extends Block implements BakedModels.Holder {

    public static final int GUI = 4;

    private final String name;

    BlockGrindstone(Spec.BlockSpec spec, Material material) {
        super(material);
        this.name = spec.name;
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

    /** Its wheel and legs: most of the block, standing on its face. */
    @Override
    public void setBlockBoundsBasedOnState(IBlockAccess world, int x, int y, int z) {
        float p = 1.0F / 16;
        int meta = world.getBlockMetadata(x, y, z);
        boolean alongX = (meta & 1) == 1;
        int face = meta >> 2 & 3;
        if (face == 1) {
            // On a wall: the wheel's axis along the wall
            setBlockBounds(
                alongX ? 0 : 2 * p,
                2 * p,
                alongX ? 2 * p : 0,
                alongX ? 1 : 14 * p,
                14 * p,
                alongX ? 14 * p : 1);
        } else {
            setBlockBounds(2 * p, face == 2 ? 3 * p : 0, 2 * p, 14 * p, face == 2 ? 1 : 13 * p, 14 * p);
        }
    }

    /** On the face clicked: a floor, a ceiling (turned by the look) or a wall (facing out of it). */
    @Override
    public int onBlockPlaced(World world, int x, int y, int z, int side, float hx, float hy, float hz, int meta) {
        if (side == 0) {
            return 2 << 2;
        }
        if (side == 1) {
            return 0;
        }
        int[] facing = { 0, 0, 2, 0, 1, 3 };
        return facing[side] | 1 << 2;
    }

    @Override
    public void onBlockPlacedBy(World world, int x, int y, int z, EntityLivingBase placer, ItemStack stack) {
        int meta = world.getBlockMetadata(x, y, z);
        if ((meta >> 2 & 3) != 1) {
            int look = MathHelper.floor_double(placer.rotationYaw * 4.0F / 360.0F + 0.5D) & 3;
            world.setBlockMetadataWithNotify(x, y, z, meta & 12 | (look + 2) & 3, 2);
        }
    }

    @Override
    public boolean onBlockActivated(World world, int x, int y, int z, EntityPlayer player, int side, float hx, float hy,
        float hz) {
        if (!world.isRemote) {
            player.openGui(FutureOld.instance, GUI, world, x, y, z);
        }
        return true;
    }

    @Override
    public int damageDropped(int meta) {
        return 0;
    }

    @Override
    public int getDamageValue(World world, int x, int y, int z) {
        return 0;
    }

    /** 26.3's GrindstoneMenu. */
    public static class ContainerGrind extends Container {

        public final IInventory input = new InventoryBasic("grindstone", false, 2) {

            @Override
            public void markDirty() {
                super.markDirty();
                ContainerGrind.this.onCraftMatrixChanged(this);
            }
        };
        private final InventoryCraftResult output = new InventoryCraftResult();
        private final World world;
        private final int x;
        private final int y;
        private final int z;

        public ContainerGrind(InventoryPlayer inv, World world, int x, int y, int z) {
            this.world = world;
            this.x = x;
            this.y = y;
            this.z = z;
            addSlotToContainer(new Slot(this.input, 0, 49, 19) {

                @Override
                public boolean isItemValid(ItemStack s) {
                    return s.isItemStackDamageable() || s.getItem() == Items.enchanted_book || s.isItemEnchanted();
                }
            });
            addSlotToContainer(new Slot(this.input, 1, 49, 40) {

                @Override
                public boolean isItemValid(ItemStack s) {
                    return s.isItemStackDamageable() || s.getItem() == Items.enchanted_book || s.isItemEnchanted();
                }
            });
            addSlotToContainer(new Slot(this.output, 2, 129, 34) {

                @Override
                public boolean isItemValid(ItemStack s) {
                    return false;
                }

                @Override
                public void onPickupFromSlot(EntityPlayer player, ItemStack stack) {
                    if (!player.worldObj.isRemote) {
                        int xp = experience(ContainerGrind.this.input.getStackInSlot(0), player)
                            + experience(ContainerGrind.this.input.getStackInSlot(1), player);
                        while (xp > 0) {
                            int orb = EntityXPOrb.getXPSplit(xp);
                            xp -= orb;
                            player.worldObj.spawnEntityInWorld(
                                new EntityXPOrb(
                                    player.worldObj,
                                    ContainerGrind.this.x + 0.5D,
                                    ContainerGrind.this.y + 0.5D,
                                    ContainerGrind.this.z + 0.5D,
                                    orb));
                        }
                        player.worldObj.playSoundEffect(
                            ContainerGrind.this.x + 0.5D,
                            ContainerGrind.this.y + 0.5D,
                            ContainerGrind.this.z + 0.5D,
                            FutureOld.MOD_ID + ":block.grindstone.use",
                            1.0F,
                            1.0F);
                    }
                    ContainerGrind.this.input.setInventorySlotContents(0, null);
                    ContainerGrind.this.input.setInventorySlotContents(1, null);
                    super.onPickupFromSlot(player, stack);
                }
            });
            for (int row = 0; row < 3; row++) {
                for (int col = 0; col < 9; col++) {
                    addSlotToContainer(new Slot(inv, col + row * 9 + 9, 8 + col * 18, 84 + row * 18));
                }
            }
            for (int col = 0; col < 9; col++) {
                addSlotToContainer(new Slot(inv, col, 8 + col * 18, 142));
            }
        }

        /** 26.3's getExperienceFromItem: half to all of the enchantments' minimal costs. */
        @SuppressWarnings("unchecked")
        private static int experience(ItemStack s, EntityPlayer player) {
            if (s == null) {
                return 0;
            }
            int cost = 0;
            Map<Integer, Integer> enchantments = EnchantmentHelper.getEnchantments(s);
            for (Map.Entry<Integer, Integer> e : enchantments.entrySet()) {
                Enchantment en = Enchantment.enchantmentsList[e.getKey()];
                if (en != null) {
                    cost += en.getMinEnchantability(e.getValue());
                }
            }
            if (cost <= 0) {
                return 0;
            }
            int half = (int) Math.ceil(cost / 2.0D);
            return half + player.worldObj.rand.nextInt(cost - half + 1);
        }

        /** The item without its enchantments (an enchanted book: a book). */
        private static ItemStack bare(ItemStack s) {
            if (s.getItem() == Items.enchanted_book) {
                return new ItemStack(Items.book, s.stackSize);
            }
            ItemStack out = s.copy();
            if (out.hasTagCompound()) {
                out.getTagCompound()
                    .removeTag("ench");
                out.getTagCompound()
                    .removeTag("RepairCost");
                if (out.getTagCompound()
                    .hasNoTags()) {
                    out.setTagCompound(null);
                }
            }
            return out;
        }

        @Override
        public void onCraftMatrixChanged(IInventory inv) {
            this.output.setInventorySlotContents(0, result(this.input.getStackInSlot(0), this.input.getStackInSlot(1)));
            detectAndSendChanges();
        }

        /** What the two slots (either may be empty) give, or null. */
        public static ItemStack result(ItemStack a, ItemStack b) {
            ItemStack out = null;
            if (a != null && b != null) {
                if (a.getItem() == b.getItem() && a.isItemStackDamageable() && a.stackSize == 1 && b.stackSize == 1) {
                    int max = a.getMaxDamage();
                    int left = (max - a.getItemDamage()) + (max - b.getItemDamage()) + max * 5 / 100;
                    out = bare(a);
                    out.setItemDamage(Math.max(0, max - left));
                }
            } else if (a != null || b != null) {
                ItemStack s = a != null ? a : b;
                if (s.isItemEnchanted() || s.getItem() == Items.enchanted_book) {
                    out = bare(s);
                    out.stackSize = 1;
                }
            }
            return out;
        }

        @Override
        public boolean canInteractWith(EntityPlayer player) {
            return this.world.getBlock(this.x, this.y, this.z) instanceof BlockGrindstone
                && player.getDistanceSq(this.x + 0.5D, this.y + 0.5D, this.z + 0.5D) <= 64.0D;
        }

        @Override
        public void onContainerClosed(EntityPlayer player) {
            super.onContainerClosed(player);
            if (!this.world.isRemote) {
                for (int i = 0; i < 2; i++) {
                    ItemStack s = this.input.getStackInSlotOnClosing(i);
                    if (s != null) {
                        player.dropPlayerItemWithRandomChoice(s, false);
                    }
                }
            }
        }

        @Override
        public ItemStack transferStackInSlot(EntityPlayer player, int index) {
            Slot slot = (Slot) this.inventorySlots.get(index);
            if (slot == null || !slot.getHasStack()) {
                return null;
            }
            ItemStack stack = slot.getStack();
            ItemStack copy = stack.copy();
            if (index <= 2) {
                if (!mergeItemStack(stack, 3, 39, true)) {
                    return null;
                }
                slot.onSlotChange(stack, copy);
            } else if (((Slot) this.inventorySlots.get(0)).isItemValid(stack)) {
                if (!mergeItemStack(stack, 0, 2, false)) {
                    return null;
                }
            } else if (index < 30) {
                if (!mergeItemStack(stack, 30, 39, false)) {
                    return null;
                }
            } else if (!mergeItemStack(stack, 3, 30, false)) {
                return null;
            }
            if (stack.stackSize == 0) {
                slot.putStack(null);
            } else {
                slot.onSlotChanged();
            }
            if (stack.stackSize == copy.stackSize) {
                return null;
            }
            slot.onPickupFromSlot(player, stack);
            return copy;
        }
    }

}
