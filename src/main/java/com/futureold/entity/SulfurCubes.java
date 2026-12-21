package com.futureold.entity;

import java.io.InputStream;
import java.io.InputStreamReader;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;

import net.minecraft.block.BlockDispenser;
import net.minecraft.dispenser.BehaviorDefaultDispenseItem;
import net.minecraft.dispenser.IBehaviorDispenseItem;
import net.minecraft.dispenser.IBlockSource;
import net.minecraft.entity.Entity;
import net.minecraft.entity.EntityLivingBase;
import net.minecraft.entity.SharedMonsterAttributes;
import net.minecraft.entity.ai.attributes.AttributeModifier;
import net.minecraft.entity.ai.attributes.IAttribute;
import net.minecraft.entity.ai.attributes.IAttributeInstance;
import net.minecraft.entity.ai.attributes.RangedAttribute;
import net.minecraft.item.Item;
import net.minecraft.item.ItemStack;
import net.minecraft.util.AxisAlignedBB;
import net.minecraft.util.DamageSource;
import net.minecraft.util.EntityDamageSource;
import net.minecraft.util.EnumFacing;
import net.minecraft.world.World;
import net.minecraftforge.oredict.OreDictionary;

import com.futureold.FutureOld;
import com.futureold.content.Refs;
import com.google.gson.Gson;

/** Sulfur cube data: archetypes, their attributes, hot damage and dispenser behaviors. */
public final class SulfurCubes {

    private SulfurCubes() {}

    // ------------------------------------------------------------------ attributes (26.3's Attributes)

    /** BOUNCINESS: RangedAttribute(0, 0, 1). */
    public static final IAttribute BOUNCINESS = new RangedAttribute("futureold.bounciness", 0.0D, 0.0D, 1.0D)
        .setDescription("Bounciness");
    /** FRICTION_MODIFIER: RangedAttribute(1, 0, 2048). */
    public static final IAttribute FRICTION_MODIFIER = new RangedAttribute(
        "futureold.frictionModifier",
        1.0D,
        0.0D,
        2048.0D).setDescription("Friction Modifier");
    /** AIR_DRAG_MODIFIER: RangedAttribute(1, 0, 2048). */
    public static final IAttribute AIR_DRAG_MODIFIER = new RangedAttribute(
        "futureold.airDragModifier",
        1.0D,
        0.0D,
        2048.0D).setDescription("Air Drag Modifier");
    /** EXPLOSION_KNOCKBACK_RESISTANCE: RangedAttribute(0, 0, 1). */
    public static final IAttribute EXPLOSION_KNOCKBACK_RESISTANCE = new RangedAttribute(
        "futureold.explosionKnockbackResistance",
        0.0D,
        0.0D,
        1.0D).setDescription("Explosion Knockback Resistance");

    static IAttribute attribute(String name) {
        switch (name) {
            case "knockback_resistance":
                return SharedMonsterAttributes.knockbackResistance;
            case "bounciness":
                return BOUNCINESS;
            case "friction_modifier":
                return FRICTION_MODIFIER;
            case "air_drag_modifier":
                return AIR_DRAG_MODIFIER;
            case "explosion_knockback_resistance":
                return EXPLOSION_KNOCKBACK_RESISTANCE;
            default:
                throw new IllegalArgumentException(name);
        }
    }

    /** Scales explosion knockback by (1 - explosion_knockback_resistance), for entities that have it. */
    public static double explosionKnockback(Entity entity, double knock) {
        if (entity instanceof EntityLivingBase) {
            IAttributeInstance a = ((EntityLivingBase) entity).getEntityAttribute(EXPLOSION_KNOCKBACK_RESISTANCE);
            if (a != null) {
                return knock * (1.0D - a.getAttributeValue());
            }
        }
        return knock;
    }

    // ------------------------------------------------------------------ the archetypes

    public static final class Data {

        public List<Archetype> archetypes = new ArrayList<>();
        /** sulfur_cube_food: what a small one eats to grow. */
        public List<String> food = new ArrayList<>();
        /** sulfur_cube_swallowable: every archetype's blocks. */
        public List<String> swallowable = new ArrayList<>();
    }

    public static final class Archetype {

        public String id;
        public List<String> items = new ArrayList<>();
        public boolean buoyant;
        public List<Modifier> modifiers = new ArrayList<>();
        public Knockback knockback;
        public Sounds sounds;
        public Explosion explosion;
        public ContactDamage contact_damage;
        /** location_based_effects (26.4): run by SulfurCube.onChangedBlock while it holds the archetype's block. */
        public List<LocationEffect> location_effects = new ArrayList<>();
        /** Its modifiers as 1.7.10's (transient: not saved). */
        transient List<AttributeModifier> built;
    }

    public static final class Modifier {

        public String attribute;
        public double amount;
        /** 0 add_value, 1 add_multiplied_base, 2 add_multiplied_total (1.7.10's operations are these). */
        public int operation;
        public String id;
    }

    /** KnockbackModifiers. */
    public static final class Knockback {

        public float horizontal;
        public float vertical;

