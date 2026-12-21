package com.futureold.item;

import java.util.List;

import net.minecraft.block.Block;
import net.minecraft.client.renderer.texture.IIconRegister;
import net.minecraft.creativetab.CreativeTabs;
import net.minecraft.entity.player.EntityPlayer;
import net.minecraft.item.Item;
import net.minecraft.item.ItemFood;
import net.minecraft.item.ItemStack;
import net.minecraft.util.EnumChatFormatting;
import net.minecraft.util.IIcon;
import net.minecraft.util.StatCollector;

import com.futureold.FutureOld;
import com.futureold.block.ModBlocks;
import com.futureold.content.Spec;
import com.futureold.entity.EntityCushion;
import com.futureold.entity.EntityModBoat;

import cpw.mods.fml.common.registry.GameRegistry;
import cpw.mods.fml.relauncher.Side;
import cpw.mods.fml.relauncher.SideOnly;

/** Registers the items of items.json as {@code futureold:<name>}, the 26.3 items told apart by damage. */
public final class ModItems {

    /** 26.3 name -> the item. */
    private static final java.util.Map<String, ItemStack> BY_ID = new java.util.HashMap<>();

    private ModItems() {}

    /** A new stack of a 26.3 item of the mod. */
    public static ItemStack stack(String id26, int count) {
        ItemStack s = BY_ID.get(id26);
        return s == null ? null : new ItemStack(s.getItem(), count, s.getItemDamage());
    }

    public static boolean is(ItemStack stack, String id26) {
        ItemStack s = BY_ID.get(id26);
        return s != null && stack != null
            && stack.getItem() == s.getItem()
            && stack.getItemDamage() == s.getItemDamage();
    }

    /** 26.3's fuels among the mod's things that 1.7.10 does not burn by their material. */
    public static int burnTime(ItemStack stack) {
        if (is(stack, "bamboo") || stack.getItem() instanceof ItemCushion
            || stack.getItem() instanceof com.futureold.block.BlockScaffolding.ItemScaffolding) {
            // cooking/time_bamboo: 50 (scaffolding too)
            return 50;
        }
        Block b = Block.getBlockFromItem(stack.getItem());
        return b == ModBlocks.get("dried_kelp_block") && stack.getItemDamage() == ModBlocks.metaOf("dried_kelp_block")
            ? 4001
            : 0;
    }

    /** A boat item by its 26.3 name ({wood}_boat, {wood}_chest_boat, bamboo_raft...). */
    private static Item boat(String name) {
        boolean chest = name.contains("_chest_");
        String wood = name.substring(0, name.lastIndexOf(chest ? "_chest_" : "_"));
        for (int i = 0; i < EntityModBoat.TYPES.length; i++) {
            if (EntityModBoat.TYPES[i].equals(wood)) {
                return new ItemModBoat(i, chest);
            }
        }
        throw new IllegalArgumentException("No boat of " + name);
    }

