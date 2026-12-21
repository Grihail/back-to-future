package com.futureold.block;

import java.io.InputStream;
import java.io.InputStreamReader;
import java.io.Reader;
import java.nio.charset.StandardCharsets;
import java.util.Collections;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Random;
import java.util.Set;
import java.util.WeakHashMap;

import net.minecraft.block.Block;
import net.minecraft.block.BlockDoor;
import net.minecraft.entity.effect.EntityLightningBolt;
import net.minecraft.entity.player.EntityPlayer;
import net.minecraft.item.ItemAxe;
import net.minecraft.item.ItemStack;
import net.minecraft.util.MathHelper;
import net.minecraft.world.World;
import net.minecraftforge.event.entity.player.PlayerInteractEvent;

import com.futureold.FutureOld;
import com.futureold.item.ModItems;
import com.google.gson.Gson;

import cpw.mods.fml.common.eventhandler.SubscribeEvent;
import cpw.mods.fml.common.gameevent.TickEvent;

/** Weathering copper in 8-stage families from copper.json: ages on random ticks, honeycomb waxes, axe scrapes. */
public final class Copper {

    /** 26.3's ChangeOverTimeBlock: the chance a random tick tries to age the block. */
    private static final float TRY_CHANCE = 0.05688889F;

    private static final class File {

        List<List<String>> families;
    }

    /** Per block, per variant index: {family, stage}. */
    private static final Map<Block, int[][]> BY_BLOCK = new HashMap<>();
    /** Per family and stage: the block and its variant meta. */
    private static Block[][] blocks;
    private static int[][] metas;

    /** The event handler; the rest is static. */
    public Copper() {}

    /** Reads the families; call once all blocks are registered. */
    static void load() {
        File f;
        try (InputStream in = Copper.class.getResourceAsStream("/assets/futureold/copper.json");
            Reader r = new InputStreamReader(in, StandardCharsets.UTF_8)) {
            f = new Gson().fromJson(r, File.class);
        } catch (java.io.IOException | NullPointerException e) {
            throw new IllegalStateException("Cannot read copper.json", e);
        }
        blocks = new Block[f.families.size()][8];
        metas = new int[f.families.size()][8];
        for (int fam = 0; fam < f.families.size(); fam++) {
            for (int stage = 0; stage < 8; stage++) {
                String ref = f.families.get(fam)
                    .get(stage);
                int at = ref.lastIndexOf(':');
                Block b = (Block) Block.blockRegistry.getObject(ref.substring(0, at));
                int meta = Integer.parseInt(ref.substring(at + 1));
                blocks[fam][stage] = b;
                metas[fam][stage] = meta;
                put(b, meta, fam, stage);
                if (b instanceof BlockModSlab) {
                    put(((BlockModSlab) b).other, meta, fam, stage);
                }
            }
        }
    }

    private static void put(Block b, int meta, int fam, int stage) {
        int[][] byVariant = BY_BLOCK.computeIfAbsent(b, k -> new int[16][]);
        // A reference's meta is the variant's index
        byVariant[b instanceof ModBlocks.HasVariants ? meta : 0] = new int[] { fam, stage };
        if (stage < 3) {
            b.setTickRandomly(true);
        }
    }

    private static int variant(Block b, int meta) {
        return b instanceof ModBlocks.HasVariants ? ((ModBlocks.HasVariants) b).variants()
            .index(meta) : 0;
    }

    /** {family, stage} of a block of the world, or null when it is not aging copper. */
    public static int[] of(Block b, int meta) {
        int[][] v = BY_BLOCK.get(b);
        return v == null ? null : v[variant(b, meta)];
    }

    /** The block of a family's stage (0 to 3 unwaxed, 4 to 7 the waxed ones). */
    public static Block block(int family, int stage) {
        return blocks[family][stage];
    }

    /** The meta of a family's stage (the variant's: its block's own state, such as facing, is left out). */
    public static int variantMeta(int family, int stage) {
        Block b = blocks[family][stage];
        int m = metas[family][stage];
        return b instanceof ModBlocks.HasVariants ? ((ModBlocks.HasVariants) b).variants()
            .withVariant(m, 0) : m;
    }

