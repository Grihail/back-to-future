package com.futureold.command;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.IdentityHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

import net.minecraft.block.Block;
import net.minecraft.command.CommandBase;
import net.minecraft.command.CommandException;
import net.minecraft.command.ICommandSender;
import net.minecraft.command.WrongUsageException;
import net.minecraft.entity.Entity;
import net.minecraft.event.ClickEvent;
import net.minecraft.event.HoverEvent;
import net.minecraft.init.Blocks;
import net.minecraft.util.ChatComponentText;
import net.minecraft.util.ChatComponentTranslation;
import net.minecraft.util.ChunkCoordinates;
import net.minecraft.util.EnumChatFormatting;
import net.minecraft.util.IChatComponent;
import net.minecraft.util.MathHelper;
import net.minecraft.world.World;
import net.minecraft.world.biome.BiomeGenBase;
import net.minecraft.world.biome.WorldChunkManager;
import net.minecraft.world.chunk.Chunk;
import net.minecraft.world.chunk.storage.ExtendedBlockStorage;

import com.futureold.FutureOld;
import com.futureold.advancement.Biomes26;
import com.futureold.block.ModBlocks;
import com.futureold.compat.Height;
import com.futureold.entity.Pois;

/**
 * 26.3's /locate: the nearest structure, biome or point of interest of a type or tag (#), its coordinates (a click puts
 * /tp to them in the chat) and distance; the messages are 26.3's.
 * <ul>
 * <li>structure: where the world's generators would start one, 100 placement cells out at most
 * ({@link StructureLocators}: 1.7.10's villages, mineshafts, temples, strongholds, fortresses, and another mod's).
 * The world type "Default (26.3)" has no structures yet: not found.
 * <li>biome: 6400 blocks out, sampled every 32 (and 64 high): in "Default (26.3)" 26.3's biome source
 * (worldgen/platform/Locate26), elsewhere 1.7.10's biomes (their biome layer, as 26.3 its noise biomes) by 26.3's
 * names (advancement/Biomes26), another mod's by its own name.
 * <li>poi: 256 blocks out, in the loaded chunks: the villagers' places (entity/Pois: job sites, beds, bells) and the
 * blocks of the others (beehive, bee nest, nether portal, lodestone, lightning rods). test_instance is not in the mod.
 * </ul>
 */
public final class LocateCommand extends CommandBase {

    /** 26.3's MAX_BIOME_SEARCH_RADIUS, BIOME_SAMPLE_RESOLUTION_HORIZONTAL and _VERTICAL, POI_SEARCH_RADIUS. */
    private static final int BIOME_RADIUS = 6400, BIOME_STEP = 32, BIOME_STEP_Y = 64, POI_RADIUS = 256;
    /** 26.3's PoiTypes. */
    private static final List<String> POI_TYPES = Arrays.asList("armorer", "butcher", "cartographer", "cleric",
        "farmer", "fisherman", "fletcher", "leatherworker", "librarian", "mason", "shepherd", "toolsmith", "weaponsmith",
        "home", "meeting", "beehive", "bee_nest", "nether_portal", "lodestone", "test_instance", "lightning_rod");
    private static final List<String> LIGHTNING_RODS = Arrays.asList("lightning_rod", "exposed_lightning_rod",
        "weathered_lightning_rod", "oxidized_lightning_rod", "waxed_lightning_rod", "waxed_exposed_lightning_rod",
        "waxed_weathered_lightning_rod", "waxed_oxidized_lightning_rod");

    @Override
    public String getCommandName() {
        return "locate";
    }

    @Override
    public int getRequiredPermissionLevel() {
        return 2;
    }

    @Override
    public String getCommandUsage(ICommandSender sender) {
        return "/locate (structure|biome|poi) <id or #tag>";
    }

    @Override
    public void processCommand(ICommandSender sender, String[] args) {
        if (args.length != 2) {
            throw new WrongUsageException(getCommandUsage(sender));
        }
        Arg arg = Arg.parse(args[1]);
        switch (args[0]) {
            case "structure":
                locateStructure(sender, arg);
                break;
            case "biome":
                locateBiome(sender, arg);
                break;
            case "poi":
                locatePoi(sender, arg);
                break;
            default:
                throw new WrongUsageException(getCommandUsage(sender));
        }
    }

    // ---- structure ----

