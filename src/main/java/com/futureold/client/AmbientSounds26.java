package com.futureold.client;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.Iterator;
import java.util.List;
import java.util.Map;
import java.util.Random;

import net.minecraft.block.Block;
import net.minecraft.client.Minecraft;
import net.minecraft.client.audio.ISound;
import net.minecraft.client.audio.MovingSound;
import net.minecraft.client.audio.PositionedSound;
import net.minecraft.client.audio.PositionedSoundRecord;
import net.minecraft.entity.player.EntityPlayer;
import net.minecraft.init.Blocks;
import net.minecraft.util.MathHelper;
import net.minecraft.util.ResourceLocation;
import net.minecraft.world.EnumSkyBlock;
import net.minecraft.world.World;
import net.minecraft.world.WorldProviderEnd;
import net.minecraft.world.WorldProviderHell;

import com.futureold.FutureOld;
import com.futureold.advancement.Biomes26;
import com.futureold.entity.spawn.NaturalSpawner26;
import com.futureold.worldgen.platform.DataPack;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;

import cpw.mods.fml.common.eventhandler.SubscribeEvent;
import cpw.mods.fml.common.gameevent.TickEvent;

/** 26.3 biome ambient sounds (loop, additions, cave mood) and desert block sounds. */
public final class AmbientSounds26 {

    private static final Settings NONE = new Settings(null, new ArrayList<>(), null);
    private static final Map<String, Settings> BIOMES = new HashMap<>();
    private static Settings overworld;
    private static Settings nether;
    private static Settings end;

    private final Random random = new Random();
    private final Map<ResourceLocation, Loop> loops = new HashMap<>();
    private EntityPlayer player;
    private ResourceLocation previousLoop;
    private float moodiness;

    @SubscribeEvent
    public void onClientTick(TickEvent.ClientTickEvent event) {
        Minecraft mc = Minecraft.getMinecraft();
        if (event.phase != TickEvent.Phase.END || mc.isGamePaused()) {
            return;
        }
        if (mc.thePlayer != this.player) {
            // a new LocalPlayer: a new handler (1.7.10 stops every sound with the world)
            this.player = mc.thePlayer;
            this.loops.clear();
            this.previousLoop = null;
            this.moodiness = 0.0F;
        }
        if (mc.theWorld == null || this.player == null) {
            return;
        }
        tick(mc, this.player.worldObj);
    }

    private void tick(Minecraft mc, World world) {
        Iterator<Loop> it = this.loops.values()
            .iterator();
        while (it.hasNext()) {
            if (it.next()
                .isDonePlaying()) {
                it.remove();
            }
        }
        EntityPlayer p = this.player;
        Settings s = settings(world, p);
        if (s.loop == null ? this.previousLoop != null : !s.loop.equals(this.previousLoop)) {
            this.previousLoop = s.loop;
            for (Loop l : this.loops.values()) {
                l.fadeOut();
            }
            if (s.loop != null) {
                Loop l = this.loops.get(s.loop);
                if (l == null || !mc.getSoundHandler()
                    .isSoundPlaying(l)) {
                    // none, or one never heard (no channel was free)
                    l = new Loop(s.loop, p);
                    this.loops.put(s.loop, l);
                    mc.getSoundHandler()
                        .playSound(l);
                }
                l.fadeIn();
            }
        }
        for (Addition a : s.additions) {
            if (this.random.nextDouble() < a.chance) {
                mc.getSoundHandler()
                    .playSound(
                        new Local(a.sound, p));
            }
        }
        if (s.mood != null) {
            mood(mc, world, p, s.mood);
        }
    }

