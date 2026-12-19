package com.futureold.command;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;

import net.minecraft.command.CommandBase;
import net.minecraft.command.CommandException;
import net.minecraft.command.ICommandSender;
import net.minecraft.command.WrongUsageException;
import net.minecraft.entity.Entity;
import net.minecraft.util.ChunkCoordinates;
import net.minecraft.util.MathHelper;
import net.minecraft.world.World;

import com.futureold.compat.Height;
import com.futureold.worldgen.platform.Place26;

/**
 * 26.3's /place (PlaceCommand), level 2: a feature, a jigsaw, a structure or a template put into the world by 26.3's
 * generation (worldgen/platform/Place26), its arguments, checks and messages 26.3's.
 * <ul>
 * <li>feature &lt;feature&gt; [pos]: the chunks around loaded;
 * <li>jigsaw &lt;pool&gt; &lt;target&gt; &lt;max_depth 1–20&gt; [pos]: the pool's start piece at its jigsaw named target,
 * its pieces to the depth, 128 blocks out at most;
 * <li>structure &lt;structure&gt; [pos]: the structure in the place's chunk whatever its biome, the chunks of its box
 * loaded;
 * <li>template &lt;template&gt; [pos [rotation [mirror [integrity [seed [strict]]]]]].
 * </ul>
 * feature, jigsaw and structure only in a world "Default (26.3)" (its generator), template in any. Ids by 26.3's names,
 * only what the mod carries (an inline feature of 26.3, a JSON or SNBT argument, is not taken). A position typed is
 * 1.7.10's coordinates (~ relative, no ^); it must be loaded and in the world.
 */
public final class PlaceCommand extends CommandBase {

    private static final List<String> KINDS = List.of("feature", "jigsaw", "structure", "template");
    private static final String USAGE = "/place feature <feature> [pos] | jigsaw <pool> <target> <max_depth> [pos]"
        + " | structure <structure> [pos] | template <template> [pos] [rotation] [mirror] [integrity] [seed] [strict]";

    @Override
    public String getCommandName() {
        return "place";
    }

    @Override
    public int getRequiredPermissionLevel() {
        return 2;
    }

    @Override
    public String getCommandUsage(ICommandSender sender) {
        return USAGE;
    }

    @Override
    public void processCommand(ICommandSender sender, String[] args) {
        if (args.length < 2) {
            throw new WrongUsageException(getCommandUsage(sender));
        }
        World world = sender.getEntityWorld();
        switch (args[0]) {
            case "feature": {
                int[] pos = position(sender, world, args, 2, 2);
                Place26.feature(world, args[1], pos[0], pos[1], pos[2]);
                func_152373_a(sender, this, "commands.place.feature.success", id(args[1]), pos[0], pos[1], pos[2]);
                break;
            }
            case "jigsaw": {
                if (args.length < 4) {
                    throw new WrongUsageException(getCommandUsage(sender));
                }
                int maxDepth = integer(args[3], 1, 20);
                int[] pos = position(sender, world, args, 4, 4);
                Place26.jigsaw(world, args[1], args[2], maxDepth, pos[0], pos[1], pos[2]);
                func_152373_a(sender, this, "commands.place.jigsaw.success", pos[0], pos[1], pos[2]);
                break;
            }
            case "structure": {
                int[] pos = position(sender, world, args, 2, 2);
                Place26.structure(world, args[1], pos[0], pos[1], pos[2]);
                func_152373_a(sender, this, "commands.place.structure.success", id(args[1]), pos[0], pos[1], pos[2]);
                break;
            }
            case "template": {
                if (args.length > 10 || args.length == 10 && !args[9].equals("strict")) {
                    throw new WrongUsageException(getCommandUsage(sender));
                }
                int[] pos = position(sender, world, args, 2, 10);
                String rotation = args.length > 5 ? args[5] : "none";
                String mirror = args.length > 6 ? args[6] : "none";
                float integrity = args.length > 7 ? floating(args[7], 0.0F, 1.0F) : 1.0F;
                int seed = args.length > 8 ? integer(args[8], Integer.MIN_VALUE, Integer.MAX_VALUE) : 0;
                Place26.template(world, args[1], pos[0], pos[1], pos[2], rotation, mirror, integrity, seed, args.length == 10);
                func_152373_a(sender, this, "commands.place.template.success", id(args[1]), pos[0], pos[1], pos[2]);
                break;
            }
            default:
                throw new WrongUsageException(getCommandUsage(sender));
        }
    }

    /** The id as 26.3 shows it (with its namespace). */
    private static String id(String typed) {
        return typed.indexOf(':') < 0 ? "minecraft:" + typed : typed;
    }

