package com.futureold.block;

import java.util.HashMap;
import java.util.Map;
import java.util.Random;

import net.minecraft.block.Block;
import net.minecraft.block.BlockContainer;
import net.minecraft.block.material.Material;
import net.minecraft.client.renderer.texture.IIconRegister;
import net.minecraft.entity.player.EntityPlayer;
import net.minecraft.init.Items;
import net.minecraft.item.Item;
import net.minecraft.item.ItemStack;
import net.minecraft.tileentity.TileEntity;
import net.minecraft.util.AxisAlignedBB;
import net.minecraft.util.IIcon;
import net.minecraft.util.MathHelper;
import net.minecraft.world.IBlockAccess;
import net.minecraft.world.World;
import net.minecraftforge.common.util.ForgeDirection;

import com.futureold.FutureOld;
import com.futureold.content.Spec;
import com.futureold.item.ModItems;
import com.futureold.network.SignNet;

import cpw.mods.fml.relauncher.Side;
import cpw.mods.fml.relauncher.SideOnly;

/** Signs of all five 26.3 kinds; a click edits the facing side, dyes color it, honeycomb waxes it. */
public class BlockModSign extends BlockContainer implements ModBlocks.HasVariants, BakedModels.Holder {

    /** The items of the signs, by the 26.3 name of the block they place (oak's sign: vanilla's). */
    static final Map<String, Item> ITEMS = new HashMap<>();
    /** The way each facing points (x, z): south, west, north, east. */
    static final int[][] DIRS = { { 0, 1 }, { -1, 0 }, { 0, -1 }, { 1, 0 } };
    static final ForgeDirection[] SIDES = { ForgeDirection.SOUTH, ForgeDirection.WEST, ForgeDirection.NORTH,
        ForgeDirection.EAST };

    final String kind;
    private final String name;
    private final Variants variants;

    BlockModSign(Spec.BlockSpec spec, Material material) {
        super(material);
        this.kind = spec.kind;
        this.name = spec.name;
        this.variants = new Variants(spec);
    }

    @Override
    public Variants variants() {
        return this.variants;
    }

    @Override
    public String modelName() {
        return this.name;
    }

    public boolean isHanging() {
        return !this.kind.equals("sign") && !this.kind.equals("wall_sign");
    }

    public boolean isWall() {
        return this.kind.equals("wall_sign");
    }

    /** By 16 turns, or by 4 facings. */
    private boolean turns() {
        return this.kind.equals("sign") || this.kind.equals("hanging_sign");
    }

    /** The way the front faces, in degrees (26.3's yRot: 0 south, 90 west). */
    public float yRot(int meta) {
        return turns() ? (meta & 15) * 22.5F : (meta & 3) * 90.0F;
    }

    /** The 26.3 name of the block whose item places this one. */
    String itemBlock(int meta) {
        return this.variants.get(meta).special;
    }

    /** The wood (oak, cherry...). */
    public String woodOf(int meta) {
        String s = itemBlock(meta);
        return s.substring(0, s.lastIndexOf(s.endsWith("_hanging_sign") ? "_hanging_sign" : "_sign"));
    }

    // ------------------------------------------------------------------ looks and shape

    @Override
    @SideOnly(Side.CLIENT)
    public void registerBlockIcons(IIconRegister register) {
        this.variants.registerIcons(register);
        BakedModels.registerIcons(register);
    }

