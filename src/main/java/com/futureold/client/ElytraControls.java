package com.futureold.client;

import java.io.File;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.util.ArrayList;
import java.util.List;

import net.minecraft.client.Minecraft;
import net.minecraft.client.resources.I18n;

import com.futureold.FutureOld;
import com.futureold.ModConfig;

/**
 * The elytra controls (ModConfig.elytraFreeFlight: vanilla, as 26.3's, or realistic, client/FreeFlight) as a game
 * option: a line "elytraControls:vanilla|realistic" of options.txt, which 1.7.10 skips when it reads the file and
 * which is written back after it saves it (MixinGameSettingsChunkFade); set in the controls (client/menu/Controls26,
 * and 1.7.10's GuiControls: MixinGuiControls). The mod's config had it before (elytraControls in client): its value
 * moves here once.
 */
public final class ElytraControls {

    public static final String KEY = "elytraControls";
    /** The button's id in 1.7.10's controls screen. */
    public static final int BUTTON = 0x26E1;

    /** options.txt had the line (read before the mod's config, which then keeps its old value to itself). */
    public static boolean fromOptions;

    private ElytraControls() {}

    /** After GameSettings.loadOptions. */
    public static void load(File options) {
        if (options == null || !options.exists()) {
            return;
        }
        try {
            for (String line : Files.readAllLines(options.toPath(), StandardCharsets.UTF_8)) {
                if (line.startsWith(KEY + ":")) {
                    ModConfig.elytraFreeFlight = "realistic".equals(line.substring(KEY.length() + 1).trim());
                    fromOptions = true;
                }
            }
        } catch (Exception e) {
            FutureOld.LOGGER.warn("Could not read {} from {}", KEY, options, e);
        }
    }

    /** After GameSettings.saveOptions (or once, when the config's old value moves here): the line, replaced. */
    public static void save(File options) {
        if (options == null) {
            return;
        }
        try {
            List<String> lines = new ArrayList<>();
            if (options.exists()) {
                for (String line : Files.readAllLines(options.toPath(), StandardCharsets.UTF_8)) {
                    if (!line.startsWith(KEY + ":")) {
                        lines.add(line);
                    }
                }
            }
            lines.add(KEY + ":" + (ModConfig.elytraFreeFlight ? "realistic" : "vanilla"));
            Files.write(options.toPath(), lines, StandardCharsets.UTF_8);
            fromOptions = true;
        } catch (Exception e) {
            FutureOld.LOGGER.warn("Could not write {} to {}", KEY, options, e);
        }
    }

    /** The config's old value, moved: written to options.txt now. */
    public static void moved() {
        save(new File(Minecraft.getMinecraft().mcDataDir, "options.txt"));
    }

    public static void toggle() {
        ModConfig.elytraFreeFlight = !ModConfig.elytraFreeFlight;
    }

    /** CycleButton's "name: value" (options.generic_value). */
    public static String caption() {
        return I18n.format(
            "options.generic_value",
            I18n.format("futureold.options.elytraControls"),
            I18n.format(value()));
    }

    /** The value's tooltip. */
    public static String tooltip() {
        return I18n.format(value() + ".tooltip");
    }

    private static String value() {
        return "futureold.options.elytraControls." + (ModConfig.elytraFreeFlight ? "realistic" : "vanilla");
    }
}
