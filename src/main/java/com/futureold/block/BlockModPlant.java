package com.futureold.block;

import java.util.ArrayList;
import java.util.Collections;
import java.util.HashSet;
import java.util.List;
import java.util.Random;
import java.util.Set;

import net.minecraft.block.Block;
import net.minecraft.block.BlockBush;
import net.minecraft.block.IGrowable;
import net.minecraft.block.material.Material;
import net.minecraft.client.renderer.texture.IIconRegister;
import net.minecraft.creativetab.CreativeTabs;
import net.minecraft.entity.Entity;
import net.minecraft.entity.EntityLivingBase;
import net.minecraft.entity.player.EntityPlayer;
import net.minecraft.item.Item;
import net.minecraft.item.ItemStack;
import net.minecraft.potion.Potion;
import net.minecraft.potion.PotionEffect;
import net.minecraft.util.IIcon;
import net.minecraft.world.ColorizerGrass;
import net.minecraft.world.EnumDifficulty;
import net.minecraft.world.IBlockAccess;
import net.minecraft.world.World;
import net.minecraftforge.common.IShearable;

import com.futureold.FutureOld;
import com.futureold.content.Spec;

import cpw.mods.fml.relauncher.Side;
import cpw.mods.fml.relauncher.SideOnly;

/** Small cross-drawn plants, up to 16 per id, each with its own soil, shape and special behavior. */
public class BlockModPlant extends BlockBush implements ModBlocks.HasVariants, IGrowable, IShearable {

    public static int renderType = 1;

    private final Variants variants;

    BlockModPlant(Spec.BlockSpec spec, Material material) {
        super(material);
        this.variants = new Variants(spec);
        for (Spec.VariantSpec v : spec.variants) {
            if ("eyeblossom".equals(v.special)) {
                setTickRandomly(true);
            }
        }
    }

    @Override
    public Variants variants() {
        return this.variants;
    }

    private String special(int meta) {
        String s = this.variants.get(meta).special;
        return s == null ? "" : s;
    }

    // ------------------------------------------------------------------ looks

    @Override
    @SideOnly(Side.CLIENT)
    public void registerBlockIcons(IIconRegister register) {
        this.variants.registerIcons(register);
    }

    @Override
    @SideOnly(Side.CLIENT)
    public IIcon getIcon(int side, int meta) {
        return this.variants.icon(meta, 0);
    }

    /** The sprite drawn at full light over the plant (the open eyeblossom's), or null. */
    @SideOnly(Side.CLIENT)
    public IIcon glow(int meta) {
        return Variants.sprites(this.variants.get(meta)).length > 1 ? this.variants.icon(meta, 1) : null;
    }

    @Override
    public int getRenderType() {
        return renderType;
    }

    @Override
    @SideOnly(Side.CLIENT)
    public void getSubBlocks(Item item, CreativeTabs tab, List<ItemStack> list) {
        this.variants.subBlocks(item, list);
    }

    @Override
    public int damageDropped(int meta) {
        return this.variants.itemMeta(meta);
    }

    @Override
    @SideOnly(Side.CLIENT)
    public int getRenderColor(int meta) {
        return this.variants.get(meta).tint ? ColorizerGrass.getGrassColor(0.5D, 1.0D) : 0xFFFFFF;
    }

    @Override
    @SideOnly(Side.CLIENT)
    public int colorMultiplier(IBlockAccess world, int x, int y, int z) {
        if (!this.variants.get(world.getBlockMetadata(x, y, z)).tint) {
            return 0xFFFFFF;
        }
        return com.futureold.worldgen.platform.Biomes3D.point(world, x, y, z)
            .getBiomeGrassColor(x, y, z);
    }

    @Override
    public void setBlockBoundsBasedOnState(IBlockAccess world, int x, int y, int z) {
        int[] shape = this.variants.get(world.getBlockMetadata(x, y, z)).shape;
        float w = shape[0] / 32.0F;
        setBlockBounds(0.5F - w, 0.0F, 0.5F - w, 0.5F + w, shape[1] / 16.0F, 0.5F + w);
    }