        Knockback(float horizontal, float vertical) {
            this.horizontal = horizontal;
            this.vertical = vertical;
        }
    }

    /** The cold archetype's effect: a disk of frosted ice under it on the ground, like Frost Walker. */
    public static final class LocationEffect {

        public String type;
        public float radius;
    }

    /** SoundSettings (the sounds' 26.3 names; since 26.4 either may be missing: null, no sound). */
    public static final class Sounds {

        public String hit;
        public String push;
        public float push_cooldown;
        public float push_threshold;

        Sounds(String hit, String push, float threshold, float cooldown) {
            this.hit = hit;
            this.push = push;
            this.push_threshold = threshold;
            this.push_cooldown = cooldown;
        }
    }

    /** ExplosionData. */
    public static final class Explosion {

        public int fuse;
        public int power;
        public boolean causes_fire;
    }

    /** ContactDamage (always sulfur_cube_hot, a fixed amount: the generator checks). */
    public static final class ContactDamage {

        public float amount;
        public boolean attribute_to_source;
    }

    /** SulfurCubeArchetype.DEFAULT_KNOCKBACK_MODIFIERS. */
    static final Knockback DEFAULT_KNOCKBACK = new Knockback(0.33F, 0.06F);
    /** SulfurCubeArchetype.DEFAULT_SOUND_SETTINGS: the regular ones, threshold 0.2, cooldown 0.5. */
    static final Sounds DEFAULT_SOUNDS = new Sounds(
        "entity.sulfur_cube.regular.hit",
        "entity.sulfur_cube.regular.push",
        0.2F,
        0.5F);

    private static Data data;
    /** The archetypes of an item, by its damage ({@link OreDictionary#WILDCARD_VALUE} for any). */
    private static Map<Item, Map<Integer, List<Archetype>>> byItem;
    private static final List<AttributeModifier> ALL_MODIFIERS = new ArrayList<>();

    public static Data data() {
        if (data == null) {
            try (InputStream in = SulfurCubes.class.getResourceAsStream("/assets/futureold/sulfur_cubes.json")) {
                data = new Gson().fromJson(new InputStreamReader(in, "UTF-8"), Data.class);
            } catch (Exception e) {
                FutureOld.LOGGER.error("sulfur_cubes.json", e);
                data = new Data();
            }
            byItem = new HashMap<>();
            for (Archetype a : data.archetypes) {
                a.built = new ArrayList<>();
                for (Modifier m : a.modifiers) {
                    AttributeModifier am = new AttributeModifier(
                        UUID.nameUUIDFromBytes(m.id.getBytes(java.nio.charset.StandardCharsets.UTF_8)),
                        m.id,
                        m.amount,
                        m.operation).setSaved(false);
                    a.built.add(am);
                    ALL_MODIFIERS.add(am);
                }
                for (String ref : a.items) {
                    ItemStack s = Refs.stack(ref, 1);
                    if (s != null) {
                        byItem.computeIfAbsent(s.getItem(), k -> new HashMap<>())
                            .computeIfAbsent(s.getItemDamage(), k -> new ArrayList<>())
                            .add(a);
                    }
                }
            }
        }
        return data;
    }

    /** matchingArchetypes: those whose blocks the stack is of. */
    static List<Archetype> archetypes(ItemStack stack) {
        data();
        if (stack == null) {
            return java.util.Collections.emptyList();
        }
        Map<Integer, List<Archetype>> m = byItem.get(stack.getItem());
        if (m == null) {
            return java.util.Collections.emptyList();
        }
        List<Archetype> out = new ArrayList<>();
        List<Archetype> any = m.get(OreDictionary.WILDCARD_VALUE);
        if (any != null) {
            out.addAll(any);
        }
        List<Archetype> exact = m.get(stack.getItemDamage());
        if (exact != null) {
            out.addAll(exact);
        }
        return out;
    }

    /** isSwallowableItem: of sulfur_cube_swallowable (every archetype's blocks). */
    public static boolean isSwallowable(ItemStack stack) {
        return !archetypes(stack).isEmpty();
    }

    /** sulfur_cube_food. */
    public static boolean isFood(ItemStack stack) {
        return Refs.matchesAny(data().food, stack);
    }

    /** Every archetype's modifier, to take off what the old block gave. */
    static List<AttributeModifier> allModifiers() {
        data();
        return ALL_MODIFIERS;
    }

    // ------------------------------------------------------------------ the hot cube's damage

    /** The sulfur_cube_hot damage source: burning, scaled by difficulty when a mob causes it. */
    public static DamageSource hotDamage(Entity cube) {
        DamageSource s = cube == null ? new DamageSource(HOT) {

            @Override
            public float getHungerDamage() {
                return 0.1F;
            }
        } : new EntityDamageSource(HOT, cube) {

            @Override
            public float getHungerDamage() {
                return 0.1F;
            }
        };
        return s.setFireDamage();
    }

    public static final String HOT = "sulfurCubeHot";

