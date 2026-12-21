package com.futureold.item;


import net.minecraft.entity.Entity;
import net.minecraft.entity.player.EntityPlayer;
import net.minecraft.item.Item;
import net.minecraft.item.ItemArmor;
import net.minecraft.item.ItemStack;
import net.minecraft.world.World;
import net.minecraftforge.common.util.EnumHelper;
import net.minecraftforge.oredict.OreDictionary;

import com.futureold.FutureOld;

import cpw.mods.fml.common.eventhandler.SubscribeEvent;
import cpw.mods.fml.common.gameevent.TickEvent;

/** Copper and netherite armor; right-click swaps with what's worn and plays the equip sound. */
public class ItemModArmor extends ItemArmor {

    /** The kinds by 1.7.10's armor type (0 helmet ... 3 boots). */
    private static final String[] KINDS = { "helmet", "chestplate", "leggings", "boots" };
    public static final ArmorMaterial COPPER = EnumHelper
        .addArmorMaterial("FUTUREOLD_COPPER", 11, new int[] { 2, 4, 3, 1 }, 8);
    public static final ArmorMaterial NETHERITE = EnumHelper
        .addArmorMaterial("FUTUREOLD_NETHERITE", 37, new int[] { 3, 8, 6, 3 }, 15);
    /** ArmorMaterials.TURTLE_SCUTE: durability 25, the helmet's defense 2, enchantability 9. */
    public static final ArmorMaterial TURTLE = EnumHelper
        .addArmorMaterial("FUTUREOLD_TURTLE", 25, new int[] { 2, 6, 5, 2 }, 9);

    private final String material;
    public final float toughness;
    public final float knockbackResistance;

    private ItemModArmor(String material, ArmorMaterial armor, int type, float toughness, float knockbackResistance) {
        super(armor, 0, type);
        this.material = material;
        this.toughness = toughness;
        this.knockbackResistance = knockbackResistance;
    }

    /** The armor of a 26.3 name (copper_helmet ...), or null. */
    public static Item of(String name) {
        for (int i = 0; i < KINDS.length; i++) {
            if (name.equals("copper_" + KINDS[i])) {
                return new ItemModArmor("copper", COPPER, i, 0.0F, 0.0F);
            }
            if (name.equals("netherite_" + KINDS[i])) {
                return new ItemModArmor("netherite", NETHERITE, i, 3.0F, 0.1F);
            }
        }
        if (name.equals("turtle_helmet")) {
            return new ItemModArmor("turtle_scute", TURTLE, 0, 0.0F, 0.0F);
        }
        return null;
    }

    /** Its equipment asset (26.3's EquipmentAssets: copper, netherite, turtle_scute). */
    public String material() {
        return this.material;
    }

    public String equipSound() {
        return FutureOld.MOD_ID + ":item.armor.equip_" + (this.material.equals("turtle_scute") ? "turtle" : this.material);
    }

    @Override
    public String getArmorTexture(ItemStack stack, Entity entity, int slot, String type) {
        return FutureOld.MOD_ID + ":textures/entity/equipment/humanoid" + (slot == 2 ? "_leggings" : "")
            + "/"
            + this.material
            + ".png";
    }

    @Override
    public boolean getIsRepairable(ItemStack stack, ItemStack material) {
        if (this.material.equals("turtle_scute")) {
            // repairs_turtle_helmet
            ItemStack scute = ModItems.stack("turtle_scute", 1);
            return scute != null && material != null && material.getItem() == scute.getItem()
                && material.getItemDamage() == scute.getItemDamage();
        }
        int wanted = OreDictionary.getOreID("ingot" + Character.toUpperCase(this.material.charAt(0))
            + this.material.substring(1));
        for (int id : OreDictionary.getOreIDs(material)) {
            if (id == wanted) {
                return true;
            }
        }
        return false;
    }

    /** Equippable.swapWithEquipmentSlot: on, and what was there back in the hand. */
    @Override
    public ItemStack onItemRightClick(ItemStack stack, World world, EntityPlayer player) {
        int slot = 4 - this.armorType;
        ItemStack worn = player.getCurrentArmor(slot - 1);
        player.setCurrentItemOrArmor(slot, stack.copy());
        if (worn != null) {
            return worn;
        }
        stack.stackSize = 0;
        return stack;
    }

    /** Plays the armor's equip sound when it goes into its slot (not on the player's first tick). */
    public static final class Sounds {

        @SubscribeEvent
        public void onPlayerTick(TickEvent.PlayerTickEvent event) {
            EntityPlayer p = event.player;
            if (event.phase != TickEvent.Phase.START || p.worldObj.isRemote) {
                return;
            }
            turtleHelmetTick(p);
        }

        /** Turtle helmet worn out of water gives 10 seconds of water breathing. */
        private static void turtleHelmetTick(EntityPlayer p) {
            ItemStack head = p.getCurrentArmor(3);
            if (head != null && head.getItem() instanceof ItemModArmor
                && ((ItemModArmor) head.getItem()).material.equals("turtle_scute")
                && !p.isInsideOfMaterial(net.minecraft.block.material.Material.water)) {
                p.addPotionEffect(new net.minecraft.potion.PotionEffect(net.minecraft.potion.Potion.waterBreathing.id, 200, 0, true));
            }
        }
    }
}