    // ------------------------------------------------------------------ what it stands on

    private boolean supports(World world, int x, int y, int z, int meta) {
        return ModBlocks.isAny(this.variants.get(meta).support, world, x, y - 1, z)
            // CactusFlowerBlock.mayPlaceOn: its tag or a sturdy top
            || special(meta).equals("cactus_flower") && World.doesBlockHaveSolidTopSurface(world, x, y - 1, z);
    }

    @Override
    public boolean canBlockStay(World world, int x, int y, int z) {
        return supports(world, x, y, z, world.getBlockMetadata(x, y, z));
    }

    /** The placed variant's ground (canPlaceBlockAt only knows the first one's). */
    @Override
    public boolean canReplace(World world, int x, int y, int z, int side, ItemStack stack) {
        return world.getBlock(x, y, z)
            .isReplaceable(world, x, y, z) && supports(world, x, y, z, stack.getItemDamage());
    }

    // ------------------------------------------------------------------ drops: some only with shears or silk touch

    @Override
    public ArrayList<ItemStack> getDrops(World world, int x, int y, int z, int meta, int fortune) {
        if (this.variants.get(meta).shears) {
            return new ArrayList<>();
        }
        return super.getDrops(world, x, y, z, meta, fortune);
    }

    @Override
    public boolean canSilkHarvest(World world, EntityPlayer player, int x, int y, int z, int meta) {
        return this.variants.get(meta).shears;
    }

    @Override
    protected ItemStack createStackedBlock(int meta) {
        return new ItemStack(Item.getItemFromBlock(this), 1, this.variants.itemMeta(meta));
    }

    @Override
    public boolean isShearable(ItemStack item, IBlockAccess world, int x, int y, int z) {
        return this.variants.get(world.getBlockMetadata(x, y, z)).shears;
    }

    @Override
    public ArrayList<ItemStack> onSheared(ItemStack item, IBlockAccess world, int x, int y, int z, int fortune) {
        ArrayList<ItemStack> out = new ArrayList<>();
        out.add(createStackedBlock(world.getBlockMetadata(x, y, z)));
        return out;
    }

    // ------------------------------------------------------------------ bone meal

    /** 26.3's findSpreadableNeighbourPos: a free side (in random order) where the plant of {@code id} can stand. */
    private static int[] spreadable(World world, int x, int y, int z, String id, Random random) {
        BlockModPlant plant = (BlockModPlant) ModBlocks.get(id);
        int meta = ModBlocks.metaOf(id);
        List<int[]> sides = new ArrayList<>();
        sides.add(new int[] { x, z - 1 });
        sides.add(new int[] { x, z + 1 });
        sides.add(new int[] { x - 1, z });
        sides.add(new int[] { x + 1, z });
        if (random != null) {
            Collections.shuffle(sides, random);
        }
        for (int[] s : sides) {
            if (world.isAirBlock(s[0], y, s[1]) && plant.supports(world, s[0], y, s[1], meta)) {
                return s;
            }
        }
        return null;
    }

    /** What bone meal spreads: the plant itself, or short dry grass from tall. */
    private String spreads(int meta) {
        return special(meta).equals("dry_tall") ? "short_dry_grass" : this.variants.get(meta).id;
    }

    @Override
    public boolean func_149851_a(World world, int x, int y, int z, boolean client) {
        int meta = world.getBlockMetadata(x, y, z);
        switch (special(meta)) {
            case "dry_short":
                return true;
            case "spread":
            case "firefly":
            case "dry_tall":
                return spreadable(world, x, y, z, spreads(meta), null) != null;
            default:
                return false;
        }
    }

    @Override
    public boolean func_149852_a(World world, Random random, int x, int y, int z) {
        return true;
    }