    /** The mood: a block sampled about the eyes each tick, the dark filling it up, the sky's light emptying it. */
    private void mood(Minecraft mc, World world, EntityPlayer p, Mood mood) {
        int span = mood.extent * 2 + 1;
        // getEyeY: 1.7.10's own client player stands with posY near its eyes
        double eyeY = p.posY + p.getEyeHeight();
        int x = MathHelper.floor_double(p.posX + this.random.nextInt(span) - mood.extent);
        int y = MathHelper.floor_double(eyeY + this.random.nextInt(span) - mood.extent);
        int z = MathHelper.floor_double(p.posZ + this.random.nextInt(span) - mood.extent);
        int sky = world.getSavedLightValue(EnumSkyBlock.Sky, x, y, z);
        if (sky > 0) {
            this.moodiness -= sky / 15.0F * 0.001F;
        } else {
            this.moodiness -= (float) (world.getSavedLightValue(EnumSkyBlock.Block, x, y, z) - 1) / mood.delay;
        }
        if (this.moodiness >= 1.0F) {
            double dx = x + 0.5D - p.posX;
            double dy = y + 0.5D - eyeY;
            double dz = z + 0.5D - p.posZ;
            double dist = Math.sqrt(dx * dx + dy * dy + dz * dz);
            double far = dist + mood.offset;
            double k = dist > 1.0E-4D ? far / dist : 0.0D;
            mc.getSoundHandler()
                .playSound(
                    new PositionedSoundRecord(
                        mood.sound,
                        1.0F,
                        1.0F,
                        (float) (p.posX + dx * k),
                        (float) (eyeY + dy * k),
                        (float) (p.posZ + dz * k)));
            this.moodiness = 0.0F;
        } else {
            this.moodiness = Math.max(this.moodiness, 0.0F);
        }
    }

    // ------------------------------------------------------------------ the attribute

    /** audio/ambient_sounds at the player: its biome's, else its dimension's. */
    private static Settings settings(World world, EntityPlayer p) {
        if (overworld == null) {
            overworld = read("dimension_type/overworld.json");
            nether = read("dimension_type/the_nether.json");
            end = read("dimension_type/the_end.json");
        }
        String name = Biomes26.name(
            world,
            MathHelper.floor_double(p.posX),
            MathHelper.floor_double(p.boundingBox.minY),
            MathHelper.floor_double(p.posZ));
        Settings biome = name == null ? null : BIOMES.computeIfAbsent(name, n -> read("worldgen/biome/" + n + ".json"));
        if (biome != null && biome != NONE) {
            return biome;
        }
        return world.provider instanceof WorldProviderHell ? nether
            : world.provider instanceof WorldProviderEnd ? end : overworld;
    }

    /** AmbientSounds of 26.3's data (the mod's copy), NONE without them. */
    private static Settings read(String path) {
        JsonElement json = DataPack.read("minecraft", path);
        if (json == null || !json.isJsonObject()
            || !json.getAsJsonObject()
                .has("attributes")) {
            return NONE;
        }
        JsonObject a = json.getAsJsonObject()
            .getAsJsonObject("attributes");
        if (!a.has("minecraft:audio/ambient_sounds")) {
            return NONE;
        }
        JsonObject o = a.getAsJsonObject("minecraft:audio/ambient_sounds");
        ResourceLocation loop = o.has("loop") ? event(o.get("loop")) : null;
        List<Addition> additions = new ArrayList<>();
        if (o.has("additions")) {
            JsonElement e = o.get("additions");
            if (e.isJsonArray()) {
                for (JsonElement i : e.getAsJsonArray()) {
                    additions.add(addition(i.getAsJsonObject()));
                }
            } else {
                additions.add(addition(e.getAsJsonObject()));
            }
        }
        Mood mood = null;
        if (o.has("mood")) {
            JsonObject m = o.getAsJsonObject("mood");
            mood = new Mood(
                event(m.get("sound")),
                m.get("tick_delay")
                    .getAsInt(),
                m.get("block_search_extent")
                    .getAsInt(),
                m.get("offset")
                    .getAsDouble());
        }
        return new Settings(loop, additions, mood);
    }

