package com.futureold.item;

import java.io.InputStream;
import java.io.InputStreamReader;
import java.util.Collection;
import java.util.Collections;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

import net.minecraft.item.ItemMap;
import net.minecraft.item.ItemStack;
import net.minecraft.nbt.NBTTagCompound;
import net.minecraft.nbt.NBTTagList;
import net.minecraft.util.MathHelper;
import net.minecraft.world.WorldSavedData;
import net.minecraft.world.WorldServer;
import net.minecraft.world.biome.BiomeGenBase;
import net.minecraft.world.storage.MapData;

import com.futureold.FutureOld;
import com.futureold.advancement.Biomes26;
import com.futureold.command.LocateData;
import com.futureold.command.StructureLocators;
import com.google.gson.Gson;
import com.google.gson.reflect.TypeToken;

/** Explorer maps centered on the nearest structure, with water outlined and a target mark. */
public final class ExplorerMaps {

    /** The stack's marks (26.3's map_decorations component). */
    public static final String TAG = "Decorations";

    /** A decoration type of 26.3 (MapDecorationType): its sprite, whether a map in a frame shows it. */
    public static final class Decoration {

        public String asset;
        public boolean frame;
    }

    private static Map<String, Decoration> decorations;

    private ExplorerMaps() {}

    /** 26.3's decoration types by id (map_decorations.json of the generator). */
    public static Map<String, Decoration> decorations() {
        if (decorations == null) {
            try (InputStream in = ExplorerMaps.class.getResourceAsStream("/assets/futureold/map_decorations.json")) {
                decorations = new Gson().fromJson(
                    new InputStreamReader(in, "UTF-8"),
                    new TypeToken<Map<String, Decoration>>() {}.getType());
            } catch (Exception e) {
                FutureOld.LOGGER.error("map_decorations.json", e);
                decorations = Collections.emptyMap();
            }
        }
        return decorations;
    }

    /** Makes the map of the nearest destination structure; returns the stack unchanged if none is found. */
    public static ItemStack explore(WorldServer world, ItemStack stack, double x, double y, double z,
        Collection<String> destination, String decoration, int zoom, int searchRadius, boolean skipKnown) {
        if (stack == null || !(stack.getItem() instanceof ItemMap)) {
            return stack;
        }
        Set<String> wanted = new LinkedHashSet<>(destination);
        int bx = MathHelper.floor_double(x), by = MathHelper.floor_double(y), bz = MathHelper.floor_double(z);
        Claims claims = skipKnown ? Claims.of(world) : null;
        if (skipKnown) {
            claimStructureAt(world, wanted, bx, by, bz, claims);
        }
        StructureLocators.Found found = StructureLocators
            .nearest(world, wanted, bx, bz, searchRadius, skipKnown ? claims::has : null);
        if (found == null) {
            return stack;
        }
        if (skipKnown) {
            claims.add(found);
        }
        MapData data = applyNewSavedData(world, stack, found.x, found.z, zoom);
        renderBiomePreviewMap(world, data);
        addTargetDecoration(stack, data, found.x, found.z, "+", decoration);
        return stack;
    }

    /** Whether an explorer map was made (26.3's map_id filter). */
    public static boolean hasMap(ItemStack stack) {
        return stack != null && stack.getItem() instanceof ItemMap
            && stack.hasTagCompound()
            && stack.getTagCompound()
                .hasKey(TAG, 9);
    }

    /** claimStructureAt: the structure of the destination the place is in has a map (no map leads to it). */
    private static void claimStructureAt(WorldServer world, Set<String> wanted, int x, int y, int z, Claims claims) {
        for (String id : wanted) {
            if (com.futureold.advancement.Structures.at(world, x, y, z, Collections.singletonList(id))) {
                StructureLocators.Found f = StructureLocators.nearest(world, Collections.singleton(id), x, z, 1, null);
                if (f != null) {
                    claims.add(f);
                }
            }
        }
    }

    /** MapItem.applyNewSavedData (MapItemSavedData.createFresh): a new map about a place, its id the damage. */
    private static MapData applyNewSavedData(WorldServer world, ItemStack stack, int originX, int originZ, int zoom) {
        int id = world.getUniqueDataId("map");
        String name = "map_" + id;
        MapData data = new MapData(name);
        data.scale = (byte) MathHelper.clamp_int(zoom, 0, 4);
        int size = 128 * (1 << data.scale);
        data.xCenter = MathHelper.floor_double((originX + 64.0D) / size) * size + size / 2 - 64;
        data.zCenter = MathHelper.floor_double((originZ + 64.0D) / size) * size + size / 2 - 64;
        data.dimension = world.provider.dimensionId;
        data.markDirty();
        world.setItemData(name, data);
        stack.setItemDamage(id);
        return data;
    }

    // MapColor of 1.7.10 (the same ids as 26.3's): COLOR_ORANGE, COLOR_BROWN; Brightness: LOW, NORMAL, HIGH, LOWEST
    private static final int ORANGE = 15;
    private static final int BROWN = 26;
    private static final int LOW = 0;
    private static final int NORMAL = 1;
    private static final int HIGH = 2;
    private static final int LOWEST = 3;