    /** Call in pre-init. */
    public static void register() {
        GameRegistry.registerFuelHandler(ModItems::burnTime);
        for (Spec.ItemSpec spec : Spec.items()) {
            Item item;
            switch (spec.name) {
                case "glow_berries":
                    item = new ItemGlowBerries("cave_vines");
                    break;
                case "sweet_berries":
                    item = new ItemGlowBerries("sweet_berry_bush");
                    break;
                case "powder_snow_bucket":
                    item = new ItemPowderSnowBucket();
                    break;
                case "dried_kelp":
                    // 26.3: nutrition 1, saturation 0.3, eaten in 0.8 s
                    item = new ItemFood(1, 0.3F, false) {

                        @Override
                        public int getMaxItemUseDuration(ItemStack stack) {
                            return 16;
                        }
                    };
                    break;
                case "bamboo":
                    item = new ItemBamboo();
                    break;
                case "armor_stand":
                    item = new ItemArmorStand();
                    break;
                case "honey_bottle":
                    item = new ItemHoneyBottle();
                    break;
                case "rabbit":
                    // rabbit 3 (0.3), cooked 5 (0.6), both meat; the stew 10, bowl returned, stacks to 1
                    item = new ItemFood(3, 0.3F, true);
                    break;
                case "cooked_rabbit":
                    item = new ItemFood(5, 0.6F, true);
                    break;
                case "rabbit_stew":
                    item = new net.minecraft.item.ItemSoup(10);
                    break;
                case "mutton":
                    // 26.3's Foods: mutton 2 (0.3), cooked 6 (0.8), both meat; beetroot 1 (0.6); its soup 6
                    item = new ItemFood(2, 0.3F, true);
                    break;
                case "cooked_mutton":
                    item = new ItemFood(6, 0.8F, true);
                    break;
                case "beetroot":
                    item = new ItemFood(1, 0.6F, false);
                    break;
                case "beetroot_soup":
                    item = new net.minecraft.item.ItemSoup(6);
                    break;
                case "beetroot_seeds":
                    item = new net.minecraft.item.ItemSeeds(
                        ModBlocks.get("beetroots"),
                        net.minecraft.init.Blocks.farmland);
                    break;
                case "torchflower_seeds":
                    item = new ItemModSeeds("torchflower_crop");
                    break;
                case "pitcher_pod":
                    item = new ItemModSeeds("pitcher_crop");
                    break;
                case "chorus_fruit":
                    item = new ItemChorusFruit();
                    break;
                case "lingering_potion":
                    item = new ItemLingeringPotion();
                    break;
                case "tipped_arrow":
                    item = new ItemTippedArrow();
                    break;
                case "spyglass":
                    item = new ItemSpyglass();
                    break;
                case "debug_stick":
                    item = new ItemDebugStick();
                    break;
                case "recovery_compass":
                    item = new ItemRecoveryCompass();
                    break;
                case "glow_item_frame":
                    item = new ItemGlowItemFrame();
                    break;
                case "end_crystal":
                    item = new ItemEndCrystal();
                    break;
                case "wind_charge":
                    item = new ItemWindCharge();
                    break;
                case "ice_ball":
                    item = new ItemIceBall();
                    break;
                case "goat_horn":
                    item = new ItemGoatHorn();
                    break;
                case "warped_fungus_on_a_stick":
                    item = new ItemWarpedFungusOnAStick();
                    break;
                case "shield":
                    item = new ItemShield();
                    break;
                case "trident":
                    item = new ItemTrident();
                    break;
                case "mace":
                    item = new ItemMace();
                    break;
                case "crossbow":
                    item = new ItemCrossbow();
                    break;
                case "elytra":
                    item = new ItemElytra();
                    break;
                case "brown_egg":
                    item = new ItemModEgg(com.futureold.entity.TemperatureVariants.WARM);
                    break;
                case "ominous_bottle":
                    item = new ItemOminousBottle();
                    break;
                case "totem_of_undying":
                    item = new ItemTotem();
                    break;
                case "blue_egg":
                    item = new ItemModEgg(com.futureold.entity.TemperatureVariants.COLD);
                    break;
                case "dragon_breath":
                    item = new Item() {

                        /** Uncommon; brewed (MixinTileEntityBrewingStand), its bottle left behind. */
                        @Override
                        public net.minecraft.item.EnumRarity getRarity(ItemStack stack) {
                            return net.minecraft.item.EnumRarity.uncommon;
                        }

                        @Override
                        public String getPotionEffect(ItemStack stack) {
                            return "";
                        }

                        @Override
                        public boolean isPotionIngredient(ItemStack stack) {
                            return true;
                        }
                    };
                    break;
                default:
                    if (spec.name.endsWith("_spawn_egg")) {
                        item = new ItemModSpawnEgg(spec.name);
                        break;
                    }
                    if (spec.name.equals("copper_horse_armor") || spec.name.equals("netherite_horse_armor")
                        || spec.name.equals("leather_horse_armor")) {
                        item = new ItemModHorseArmor(
                            spec.name.startsWith("copper") ? ItemModHorseArmor.COPPER
                                : spec.name.startsWith("netherite") ? ItemModHorseArmor.NETHERITE
                                    : ItemModHorseArmor.LEATHER);
                        break;
                    }
                    if (spec.name.endsWith("_nautilus_armor")) {
                        item = ItemNautilusArmor.of(spec.name);
                        break;
                    }
                    if (spec.name.equals("bundle") || spec.name.endsWith("_bundle")) {
                        item = ItemBundle.of(spec.name);
                        break;
                    }
                    if (spec.name.endsWith("_harness")) {
                        item = ItemHarness.of(spec.name);
                        break;
                    }
                    if (spec.name.equals("wolf_armor")) {
                        item = new ItemWolfArmor();
                        break;
                    }
                    item = ItemMobBucket.of(spec.name);
                    if (item != null) {
                        break;
                    }
                    if (spec.name.equals("sulfur_cube_bucket")) {
                        item = new ItemSulfurCubeBucket();
                        break;
                    }
                    if (spec.name.equals("suspicious_stew")) {
                        item = new ItemSuspiciousStew();
                        break;
                    }
                    if (spec.name.endsWith("_smithing_template")) {
                        item = new ItemSmithingTemplate(spec.name.endsWith("_armor_trim_smithing_template"));
                        break;
                    }
                    if (spec.name.endsWith("_map")) {
                        // an explorer map (item/ItemExplorerMap)
                        item = new ItemExplorerMap();
                        break;
                    }
                    if (spec.name.equals("brush")) {
                        item = new ItemBrush();
                        break;
                    }
                    if (spec.name.startsWith("music_disc_")) {
                        item = new ItemModRecord(spec.name.substring("music_disc_".length()));
                        break;
                    }
                    item = ModTools.of(spec.name);
                    if (item == null) {
                        item = ItemModArmor.of(spec.name);
                    }
                    if (item != null) {
                        break;
                    }
                    if (spec.name.endsWith("_spear")) {
                        item = ItemSpear.of(spec.name);
                        break;
                    }
                    if (spec.name.endsWith("_cushion")) {
                        item = new ItemCushion(
                            java.util.Arrays.asList(EntityCushion.COLORS)
                                .indexOf(spec.name.substring(0, spec.name.length() - "_cushion".length())));
                        break;
                    }
                    item = spec.name.endsWith("_boat") || spec.name.endsWith("_raft") ? boat(spec.name)
                        : new ItemVariants(spec);
                    break;
            }
            if (!(item instanceof ItemVariants)) {
                Spec.ItemVariantSpec v = spec.variants.get(0);
                item.setUnlocalizedName(FutureOld.MOD_ID + "." + v.id)
                    .setTextureName(FutureOld.MOD_ID + ":" + v.tex)
                    .setCreativeTab(ModBlocks.TAB);
            }
            if (item instanceof ItemDebugStick || item instanceof ItemExplorerMap) {
                // 26.3's operators' tab, which 1.7.10 has not; explorer maps are in no tab (as filled maps)
                item.setCreativeTab(null);
            }
            GameRegistry.registerItem(item, spec.name);
            for (Spec.ItemVariantSpec v : spec.variants) {
                BY_ID.put(v.id, new ItemStack(item, 1, v.meta));
            }
        }
    }

