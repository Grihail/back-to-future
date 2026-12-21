package com.futureold.client.menu;

import net.minecraft.client.gui.GuiButton;
import net.minecraft.client.gui.GuiScreen;
import net.minecraft.client.settings.GameSettings;

/** Font settings screen with only the Force Unicode Font option. */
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
