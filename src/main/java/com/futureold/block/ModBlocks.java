package com.futureold.block;

import java.util.HashMap;
import java.util.Map;

import net.minecraft.block.Block;
import net.minecraft.block.material.MapColor;
import net.minecraft.block.material.Material;
import net.minecraft.creativetab.CreativeTabs;
import net.minecraft.init.Blocks;
import net.minecraft.world.IBlockAccess;

import com.futureold.FutureOld;
import com.futureold.content.Refs;
import com.futureold.content.Spec;

import cpw.mods.fml.common.registry.GameRegistry;

/**
 * Registers the blocks of blocks.json as {@code futureold:<name>}: one class per kind of block, the variants of a
 * block id told apart by meta (see {@link Variants}).
 */
public final class ModBlocks {

    /** Mined best with a pickaxe, but drops without one (unlike {@link Material#rock}). */
    static final Material ROCK_SOFT = new Material(MapColor.stoneColor);

    /** The tab of the mod's things (set by CreativeOrder before they are made; the tabs list them in 26.3's order). */
    public static CreativeTabs TAB;

    /** 26.3 name -> the block holding it. */
    private static final Map<String, Block> byId = new HashMap<>();
    /** 26.3 name -> the meta of its block (its variant, no state). */
    private static final Map<String, Integer> META_BY_ID = new HashMap<>();
    /** Every registered block with its spec (double slabs and the parts of lichen too). */
    private static final Map<Block, Spec.BlockSpec> SPECS = new java.util.LinkedHashMap<>();

    private ModBlocks() {}

    public static Block get(String id26) {
        return byId.get(id26);
    }

    public static int metaOf(String id26) {
        Integer m = META_BY_ID.get(id26);
        return m == null ? 0 : m;
    }

    /** The 26.3 name of the mod's block at a position (its variant's), or null for other blocks. */
    public static String idAt(IBlockAccess world, int x, int y, int z) {
        Block b = world.getBlock(x, y, z);
        if (b instanceof HasVariants) {
            return ((HasVariants) b).variants()
                .get(world.getBlockMetadata(x, y, z)).id;
        }
        Spec.BlockSpec spec = SPECS.get(b);
        return spec == null ? null : spec.variants.get(0).id;
    }

    /** The 26.3 name of the mod's block an item stack places (its variant's), or null for other items. */
    public static String idOf(net.minecraft.item.ItemStack stack) {
        if (stack == null) {
            return null;
        }
        Block b = Block.getBlockFromItem(stack.getItem());
        if (b instanceof HasVariants) {
            return ((HasVariants) b).variants()
                .get(stack.getItemDamage()).id;
        }
        Spec.BlockSpec spec = SPECS.get(b);
        return spec == null ? null : spec.variants.get(0).id;
    }

    /** The kind of the mod's block at a position (its spec's), or null for other blocks. */
    public static String kindAt(IBlockAccess world, int x, int y, int z) {
        Spec.BlockSpec spec = SPECS.get(world.getBlock(x, y, z));
        return spec == null ? null : spec.kind;
    }

    /**
     * Whether the block at a position is one of the references (a tag's blocks, as the generator writes them); for the
     * mod's blocks with variants the reference's meta is the variant.
     */
    public static boolean isAny(java.util.List<String> refs, IBlockAccess world, int x, int y, int z) {
        Block b = world.getBlock(x, y, z);
        int meta = world.getBlockMetadata(x, y, z);
        if (b instanceof HasVariants) {
            meta = ((HasVariants) b).variants()
                .index(meta);
        }
        for (String ref : refs) {
            if (Refs.matches(ref, b, meta)) {
                return true;
            }
        }
        return false;
    }

    /** As {@link #isAny}, any meta of a block that has no variants (leaves, natural or placed). */
    public static boolean isAnyBlock(java.util.List<String> refs, IBlockAccess world, int x, int y, int z) {
        Block b = world.getBlock(x, y, z);
        boolean variants = b instanceof HasVariants;
        int meta = variants ? ((HasVariants) b).variants()
            .index(world.getBlockMetadata(x, y, z)) : 0;
        for (String ref : refs) {
            if (Refs.block(ref) == b && (!variants || ref.endsWith(":*") || Refs.meta(ref) == meta)) {
                return true;
            }
        }
        return false;
    }