    private static Addition addition(JsonObject o) {
        return new Addition(
            event(o.get("sound")),
            o.get("tick_chance")
                .getAsDouble());
    }

    /** The event playing 26.3's: the cave's is 1.7.10's (vanilla_pack), the rest the mod's. */
    private static ResourceLocation event(JsonElement sound) {
        String id = sound.isJsonObject() ? sound.getAsJsonObject()
            .get("sound_id")
            .getAsString() : sound.getAsString();
        String name = id.startsWith("minecraft:") ? id.substring("minecraft:".length()) : id;
        return name.equals("ambient.cave") ? new ResourceLocation("minecraft", "ambient.cave.cave")
            : new ResourceLocation(FutureOld.MOD_ID, name);
    }

    private static final class Settings {

        final ResourceLocation loop;
        final List<Addition> additions;
        final Mood mood;

        Settings(ResourceLocation loop, List<Addition> additions, Mood mood) {
            this.loop = loop;
            this.additions = additions;
            this.mood = mood;
        }
    }

    private static final class Addition {

        final ResourceLocation sound;
        final double chance;

        Addition(ResourceLocation sound, double chance) {
            this.sound = sound;
            this.chance = chance;
        }
    }

    /** AmbientMoodSettings. */
    private static final class Mood {

        final ResourceLocation sound;
        final int delay;
        final int extent;
        final double offset;

        Mood(ResourceLocation sound, int delay, int extent, double offset) {
            this.sound = sound;
            this.delay = delay;
            this.extent = extent;
            this.offset = offset;
        }
    }

    /** Looping ambient sound that fades over 40 ticks and stops once silent. */
    private static final class Loop extends MovingSound {

        private final EntityPlayer player;
        private int fade;
        private int direction;

        Loop(ResourceLocation sound, EntityPlayer player) {
            super(sound);
            this.player = player;
            this.repeat = true;
            this.field_147665_h = 0;
            this.volume = 1.0E-4F;
            this.field_147666_i = ISound.AttenuationType.NONE;
            follow();
        }

        void fadeOut() {
            this.fade = Math.min(this.fade, 40);
            this.direction = -1;
        }

        void fadeIn() {
            this.fade = Math.max(0, this.fade);
            this.direction = 1;
        }

        private void follow() {
            this.xPosF = (float) this.player.posX;
            this.yPosF = (float) this.player.posY;
            this.zPosF = (float) this.player.posZ;
        }

        @Override
        public void update() {
            if (this.fade < 0 || this.player.isDead) {
                this.donePlaying = true;
                return;
            }
            this.fade += this.direction;
            this.volume = MathHelper.clamp_float(this.fade / 40.0F, 0.0F, 1.0F);
            follow();
        }
    }

    /** SimpleSoundInstance.forLocalAmbience: once, at the listener, without attenuation. */
    private static final class Local extends PositionedSound {

        Local(ResourceLocation sound, EntityPlayer player) {
            super(sound);
            this.volume = 1.0F;
            this.field_147663_c = 1.0F;
            this.field_147666_i = ISound.AttenuationType.NONE;
            this.xPosF = (float) player.posX;
            this.yPosF = (float) player.posY;
            this.zPosF = (float) player.posZ;
        }
    }

    // ------------------------------------------------------------------ AmbientDesertBlockSoundsPlayer

    /** SandBlock.animateTick: sand under air, among sand about it, now and then. */
    public static void sand(World world, int x, int y, int z, Random random) {
        if (world.getBlock(x, y + 1, z) == Blocks.air && random.nextInt(2100) == 0 && sandAround(world, x, y, z)) {
            world.playSound(x, y, z, FutureOld.MOD_ID + ":block.sand.idle", 4.0F, 1.0F, false);
        }
    }

