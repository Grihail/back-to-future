package com.futureold.block;

import java.util.List;
import java.util.Random;

import net.minecraft.block.Block;
import net.minecraft.block.material.Material;
import net.minecraft.client.renderer.texture.IIconRegister;
import net.minecraft.entity.Entity;
import net.minecraft.entity.EntityLivingBase;
import net.minecraft.entity.player.EntityPlayer;
import net.minecraft.entity.projectile.EntityArrow;
import net.minecraft.init.Blocks;
import net.minecraft.item.Item;
import net.minecraft.item.ItemStack;
import net.minecraft.util.AxisAlignedBB;
import net.minecraft.util.IIcon;
import net.minecraft.util.MathHelper;
import net.minecraft.world.IBlockAccess;
import net.minecraft.world.World;
import net.minecraftforge.common.util.ForgeDirection;
import net.minecraftforge.event.entity.player.PlayerInteractEvent;

import com.futureold.FutureOld;
import com.futureold.content.Spec;

import cpw.mods.fml.common.eventhandler.SubscribeEvent;
import cpw.mods.fml.relauncher.Side;
import cpw.mods.fml.relauncher.SideOnly;

/** Button on a wall, floor or ceiling (bit 8 pressed); wooden ones are pressed by arrows. */
public class BlockModButton extends Block implements BakedModels.Holder {

    static final int PRESSED = 8;
    /** The vanilla side each place looks out of (floor up, ceiling down, then the wall's way). */
    private static final int[] SIDE = { 1, 1, 0, 0, 2, 3, 4, 5 };

    private final String name;
    private final boolean wooden;
    /** 26.3's sound set: block.<sounds>.click_on and click_off. */
    private final String sounds;

    BlockModButton(Spec.BlockSpec spec, Material material) {
        super(material);
        this.name = spec.name;
        this.sounds = spec.variants.get(0).special;
        this.wooden = !"stone_button".equals(this.sounds);
        setTickRandomly(false);
    }

    @Override
    public String modelName() {
        return this.name;
    }