    private static void locateStructure(ICommandSender sender, Arg arg) {
        LocateData data = LocateData.get();
        // ResourceOrTagKeyArgument: any id parses; one not in the registry is invalid
        List<String> ids = arg.tag ? data.structure_tags.get(arg.name)
            : data.structures.containsKey(arg.name) ? Collections.singletonList(arg.name) : null;
        if (ids == null || arg.foreign) {
            throw new CommandException("commands.locate.structure.invalid", arg.printable());
        }
        World world = sender.getEntityWorld();
        int[] pos = position(sender);
        long t0 = System.nanoTime();
        StructureLocators.Found found = ids.isEmpty() ? null
            : StructureLocators.nearest(world, new LinkedHashSet<>(ids), pos[0], pos[2]);
        long ms = (System.nanoTime() - t0) / 1000000;
        if (found == null) {
            throw new CommandException("commands.locate.structure.not_found", arg.printable());
        }
        show(sender, arg, found.id, pos, found.x, 0, found.z, "commands.locate.structure.success", false, ms);
    }

    // ---- biome ----

    private static void locateBiome(ICommandSender sender, Arg arg) {
        World world = sender.getEntityWorld();
        boolean is26 = com.futureold.worldgen.platform.Locate26.is26(world);
        Set<String> names = members(arg, "minecraft:worldgen/biome", LocateData.get().biome_tags, biomeIds(world, is26));
        int[] pos = position(sender);
        long t0 = System.nanoTime();
        Object[] found = is26
            ? com.futureold.worldgen.platform.Locate26.findClosestBiome3d(world, names, pos[0], pos[1], pos[2],
                BIOME_RADIUS, BIOME_STEP, BIOME_STEP_Y)
            : findClosestBiome(world, names, pos);
        long ms = (System.nanoTime() - t0) / 1000000;
        if (found == null) {
            throw new CommandException("commands.locate.biome.not_found", arg.printable());
        }
        show(sender, arg, strip((String) found[3]), pos, (Integer) found[0], (Integer) found[1], (Integer) found[2],
            "commands.locate.biome.success", true, ms);
    }

    /** The biomes of the world by 26.3's names: 26.3's, and in a 1.7.10 world those of the biomes registered. */
    private static Set<String> biomeIds(World world, boolean is26) {
        Set<String> out = new LinkedHashSet<>(LocateData.get().biomes);
        if (!is26) {
            for (BiomeGenBase b : BiomeGenBase.getBiomeGenArray()) {
                String n = Biomes26.name(b);
                if (n != null && !n.isEmpty()) {
                    out.add(n);
                }
            }
        }
        return out;
    }

    /**
     * BiomeSource.findClosestBiome3d over 1.7.10's biomes: columns in a spiral every 32 blocks, 6400 out; a biome of
     * 1.7.10 is the column's, so the first height sampled (the place's, in the world) is the answer's. The biome of a
     * column is its biome layer's (WorldChunkManager.getBiomesForGeneration: a biome every 4 blocks, as 26.3's noise
     * biomes), the world's chunks not loaded.
     */
    private static Object[] findClosestBiome(World world, Set<String> names, int[] pos) {
        Map<BiomeGenBase, String> candidates = new IdentityHashMap<>();
        for (BiomeGenBase b : BiomeGenBase.getBiomeGenArray()) {
            String n = b == null ? null : Biomes26.name(b);
            if (n != null && names.contains(n)) {
                candidates.put(b, n);
            }
        }
        if (candidates.isEmpty()) {
            return null;
        }
        WorldChunkManager manager = world.getWorldChunkManager();
        int y = Math.max(Height.minY(world) + 1, Math.min(Height.maxY(world), pos[1]));
        int radius = Math.floorDiv(BIOME_RADIUS, BIOME_STEP);
        BiomeGenBase[] cache = null;
        for (int r = 0; r <= radius; r++) {
            for (int[] c : StructureLocators.ringCells(0, 0, r)) {
                int x = pos[0] + c[0] * BIOME_STEP, z = pos[2] + c[1] * BIOME_STEP;
                BiomeGenBase b;
                try {
                    cache = manager.getBiomesForGeneration(cache, x >> 2, z >> 2, 1, 1);
                    b = cache == null ? null : cache[0];
                } catch (RuntimeException e) {
                    b = null;
                }
                if (b == null) {
                    b = manager.getBiomeGenAt(x, z);
                }
                String n = candidates.get(b);
                if (n != null) {
                    return new Object[] { x, y, z, "minecraft:" + n };
                }
            }
        }
        return null;
    }

    // ---- poi ----

