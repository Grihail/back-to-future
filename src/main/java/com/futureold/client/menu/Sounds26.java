package com.futureold.client.menu;

import java.util.List;

import net.minecraft.client.Minecraft;
import net.minecraft.client.audio.SoundCategory;
import net.minecraft.client.gui.GuiButton;
import net.minecraft.client.gui.GuiScreen;
import net.minecraft.client.gui.GuiScreenOptionsSounds;
import net.minecraft.client.resources.I18n;

/**
 * 26.4's SoundOptionsScreen (an OptionsSubScreen) over 1.7.10's music and sounds (GuiScreenOptionsSounds,
 * MixinGuiScreenOptionsSounds): the master volume 310 wide (addBig), then the other categories two in a row in
 * 1.7.10's order (26.4 has more of them and its own switches, which 1.7.10 has not). 1.7.10's own buttons go; other
 * mods' stay (OptionsSub26 takes them into the list).
 */
public final class Sounds26 extends OptionsSub26 {

    public Sounds26(GuiScreen screen, GuiScreen parent) {
        super(screen, parent, "options.sounds.title");
    }

    @Override
    public void init(List<GuiButton> buttons, int width, int height) {
        buttons.removeIf(b -> {
            Class<?> c = b.getClass();
            return c.getEnclosingClass() == GuiScreenOptionsSounds.class || c == GuiButton.class && b.id == 200;
        });
        super.init(buttons, width, height);
    }

    @Override
    protected boolean adoptsOthers() {
        return true;
    }

    @Override
    protected void addOptions() {
        this.addBig(new Volume(SoundCategory.MASTER, 310));
        Volume pending = null;
        for (SoundCategory c : SoundCategory.values()) {
            if (c == SoundCategory.MASTER) {
                continue;
            }
            Volume v = new Volume(c, 150);
            if (pending == null) {
                pending = v;
            } else {
                this.addSmall(pending, v);
                pending = null;
            }
        }
        if (pending != null) {
            this.addSmall(pending, null);
        }
    }

    /**
     * The slider of a sound category's volume (SoundOptionsScreen's OptionInstance of SoundSource): the volume set and
     * the options saved as it moves, as 1.7.10's; its label 1.7.10's ("Music: 50%", "Off" at 0).
     */
    static final class Volume extends Slider26 {

        private final SoundCategory category;

        Volume(SoundCategory category, int width) {
            super(
                category.getCategoryId(),
                0,
                0,
                width,
                Minecraft.getMinecraft().gameSettings.getSoundLevel(category),
                label(category, Minecraft.getMinecraft().gameSettings.getSoundLevel(category)));
            this.category = category;
        }

        private static String label(SoundCategory category, float v) {
            return I18n.format("soundCategory." + category.getCategoryName()) + ": "
                + (v == 0.0F ? I18n.format("options.off") : (int) (v * 100.0F) + "%");
        }

        @Override
        protected void apply(float v) {
            Minecraft mc = Minecraft.getMinecraft();
            mc.gameSettings.setSoundLevel(this.category, v);
            mc.gameSettings.saveOptions();
            this.value = v;
            this.displayString = label(this.category, v);
        }
    }
}