    @Override
    public void func_149853_b(World world, Random random, int x, int y, int z) {
        int meta = world.getBlockMetadata(x, y, z);
        if (special(meta).equals("dry_short")) {
            world.setBlock(x, y, z, ModBlocks.get("tall_dry_grass"), ModBlocks.metaOf("tall_dry_grass"), 3);
            return;
        }
        String id = spreads(meta);
        int[] at = spreadable(world, x, y, z, id, random);
        if (at != null) {
            world.setBlock(at[0], y, at[1], ModBlocks.get(id), ModBlocks.metaOf(id), 3);
        }
    }

    // ------------------------------------------------------------------ the wither rose

    @Override
    public void onEntityCollidedWithBlock(World world, int x, int y, int z, Entity entity) {
        if (world.isRemote || !special(world.getBlockMetadata(x, y, z)).equals("wither")
            || world.difficultySetting == EnumDifficulty.PEACEFUL
            || !(entity instanceof EntityLivingBase)) {
            return;
        }
        PotionEffect wither = new PotionEffect(Potion.wither.id, 40);
        EntityLivingBase living = (EntityLivingBase) entity;
        if (living.isPotionApplicable(wither)) {
            living.addPotionEffect(wither);
        }
    }

    @Override
    @SideOnly(Side.CLIENT)
    public void randomDisplayTick(World world, int x, int y, int z, Random random) {
        int meta = world.getBlockMetadata(x, y, z);
        switch (special(meta)) {
            case "wither":
                // 26.3: smoke around the middle of its shape
                for (int i = 0; i < 3; i++) {
                    if (random.nextBoolean()) {
                        world.spawnParticle(
                            "smoke",
                            x + 0.5D + random.nextDouble() / 5.0D,
                            y + (0.5D - random.nextDouble()),
                            z + 0.5D + random.nextDouble() / 5.0D,
                            0.0D,
                            0.0D,
                            0.0D);
                    }
                }
                break;
            case "firefly":
                // Firefly bush: night sound under open sky, volume 4 so it carries 64 blocks; fireflies in the dark
                long time = world.getWorldTime() % 24000L;
                if (random.nextInt(30) == 0 && time >= 12600L
                    && time < 23401L
                    && world.getPrecipitationHeight(x, z) <= y) {
                    world.playSound(
                        x + 0.5D,
                        y + 0.5D,
                        z + 0.5D,
                        FutureOld.MOD_ID + ":block.firefly_bush.idle",
                        4.0F,
                        1.0F,
                        false);
                }
                if (world.getBlockLightValue(x, y, z) <= 13 && random.nextDouble() <= 0.7D) {
                    FutureOld.proxy.firefly(
                        world,
                        x + random.nextDouble() * 10.0D - 5.0D,
                        y + random.nextDouble() * 5.0D,
                        z + random.nextDouble() * 10.0D - 5.0D);
                }
                break;
            case "dry_short":
            case "dry_tall":
                com.futureold.client.AmbientSounds26.dryGrass(world, x, y, z, random);
                break;
            case "eyeblossom":
                if (Eyeblossom.isOpen(this.variants.get(meta).id) && random.nextInt(700) == 0
                    && "pale_moss_block".equals(ModBlocks.idAt(world, x, y - 1, z))) {
                    world.playSound(x, y, z, FutureOld.MOD_ID + ":block.eyeblossom.idle", 1.0F, 1.0F, false);
                }
                break;
            default:
                break;
        }
    }

    // ------------------------------------------------------------------ the eyeblossom

    /** Positions whose next tick is one the eyeblossom scheduled (26.3's tick, with the short sound). */
    private static final Set<String> SCHEDULED = Collections.synchronizedSet(new HashSet<>());

    private static String key(World world, int x, int y, int z) {
        return world.provider.dimensionId + ":" + x + ":" + y + ":" + z;
    }