    private static void locatePoi(ICommandSender sender, Arg arg) {
        Set<String> types = members(arg, "minecraft:point_of_interest_type", LocateData.get().poi_tags,
            new LinkedHashSet<>(POI_TYPES));
        World world = sender.getEntityWorld();
        int[] pos = position(sender);
        long t0 = System.nanoTime();
        int[] best = null;
        String bestType = null;
        double bestDist = (double) POI_RADIUS * POI_RADIUS;
        // the villagers' places, as PoiManager keeps them
        for (String t : types) {
            int type = Pois.typeOf(t);
            if (type < 0 || !(Pois.isJobSite(type) || type == Pois.HOME || type == Pois.MEETING)) {
                continue;
            }
            Pois.Poi p = Pois.findClosest(world, pos[0], pos[1], pos[2], POI_RADIUS, k -> k == type, Pois.Occupancy.ANY);
            if (p != null && p.distSqr(pos[0], pos[1], pos[2]) <= bestDist) {
                bestDist = p.distSqr(pos[0], pos[1], pos[2]);
                best = p.pos();
                bestType = t;
            }
        }
        // the others by their blocks
        Map<Block, String> blocks = poiBlocks(types);
        if (!blocks.isEmpty()) {
            Object[] found = nearestBlock(world, blocks, pos, bestDist);
            if (found != null) {
                best = (int[]) found[0];
                bestType = (String) found[1];
            }
        }
        long ms = (System.nanoTime() - t0) / 1000000;
        if (best == null) {
            throw new CommandException("commands.locate.poi.not_found", arg.printable());
        }
        show(sender, arg, bestType, pos, best[0], best[1], best[2], "commands.locate.poi.success", false, ms);
    }

    /** The blocks of the types that are not the villagers' (PoiTypes.bootstrap). */
    private static Map<Block, String> poiBlocks(Set<String> types) {
        Map<Block, String> out = new IdentityHashMap<>();
        for (String t : types) {
            List<String> ids = t.equals("lightning_rod") ? LIGHTNING_RODS
                : t.equals("beehive") || t.equals("bee_nest") || t.equals("lodestone") ? Collections.singletonList(t)
                : Collections.<String>emptyList();
            for (String id : ids) {
                Block b = ModBlocks.get(id);
                if (b != null) {
                    out.put(b, t);
                }
            }
            if (t.equals("nether_portal")) {
                out.put(Blocks.portal, t);
            }
        }
        return out;
    }

    /** The nearest of the blocks within the distance (squared) in the loaded chunks: {{x, y, z}, its type}, or null. */
    private static Object[] nearestBlock(World world, Map<Block, String> blocks, int[] pos, double within) {
        int r = Math.floorDiv(POI_RADIUS, 16) + 1;
        int[] best = null;
        String type = null;
        double bestDist = within;
        for (int cx = (pos[0] >> 4) - r; cx <= (pos[0] >> 4) + r; cx++) {
            for (int cz = (pos[2] >> 4) - r; cz <= (pos[2] >> 4) + r; cz++) {
                if (!world.getChunkProvider().chunkExists(cx, cz)) {
                    continue;
                }
                Chunk chunk = world.getChunkFromChunkCoords(cx, cz);
                for (ExtendedBlockStorage s : chunk.getBlockStorageArray()) {
                    if (s == null || s.isEmpty()) {
                        continue;
                    }
                    int y0 = s.getYLocation();
                    for (int i = 0; i < 4096; i++) {
                        int x = i & 15, y = i >> 8, z = i >> 4 & 15;
                        String t = blocks.get(s.getBlockByExtId(x, y, z));
                        if (t == null) {
                            continue;
                        }
                        int bx = (cx << 4) + x, by = y0 + y, bz = (cz << 4) + z;
                        double dx = bx - pos[0], dy = by - pos[1], dz = bz - pos[2];
                        double d = dx * dx + dy * dy + dz * dz;
                        if (d <= bestDist) {
                            bestDist = d;
                            best = new int[] { bx, by, bz };
                            type = t;
                        }
                    }
                }
            }
        }
        return best == null ? null : new Object[] { best, type };
    }

    // ---- the argument and the answer ----

    /** ResourceOrTagArgument: the element's or tag's members, or the error 26.3 parses it with. */
    private static Set<String> members(Arg arg, String registry, Map<String, List<String>> tags, Set<String> elements) {
        if (arg.tag) {
            List<String> m = arg.foreign ? null : tags.get(arg.name);
            if (m == null) {
                throw new CommandException("argument.resource_tag.not_found", arg.id(), registry);
            }
            return new LinkedHashSet<>(m);
        }
        if (arg.foreign || !elements.contains(arg.name)) {
            throw new CommandException("argument.resource.not_found", arg.id(), registry);
        }
        return Collections.singleton(arg.name);
    }