    public static boolean isDoubleSlab(Block b) {
        return b instanceof BlockModSlab && ((BlockModSlab) b).isDouble();
    }

    /** Every block of the mod with its spec. */
    public static Map<Block, Spec.BlockSpec> all() {
        return SPECS;
    }

    /** Call in pre-init. */
    public static void register() {
        Map<String, Spec.BlockSpec> slabs = new HashMap<>();
        for (Spec.BlockSpec spec : Spec.blocks()) {
            if (spec.kind.equals("slab")) {
                slabs.put(spec.name, spec);
                continue;
            }
            Block block = create(spec);
            setup(block, spec);
            if (hasNoItem(spec)) {
                // Placed by another item (the fan, the head, bamboo, kelp...) or by the game only
                block.setCreativeTab(null);
                GameRegistry.registerBlock(block, null, spec.name);
                index(block, spec);
                continue;
            }
            switch (spec.kind) {
                case "coral":
                case "bulb":
                    GameRegistry.registerBlock(block, ItemBlockVariants.class, spec.name);
                    break;
                case "coral_fan":
                    GameRegistry.registerBlock(block, ItemCoralFan.class, spec.name);
                    break;
                case "dragon_head":
                    GameRegistry.registerBlock(block, BlockDragonHead.ItemDragonHead.class, spec.name);
                    break;
                case "sea_pickle":
                    GameRegistry.registerBlock(block, BlockSeaPickle.ItemSeaPickle.class, spec.name);
                    break;
                case "plant":
                    GameRegistry.registerBlock(block, BlockModPlant.ItemPlant.class, spec.name);
                    break;
                case "lantern":
                    GameRegistry.registerBlock(block, ItemFlatVariants.class, spec.name);
                    break;
                case "candle":
                    GameRegistry.registerBlock(block, BlockCandle.ItemCandle.class, spec.name);
                    break;
                case "copper_chest":
                case "item_shelf":
                    GameRegistry.registerBlock(block, ItemBlockVariants.class, spec.name);
                    break;
                case "shulker":
                    GameRegistry.registerBlock(block, BlockShulkerBox.ItemShulkerBox.class, spec.name);
                    break;
                case "segments":
                    GameRegistry.registerBlock(block, BlockSegments.ItemSegments.class, spec.name);
                    break;
                case "frogspawn":
                    GameRegistry.registerBlock(block, BlockFrogspawn.ItemFrogspawn.class, spec.name);
                    break;
                case "sniffer_egg":
                    GameRegistry.registerBlock(block, BlockSnifferEgg.ItemSnifferEgg.class, spec.name);
                    break;
                case "beehive":
                    GameRegistry.registerBlock(block, BlockBeehive.ItemBeehive.class, spec.name);
                    break;
                case "decorated_pot":
                    GameRegistry.registerBlock(block, BlockDecoratedPot.ItemDecoratedPot.class, spec.name);
                    break;
                case "conduit":
                    GameRegistry.registerBlock(block, BlockConduit.ItemConduit.class, spec.name);
                    break;
                case "door":
                    GameRegistry.registerBlock(block, null, spec.name);
                    ItemModDoor item = new ItemModDoor(block, spec.variants.get(0).item);
                    item.setCreativeTab(TAB);
                    GameRegistry.registerItem(item, spec.name + "_item");
                    ((BlockModDoor) block).item = item;
                    Refs.doorItem(block, item);
                    break;
                case "face":
                    GameRegistry.registerBlock(block, BlockGlowLichen.ItemLichen.class, spec.name);
                    BlockGlowLichen[] parts = ((BlockGlowLichen) block).makeParts(spec);
                    for (int k = 1; k < parts.length; k++) {
                        setup(parts[k], spec);
                        parts[k].setCreativeTab(null);
                        GameRegistry.registerBlock(parts[k], null, spec.name + "_" + k);
                        SPECS.put(parts[k], spec);
                    }
                    break;
                case "cube":
                case "falling":
                case "glazed":
                case "pillar":
                case "wall":
                    GameRegistry.registerBlock(block, ItemBlockVariants.class, spec.name);
                    break;
                default:
                    GameRegistry.registerBlock(block, spec.name);
                    break;
            }
            index(block, spec);
            fire(block, spec);
            if (spec.kind.equals("vines") || spec.kind.equals("powder_snow")) {
                // Their item is the glow berries, the powder snow bucket (as 26.3). Powder snow keeps an ItemBlock all
                // the same: worlds have its item id, and FML will not load a world whose block lost its item
                block.setCreativeTab(null);
            }
        }
        // Slabs: the single and the double one, placed by vanilla's ItemSlab
        for (Spec.BlockSpec spec : slabs.values()) {
            BlockModSlab single = new BlockModSlab(spec, material(spec.material), false);
            BlockModSlab full = new BlockModSlab(spec, material(spec.material), true);
            single.other = full;
            full.other = single;
            setup(single, spec);
            setup(full, spec);
            full.setCreativeTab(null);
            GameRegistry.registerBlock(single, ItemModSlab.class, spec.name);
            GameRegistry.registerBlock(full, ItemModSlab.class, spec.name + "_double");
            index(single, spec);
            SPECS.put(full, spec);
            fire(single, spec);
            fire(full, spec);
        }
        registerSignItems();
        Copper.load();
    }