    /** Dispenser with honeycomb waxes the copper in front of it, else drops the honeycomb. */
    public static void registerDispenser() {
        net.minecraft.block.BlockDispenser.dispenseBehaviorRegistry.putObject(
            ModItems.stack("honeycomb", 1)
                .getItem(),
            new net.minecraft.dispenser.BehaviorDefaultDispenseItem() {

                @Override
                protected ItemStack dispenseStack(net.minecraft.dispenser.IBlockSource source, ItemStack stack) {
                    World world = source.getWorld();
                    net.minecraft.util.EnumFacing f = net.minecraft.block.BlockDispenser
                        .func_149937_b(source.getBlockMetadata());
                    int x = source.getXInt() + f.getFrontOffsetX();
                    int y = source.getYInt() + f.getFrontOffsetY();
                    int z = source.getZInt() + f.getFrontOffsetZ();
                    int[] e = of(world.getBlock(x, y, z), world.getBlockMetadata(x, y, z));
                    if (e == null || e[1] >= 4) {
                        return super.dispenseStack(source, stack);
                    }
                    set(world, x, y, z, e[1] + 4);
                    world.playAuxSFX(com.futureold.client.EffectParticles.WAX_ON, x, y, z, 0);
                    world.playSoundEffect(x + 0.5D, y + 0.5D, z + 0.5D, FutureOld.MOD_ID + ":item.honeycomb.wax_on", 1.0F, 1.0F);
                    stack.splitStack(1);
                    return stack;
                }
            });
    }

    /** Turns the copper at (x, y, z) into another stage of its family, keeping its state (facing, half...). */
    static void set(World world, int x, int y, int z, int stage) {
        Block b = world.getBlock(x, y, z);
        int meta = world.getBlockMetadata(x, y, z);
        int[] e = of(b, meta);
        if (e == null) {
            return;
        }
        Block to = blocks[e[0]][stage];
        int toMeta = metas[e[0]][stage];
        if (b instanceof BlockModSlab && ((BlockModSlab) b).isDouble()) {
            to = ((BlockModSlab) to).other;
        }
        int newMeta;
        if (b instanceof ModBlocks.HasVariants) {
            Variants from = ((ModBlocks.HasVariants) b).variants();
            newMeta = ((ModBlocks.HasVariants) to).variants()
                .withVariant(toMeta, from.state(meta));
        } else {
            newMeta = meta;
        }
        if (b instanceof BlockDoor) {
            // Both halves: the other first, quietly, so that neither sees a foreign door next to it
            int oy = (meta & 8) != 0 ? y - 1 : y + 1;
            if (world.getBlock(x, oy, z) == b) {
                world.setBlock(x, oy, z, to, world.getBlockMetadata(x, oy, z), 2);
            }
        }
        // A container keeps what it holds (setBlock makes a new tile); a double copper chest ages as one
        net.minecraft.tileentity.TileEntity te = world.getTileEntity(x, y, z);
        net.minecraft.nbt.NBTTagCompound saved = null;
        if (te != null) {
            saved = new net.minecraft.nbt.NBTTagCompound();
            te.writeToNBT(saved);
            if (te instanceof net.minecraft.inventory.IInventory) {
                // Not dropped by breakBlock as the old block goes
                net.minecraft.inventory.IInventory inv = (net.minecraft.inventory.IInventory) te;
                if (te instanceof LootContainers.Holder h) {
                    // its loot not rolled yet goes with the saved tag (clearing the slots would roll it here)
                    h.futureold$setLootTable(null);
                }
                for (int i = 0; i < inv.getSizeInventory(); i++) {
                    inv.setInventorySlotContents(i, null);
                }
            }
        }
        BlockCopperChest.Tile other = b instanceof BlockCopperChest ? BlockCopperChest.other(world, x, y, z) : null;
        if (other != null) {
            // Unpaired for a moment, so that breakBlock leaves it be
            other.type = BlockCopperChest.SINGLE;
        }
        world.setBlock(x, y, z, to, newMeta, 3);
        if (saved != null) {
            net.minecraft.tileentity.TileEntity now = world.getTileEntity(x, y, z);
            if (now != null) {
                now.readFromNBT(saved);
                now.markDirty();
                world.markBlockForUpdate(x, y, z);
            }
        }
        if (other != null) {
            other.type = saved != null
                ? (saved.getByte("Type") == BlockCopperChest.LEFT ? BlockCopperChest.RIGHT : BlockCopperChest.LEFT)
                : BlockCopperChest.SINGLE;
            int[] oe = of(world.getBlock(other.xCoord, other.yCoord, other.zCoord), other.getBlockMetadata());
            if (oe != null && oe[1] != stage) {
                set(world, other.xCoord, other.yCoord, other.zCoord, stage);
            }
        }
    }