    /** Damage types a cube holding a block is immune to. */
    private static final Set<String> IMMUNE_WITH_BLOCK = new HashSet<>(
        Arrays.asList(
            "arrow",
            "cactus",
            "dryout",
            "fall",
            "anvil",
            "fallingBlock",
            "fallingStalactite",
            "freeze",
            "mace_smash",
            "hotFloor",
            "mob",
            "player",
            "spear",
            "stalagmite",
            "sting",
            HOT,
            "sweetBerryBush",
            "thrown",
            "trident"));

    static boolean immuneWithBlock(DamageSource source) {
        return source.isExplosion() || IMMUNE_WITH_BLOCK.contains(source.getDamageType());
    }

    /** Damage types that cause no knockback. */
    private static final Set<String> NO_KNOCKBACK = new HashSet<>(
        Arrays.asList(
            "badRespawnPoint",
            "inFire",
            "lightningBolt",
            "onFire",
            "lava",
            "hotFloor",
            HOT,
            "inWall",
            "cramming",
            "drown",
            "starve",
            "cactus",
            "fall",
            "flyIntoWall",
            "outOfWorld",
            "generic",
            "magic",
            "wither",
            "dragonBreath",
            "dryout",
            "sweetBerryBush",
            "freeze",
            "stalagmite",
            "outsideBorder",
            "genericKill",
            "campfire",
            "spear"));

    static boolean noKnockback(DamageSource source) {
        return source.isExplosion() || NO_KNOCKBACK.contains(source.getDamageType());
    }

    // ------------------------------------------------------------------ dispensers

    /** Dispenser behaviors: feed a swallowable block to a cube in front, or let a cube out of its bucket. */
    public static void registerDispensers() {
        Set<Item> done = new HashSet<>();
        for (String ref : data().swallowable) {
            ItemStack s = Refs.stack(ref, 1);
            if (s == null || !done.add(s.getItem())) {
                continue;
            }
            IBehaviorDispenseItem old = (IBehaviorDispenseItem) BlockDispenser.dispenseBehaviorRegistry
                .getObject(s.getItem());
            BlockDispenser.dispenseBehaviorRegistry.putObject(s.getItem(), new Feed(old));
        }
        ItemStack bucket = com.futureold.item.ModItems.stack("sulfur_cube_bucket", 1);
        if (bucket != null) {
            BlockDispenser.dispenseBehaviorRegistry.putObject(bucket.getItem(), new BehaviorDefaultDispenseItem() {

                private final BehaviorDefaultDispenseItem drop = new BehaviorDefaultDispenseItem();

                @Override
                protected ItemStack dispenseStack(IBlockSource source, ItemStack stack) {
                    EnumFacing facing = BlockDispenser.func_149937_b(source.getBlockMetadata());
                    int x = source.getXInt() + facing.getFrontOffsetX();
                    int y = source.getYInt() + facing.getFrontOffsetY();
                    int z = source.getZInt() + facing.getFrontOffsetZ();
                    World world = source.getWorld();
                    com.futureold.item.ItemSulfurCubeBucket.release(world, x, y, z, stack, null);
                    // consumeWithRemainder: the empty bucket back into the dispenser, or out of it
                    if (--stack.stackSize <= 0) {
                        return new ItemStack(net.minecraft.init.Items.bucket);
                    }
                    if (((net.minecraft.tileentity.TileEntityDispenser) source.getBlockTileEntity())
                        .func_146019_a(new ItemStack(net.minecraft.init.Items.bucket)) < 0) {
                        this.drop.dispense(source, new ItemStack(net.minecraft.init.Items.bucket));
                    }
                    return stack;
                }
            });
        }
    }

    /** dispenseBlock: the first cube at the block that takes it; else the item's old behavior. */
    private static final class Feed implements IBehaviorDispenseItem {

        private final IBehaviorDispenseItem old;

        Feed(IBehaviorDispenseItem old) {
            this.old = old;
        }

        @Override
        @SuppressWarnings("unchecked")
        public ItemStack dispense(IBlockSource source, ItemStack stack) {
            EnumFacing facing = BlockDispenser.func_149937_b(source.getBlockMetadata());
            int x = source.getXInt() + facing.getFrontOffsetX();
            int y = source.getYInt() + facing.getFrontOffsetY();
            int z = source.getZInt() + facing.getFrontOffsetZ();
            World world = source.getWorld();
            AxisAlignedBB box = AxisAlignedBB.getBoundingBox(x, y, z, x + 1, y + 1, z + 1);
            for (EntitySulfurCube cube : (List<EntitySulfurCube>) world
                .getEntitiesWithinAABB(EntitySulfurCube.class, box)) {
                if (cube.equipItem(stack)) {
                    stack.stackSize--;
                    // DefaultDispenseItemBehavior's sound and particles
                    world.playAuxSFX(1000, source.getXInt(), source.getYInt(), source.getZInt(), 0);
                    world.playAuxSFX(
                        2000,
                        source.getXInt(),
                        source.getYInt(),
                        source.getZInt(),
                        facing.getFrontOffsetX() + 1 + (facing.getFrontOffsetZ() + 1) * 3);
                    return stack;
                }
            }
            return this.old.dispense(source, stack);
        }
    }
}
