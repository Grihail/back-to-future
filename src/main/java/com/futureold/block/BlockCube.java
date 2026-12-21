package com.futureold.block;

import java.util.ArrayList;
import java.util.List;
import java.util.Random;

import net.minecraft.block.Block;
import net.minecraft.block.IGrowable;
import net.minecraft.block.material.Material;
import net.minecraft.client.renderer.texture.IIconRegister;
import net.minecraft.creativetab.CreativeTabs;
import net.minecraft.entity.Entity;
import net.minecraft.entity.EntityLivingBase;
import net.minecraft.entity.monster.EntitySilverfish;
import net.minecraft.entity.player.EntityPlayer;
import net.minecraft.item.Item;
import net.minecraft.item.ItemStack;
import net.minecraft.util.AxisAlignedBB;
import net.minecraft.util.IIcon;
import net.minecraft.util.MathHelper;
import net.minecraft.world.IBlockAccess;
import net.minecraft.world.World;
import net.minecraftforge.common.EnumPlantType;
import net.minecraftforge.common.IPlantable;
import net.minecraftforge.common.util.ForgeDirection;

import com.futureold.content.Spec;

import cpw.mods.fml.relauncher.Side;
import cpw.mods.fml.relauncher.SideOnly;

/** Full blocks, up to 16 per id, with a sprite per face; glazed terracotta packs 4 facings per id. */
public class BlockCube extends Block implements ModBlocks.HasVariants, IGrowable {

    private final Variants variants;
    private final boolean glazed;

    BlockCube(Spec.BlockSpec spec, Material material) {
        super(material);
        this.variants = new Variants(spec);
        this.glazed = spec.kind.equals("glazed");
        for (Spec.VariantSpec v : spec.variants) {
            if ("budding".equals(v.special) || "redstone_ore".equals(v.special)) {
                setTickRandomly(true);
            }
        }
        // Block's constructor asked isOpaqueCube() before the variants were set
        this.opaque = spec.opaque;
        this.lightOpacity = spec.opaque ? 255 : 0;
    }

    @Override
    public Variants variants() {
        return this.variants;
    }

    @Override
    @SideOnly(Side.CLIENT)
    public void registerBlockIcons(IIconRegister register) {
        this.variants.registerIcons(register);
    }

    @Override
    @SideOnly(Side.CLIENT)
    public IIcon getIcon(int side, int meta) {
        return this.variants.icon(meta, side);
    }

    @Override
    @SideOnly(Side.CLIENT)
    public void getSubBlocks(Item item, CreativeTabs tab, List<ItemStack> list) {
        this.variants.subBlocks(item, list);
    }

    @Override
    public void onBlockPlacedBy(World world, int x, int y, int z, EntityLivingBase placer, ItemStack stack) {
        if (this.glazed) {
            // Faces the placer: the opposite of where they look
            int look = MathHelper.floor_double(placer.rotationYaw * 4.0F / 360.0F + 0.5D) & 3;
            world
                .setBlockMetadataWithNotify(x, y, z, this.variants.itemMeta(stack.getItemDamage()) | (look + 2) & 3, 2);
        }
    }

    @Override
    public void updateTick(World world, int x, int y, int z, Random random) {
        int meta = world.getBlockMetadata(x, y, z);
        if (RedstoneOre.is(this.variants, meta)) {
            RedstoneOre.randomTick(world, x, y, z, this, this.variants, meta);
        } else if ("budding".equals(this.variants.get(meta).special)) {
            CaveBlocks.growBud(world, x, y, z, random);
        } else if (this.variants.get(meta).dead != null) {
            if (!Water.nextTo(world, x, y, z)) {
                BlockCoral.die(world, x, y, z, meta, this.variants);
            }
        } else {
            Copper.randomTick(world, x, y, z, random);
        }
    }

    /** A coral block, living or dead (26.3's coral_blocks tag). */
    boolean isCoral(int meta) {
        return this.variants.get(meta).id.endsWith("coral_block");
    }

    /** Crying obsidian and wet sponge drip from a random uncovered side face. */
    @Override
    @cpw.mods.fml.relauncher.SideOnly(cpw.mods.fml.relauncher.Side.CLIENT)
    public void randomDisplayTick(World world, int x, int y, int z, Random random) {
        int meta = world.getBlockMetadata(x, y, z);
        if (RedstoneOre.is(this.variants, meta)) {
            // 26.3's animateTick of a lit redstone ore
            if (RedstoneOre.lit(this.variants, meta)) {
                RedstoneOre.particles(world, x, y, z);
            }
            return;
        }
        String s = this.variants.get(meta).special;
        boolean tear = "crying_obsidian".equals(s);
        if (!tear && !"wet_sponge".equals(s) || tear && random.nextInt(5) != 0) {
            return;
        }
        int side = random.nextInt(6);
        if (side == 1) {
            return;
        }
        int nx = x + net.minecraft.util.Facing.offsetsXForSide[side];
        int ny = y + net.minecraft.util.Facing.offsetsYForSide[side];
        int nz = z + net.minecraft.util.Facing.offsetsZForSide[side];
        if (world.getBlock(nx, ny, nz)
            .isSideSolid(
                world,
                nx,
                ny,
                nz,
                ForgeDirection.getOrientation(side)
                    .getOpposite())) {
            return;
        }
        int ox = net.minecraft.util.Facing.offsetsXForSide[side];
        int oy = net.minecraft.util.Facing.offsetsYForSide[side];
        int oz = net.minecraft.util.Facing.offsetsZForSide[side];
        double px = ox == 0 ? random.nextDouble() : 0.5D + ox * 0.6D;
        double py = oy == 0 ? random.nextDouble() : 0.5D + oy * 0.6D;
        double pz = oz == 0 ? random.nextDouble() : 0.5D + oz * 0.6D;
        com.futureold.FutureOld.proxy.dripKind(world, x + px, y + py, z + pz, tear ? 2 : 0);
    }