    /**
     * One item per sign and hanging sign of a wood, flat; oak's sign is vanilla's (which places the mod's). One per bed
     * (the red one vanilla's) and per banner.
     */
    private static void registerSignItems() {
        for (Spec.BlockSpec spec : new java.util.ArrayList<>(SPECS.values())) {
            Spec.VariantSpec first = spec.variants.get(0);
            if (spec.kind.equals("bed")) {
                net.minecraft.item.Item item;
                if (first.special.equals("red")) {
                    item = net.minecraft.init.Items.bed;
                } else {
                    item = new BlockModBed.ItemModBed(first.special);
                    item.setCreativeTab(TAB);
                    GameRegistry.registerItem(item, first.id + "_item");
                }
                BlockModBed.ITEMS.put(first.special, item);
                Refs.doorItem(get(first.id), item);
                continue;
            }
            if (spec.kind.equals("banner")) {
                net.minecraft.item.Item item = new BlockBanner.ItemBanner(first.special);
                item.setCreativeTab(TAB);
                GameRegistry.registerItem(item, first.id + "_item");
                BlockBanner.ITEMS.put(first.special, item);
                Refs.doorItem(get(first.id), item);
                continue;
            }
            if (!spec.kind.equals("sign") && !spec.kind.equals("hanging_sign")) {
                continue;
            }
            Spec.VariantSpec v = spec.variants.get(0);
            net.minecraft.item.Item item;
            if (v.id.equals("oak_sign")) {
                item = net.minecraft.init.Items.sign;
            } else {
                item = new ItemModSign(v.id, v.item);
                item.setCreativeTab(TAB);
                GameRegistry.registerItem(item, v.id + "_item");
            }
            BlockModSign.ITEMS.put(v.id, item);
            Refs.doorItem(get(v.id), item);
        }
    }

    private static void index(Block block, Spec.BlockSpec spec) {
        SPECS.put(block, spec);
        for (Spec.VariantSpec v : spec.variants) {
            META_BY_ID.put(
                v.id,
                block instanceof HasVariants ? ((HasVariants) block).variants()
                    .withVariant(v.meta, 0) : v.meta);
        }
        for (Spec.VariantSpec v : spec.variants) {
            byId.put(v.id, block);
        }
    }