    /** A random tick of an aging block (any stage; only the unwaxed ones below oxidized change). */
    static void randomTick(World world, int x, int y, int z, Random random) {
        Block b = world.getBlock(x, y, z);
        int meta = world.getBlockMetadata(x, y, z);
        int[] e = of(b, meta);
        if (e == null || e[1] >= 3 || b instanceof BlockDoor && (meta & 8) != 0 || random.nextFloat() >= TRY_CHANCE) {
            return;
        }
        int age = e[1];
        int same = 0;
        int older = 0;
        for (int dx = -4; dx <= 4; dx++) {
            for (int dy = -4 + Math.abs(dx); dy <= 4 - Math.abs(dx); dy++) {
                int rest = 4 - Math.abs(dx) - Math.abs(dy);
                for (int dz = -rest; dz <= rest; dz++) {
                    if (dx == 0 && dy == 0 && dz == 0) {
                        continue;
                    }
                    int[] o = of(
                        world.getBlock(x + dx, y + dy, z + dz),
                        world.getBlockMetadata(x + dx, y + dy, z + dz));
                    if (o == null || o[1] >= 4) {
                        continue;
                    }
                    if (o[1] < age) {
                        return;
                    }
                    if (o[1] > age) {
                        older++;
                    } else {
                        same++;
                    }
                }
            }
        }
        float ratio = (float) (older + 1) / (older + same + 1);
        float chance = ratio * ratio * (age == 0 ? 0.75F : 1.0F);
        if (random.nextFloat() < chance) {
            set(world, x, y, z, age + 1);
        }
    }

    // ------------------------------------------------------------------ honeycomb, axe, lightning

    private static final Set<EntityLightningBolt> STRUCK = Collections.newSetFromMap(new WeakHashMap<>());

    /** Honeycomb waxes; an axe takes the wax off, or else scrapes a stage. */
    @SubscribeEvent
    public void onInteract(PlayerInteractEvent event) {
        if (event.action != PlayerInteractEvent.Action.RIGHT_CLICK_BLOCK) {
            return;
        }
        EntityPlayer player = event.entityPlayer;
        ItemStack held = player.getCurrentEquippedItem();
        World world = event.world;
        Block block = world.getBlock(event.x, event.y, event.z);
        int[] e = of(block, world.getBlockMetadata(event.x, event.y, event.z));
        if (held == null || e == null) {
            return;
        }
        // Doors, trapdoors and chests open by hand, so the item works on them only while sneaking
        if (!player.isSneaking() && (block instanceof BlockDoor || block instanceof net.minecraft.block.BlockTrapDoor
            || block instanceof BlockCopperChest)) {
            return;
        }
        int stage;
        String sound;
        if (ModItems.is(held, "honeycomb") && e[1] < 4) {
            stage = e[1] + 4;
            sound = "item.honeycomb.wax_on";
        } else if (held.getItem() instanceof ItemAxe || held.getItem()
            .getToolClasses(held)
            .contains("axe")) {
                ItemStack offhand = com.grihail.modernposes.api.ModernHands.getOffhand(player);
                if (offhand != null && offhand.getItem() instanceof com.futureold.item.ItemShield
                    && !player.isSneaking()) {
                    // BlockTransformer.playerHasBlockingItemUseIntent: the axe leaves it be, the shield is raised
                    return;
                }
                if (e[1] >= 4) {
                    stage = e[1] - 4;
                    sound = "item.axe.wax_off";
                } else if (e[1] > 0) {
                    stage = e[1] - 1;
                    sound = "item.axe.scrape";
                } else {
                    return;
                }
            } else {
                return;
            }
        event.setCanceled(true);
        player.swingItem();
        if (world.isRemote) {
            FutureOld.proxy.sendClick(event);
            return;
        }
        // item_used_on_block trigger: before the change with the old block, then after with the new one
        ItemStack used = held.copy();
        com.futureold.advancement.Triggers
            .itemOnBlock(player, "item_used_on_block", world, event.x, event.y, event.z, used);
        // 26.3's level events: 3003 on both halves of a double chest, 3004 and 3005 on the block clicked
        int particles = sound.endsWith("wax_on") ? com.futureold.client.EffectParticles.WAX_ON
            : sound.endsWith("wax_off") ? com.futureold.client.EffectParticles.WAX_OFF : com.futureold.client.EffectParticles.SCRAPE;
        BlockCopperChest.Tile otherHalf = particles == com.futureold.client.EffectParticles.WAX_ON && block instanceof BlockCopperChest
            ? BlockCopperChest.other(world, event.x, event.y, event.z)
            : null;
        set(world, event.x, event.y, event.z, stage);
        world.playAuxSFX(particles, event.x, event.y, event.z, 0);
        if (otherHalf != null) {
            world.playAuxSFX(particles, otherHalf.xCoord, otherHalf.yCoord, otherHalf.zCoord, 0);
        }
        com.futureold.advancement.Triggers
            .itemOnBlock(player, "item_used_on_block", world, event.x, event.y, event.z, used);
        world.playSoundEffect(
            event.x + 0.5D,
            event.y + 0.5D,
            event.z + 0.5D,
            FutureOld.MOD_ID + ":" + sound,
            1.0F,
            1.0F);
        if (!player.capabilities.isCreativeMode) {
            if (stage > e[1]) {
                held.stackSize--;
            } else {
                held.damageItem(1, player);
            }
            if (held.stackSize <= 0) {
                player.inventory.setInventorySlotContents(player.inventory.currentItem, null);
            }
        }
    }