    /** Plain items (materials): name and sprite per damage. */
    static final class ItemVariants extends Item {

        private final Spec.ItemVariantSpec[] variants;
        @SideOnly(Side.CLIENT)
        private IIcon[] icons;

        ItemVariants(Spec.ItemSpec spec) {
            int n = 0;
            for (Spec.ItemVariantSpec v : spec.variants) {
                n = Math.max(n, v.meta + 1);
            }
            this.variants = new Spec.ItemVariantSpec[n];
            for (Spec.ItemVariantSpec v : spec.variants) {
                this.variants[v.meta] = v;
            }
            setHasSubtypes(true);
            setMaxDamage(0);
            setUnlocalizedName(FutureOld.MOD_ID + "." + spec.name);
            setCreativeTab(ModBlocks.TAB);
        }

        /** The rabbit's foot brews (RabbitFoot). */
        @Override
        public String getPotionEffect(ItemStack stack) {
            return "rabbit_foot".equals(get(stack.getItemDamage()).id) ? RabbitFoot.EFFECT : null;
        }

        @Override
        public boolean isPotionIngredient(ItemStack stack) {
            return getPotionEffect(stack) != null;
        }

        private Spec.ItemVariantSpec get(int damage) {
            Spec.ItemVariantSpec v = damage >= 0 && damage < this.variants.length ? this.variants[damage] : null;
            return v != null ? v : this.variants[0];
        }

        @Override
        public String getUnlocalizedName(ItemStack stack) {
            return "item." + FutureOld.MOD_ID + "." + get(stack.getItemDamage()).id;
        }

        /** 26.3's rarity: the pottery sherds, the heart of the sea and the echo shard are uncommon. */
        @Override
        public net.minecraft.item.EnumRarity getRarity(ItemStack stack) {
            String id = get(stack.getItemDamage()).id;
            return id.endsWith("_pottery_sherd") || id.equals("heart_of_the_sea") || id.equals("echo_shard")
                ? net.minecraft.item.EnumRarity.uncommon
                : super.getRarity(stack);
        }

        @Override
        @SideOnly(Side.CLIENT)
        public void registerIcons(IIconRegister register) {
            this.icons = new IIcon[this.variants.length];
            for (Spec.ItemVariantSpec v : this.variants) {
                if (v != null) {
                    this.icons[v.meta] = register.registerIcon(FutureOld.MOD_ID + ":" + v.tex);
                }
            }
        }

        @Override
        @SideOnly(Side.CLIENT)
        public IIcon getIconFromDamage(int damage) {
            return this.icons[get(damage).meta];
        }

        /** A description line where 26.3 has one (the pattern items': futureold.<id>.desc). */
        @Override
        @SideOnly(Side.CLIENT)
        @SuppressWarnings({ "rawtypes", "unchecked" })
        public void addInformation(ItemStack stack, EntityPlayer player, List lines, boolean advanced) {
            String key = FutureOld.MOD_ID + "." + get(stack.getItemDamage()).id + ".desc";
            if (StatCollector.canTranslate(key)) {
                lines.add(EnumChatFormatting.GRAY + StatCollector.translateToLocal(key));
            }
        }

        @Override
        @SideOnly(Side.CLIENT)
        public void getSubItems(Item item, CreativeTabs tab, List<ItemStack> list) {
            for (Spec.ItemVariantSpec v : this.variants) {
                if (v != null) {
                    list.add(new ItemStack(item, 1, v.meta));
                }
            }
        }
    }

}