    /** LocateCommand.showLocateResult. */
    private static void show(ICommandSender sender, Arg arg, String foundId, int[] from, int x, int y, int z,
        String key, boolean includeY, long ms) {
        String name = arg.tag ? arg.printable() + " (minecraft:" + foundId + ")" : arg.printable();
        double dx = x - from[0], dz = z - from[2], dy = includeY ? y - from[1] : 0;
        int distance = MathHelper.floor_double(Math.sqrt(dx * dx + dy * dy + dz * dz));
        // the player's y, 26.3's (Height.shift: a world kept above it)
        String shownY = includeY ? String.valueOf(Height.to26(sender.getEntityWorld(), y)) : "~";
        IChatComponent coordinates = new ChatComponentText("[")
            .appendSibling(new ChatComponentTranslation("chat.coordinates", x, shownY, z))
            .appendText("]");
        // 26.3 suggests /tp @s: 1.7.10's /tp takes the sender without it
        coordinates.getChatStyle()
            .setColor(EnumChatFormatting.GREEN)
            .setChatClickEvent(new ClickEvent(ClickEvent.Action.SUGGEST_COMMAND, "/tp " + x + " " + shownY + " " + z))
            .setChatHoverEvent(new HoverEvent(HoverEvent.Action.SHOW_TEXT, new ChatComponentTranslation("chat.coordinates.tooltip")));
        sender.addChatMessage(new ChatComponentTranslation(key, name, coordinates, distance));
        FutureOld.LOGGER.info("Locating element {} took {} ms", name, ms);
    }

    /** BlockPos.containing(source.getPosition()): the block of an entity's feet, or the sender's block. */
    private static int[] position(ICommandSender sender) {
        if (sender instanceof Entity) {
            Entity e = (Entity) sender;
            return new int[] { MathHelper.floor_double(e.posX), MathHelper.floor_double(e.posY),
                MathHelper.floor_double(e.posZ) };
        }
        ChunkCoordinates c = sender.getPlayerCoordinates();
        return new int[] { c.posX, c.posY, c.posZ };
    }

    private static String strip(String id) {
        int i = id.indexOf(':');
        return i < 0 ? id : id.substring(i + 1);
    }

    /** An id or #tag as typed: its path, and whether it is of another namespace (26.3's registries have none). */
    private static final class Arg {

        final boolean tag;
        final String namespace;
        final String name;
        final boolean foreign;

        private Arg(boolean tag, String namespace, String name) {
            this.tag = tag;
            this.namespace = namespace;
            this.name = name;
            this.foreign = !namespace.equals("minecraft");
        }

        static Arg parse(String s) {
            boolean tag = s.startsWith("#");
            String id = tag ? s.substring(1) : s;
            int i = id.indexOf(':');
            return new Arg(tag, i < 0 ? "minecraft" : id.substring(0, i), i < 0 ? id : id.substring(i + 1));
        }

        String id() {
            return namespace + ":" + name;
        }

        /** ResourceOrTagArgument.Result.asPrintable. */
        String printable() {
            return (tag ? "#" : "") + id();
        }
    }

    // ---- completion ----

    @Override
    public List<String> addTabCompletionOptions(ICommandSender sender, String[] args) {
        if (args.length == 1) {
            return getListOfStringsMatchingLastWord(args, "structure", "biome", "poi");
        }
        if (args.length != 2) {
            return null;
        }
        LocateData data = LocateData.get();
        Set<String> elements;
        Set<String> tags;
        switch (args[0]) {
            case "structure":
                elements = data.structures.keySet();
                tags = data.structure_tags.keySet();
                break;
            case "biome": {
                World world = sender.getEntityWorld();
                elements = biomeIds(world, com.futureold.worldgen.platform.Locate26.is26(world));
                tags = data.biome_tags.keySet();
                break;
            }
            case "poi":
                elements = new LinkedHashSet<>(POI_TYPES);
                tags = data.poi_tags.keySet();
                break;
            default:
                return null;
        }
        String typed = args[1];
        List<String> out = new ArrayList<>();
        for (String e : elements) {
            suggest(out, typed, "minecraft:" + e, e);
        }
        for (String t : tags) {
            suggest(out, typed, "#minecraft:" + t, "#" + t);
        }
        Collections.sort(out);
        return out;
    }

    /** The full id, if what is typed begins it, with the namespace or without. */
    private static void suggest(List<String> out, String typed, String full, String plain) {
        if (full.startsWith(typed) || plain.startsWith(typed)) {
            out.add(full);
        }
    }
}