    @Override
    public void updateTick(World world, int x, int y, int z, Random random) {
        super.updateTick(world, x, y, z, random);
        int meta = world.getBlockMetadata(x, y, z);
        if (world.getBlock(x, y, z) != this || !special(meta).equals("eyeblossom")) {
            return;
        }
        boolean scheduled = SCHEDULED.remove(key(world, x, y, z));
        String id = this.variants.get(meta).id;
        Boolean open = Eyeblossom.shouldBeOpen(world);
        if (open == null || open == Eyeblossom.isOpen(id)) {
            return;
        }
        String to = Eyeblossom.other(id);
        world.setBlock(x, y, z, ModBlocks.get(to), ModBlocks.metaOf(to), 3);
        world.addBlockEvent(x, y, z, ModBlocks.get(to), 1, 0);
        world.playSoundEffect(
            x + 0.5D,
            y + 0.5D,
            z + 0.5D,
            FutureOld.MOD_ID + ":block.eyeblossom." + (open ? "open" : "close") + (scheduled ? "" : "_long"),
            1.0F,
            1.0F);
        // The ones around (as this one was) follow, later the farther they are
        for (int dx = -3; dx <= 3; dx++) {
            for (int dy = -2; dy <= 2; dy++) {
                for (int dz = -3; dz <= 3; dz++) {
                    if (world.getBlock(x + dx, y + dy, z + dz) == this
                        && world.getBlockMetadata(x + dx, y + dy, z + dz) == meta) {
                        double d = Math.sqrt(dx * dx + dy * dy + dz * dz);
                        int lo = (int) (d * 5.0D);
                        int hi = (int) (d * 10.0D);
                        SCHEDULED.add(key(world, x + dx, y + dy, z + dz));
                        world.scheduleBlockUpdate(x + dx, y + dy, z + dz, this, lo + random.nextInt(hi - lo + 1));
                    }
                }
            }
        }
    }

    /** The trail of the eyeblossom that just turned (the server's block event). */
    @Override
    public boolean onBlockEventReceived(World world, int x, int y, int z, int id, int param) {
        if (world.isRemote && id == 1) {
            FutureOld.proxy.eyeblossomTrail(world, x, y, z, Eyeblossom.isOpen(ModBlocks.idAt(world, x, y, z)));
        }
        return true;
    }

    /** The two eyeblossoms and the time they are open. */
    static final class Eyeblossom {

        private Eyeblossom() {}

        static boolean isOpen(String id) {
            return "open_eyeblossom".equals(id);
        }

        static String other(String id) {
            return isOpen(id) ? "closed_eyeblossom" : "open_eyeblossom";
        }

        /** 26.3's day timeline: open from tick 12600 to 23400 of the day, in worlds with days; null elsewhere. */
        static Boolean shouldBeOpen(World world) {
            if (!world.provider.isSurfaceWorld()) {
                return null;
            }
            long t = world.getWorldTime() % 24000L;
            return t >= 12600L && t < 23401L;
        }
    }

    // ------------------------------------------------------------------ the item

    /** The item: names and sprites by variant. */
    public static class ItemPlant extends ItemBlockVariants {

        public ItemPlant(Block block) {
            super(block);
        }

        @Override
        @SideOnly(Side.CLIENT)
        public int getColorFromItemStack(ItemStack stack, int pass) {
            return pass > 0 ? 0xFFFFFF : this.field_150939_a.getRenderColor(stack.getItemDamage());
        }

        /** The open eyeblossom's item has its glowing sprite over it (26.3's layer1). */
        @Override
        @SideOnly(Side.CLIENT)
        public boolean requiresMultipleRenderPasses() {
            return true;
        }

        @Override
        public int getRenderPasses(int meta) {
            return ((BlockModPlant) this.field_150939_a).variants()
                .get(meta).special != null
                && Variants.sprites(
                    ((BlockModPlant) this.field_150939_a).variants()
                        .get(meta)).length
                    > 1 ? 2 : 1;
        }

        @Override
        @SideOnly(Side.CLIENT)
        public IIcon getIconFromDamageForRenderPass(int damage, int pass) {
            if (pass > 0) {
                IIcon glow = ((BlockModPlant) this.field_150939_a).glow(damage);
                if (glow != null) {
                    return glow;
                }
            }
            return getIconFromDamage(damage);
        }
    }

}