    /** The particles: the planks, or stripped logs for hanging signs (26.3's particle textures). */
    @Override
    @SideOnly(Side.CLIENT)
    public IIcon getIcon(int side, int meta) {
        return this.variants.icon(meta, 0);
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
    public AxisAlignedBB getCollisionBoundingBoxFromPool(World world, int x, int y, int z) {
        return null;
    }

    @Override
    public boolean getBlocksMovement(IBlockAccess world, int x, int y, int z) {
        return true;
    }

    /** 26.3's shapes. */
    @Override
    public void setBlockBoundsBasedOnState(IBlockAccess world, int x, int y, int z) {
        int meta = world.getBlockMetadata(x, y, z);
        float p = 1.0F / 16;
        switch (this.kind) {
            case "sign":
                setBlockBounds(4 * p, 0.0F, 4 * p, 12 * p, 1.0F, 12 * p);
                break;
            case "wall_sign": {
                // Against the wall behind the front
                int[] d = DIRS[meta & 3];
                float x0 = d[0] > 0 ? 0 : d[0] < 0 ? 14 * p : 0;
                float x1 = d[0] > 0 ? 2 * p : 1;
                float z0 = d[1] > 0 ? 0 : d[1] < 0 ? 14 * p : 0;
                float z1 = d[1] > 0 ? 2 * p : 1;
                setBlockBounds(x0, 4.5F * p, z0, x1, 12.5F * p, z1);
                break;
            }
            case "wall_hanging_sign":
                if ((meta & 1) == 0) {
                    setBlockBounds(0.0F, 0.0F, 6 * p, 1.0F, 1.0F, 10 * p);
                } else {
                    setBlockBounds(6 * p, 0.0F, 0.0F, 10 * p, 1.0F, 1.0F);
                }
                break;
            default:
                setBlockBounds(3 * p, 0.0F, 3 * p, 13 * p, 1.0F, 13 * p);
                break;
        }
    }

    // ------------------------------------------------------------------ what holds it

    /** 26.3's canAttachTo of wall hanging signs: a full face, or a wall hanging sign along the same line. */
    private static boolean holdsBracket(World world, int x, int y, int z, ForgeDirection face, int meta) {
        Block b = world.getBlock(x, y, z);
        if (b instanceof BlockModSign && ((BlockModSign) b).kind.equals("wall_hanging_sign")) {
            return (world.getBlockMetadata(x, y, z) & 1) == (meta & 1);
        }
        return Support.full(world, x, y, z, face);
    }

    boolean canStay(World world, int x, int y, int z, int meta) {
        switch (this.kind) {
            case "sign":
                return world.getBlock(x, y - 1, z)
                    .getMaterial()
                    .isSolid();
            case "wall_sign": {
                int[] d = DIRS[meta & 3];
                return world.getBlock(x - d[0], y, z - d[1])
                    .getMaterial()
                    .isSolid();
            }
            case "wall_hanging_sign": {
                // The bracket reaches to the side of the front
                int[] d = DIRS[meta & 3];
                return holdsBracket(world, x - d[1], y, z + d[0], SIDES[(meta + 3) & 3], meta)
                    || holdsBracket(world, x + d[1], y, z - d[0], SIDES[(meta + 1) & 3], meta);
            }
            default:
                return BlockLantern.holdsCenter(world, x, y + 1, z, ForgeDirection.DOWN);
        }
    }

    @Override
    public boolean canPlaceBlockAt(World world, int x, int y, int z) {
        return false;
    }

    @Override
    public void onNeighborBlockChange(World world, int x, int y, int z, Block neighbor) {
        if (!canStay(world, x, y, z, world.getBlockMetadata(x, y, z))) {
            dropBlockAsItem(world, x, y, z, world.getBlockMetadata(x, y, z), 0);
            world.setBlockToAir(x, y, z);
        }
    }

    // ------------------------------------------------------------------ the text

    @Override
    public TileEntity createNewTileEntity(World world, int meta) {
        return new TileModSign();
    }

    /** True if the player is in front of the sign's front. */
    public boolean facesFront(EntityPlayer player, int x, int y, int z, int meta) {
        double cx = x + 0.5D, cz = z + 0.5D;
        if (isWall()) {
            double r = Math.toRadians(yRot(meta));
            cx -= -Math.sin(r) * 0.4375D;
            cz -= Math.cos(r) * 0.4375D;
        }
        double dx = player.posX - cx;
        double dz = player.posZ - cz;
        float angle = (float) (Math.atan2(dz, dx) * 180.0D / Math.PI) - 90.0F;
        return Math.abs(MathHelper.wrapAngleTo180_float(yRot(meta) - angle)) <= 90.0F;
    }

    /** Opens the editor of a side for a player (server): from now on they may change it. */
    static void edit(EntityPlayer player, TileModSign sign, boolean front) {
        sign.editor = player;
        SignNet.openEditor(player, sign.xCoord, sign.yCoord, sign.zCoord, front);
    }

    private static void sound(World world, int x, int y, int z, String name) {
        world.playSoundEffect(x + 0.5D, y + 0.5D, z + 0.5D, FutureOld.MOD_ID + ":" + name, 1.0F, 1.0F);
    }

    @Override
    public boolean onBlockActivated(World world, int x, int y, int z, EntityPlayer player, int side, float hx, float hy,
        float hz) {
        TileEntity te = world.getTileEntity(x, y, z);
        if (!(te instanceof TileModSign)) {
            return false;
        }
        if (world.isRemote) {
            return true;
        }
        TileModSign sign = (TileModSign) te;
        if (sign.waxed) {
            // HangingSignBlockEntity.getSignInteractionFailedSoundEvent: the hanging ones' own
            sound(world, x, y, z,
                isHanging() ? "block.hanging_sign.waxed_interact_fail" : "block.sign.waxed_interact_fail");
            return true;
        }
        int meta = world.getBlockMetadata(x, y, z);
        boolean front = facesFront(player, x, y, z, meta);
        TileModSign.Side text = sign.side(front);
        ItemStack held = player.getCurrentEquippedItem();
        String sound = null;
        if (held != null && ModItems.is(held, "honeycomb")) {
            sign.waxed = true;
            sound = "item.honeycomb.wax_on";
            world.playAuxSFX(com.futureold.client.EffectParticles.WAX_ON, x, y, z, 0);
        } else if (held != null && !text.isEmpty()) {
            // 26.3's SignApplicator: on a side with text, and only when it changes something
            if (ModItems.is(held, "glow_ink_sac") && !text.glowing) {
                text.glowing = true;
                sound = "item.glow_ink_sac.use";
            } else if (held.getItem() == Items.dye && (held.getItemDamage() & 15) != 15
                || held.getItem() != Items.dye && BannerPatterns.dyeColor(held) >= 0) {
                    // bone meal is no dye in 26.3; the mod's dyes go by their dye names
                    int color = held.getItem() == Items.dye ? 15 - (held.getItemDamage() & 15)
                        : BannerPatterns.dyeColor(held);
                    if (color == TileModSign.BLACK && text.glowing) {
                        text.glowing = false;
                        sound = "item.ink_sac.use";
                    } else if (text.color != color) {
                        text.color = color;
                        sound = "item.dye.use";
                    }
                }
        }
        if (sound == null) {
            edit(player, sign, front);
            return true;
        }
        sound(world, x, y, z, sound);
        if (!player.capabilities.isCreativeMode) {
            held.stackSize--;
        }
        sign.changed();
        return true;
    }

    // ------------------------------------------------------------------ the item

    @Override
    public Item getItemDropped(int meta, Random random, int fortune) {
        return ITEMS.get(itemBlock(meta));
    }

    @Override
    public int damageDropped(int meta) {
        return 0;
    }

    @Override
    @SideOnly(Side.CLIENT)
    public Item getItem(World world, int x, int y, int z) {
        return ITEMS.get(itemBlock(world.getBlockMetadata(x, y, z)));
    }

}
