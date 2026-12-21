package com.futureold.content;

import java.util.HashMap;
import java.util.Map;

import net.minecraft.block.Block;
import net.minecraft.item.Item;
import net.minecraft.item.ItemStack;
import net.minecraftforge.oredict.OreDictionary;

import com.futureold.block.ModBlocks;

/** Item references in generated files: mod:id:meta, meta * for any. */
public final class Refs {

    private static final Map<Block, Item> DOOR_ITEMS = new HashMap<>();

    private Refs() {}

    public static void doorItem(Block door, Item item) {
        DOOR_ITEMS.put(door, item);
    }

    /** The block a reference names, or null. */
    public static Block block(String ref) {
        return (Block) Block.blockRegistry.getObject(ref.substring(0, ref.lastIndexOf(':')));
    }

    /** The meta of a reference ({@code *}: 0). */
    public static int meta(String ref) {
        String m = ref.substring(ref.lastIndexOf(':') + 1);
        return m.equals("*") ? 0 : Integer.parseInt(m);
    }

    /** Whether a block of the world (block and meta) is the one a reference names. */
    public static boolean matches(String ref, Block block, int meta) {
        int at = ref.lastIndexOf(':');
        if (Block.blockRegistry.getObject(ref.substring(0, at)) != block) {
            return false;
        }
        String m = ref.substring(at + 1);
        return m.equals("*") || Integer.parseInt(m) == meta;
    }

    /** The stack is the item of one of the references (any damage for "*"). */
    public static boolean matchesAny(java.util.List<String> refs, ItemStack stack) {
        if (stack == null) {
            return false;
        }
        for (String ref : refs) {
            ItemStack s = stack(ref, 1);
            if (s != null && s.getItem() == stack.getItem()
                && (s.getItemDamage() == OreDictionary.WILDCARD_VALUE || s.getItemDamage() == stack.getItemDamage())) {
                return true;
            }
        }
        return false;
    }

    /** The item of a reference with the given count, or null when the game has no such item. */
    public static ItemStack stack(String ref, int count) {
        int at = ref.lastIndexOf(':');
        String name = ref.substring(0, at);
        String meta = ref.substring(at + 1);
        Item item = (Item) Item.itemRegistry.getObject(name);
        if (item == null) {
            Block block = (Block) Block.blockRegistry.getObject(name);
            item = block == null ? null : DOOR_ITEMS.get(block);
        }
        if (item == null) {
            return null;
        }
        if (meta.equals("*")) {
            return new ItemStack(item, count, OreDictionary.WILDCARD_VALUE);
        }
        // A reference's meta is the variant; the item's damage holds it where the block keeps it (candles: << 3)
        int damage = Integer.parseInt(meta);
        Block block = Block.getBlockFromItem(item);
        if (block instanceof ModBlocks.HasVariants) {
            damage = ((ModBlocks.HasVariants) block).variants()
                .withVariant(damage, 0);
        }
        return new ItemStack(item, count, damage);
    }

}