    /** 26.3's LightningBolt.clearCopperOnLightningStrike, for the bolts of this tick. */
    @SubscribeEvent
    public void onWorldTick(TickEvent.WorldTickEvent event) {
        if (event.phase != TickEvent.Phase.END || event.world.isRemote) {
            return;
        }
        World world = event.world;
        for (Object o : world.weatherEffects) {
            if (o instanceof EntityLightningBolt && STRUCK.add((EntityLightningBolt) o)) {
                EntityLightningBolt bolt = (EntityLightningBolt) o;
                strike(
                    world,
                    MathHelper.floor_double(bolt.posX),
                    MathHelper.floor_double(bolt.posY - 1.0E-6D),
                    MathHelper.floor_double(bolt.posZ));
            }
        }
    }

    private static void strike(World world, int x, int y, int z) {
        long start = System.nanoTime();
        try {
            strikeAt(world, x, y, z);
        } finally {
            long ms = (System.nanoTime() - start) / 1000000L;
            if (ms > 50) {
                FutureOld.LOGGER.warn("Lightning at {} {} {} took {} ms", x, y, z, ms);
            }
        }
    }

    private static void strikeAt(World world, int x, int y, int z) {
        clean(world, x, y, z);
        // A rod is powered once its copper is cleaned (which makes it another block, whose tick it must be)
        Block struck = world.getBlock(x, y, z);
        if (struck instanceof BlockLightningRod) {
            ((BlockLightningRod) struck).struck(world, x, y, z);
        }
    }

    private static void clean(World world, int x, int y, int z) {
        int[] e = of(world.getBlock(x, y, z), world.getBlockMetadata(x, y, z));
        if (e == null || e[1] >= 4) {
            return;
        }
        set(world, x, y, z, 0);
        Random r = world.rand;
        int walks = r.nextInt(3) + 3;
        for (int i = 0; i < walks; i++) {
            int steps = r.nextInt(8) + 1;
            int[] at = { x, y, z };
            for (int s = 0; s < steps && step(world, at, r); s++) {}
        }
    }

    /** One step of a cleaning walk: some copper next to {@code at} gets a stage younger, and the walk goes there. */
    private static boolean step(World world, int[] at, Random r) {
        for (int i = 0; i < 10; i++) {
            int x = at[0] + r.nextInt(3) - 1;
            int y = at[1] + r.nextInt(3) - 1;
            int z = at[2] + r.nextInt(3) - 1;
            int[] e = of(world.getBlock(x, y, z), world.getBlockMetadata(x, y, z));
            if (e != null && e[1] < 4) {
                if (e[1] > 0) {
                    set(world, x, y, z, e[1] - 1);
                }
                at[0] = x;
                at[1] = y;
                at[2] = z;
                return true;
            }
        }
        return false;
    }

}
