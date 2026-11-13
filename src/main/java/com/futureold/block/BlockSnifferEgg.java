package com.futureold.block;

import java.util.ArrayList;
import java.util.Random;

import net.minecraft.block.Block;
import net.minecraft.block.material.Material;
import net.minecraft.client.renderer.texture.IIconRegister;
import net.minecraft.item.EnumRarity;
import net.minecraft.item.ItemBlock;
import net.minecraft.item.ItemStack;
import net.minecraft.util.IIcon;
import net.minecraft.util.MathHelper;
import net.minecraft.world.IBlockAccess;
import net.minecraft.world.World;

import com.futureold.FutureOld;
import com.futureold.content.Spec;
import com.futureold.entity.EntitySniffer;

import cpw.mods.fml.relauncher.Side;
import cpw.mods.fml.relauncher.SideOnly;

/**
 * 26.3's SnifferEggBlock (meta: hatch 0 to 2), drawn from its models, 14 by 12 pixels and a block high: put down (or
 * cracked further), it ticks again in a third of its hatch time and up to 300 ticks more, the time 24000 ticks or 12000
 * on a block that boosts it (sniffer_egg_hatch_boost: moss), which shows its egg crack particles on every face (level
 * event 3009). Each tick cracks it once more (its crack sound), the third hatches a baby sniffer at its middle, facing
 * anywhere (the hatch sound; the egg broken without drops). Mobs path round it (isPathfindable false); it drops
 * itself.
 * Its item is flat and uncommon; a sniffer lays one when bred (EntitySniffer).
 * <p>
 * 1.7.10 calls onBlockAdded only when the block is put, not when its meta changes: the tick after a crack schedules
 * the next itself, as 26.3's onPlace of the new state.
 */
public class BlockSnifferEgg extends Block implements BakedModels.Holder {

    public static final int MAX_HATCH_LEVEL = 2;
    private static final int REGULAR_HATCH_TIME_TICKS = 24000;
    private static final int BOOSTED_HATCH_TIME_TICKS = 12000;
    private static final int RANDOM_HATCH_OFFSET_TICKS = 300;
    /** LevelEvent.PARTICLES_EGG_CRACK. */
    public static final int EGG_CRACK = 3009;

    private final String name;
    private final Variants variants;

    BlockSnifferEgg(Spec.BlockSpec spec, Material material) {
        super(material);
        this.name = spec.name;
        this.variants = new Variants(spec);
        // SHAPE: Block.column(14, 12, 0, 16)
        setBlockBounds(1.0F / 16.0F, 0.0F, 2.0F / 16.0F, 15.0F / 16.0F, 1.0F, 14.0F / 16.0F);
    }

    // ------------------------------------------------------------------ look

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
        return BakedModels.particle(this.name, meta);
    }

    /** The item is flat, as 26.3's (item/sniffer_egg). */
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

    // ------------------------------------------------------------------ hatching

    static int hatchLevel(int meta) {
        return Math.min(MAX_HATCH_LEVEL, meta & 3);
    }

    /** hatchBoost: on sniffer_egg_hatch_boost. */
    public static boolean hatchBoost(IBlockAccess world, int x, int y, int z) {
        return ModBlocks.isAny(EntitySniffer.data().hatch_boost, world, x, y - 1, z);
    }

    /** onPlace: its next tick in a third of its hatch time (and up to 300 more); boosted, the particles. */
    @Override
    public void onBlockAdded(World world, int x, int y, int z) {
        onPlace(world, x, y, z);
    }

    private void onPlace(World world, int x, int y, int z) {
        boolean boosted = hatchBoost(world, x, y, z);
        if (!world.isRemote && boosted) {
            world.playAuxSFX(EGG_CRACK, x, y, z, 0);
        }
        int hatchTime = boosted ? BOOSTED_HATCH_TIME_TICKS : REGULAR_HATCH_TIME_TICKS;
        int progressionTickDelay = hatchTime / 3;
        // GameEvent.BLOCK_PLACE: the placing itself is heard as the item's (BlockEvent.PlaceEvent)
        world.scheduleBlockUpdate(x, y, z, this, progressionTickDelay + world.rand.nextInt(RANDOM_HATCH_OFFSET_TICKS));
    }

    @Override
    public void updateTick(World world, int x, int y, int z, Random random) {
        if (world.isRemote || world.getBlock(x, y, z) != this) {
            return;
        }
        int meta = world.getBlockMetadata(x, y, z);
        if (hatchLevel(meta) < MAX_HATCH_LEVEL) {
            world.playSoundEffect(
                x + 0.5D,
                y + 0.5D,
                z + 0.5D,
                FutureOld.MOD_ID + ":block.sniffer_egg.crack",
                0.7F,
                0.9F + random.nextFloat() * 0.2F);
            world.setBlockMetadataWithNotify(x, y, z, hatchLevel(meta) + 1, 2);
            Vibrations.emit(world, x + 0.5D, y + 0.5D, z + 0.5D, 11, null); // block_change
            onPlace(world, x, y, z);
        } else {
            world.playSoundEffect(
                x + 0.5D,
                y + 0.5D,
                z + 0.5D,
                FutureOld.MOD_ID + ":block.sniffer_egg.hatch",
                0.7F,
                0.9F + random.nextFloat() * 0.2F);
            world.func_147480_a(x, y, z, false);
            EntitySniffer sniffer = new EntitySniffer(world);
            sniffer.setBaby();
            sniffer.setLocationAndAngles(
                x + 0.5D,
                y + 0.5D,
                z + 0.5D,
                MathHelper.wrapAngleTo180_float(world.rand.nextFloat() * 360.0F),
                0.0F);
            sniffer.rotationYawHead = sniffer.renderYawOffset = sniffer.rotationYaw;
            world.spawnEntityInWorld(sniffer);
        }
    }

    /** isPathfindable: never (entity/ai/PathTypes keeps its kind out; 1.7.10's pathfinder too). */
    @Override
    public boolean getBlocksMovement(IBlockAccess world, int x, int y, int z) {
        return false;
    }

    @Override
    public ArrayList<ItemStack> getDrops(World world, int x, int y, int z, int meta, int fortune) {
        ArrayList<ItemStack> out = new ArrayList<>();
        out.add(new ItemStack(this, 1, 0));
        return out;
    }

    @Override
    public int damageDropped(int meta) {
        return 0;
    }

    @Override
    public int getDamageValue(World world, int x, int y, int z) {
        return 0;
    }

    /** Its item: uncommon, flat. */
    public static class ItemSnifferEgg extends ItemBlock {

        public ItemSnifferEgg(Block block) {
            super(block);
        }

        @Override
        public EnumRarity getRarity(ItemStack stack) {
            return EnumRarity.uncommon;
        }
    }
}