    private static Block create(Spec.BlockSpec spec) {
        Material m = material(spec.material);
        switch (spec.kind) {
            case "cube":
            case "glazed":
                return new BlockCube(spec, m);
            case "falling":
                return new BlockFallingCube(spec);
            case "pillar":
                return new BlockPillar(spec, m);
            case "stairs":
                return new BlockModStairs(spec, m);
            case "wall":
                return new BlockModWall(spec, m);
            case "fence":
                return new BlockModFence(spec, m);
            case "gate":
                return new BlockModFenceGate(spec);
            case "door":
                return new BlockModDoor(spec, m);
            case "trapdoor":
                return new BlockModTrapDoor(spec, m);
            case "pane":
                return new BlockModPane(spec, m);
            case "chain":
                return new BlockChain(spec, m);
            case "path":
                return new BlockPath(spec);
            case "powder_snow":
                return new BlockPowderSnow(spec);
            case "coral":
            case "coral_fan":
            case "wall_fan":
                return new BlockCoral(spec, m);
            case "kelp":
            case "seagrass":
            case "tall_seagrass":
                return new BlockSeaPlant(spec);
            case "bulb":
                return new BlockCopperBulb(spec, m);
            case "bamboo":
            case "bamboo_sapling":
                return new BlockBamboo(spec, m);
            case "roots":
                return new BlockModelCube(spec, m);
            case "dragon_head":
                return new BlockDragonHead(spec, m);
            case "lava_cauldron":
                return new BlockLavaCauldron();
            case "sea_pickle":
                return new BlockSeaPickle(spec, m);
            case "plant":
                return new BlockModPlant(spec, m);
            case "hanging_moss":
                return new BlockHangingMoss(spec, m);
            case "shelf":
                return new BlockShelfMushroom(spec, m);
            case "lantern":
                return new BlockLantern(spec, m);
            case "torch":
                return new BlockModTorch(spec);
            case "propagule":
                return new BlockPropagule(spec, m);
            case "sapling":
                return new BlockModSapling(spec, m);
            case "sticky":
                return new BlockSticky(spec, m);
            case "target":
                return new BlockTarget(spec, m);
            case "observer":
                return new BlockObserver(spec, m);
            case "beehive":
                return new BlockBeehive(spec, m);
            case "crafter":
                return new BlockCrafter(spec, m);
            case "candle":
                return new BlockCandle(spec, m);
            case "sign":
            case "wall_sign":
            case "hanging_sign":
            case "wall_hanging_sign":
            case "hanging_loose":
                return new BlockModSign(spec, m);
            case "barrel":
                return new BlockBarrel(spec, m);
            case "bed":
                return new BlockModBed(spec);
            case "copper_chest":
                return new BlockCopperChest(spec, m);
            case "shulker":
                return new BlockShulkerBox(spec, m);
            case "banner":
            case "wall_banner":
                return new BlockBanner(spec, m);
            case "item_shelf":
                return new BlockItemShelf(spec, m);
            case "chiseled_bookshelf":
                return new BlockChiseledBookshelf(spec, m);
            case "small_dripleaf":
                return new BlockSmallDripleaf(spec, m);
            case "big_dripleaf":
                return new BlockBigDripleaf(spec, m);
            case "button":
                return new BlockModButton(spec, m);
            case "segments":
                return new BlockSegments(spec, m);
            case "frogspawn":
                return new BlockFrogspawn(spec, m);
            case "crop":
                return new BlockBeetroots(spec, m);
            case "torchflower_crop":
                return new BlockTorchflowerCrop(spec, m);
            case "pitcher_crop":
                return new BlockPitcherCrop(spec, m);
            case "double_plant":
                return new BlockPitcherPlant(spec, m);
            case "sniffer_egg":
                return new BlockSnifferEgg(spec, m);
            case "chorus_plant":
                return new BlockChorusPlant(spec, m);
            case "chorus_flower":
                return new BlockChorusFlower(spec, m);
            case "rod":
                return new BlockLightningRod(spec, m);
            case "end_rod":
                return new BlockEndRod(spec, m);
            case "candle_cake":
                return new BlockCandleCake(spec, m);
            case "soul_fire":
                return new BlockSoulFire(spec);
            case "nether_vines":
                return new BlockNetherVines(spec, m);
            case "berry_bush":
                return new BlockSweetBerryBush(spec, m);
            case "sensor":
                return new BlockSculkSensor(spec, m);
            case "shrieker":
                return new BlockSculkShrieker(spec, m);
            case "catalyst":
                return new BlockSculkCatalyst(spec, m);
            case "campfire":
                return new BlockCampfire(spec, m);
            case "plate":
                return new BlockModPressurePlate(spec, m);
            case "furnace":
                return new BlockModFurnace(spec, m);
            case "stonecutter":
                return new BlockStonecutter(spec, m);
            case "grindstone":
                return new BlockGrindstone(spec, m);
            case "composter":
                return new BlockComposter(spec, m);
            case "loom":
                return new BlockLoom(spec, m);
            case "brushable":
                return new BlockBrushable(spec, m);
            case "creaking_heart":
                return new BlockCreakingHeart(spec, m);
            case "dried_ghast":
                return new BlockDriedGhast(spec, m);
            case "anchor":
                return new BlockRespawnAnchor(spec, m);
            case "decorated_pot":
                return new BlockDecoratedPot(spec, m);
            case "conduit":
                return new BlockConduit(spec, m);
            default:
                return CaveBlocks.create(spec);
        }
    }