    /** ShortDryGrassBlock and TallDryGrassBlock.animateTick: on two blocks of desert ground, heard at the player. */
    public static void dryGrass(World world, int x, int y, int z, Random random) {
        EntityPlayer p = Minecraft.getMinecraft().thePlayer;
        if (p != null && random.nextInt(200) == 0 && desertGround(world, x, y - 1, z)) {
            world.playSound(p.posX, p.posY, p.posZ, FutureOld.MOD_ID + ":block.dry_grass.ambient", 1.0F, 1.0F, false);
        }
    }

    /** DryVegetationBlock.animateTick: the dead bush, a third as often on red sand and terracotta. */
    public static void deadBush(World world, int x, int y, int z, Random random) {
        if (random.nextInt(130) != 0) {
            return;
        }
        Block below = world.getBlock(x, y - 1, z);
        if ((below == Blocks.sand && world.getBlockMetadata(x, y - 1, z) == 1 || terracotta(below))
            && random.nextInt(3) != 0) {
            return;
        }
        if (desertGround(world, x, y - 1, z)) {
            world.playSound(x, y, z, FutureOld.MOD_ID + ":block.deadbush.idle", 4.0F, 1.0F, false);
        }
    }

    /** Ice near water sometimes plays its ambient sound (1 in 10000). */
    public static void ice(World world, int x, int y, int z, Random random) {
        if (random.nextInt(10000) != 0) {
            return;
        }
        Block below = world.getBlock(x, y - 1, z);
        if (below != Blocks.water && below != Blocks.flowing_water || !world.isAirBlock(x, y + 1, z)) {
            return;
        }
        int[][] sides = { { 0, -1 }, { 1, 0 }, { 0, 1 }, { -1, 0 } };
        for (int[] d : sides) {
            for (int i = 1; i <= 8; i++) {
                if (world.getBlock(x + d[0] * i, y, z + d[1] * i) != Blocks.ice) {
                    return;
                }
            }
        }
        world.playSound(x, y, z, FutureOld.MOD_ID + ":block.ice.ambient", 1.0F, 1.0F, false);
    }

    private static boolean terracotta(Block b) {
        return b == Blocks.hardened_clay || b == Blocks.stained_hardened_clay;
    }

    /** #triggers_ambient_desert_dry_vegetation_block_sounds there and below: sand, red sand, terracotta. */
    private static boolean desertGround(World world, int x, int y, int z) {
        Block b = world.getBlock(x, y, z);
        Block under = world.getBlock(x, y - 1, z);
        return (b == Blocks.sand || terracotta(b)) && (under == Blocks.sand || terracotta(under));
    }

    /** shouldPlayAmbientSandSound: sand under air in three of the columns 8 blocks off on the four sides. */
    private static boolean sandAround(World world, int x, int y, int z) {
        int found = 0;
        int checked = 0;
        int[][] sides = { { 0, -8 }, { 8, 0 }, { 0, 8 }, { -8, 0 } };
        for (int[] d : sides) {
            if (sandColumn(world, x + d[0], y, z + d[1]) && found++ >= 3) {
                return true;
            }
            checked++;
            if (4 - checked + found < 3) {
                return false;
            }
        }
        return false;
    }

    /** columnContainsTriggeringBlock: sand under air at the column's surface near y, else within 5 of y. */
    private static boolean sandColumn(World world, int x, int y, int z) {
        if (!world.blockExists(x, y, z)) {
            return false;
        }
        int surface = NaturalSpawner26.worldSurface(world, x, z) - 1;
        if (Math.abs(surface - y) > 5) {
            int at = y + 5;
            Block above = world.getBlock(x, y + 6, z);
            for (int i = 0; i < 10; i++, at--) {
                Block b = world.getBlock(x, at, z);
                if (above.getMaterial() == net.minecraft.block.material.Material.air && b == Blocks.sand) {
                    return true;
                }
                above = b;
            }
            return false;
        }
        return world.getBlock(x, surface + 1, z)
            .getMaterial() == net.minecraft.block.material.Material.air && world.getBlock(x, surface, z) == Blocks.sand;
    }
}
