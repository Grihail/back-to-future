package com.futureold.block;

import java.util.Arrays;
import java.util.HashSet;
import java.util.Set;

import net.minecraft.block.Block;
import net.minecraft.item.ItemStack;

/**
 * The mod's plants 26.3 puts in a flower pot (its potted_&lt;plant&gt; blocks), taken by vanilla's pot
 * (MixinBlockFlowerPot): crossed as vanilla's flowers, or (azaleas, the mangrove propagule) drawn from 26.3's potted
 * model without its pot (models.json keyed "potted", MixinRenderBlocks). Bamboo's item places no block, which
 * vanilla's pot refuses: it goes in by {@link BambooPotter}, and the pot keeps the item.
 */
public final class Pots {

    private static final Set<String> POTTABLE = new HashSet<>(
        Arrays.asList(
            "golden_dandelion",
            "cornflower",
            "lily_of_the_valley",
            "torchflower",
            "wither_rose",
            "open_eyeblossom",
            "closed_eyeblossom",
            "crimson_fungus",
            "warped_fungus",
            "crimson_roots",
            "warped_roots",
            "cherry_sapling",
            "pale_oak_sapling",
            "poplar_sapling",
            "azalea",
            "flowering_azalea",
            "mangrove_propagule"));
    /** Drawn from their potted model. */
    private static final Set<String> MODELLED = new HashSet<>(
        Arrays.asList("azalea", "flowering_azalea", "mangrove_propagule"));

    private Pots() {}

    /** The 26.3 name of a plant of the mod by its block and meta, or null. */
    public static String plant(Block block, int meta) {
        return block == null ? null : ModBlocks.idOf(new ItemStack(block, 1, meta));
    }

    public static boolean pottable(Block block, int meta) {
        return POTTABLE.contains(plant(block, meta));
    }

    /** The potted model's key of what a pot holds that is no block (bamboo), or null. */
    public static String model(net.minecraft.item.Item item) {
        return item != null && com.futureold.item.ModItems.is(new ItemStack(item), "bamboo") ? "bamboo" : null;
    }

    /** The meta of a pot holding bamboo. */
    private static final int BAMBOO_META = 1;

    /** FlowerPotBlock.useItemOn with bamboo: an empty pot takes one. */
    public static final class BambooPotter {

        @cpw.mods.fml.common.eventhandler.SubscribeEvent
        public void onInteract(net.minecraftforge.event.entity.player.PlayerInteractEvent event) {
            if (event.action != net.minecraftforge.event.entity.player.PlayerInteractEvent.Action.RIGHT_CLICK_BLOCK
                || event.world.getBlock(event.x, event.y, event.z) != net.minecraft.init.Blocks.flower_pot) {
                return;
            }
            ItemStack held = event.entityPlayer.getHeldItem();
            if (held == null || model(held.getItem()) == null) {
                return;
            }
            net.minecraft.tileentity.TileEntity te = event.world.getTileEntity(event.x, event.y, event.z);
            if (!(te instanceof net.minecraft.tileentity.TileEntityFlowerPot)
                || ((net.minecraft.tileentity.TileEntityFlowerPot) te).getFlowerPotItem() != null) {
                return;
            }
            event.setCanceled(true);
            event.entityPlayer.swingItem();
            net.minecraft.tileentity.TileEntityFlowerPot pot = (net.minecraft.tileentity.TileEntityFlowerPot) te;
            // Both sides, as vanilla's pot: the client draws it at once
            pot.func_145964_a(held.getItem(), held.getItemDamage());
            if (event.world.isRemote) {
                // A click the client cancels never reaches the server: sent on by hand
                com.futureold.FutureOld.proxy.sendClick(event);
                event.world.markBlockForUpdate(event.x, event.y, event.z);
            } else {
                pot.markDirty();
                // A meta of its own (vanilla's pot keeps the plant's damage there, which bamboo's 0 does not change):
                // the change makes every client draw the pot again, its plant with it
                event.world.setBlockMetadataWithNotify(event.x, event.y, event.z, BAMBOO_META, 3);
                event.world.markBlockForUpdate(event.x, event.y, event.z);
                if (!event.entityPlayer.capabilities.isCreativeMode) {
                    held.stackSize--;
                }
            }
        }
    }

    /** The key of its potted model's plant, or null for a crossed one. */
    public static String model(Block block, int meta) {
        String id = plant(block, meta);
        return MODELLED.contains(id) ? id : null;
    }
}