    /** Name, sound, strength, light, tools and fire of a block; per-variant values are read by the blocks. */
    private static void setup(Block block, Spec.BlockSpec spec) {
        Spec.VariantSpec first = spec.variants.get(0);
        block.setBlockName(FutureOld.MOD_ID + "." + (spec.variants.size() == 1 ? first.id : spec.name));
        block.setStepSound(ModSounds.get(spec.sound));
        block.setHardness(first.hardness);
        // 1.7.10's blast resistance is a third of blockResistance... over 5: this gives 26.3's value
        block.setResistance(first.resistance * 5.0F / 3.0F);
        if (first.light > 0 && spec.variants.size() == 1) {
            block.setLightLevel(first.light / 15.0F);
        }
        if (spec.opacity != null) {
            block.setLightOpacity(spec.opacity);
        }
        block.slipperiness = spec.slip;
        block.setCreativeTab(TAB);
        Variants variants = block instanceof HasVariants ? ((HasVariants) block).variants() : new Variants(spec);
        for (Spec.VariantSpec v : spec.variants) {
            if (v.tool != null && !v.tool.equals("hoe")) {
                for (int meta : variants.metas(v)) {
                    block.setHarvestLevel(v.tool, v.level, meta);
                }
            }
        }
    }

    /** Blocks with no item of their own. */
    private static boolean hasNoItem(Spec.BlockSpec spec) {
        switch (spec.kind) {
            case "wall_fan":
            case "candle_cake":
            case "soul_fire":
            case "tall_seagrass":
            case "bamboo":
            case "bamboo_sapling":
            case "lava_cauldron":
            case "sign":
            case "wall_sign":
            case "hanging_sign":
            case "wall_hanging_sign":
            case "hanging_loose":
            case "bed":
            case "banner":
            case "wall_banner":
                // Placed by their items (registerSignItems)
                return true;
            case "crop":
            case "torchflower_crop":
            case "pitcher_crop":
                // Planted by its seeds
                return true;
            default:
                return spec.name.equals("kelp_plant") || spec.name.equals("dragon_wall_head")
                    || spec.name.equals("big_dripleaf_stem")
                    // Vanilla's items are theirs
                    || spec.name.equals("oak_button")
                    || spec.name.equals("stone_button")
                    // Placed by the vines' tip item and by sweet berries
                    || spec.name.equals("weeping_vines_plant")
                    || spec.name.equals("twisting_vines_plant")
                    || spec.name.equals("sweet_berry_bush");
        }
    }

    /** Fire spread; needs the block's id, so only once it is registered. */
    private static void fire(Block block, Spec.BlockSpec spec) {
        if (spec.fire != null) {
            Blocks.fire.setFireInfo(block, spec.fire[0], spec.fire[1]);
        }
    }

    static Material material(String name) {
        switch (name) {
            case "rock":
                return Material.rock;
            case "iron":
                return Material.iron;
            case "wood":
                return Material.wood;
            case "ground":
                return Material.ground;
            case "sand":
                return Material.sand;
            case "grass":
                return Material.grass;
            case "leaves":
                return Material.leaves;
            case "glass":
                return Material.glass;
            case "packed_ice":
                return Material.packedIce;
            case "sponge":
                return Material.sponge;
            case "cake":
                return Material.cake;
            case "fire":
                return Material.fire;
            case "cloth":
                return Material.cloth;
            case "plants":
                return Material.plants;
            case "vine":
                return Material.vine;
            case "circuits":
                return Material.circuits;
            case "clay":
                return Material.clay;
            default:
                return ROCK_SOFT;
        }
    }

    /** A block whose metas hold several 26.3 blocks. */
    public interface HasVariants {

        Variants variants();
    }

}