    /** Vanilla's button this one stands for (the oak and the stone one), or null. */
    private Block vanilla() {
        return this.name.equals("oak_button") ? Blocks.wooden_button
            : this.name.equals("stone_button") ? Blocks.stone_button : null;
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

    @Override
    public int tickRate(World world) {
        return this.wooden ? 30 : 20;
    }

    // ------------------------------------------------------------------ shape

    @Override
    public AxisAlignedBB getCollisionBoundingBoxFromPool(World world, int x, int y, int z) {
        return null;
    }

    @Override
    public void setBlockBoundsBasedOnState(IBlockAccess world, int x, int y, int z) {
        bounds(world.getBlockMetadata(x, y, z));
    }

    @Override
    public void setBlockBoundsForItemRender() {
        float p = 1.0F / 16;
        setBlockBounds(5 * p, 6 * p, 6 * p, 11 * p, 10 * p, 10 * p);
    }

    /** 26.3's shapes: 6 by 4 pixels, 2 deep (1 pressed). */
    private void bounds(int meta) {
        float p = 1.0F / 16;
        float d = ((meta & PRESSED) != 0 ? 1 : 2) * p;
        int o = meta & 7;
        // Long across x, or across z (floor and ceiling facing east)
        float a0 = 5 * p;
        float a1 = 11 * p;
        float b0 = 6 * p;
        float b1 = 10 * p;
        switch (o) {
            case 0:
                setBlockBounds(a0, 0, b0, a1, d, b1);
                break;
            case 1:
                setBlockBounds(b0, 0, a0, b1, d, a1);
                break;
            case 2:
                setBlockBounds(a0, 1 - d, b0, a1, 1, b1);
                break;
            case 3:
                setBlockBounds(b0, 1 - d, a0, b1, 1, a1);
                break;
            case 4:
                setBlockBounds(a0, b0, 1 - d, a1, b1, 1);
                break;
            case 5:
                setBlockBounds(a0, b0, 0, a1, b1, d);
                break;
            case 6:
                setBlockBounds(1 - d, b0, a0, 1, b1, a1);
                break;
            default:
                setBlockBounds(0, b0, a0, d, b1, a1);
                break;
        }
    }

    // ------------------------------------------------------------------ where it is

    /** The place for the side it is put on, and the way the placer looks (floors and ceilings). */
    static int placeOf(int side, EntityLivingBase placer) {
        if (side <= 1) {
            int look = MathHelper.floor_double(placer.rotationYaw * 4.0F / 360.0F + 0.5D) & 3;
            // South and north look the same, as west and east
            int east = look == 1 || look == 3 ? 1 : 0;
            return (side == 1 ? 0 : 2) + east;
        }
        return side + 2;
    }

    /** The block it is on. */
    private static int[] support(int x, int y, int z, int meta) {
        int side = SIDE[meta & 7];
        ForgeDirection d = ForgeDirection.getOrientation(side);
        return new int[] { x - d.offsetX, y - d.offsetY, z - d.offsetZ, side };
    }

    private static boolean held(World world, int x, int y, int z, int meta) {
        int[] s = support(x, y, z, meta);
        return Support.full(world, s[0], s[1], s[2], ForgeDirection.getOrientation(s[3]));
    }

    @Override
    public boolean canPlaceBlockOnSide(World world, int x, int y, int z, int side) {
        ForgeDirection d = ForgeDirection.getOrientation(side);
        return Support.full(world, x - d.offsetX, y - d.offsetY, z - d.offsetZ, d);
    }

    @Override
    public boolean canPlaceBlockAt(World world, int x, int y, int z) {
        for (int side = 0; side < 6; side++) {
            if (canPlaceBlockOnSide(world, x, y, z, side)) {
                return true;
            }
        }
        return false;
    }

    /** The side clicked, until the placer is known (onBlockPlacedBy). */
    @Override
    public int onBlockPlaced(World world, int x, int y, int z, int side, float hx, float hy, float hz, int meta) {
        return side;
    }

    @Override
    public void onBlockPlacedBy(World world, int x, int y, int z, EntityLivingBase placer, ItemStack stack) {
        world.setBlockMetadataWithNotify(x, y, z, placeOf(world.getBlockMetadata(x, y, z), placer), 2);
    }

    @Override
    public void onNeighborBlockChange(World world, int x, int y, int z, Block neighbor) {
        if (!held(world, x, y, z, world.getBlockMetadata(x, y, z))) {
            dropBlockAsItem(world, x, y, z, world.getBlockMetadata(x, y, z), 0);
            world.setBlockToAir(x, y, z);
        }
    }

    // ------------------------------------------------------------------ pressing

    @Override
    public boolean onBlockActivated(World world, int x, int y, int z, EntityPlayer player, int side, float hx, float hy,
        float hz) {
        int meta = world.getBlockMetadata(x, y, z);
        if ((meta & PRESSED) != 0) {
            return true;
        }
        press(world, x, y, z, meta);
        return true;
    }

    private void press(World world, int x, int y, int z, int meta) {
        world.setBlockMetadataWithNotify(x, y, z, meta | PRESSED, 3);
        click(world, x, y, z, true);
        notifyAround(world, x, y, z, meta);
        world.scheduleBlockUpdate(x, y, z, this, tickRate(world));
    }

    @Override
    public void updateTick(World world, int x, int y, int z, Random random) {
        int meta = world.getBlockMetadata(x, y, z);
        if (world.isRemote || (meta & PRESSED) == 0) {
            return;
        }
        if (this.wooden && arrowIn(world, x, y, z, meta)) {
            world.scheduleBlockUpdate(x, y, z, this, tickRate(world));
            return;
        }
        world.setBlockMetadataWithNotify(x, y, z, meta & 7, 3);
        click(world, x, y, z, false);
        notifyAround(world, x, y, z, meta);
    }

    @Override
    public void onEntityCollidedWithBlock(World world, int x, int y, int z, Entity entity) {
        int meta = world.getBlockMetadata(x, y, z);
        if (!world.isRemote && this.wooden && (meta & PRESSED) == 0 && entity instanceof EntityArrow) {
            press(world, x, y, z, meta);
        }
    }

    private boolean arrowIn(World world, int x, int y, int z, int meta) {
        bounds(meta & 7);
        List<?> arrows = world.getEntitiesWithinAABB(
            EntityArrow.class,
            AxisAlignedBB.getBoundingBox(
                x + this.minX,
                y + this.minY,
                z + this.minZ,
                x + this.maxX,
                y + this.maxY,
                z + this.maxZ));
        return !arrows.isEmpty();
    }

    private void click(World world, int x, int y, int z, boolean on) {
        world.playSoundEffect(
            x + 0.5D,
            y + 0.5D,
            z + 0.5D,
            FutureOld.MOD_ID + ":block." + this.sounds + ".click_" + (on ? "on" : "off"),
            1.0F,
            1.0F);
    }

    private void notifyAround(World world, int x, int y, int z, int meta) {
        world.notifyBlocksOfNeighborChange(x, y, z, this);
        int[] s = support(x, y, z, meta);
        world.notifyBlocksOfNeighborChange(s[0], s[1], s[2], this);
    }

    @Override
    public void breakBlock(World world, int x, int y, int z, Block block, int meta) {
        if ((meta & PRESSED) != 0) {
            notifyAround(world, x, y, z, meta);
        }
        super.breakBlock(world, x, y, z, block, meta);
    }

    @Override
    public boolean canProvidePower() {
        return true;
    }

    @Override
    public int isProvidingWeakPower(IBlockAccess world, int x, int y, int z, int side) {
        return (world.getBlockMetadata(x, y, z) & PRESSED) != 0 ? 15 : 0;
    }

    /** Strongly to the block it is on. */
    @Override
    public int isProvidingStrongPower(IBlockAccess world, int x, int y, int z, int side) {
        int meta = world.getBlockMetadata(x, y, z);
        return (meta & PRESSED) != 0 && SIDE[meta & 7] == side ? 15 : 0;
    }

    // ------------------------------------------------------------------ drops

    @Override
    public Item getItemDropped(int meta, Random random, int fortune) {
        Block v = vanilla();
        return Item.getItemFromBlock(v != null ? v : this);
    }

    @Override
    public int damageDropped(int meta) {
        return 0;
    }

    @Override
    @SideOnly(Side.CLIENT)
    public Item getItem(World world, int x, int y, int z) {
        return getItemDropped(0, null, 0);
    }

    @Override
    public int getDamageValue(World world, int x, int y, int z) {
        return 0;
    }

    /** Vanilla's oak and stone buttons used on a floor or a ceiling put the mod's (vanilla's cannot be there). */
    public static final class Placer {

        private static final java.util.Map<Class<?>, Boolean> USABLE = new java.util.HashMap<>();

        /** The block's class has a use of its own (overrides onBlockActivated). */
        private static synchronized boolean usable(Block block) {
            Boolean u = USABLE.get(block.getClass());
            if (u == null) {
                u = false;
                for (String m : new String[] { "onBlockActivated", "func_149727_a" }) {
                    try {
                        u = block.getClass()
                            .getMethod(
                                m,
                                World.class,
                                int.class,
                                int.class,
                                int.class,
                                EntityPlayer.class,
                                int.class,
                                float.class,
                                float.class,
                                float.class)
                            .getDeclaringClass() != Block.class;
                        break;
                    } catch (NoSuchMethodException e) {
                        // The other name (deobfuscated or not)
                    }
                }
                USABLE.put(block.getClass(), u);
            }
            return u;
        }

        @SubscribeEvent
        public void onInteract(PlayerInteractEvent event) {
            EntityPlayer player = event.entityPlayer;
            ItemStack held = player.getCurrentEquippedItem();
            if (event.action != PlayerInteractEvent.Action.RIGHT_CLICK_BLOCK || event.face > 1 || held == null) {
                return;
            }
            Block item = Block.getBlockFromItem(held.getItem());
            String id = item == Blocks.wooden_button ? "oak_button"
                : item == Blocks.stone_button ? "stone_button" : null;
            if (id == null) {
                return;
            }
            World world = event.world;
            Block clicked = world.getBlock(event.x, event.y, event.z);
            // What is used by a click (a button, a chest) is used, as vanilla's item would let it be
            if (!player.isSneaking() && usable(clicked)) {
                return;
            }
            int x = event.x;
            int y = event.y + (event.face == 1 ? 1 : -1);
            int z = event.z;
            if (clicked.isReplaceable(world, event.x, event.y, event.z)) {
                x = event.x;
                y = event.y;
                z = event.z;
            }
            Block button = ModBlocks.get(id);
            event.setCanceled(true);
            if (world.isRemote) {
                FutureOld.proxy.sendClick(event);
                return;
            }
            if (!player.canPlayerEdit(x, y, z, event.face, held) || !world.getBlock(x, y, z)
                .isReplaceable(world, x, y, z) || !button.canPlaceBlockOnSide(world, x, y, z, event.face)) {
                return;
            }
            world.setBlock(x, y, z, button, placeOf(event.face, player), 3);
            world.playSoundEffect(
                x + 0.5D,
                y + 0.5D,
                z + 0.5D,
                button.stepSound.func_150496_b(),
                (button.stepSound.getVolume() + 1.0F) / 2.0F,
                button.stepSound.getPitch() * 0.8F);
            if (!player.capabilities.isCreativeMode) {
                held.stackSize--;
            }
        }
    }

}
