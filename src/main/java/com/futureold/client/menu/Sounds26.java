package com.futureold.client.menu;

import java.util.List;

import net.minecraft.client.Minecraft;
import net.minecraft.client.audio.SoundCategory;
import net.minecraft.client.gui.GuiButton;
import net.minecraft.client.gui.GuiScreen;
import net.minecraft.client.gui.GuiScreenOptionsSounds;
import net.minecraft.client.resources.I18n;

/** 26.4 sound options: master volume on top, other categories two per row. */
public final class Sounds26 extends OptionsSub26 {

    public Sounds26(GuiScreen screen, GuiScreen parent) {
        super(screen, parent, "options.sounds.title");
    }

    @Override
    public void init(List<GuiButton> buttons, int width, int height) {
        buttons.removeIf(b -> {
            Class<?> c = b.getClass();
            // by name: the released game's classes have no InnerClasses, so getEnclosingClass() is null there
            return c.getName()
                .startsWith(GuiScreenOptionsSounds.class.getName() + "$") || c == GuiButton.class && b.id == 200;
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

    /** Volume slider for one sound category. */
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