    /**
     * The position: the sender's block if the arguments end at {@code at} (BlockPos.containing(source.getPosition())),
     * else x y z there (BlockPosArgument.getLoadedBlockPos: loaded and in the world); more arguments than {@code max}, or
     * a part of a position, are a wrong usage. Its y is 26.3's (Coords: a world kept above it, Height.shift).
     */
    private static int[] position(ICommandSender sender, World world, String[] args, int at, int max) {
        double[] base = base(sender);
        if (args.length == at) {
            return new int[] { MathHelper.floor_double(base[0]), Height.to26(world, MathHelper.floor_double(base[1])),
                MathHelper.floor_double(base[2]) };
        }
        if (args.length < at + 3 || args.length > Math.max(max, at + 3)) {
            throw new WrongUsageException(USAGE);
        }
        int x = MathHelper.floor_double(func_110666_a(sender, base[0], args[at]));
        int y = MathHelper.floor_double(Coords.y(world, func_110666_a(sender, base[1], args[at + 1]), args[at + 1]));
        int z = MathHelper.floor_double(func_110666_a(sender, base[2], args[at + 2]));
        if (!world.getChunkProvider().chunkExists(x >> 4, z >> 4)) {
            throw new CommandException("argument.pos.unloaded");
        }
        if (Height.isOutside(world, y) || x < -30000000 || z < -30000000 || x >= 30000000 || z >= 30000000) {
            throw new CommandException("argument.pos.outofworld");
        }
        // 26.3's y: /place's level (LiveLevel26) and its messages
        return new int[] { x, Height.to26(world, y), z };
    }

    /** The source's position (an entity's, else the middle of the sender's block). */
    private static double[] base(ICommandSender sender) {
        if (sender instanceof Entity) {
            Entity e = (Entity) sender;
            return new double[] { e.posX, e.posY, e.posZ };
        }
        ChunkCoordinates c = sender.getPlayerCoordinates();
        return new double[] { c.posX + 0.5, c.posY + 0.5, c.posZ + 0.5 };
    }

    /** IntegerArgumentType.integer(min, max). */
    private static int integer(String s, int min, int max) {
        int v;
        try {
            v = Integer.parseInt(s);
        } catch (NumberFormatException e) {
            throw new CommandException("parsing.int.invalid", s);
        }
        if (v < min) {
            throw new CommandException("argument.integer.low", min, v);
        }
        if (v > max) {
            throw new CommandException("argument.integer.big", max, v);
        }
        return v;
    }

    /** FloatArgumentType.floatArg(min, max). */
    private static float floating(String s, float min, float max) {
        float v;
        try {
            v = Float.parseFloat(s);
        } catch (NumberFormatException e) {
            throw new CommandException("parsing.float.invalid", s);
        }
        if (v < min) {
            throw new CommandException("argument.float.low", min, v);
        }
        if (v > max) {
            throw new CommandException("argument.float.big", max, v);
        }
        return v;
    }

    // ---- completion ----

    @Override
    public List<String> addTabCompletionOptions(ICommandSender sender, String[] args) {
        if (args.length == 1) {
            return getListOfStringsMatchingLastWord(args, KINDS.toArray(new String[0]));
        }
        String kind = args[0];
        int n = args.length - 1;
        String typed = args[n];
        if (n == 1) {
            switch (kind) {
                case "feature":
                    return ids(typed, Place26.features());
                case "jigsaw":
                    return ids(typed, Place26.pools());
                case "structure":
                    return ids(typed, Place26.structures());
                case "template":
                    return ids(typed, Place26.templates());
                default:
                    return null;
            }
        }
        int at = kind.equals("jigsaw") ? 4 : 2;
        if (!KINDS.contains(kind) || kind.equals("jigsaw") && n < 4) {
            return null;
        }
        if (n >= at && n < at + 3) {
            return typed.isEmpty() || "~".startsWith(typed) ? Collections.singletonList("~") : null;
        }
        if (!kind.equals("template")) {
            return null;
        }
        switch (n) {
            case 5:
                return getListOfStringsMatchingLastWord(args, Place26.rotations().toArray(new String[0]));
            case 6:
                return getListOfStringsMatchingLastWord(args, Place26.mirrors().toArray(new String[0]));
            case 9:
                return getListOfStringsMatchingLastWord(args, "strict");
            default:
                return null;
        }
    }

    /** The ids the typed text begins (with the namespace or without), with their namespace. */
    private static List<String> ids(String typed, List<String> ids) {
        List<String> out = new ArrayList<>();
        for (String id : ids) {
            if (id.startsWith(typed) || id.substring(id.indexOf(':') + 1).startsWith(typed)) {
                out.add(id);
            }
        }
        return out;
    }
}