    // ------------------------------------------------------------------ redstone ore (block/RedstoneOre)

    /** 26.3's attack. */
    @Override
    public void onBlockClicked(World world, int x, int y, int z, EntityPlayer player) {
        if (RedstoneOre.is(this.variants, world.getBlockMetadata(x, y, z))) {
            RedstoneOre.interact(world, x, y, z, this, this.variants);
        }
    }

    /** 26.3's stepOn, not stepping carefully: 1.7.10 calls it at a step, but not of a player sneaking. */
    @Override
    public void onEntityWalking(World world, int x, int y, int z, Entity entity) {
        if (RedstoneOre.is(this.variants, world.getBlockMetadata(x, y, z))) {
            RedstoneOre.interact(world, x, y, z, this, this.variants);
        }
    }

    /** Redstone ore: any item still gets used; an empty hand lights the ore and swings. */
    @Override
    public boolean onBlockActivated(World world, int x, int y, int z, EntityPlayer player, int side, float hitX,
        float hitY, float hitZ) {
        if (!RedstoneOre.is(this.variants, world.getBlockMetadata(x, y, z))) {
            return false;
        }
        if (world.isRemote) {
            RedstoneOre.particles(world, x, y, z);
        } else {
            RedstoneOre.interact(world, x, y, z, this, this.variants);
        }
        return player.getHeldItem() == null;
    }

    boolean isMud(int meta) {
        return "mud".equals(this.variants.get(meta).special);
    }

    private boolean isMoss(int meta) {
        String id = this.variants.get(meta).id;
        return id.equals("moss_block") || id.equals("pale_moss_block");
    }

    /** Grass, flowers and saplings grow on moss, mud and rooted dirt too (26.3's substrate_overworld). */
    @Override
    public boolean canSustainPlant(IBlockAccess world, int x, int y, int z, ForgeDirection direction,
        IPlantable plantable) {
        int meta = world.getBlockMetadata(x, y, z);
        if (plantable.getPlantType(world, x, y + 1, z) == EnumPlantType.Plains
            && (isMoss(meta) || isMud(meta) || this.variants.get(meta).id.equals("rooted_dirt"))) {
            return true;
        }
        return super.canSustainPlant(world, x, y, z, direction, plantable);
    }

    // ------------------------------------------------------------------ bone meal on moss (MossPatch)

    @Override
    public boolean func_149851_a(World world, int x, int y, int z, boolean client) {
        // 26.3 wants air on top; here a block on the moss does not stop it (asked for). Nylium: air on top (26.3's)
        int meta = world.getBlockMetadata(x, y, z);
        if (nylium(meta) != null) {
            return world.isAirBlock(x, y + 1, z);
        }
        return isMoss(meta);
    }

    @Override
    public boolean func_149852_a(World world, Random random, int x, int y, int z) {
        return true;
    }

    /** "crimson_nylium", "warped_nylium", or null. */
    private String nylium(int meta) {
        String s = this.variants.get(meta).special;
        return s != null && s.endsWith("_nylium") ? s : null;
    }

    @Override
    public void func_149853_b(World world, Random random, int x, int y, int z) {
        String n = nylium(world.getBlockMetadata(x, y, z));
        if (n != null) {
            NyliumGrowth.grow(world, random, x, y, z, n.startsWith("warped"));
            return;
        }
        MossPatch.grow(
            world,
            random,
            x,
            y,
            z,
            this.variants.get(world.getBlockMetadata(x, y, z)).id.equals("pale_moss_block"));
    }

    // ------------------------------------------------------------------ coral blocks die out of water

    @Override
    public void onBlockAdded(World world, int x, int y, int z) {
        // 26.3's WetSpongeBlock: put down where it is too hot, it dries at once
        if (!world.isRemote && world.provider.isHellWorld
            && "wet_sponge".equals(this.variants.get(world.getBlockMetadata(x, y, z)).special)) {
            world.setBlock(x, y, z, net.minecraft.init.Blocks.sponge, 0, 3);
            world.playAuxSFX(2000, x, y, z, 4);
            world.playSoundEffect(
                x + 0.5D,
                y + 0.5D,
                z + 0.5D,
                com.futureold.FutureOld.MOD_ID + ":block.wet_sponge.dries",
                1.0F,
                0.8F + world.rand.nextFloat() * 0.4F);
            return;
        }
        checkCoral(world, x, y, z);
    }