    /** Outlines the water of biomes around the map's center in orange, shores brown. */
    private static void renderBiomePreviewMap(WorldServer world, MapData data) {
        if (world.provider.dimensionId != data.dimension) {
            return;
        }
        int scale = 1 << data.scale;
        boolean[] watery = new boolean[128 * 128];
        int startX = data.xCenter / scale - 64;
        int startZ = data.zCenter / scale - 64;
        Set<String> water = new HashSet<>(LocateData.get()
            .biomeTag("water_on_map_outlines"));
        Map<BiomeGenBase, Boolean> byBiome = new HashMap<>();
        for (int row = 0; row < 128; row++) {
            for (int column = 0; column < 128; column++) {
                BiomeGenBase b = com.futureold.worldgen.platform.Biomes3D.column(world, (startX + column) * scale,
                    (startZ + row) * scale);
                Boolean w = byBiome.get(b);
                if (w == null) {
                    w = water.contains(Biomes26.name(b));
                    byBiome.put(b, w);
                }
                watery[row * 128 + column] = w;
            }
        }
        for (int mx = 1; mx < 127; mx++) {
            for (int mz = 1; mz < 127; mz++) {
                int waterCount = 0;
                for (int dx = -1; dx < 2; dx++) {
                    for (int dz = -1; dz < 2; dz++) {
                        if ((dx != 0 || dz != 0) && watery[(mz + dz) * 128 + mx + dx]) {
                            waterCount++;
                        }
                    }
                }
                int brightness = LOWEST;
                int color = 0;
                if (watery[mz * 128 + mx]) {
                    color = ORANGE;
                    if (waterCount > 7 && mz % 2 == 0) {
                        switch ((mx + (int) (MathHelper.sin(mz + 0.0F) * 7.0F)) / 8 % 5) {
                            case 0:
                            case 4:
                                brightness = LOW;
                                break;
                            case 1:
                            case 3:
                                brightness = NORMAL;
                                break;
                            case 2:
                                brightness = HIGH;
                                break;
                            default:
                                break;
                        }
                    } else if (waterCount > 7) {
                        color = 0;
                    } else if (waterCount > 5) {
                        brightness = NORMAL;
                    } else if (waterCount > 1) {
                        brightness = LOW;
                    }
                } else if (waterCount > 0) {
                    color = BROWN;
                    brightness = waterCount > 3 ? NORMAL : LOWEST;
                }
                if (color != 0) {
                    data.colors[mx + mz * 128] = (byte) (color * 4 + brightness);
                }
            }
        }
        data.markDirty();
    }

    /** Adds the target mark to the stack, with its place on the map. */
    private static void addTargetDecoration(ItemStack stack, MapData data, int x, int z, String key, String type) {
        if (!stack.hasTagCompound()) {
            stack.setTagCompound(new NBTTagCompound());
        }
        NBTTagList old = stack.getTagCompound()
            .getTagList(TAG, 10);
        NBTTagList list = new NBTTagList();
        for (int i = 0; i < old.tagCount(); i++) {
            if (!key.equals(
                old.getCompoundTagAt(i)
                    .getString("id"))) {
                list.appendTag(old.getCompoundTagAt(i));
            }
        }
        float rotation = 180.0F;
        int scaling = 1 << data.scale;
        NBTTagCompound d = new NBTTagCompound();
        d.setString("id", key);
        d.setString("type", type);
        d.setDouble("x", x);
        d.setDouble("z", z);
        d.setFloat("rot", rotation);
        d.setByte("mapX", clampMapCoordinate((float) (x - data.xCenter) / scaling));
        d.setByte("mapZ", clampMapCoordinate((float) (z - data.zCenter) / scaling));
        // calculateRotation (outside the Nether)
        d.setByte("mapRot", (byte) ((rotation < 0 ? rotation - 8.0D : rotation + 8.0D) * 16.0D / 360.0D));
        list.appendTag(d);
        stack.getTagCompound()
            .setTag(TAG, list);
    }

    private static byte clampMapCoordinate(float delta) {
        if (delta <= -63.0F) {
            return -128;
        }
        return delta >= 63.0F ? 127 : (byte) (delta * 2.0F + 0.5D);
    }

    /** The stack's marks: {type, map x, map z, rotation} (client/ExplorerMapRender). */
    public static List<Object[]> marks(ItemStack stack) {
        if (!hasMap(stack)) {
            return Collections.emptyList();
        }
        NBTTagList list = stack.getTagCompound()
            .getTagList(TAG, 10);
        List<Object[]> out = new java.util.ArrayList<>(list.tagCount());
        for (int i = 0; i < list.tagCount(); i++) {
            NBTTagCompound d = list.getCompoundTagAt(i);
            out.add(new Object[] { d.getString("type"), d.getByte("mapX"), d.getByte("mapZ"), d.getByte("mapRot") });
        }
        return out;
    }

    /** The structures maps lead to in a dimension (26.3: each start's references), by id and locate position. */
    public static final class Claims extends WorldSavedData {

        private static final String NAME = "futureold_explorer_maps";
        private final Set<String> claimed = new HashSet<>();

        public Claims(String name) {
            super(name);
        }

        static Claims of(WorldServer world) {
            Claims c = (Claims) world.perWorldStorage.loadData(Claims.class, NAME);
            if (c == null) {
                c = new Claims(NAME);
                world.perWorldStorage.setData(NAME, c);
            }
            return c;
        }

        private static String key(StructureLocators.Found f) {
            return f.id + " " + f.x + " " + f.z;
        }

        boolean has(StructureLocators.Found f) {
            return this.claimed.contains(key(f));
        }

        void add(StructureLocators.Found f) {
            if (this.claimed.add(key(f))) {
                markDirty();
            }
        }

        @Override
        public void readFromNBT(NBTTagCompound tag) {
            this.claimed.clear();
            NBTTagList l = tag.getTagList("claimed", 8);
            for (int i = 0; i < l.tagCount(); i++) {
                this.claimed.add(l.getStringTagAt(i));
            }
        }

        @Override
        public void writeToNBT(NBTTagCompound tag) {
            NBTTagList l = new NBTTagList();
            for (String s : this.claimed) {
                l.appendTag(new net.minecraft.nbt.NBTTagString(s));
            }
            tag.setTag("claimed", l);
        }
    }
}
