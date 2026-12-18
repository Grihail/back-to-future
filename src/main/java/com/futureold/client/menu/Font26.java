package com.futureold.client.menu;

import net.minecraft.client.gui.GuiButton;
import net.minecraft.client.gui.GuiScreen;
import net.minecraft.client.settings.GameSettings;

/**
 * 26.4's font settings (FontOptionsScreen) from the language screen (Language26): of its options only Force Unicode
 * Font, which 1.7.10 has (its own switch: GameSettings turns the font's Unicode on and off itself).
 */
public final class Font26 extends OptionsSub26 {

    public static GuiScreen create(GuiScreen parent) {
        return new GuiScreen26(s -> new Font26(s, parent));
    }

    private Font26(GuiScreen screen, GuiScreen parent) {
        super(screen, parent, "options.font.title");
    }

    @Override
    protected void addOptions() {
        this.addSmall(this.option(GameSettings.Options.FORCE_UNICODE_FONT), null);
    }

    @Override
    public void action(GuiButton button) {
        if (!this.toggle(button)) {
            super.action(button);
        }
    }
}
