package com.futureold.compat.angelica;

import java.util.Locale;

import net.minecraft.client.resources.I18n;

import me.jellysquid.mods.sodium.client.gui.options.OptionGroup;
import me.jellysquid.mods.sodium.client.gui.options.OptionImpact;
import me.jellysquid.mods.sodium.client.gui.options.OptionImpl;
import me.jellysquid.mods.sodium.client.gui.options.control.SliderControl;
import me.jellysquid.mods.sodium.client.gui.options.control.TickBoxControl;
import me.jellysquid.mods.sodium.client.gui.options.storage.OptionStorage;

import com.futureold.ModConfig;
import com.futureold.client.ChunkFade;
import com.futureold.client.SnowyLeaves;
import com.google.common.collect.ImmutableList;

/** Chunk fade time slider and snowy leaves switch in Angelica's video settings. */
public final class FadeOption implements OptionStorage<FadeOption> {

    private static final FadeOption STORAGE = new FadeOption();

    private FadeOption() {}

    @Override
    public FadeOption getData() {
        return this;
    }

    @Override
    public void save() {
        ModConfig.saveClient();
    }

    public static ImmutableList<OptionGroup> withFade(ImmutableList<OptionGroup> groups) {
        OptionImpl<FadeOption, Integer> fade = OptionImpl.createBuilder(int.class, STORAGE)
            .setName(I18n.format("options.chunkFade"))
            .setTooltip(I18n.format("options.chunkFade.tooltip"))
            .setControl(
                option -> new SliderControl(
                    option,
                    0,
                    ChunkFade.STEPS,
                    1,
                    v -> v <= 0 ? I18n.format("options.off") : String.format(Locale.ROOT, "%.2f", v / 20.0F)))
            .setImpact(OptionImpact.LOW)
            .setBinding((storage, value) -> ModConfig.setChunkFadeSteps(value), storage -> ModConfig.chunkFadeSteps)
            .build();
        OptionImpl<FadeOption, Boolean> snowy = OptionImpl.createBuilder(boolean.class, STORAGE)
            .setName(I18n.format("options.futureold.snowyLeaves"))
            .setTooltip(I18n.format("options.futureold.snowyLeaves.tooltip"))
            .setControl(TickBoxControl::new)
            .setImpact(OptionImpact.LOW)
            .setBinding((storage, value) -> SnowyLeaves.setEnabled(value), storage -> ModConfig.snowyLeaves)
            .build();
        return ImmutableList.<OptionGroup>builder()
            .addAll(groups)
            .add(
                OptionGroup.createBuilder()
                    .add(fade)
                    .add(snowy)
                    .build())
            .build();
    }
}
