package com.futureold.block;

import java.io.InputStream;
import java.io.InputStreamReader;
import java.util.Collections;
import java.util.HashMap;
import java.util.IdentityHashMap;
import java.util.Map;

import net.minecraft.block.Block;
import net.minecraft.init.Blocks;

import com.futureold.FutureOld;
import com.google.gson.Gson;

/** Block sounds as 26.3's SoundType, including hit and fall sounds that 1.7.10 lacks. */
public final class ModSounds {

    /** A silent event's name: what plays it plays nothing. */
    public static final String SILENT = FutureOld.MOD_ID + ":intentionally_empty";

    private static final class Data {

        Map<String, TypeData> types = Collections.emptyMap();
        /** 1.7.10's block (registry name) -> 26.3's sound type. */
        Map<String, String> vanilla = Collections.emptyMap();
    }

    private static final class TypeData {

        float volume = 1.0F;
        float pitch = 1.0F;
        String step, place, hit, fall;
        // "break" is a keyword
        @com.google.gson.annotations.SerializedName("break")
        String breakSound;
    }

    private static final Map<String, Block.SoundType> SOUNDS = new HashMap<>();
    /** 1.7.10's sound types -> 26.3's of the same name (soundTypePiston and soundTypeStone are 26.3's stone). */
    private static final Map<Block.SoundType, String> LEGACY = new IdentityHashMap<>();
    private static Data data;

    static {
        SOUNDS.put("stone", Block.soundTypeStone);
        SOUNDS.put("wood", Block.soundTypeWood);
        SOUNDS.put("gravel", Block.soundTypeGravel);
        SOUNDS.put("grass", Block.soundTypeGrass);
        SOUNDS.put("metal", Block.soundTypeMetal);
        SOUNDS.put("glass", Block.soundTypeGlass);
        SOUNDS.put("cloth", Block.soundTypeCloth);
        SOUNDS.put("sand", Block.soundTypeSand);
        SOUNDS.put("snow", Block.soundTypeSnow);
        SOUNDS.put("ladder", Block.soundTypeLadder);
        SOUNDS.put("anvil", Block.soundTypeAnvil);
        LEGACY.put(Block.soundTypeStone, "stone");
        LEGACY.put(Block.soundTypePiston, "stone");
        LEGACY.put(Block.soundTypeWood, "wood");
        LEGACY.put(Block.soundTypeGravel, "gravel");
        LEGACY.put(Block.soundTypeGrass, "grass");
        LEGACY.put(Block.soundTypeMetal, "metal");
        LEGACY.put(Block.soundTypeGlass, "glass");
        LEGACY.put(Block.soundTypeCloth, "wool");
        LEGACY.put(Block.soundTypeSand, "sand");
        LEGACY.put(Block.soundTypeSnow, "snow");
        LEGACY.put(Block.soundTypeLadder, "ladder");
        LEGACY.put(Block.soundTypeAnvil, "anvil");
    }

    private ModSounds() {}

    private static Data data() {
        if (data == null) {
            try (InputStream in = ModSounds.class.getResourceAsStream("/assets/futureold/sound_types.json")) {
                data = new Gson().fromJson(new InputStreamReader(in, "UTF-8"), Data.class);
            } catch (Exception e) {
                FutureOld.LOGGER.error("sound_types.json", e);
                data = new Data();
            }
        }
        return data;
    }

    static Block.SoundType get(String name) {
        return SOUNDS.computeIfAbsent(name, Modern::new);
    }

    /** SoundType.getHitSound: mining the block. */
    public static String hit(Block.SoundType type) {
        Modern m = modern(type);
        return m == null ? type.getStepResourcePath() : m.hit;
    }

    /** SoundType.getFallSound: landing on the block with fall damage. */
    public static String fall(Block.SoundType type) {
        Modern m = modern(type);
        return m == null ? type.getStepResourcePath() : m.fall;
    }

    /** The mod's type, or 26.3's of a type of 1.7.10's; null for another mod's. */
    private static Modern modern(Block.SoundType type) {
        if (type instanceof Modern) {
            return (Modern) type;
        }
        String legacy = LEGACY.get(type);
        return legacy == null ? null : (Modern) get(FutureOld.MOD_ID + ":" + legacy);
    }

    /** Pre-init: 1.7.10's blocks whose type 26.3 has another of take it (the cobweb's, iron's, the nether wart's...). */
    static void applyVanilla() {
        int n = 0;
        for (Map.Entry<String, String> e : data().vanilla.entrySet()) {
            Block block = Block.getBlockFromName(e.getKey());
            if (block == null || block == Blocks.air) {
                continue;
            }
            // 1.7.10's anvil has no step sound: its step.anvil isn't in sounds.json
            if (block.stepSound != Block.soundTypeAnvil && e.getValue()
                .equals(LEGACY.get(block.stepSound))) {
                continue;
            }
            block.stepSound = get(FutureOld.MOD_ID + ":" + e.getValue());
            n++;
        }
        FutureOld.LOGGER.info("26.3's sound types of 1.7.10's blocks: {}", n);
    }

    /** A 26.3 sound type: its five events (break, step — also played while mining in 1.7.10 —, place, hit, fall). */
    private static final class Modern extends Block.SoundType {

        private final String breakSound, step, place;
        final String hit, fall;

        Modern(String name) {
            this(name, data().types.get(name.substring(name.indexOf(':') + 1)));
        }

        private Modern(String name, TypeData t) {
            super(name, t == null ? 1.0F : t.volume, t == null ? 1.0F : t.pitch);
            if (t == null) {
                FutureOld.LOGGER.warn("No sound type {} in sound_types.json", name);
                t = new TypeData();
            }
            this.breakSound = event(t.breakSound);
            this.step = event(t.step);
            this.place = event(t.place);
            this.hit = event(t.hit);
            this.fall = event(t.fall);
        }

        private static String event(String name) {
            return name == null ? SILENT : FutureOld.MOD_ID + ":" + name;
        }

        @Override
        public String getBreakSound() {
            return this.breakSound;
        }

        @Override
        public String getStepResourcePath() {
            return this.step;
        }

        @Override
        public String func_150496_b() {
            return this.place;
        }
    }

    /** Client: a silent event plays nothing (1.7.10 would warn of an unknown one). */
    @cpw.mods.fml.relauncher.SideOnly(cpw.mods.fml.relauncher.Side.CLIENT)
    public static final class Silence {

        @cpw.mods.fml.common.eventhandler.SubscribeEvent
        public void play(net.minecraftforge.client.event.sound.PlaySoundEvent17 event) {
            if (SILENT.equals(event.name) || SILENT.equals(
                event.sound.getPositionedSoundLocation()
                    .toString())) {
                event.result = null;
            }
        }
    }
}