    @Override
    public void onNeighborBlockChange(World world, int x, int y, int z, Block neighbor) {
        checkCoral(world, x, y, z);
    }

    /** 26.3's CoralBlock: with no water next to it, a living coral block dies 3 to 5 seconds later. */
    private void checkCoral(World world, int x, int y, int z) {
        if (this.variants.get(world.getBlockMetadata(x, y, z)).dead != null && !Water.nextTo(world, x, y, z)) {
            world.scheduleBlockUpdate(x, y, z, this, 60 + world.rand.nextInt(40));
        }
    }

    boolean isMagma(int meta) {
        return "magma".equals(this.variants.get(meta).special);
    }

    @Override
    public int damageDropped(int meta) {
        return this.variants.itemMeta(meta);
    }

    @Override
    public int getDamageValue(World world, int x, int y, int z) {
        return this.variants.itemMeta(world.getBlockMetadata(x, y, z));
    }

    @Override
    public float getBlockHardness(World world, int x, int y, int z) {
        return this.variants.hardness(world.getBlockMetadata(x, y, z));
    }

    @Override
    public float getExplosionResistance(Entity exploder, World world, int x, int y, int z, double ex, double ey,
        double ez) {
        return this.variants.resistance(world.getBlockMetadata(x, y, z));
    }

    @Override
    public int getLightValue(IBlockAccess world, int x, int y, int z) {
        return this.variants.light(world.getBlockMetadata(x, y, z));
    }

    @Override
    public ArrayList<ItemStack> getDrops(World world, int x, int y, int z, int meta, int fortune) {
        if ("infested".equals(this.variants.get(meta).special)) {
            return new ArrayList<>();
        }
        return this.variants.drops(this, meta, fortune, world.rand);
    }

    @Override
    public int getExpDrop(IBlockAccess world, int meta, int fortune) {
        return this.variants.xp(meta, new Random());
    }

    @Override
    public boolean canSilkHarvest(World world, EntityPlayer player, int x, int y, int z, int meta) {
        return this.variants.get(meta).silk;
    }

    @Override
    protected ItemStack createStackedBlock(int meta) {
        return new ItemStack(Item.getItemFromBlock(this), 1, this.variants.itemMeta(meta));
    }

    @Override
    public void dropBlockAsItemWithChance(World world, int x, int y, int z, int meta, float chance, int fortune) {
        super.dropBlockAsItemWithChance(world, x, y, z, meta, chance, fortune);
        if (!world.isRemote && "infested".equals(this.variants.get(meta).special)) {
            Infested.spawn(world, x, y, z);
        }
    }

    @Override
    public AxisAlignedBB getCollisionBoundingBoxFromPool(World world, int x, int y, int z) {
        if ("mud".equals(this.variants.get(world.getBlockMetadata(x, y, z)).special)) {
            // Mud: entities sink in by 2 pixels
            return AxisAlignedBB.getBoundingBox(x, y, z, x + 1, y + 0.875D, z + 1);
        }
        return super.getCollisionBoundingBoxFromPool(world, x, y, z);
    }

    // see-through blocks (copper grate, tinted glass)

    @Override
    public boolean isOpaqueCube() {
        return this.variants == null || this.variants.spec.opaque;
    }

    @Override
    public boolean renderAsNormalBlock() {
        return this.variants == null || this.variants.spec.opaque;
    }

    @Override
    @SideOnly(Side.CLIENT)
    public int getRenderBlockPass() {
        return this.variants.spec.pass;
    }

    @Override
    @SideOnly(Side.CLIENT)
    public boolean shouldSideBeRendered(IBlockAccess world, int x, int y, int z, int side) {
        if (!this.variants.spec.opaque && world.getBlock(x, y, z) == this) {
            // The neighbor across this side: skip the face between two blocks of the same kind, like glass
            int ox = x - net.minecraft.util.Facing.offsetsXForSide[side];
            int oy = y - net.minecraft.util.Facing.offsetsYForSide[side];
            int oz = z - net.minecraft.util.Facing.offsetsZForSide[side];
            if (this.variants.index(world.getBlockMetadata(x, y, z))
                == this.variants.index(world.getBlockMetadata(ox, oy, oz))) {
                return false;
            }
        }
        return super.shouldSideBeRendered(world, x, y, z, side);
    }

    /** Infested blocks let out a silverfish when broken. */
    static final class Infested {

        private Infested() {}

        static void spawn(World world, int x, int y, int z) {
            EntitySilverfish fish = new EntitySilverfish(world);
            fish.setLocationAndAngles(x + 0.5D, y, z + 0.5D, 0.0F, 0.0F);
            world.spawnEntityInWorld(fish);
            fish.spawnExplosionParticle();
        }
    }

}
