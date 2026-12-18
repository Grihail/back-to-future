package com.futureold.client.menu;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;

import net.minecraft.client.gui.GuiButton;
import net.minecraft.client.gui.GuiControls;
import net.minecraft.client.gui.GuiScreen;
import net.minecraft.client.resources.I18n;
import net.minecraft.client.settings.GameSettings;
import net.minecraft.client.settings.KeyBinding;

/**
 * 26.4's KeyBindsScreen (an OptionsSubScreen) over 1.7.10's controls screen (GuiControls, MixinGuiControls), which
 * keeps binding: a press of a key's button selects it (GuiControls.buttonId), and the next key or mouse button binds
 * it (Escape unbinds), as 26.4. Its KeyBindsList (List26: rows 340 wide, 20 high): a category's name, bold and
 * underlined, centred above its keys, sorted as 26.4's KeyMapping.compareTo — the categories in 26.4's order
 * (KeyMapping.Category: movement, misc, multiplayer, gameplay, inventory, creative, spectator, debug; the others,
 * 1.7.10's stream and other mods', after them in the order of their first key), the keys of one by their names;
 * vanilla's keys in 26.4's categories (Sprint is movement's, Drop inventory's). A key's row: its name, its button
 * (75), Reset (50, inactive when the key is its default) 10 left of the scroll bar; a key bound like another (either
 * not its default) has "[ ]" around its key in yellow, a yellow stripe left of the button and a tooltip naming the
 * others; the selected key "> <". The footer: Reset Keys (1.7.10's, inactive when all keys are their defaults) and
 * Done (1.7.10's: the screen before).
 */
public final class KeyBinds26 extends OptionsSub26 {

    private static final String[] ORDER = { "key.categories.movement", "key.categories.misc",
        "key.categories.multiplayer", "key.categories.gameplay", "key.categories.inventory", "key.categories.creative",
        "key.categories.spectator", "key.categories.debug" };

    private final GuiControls controls;
    private GuiButton resetAll, done;

    public KeyBinds26(GuiControls controls, GuiScreen parent) {
        super(controls, parent, "controls.keybinds.title");
        this.controls = controls;
    }

    /** 26.4's category of a key: vanilla's as 26.4 has them, the others their own. */
    static String category(KeyBinding k) {
        String d = k.getKeyDescription();
        if ("key.sprint".equals(d)) {
            return "key.categories.movement";
        }
        if ("key.drop".equals(d)) {
            return "key.categories.inventory";
        }
        return k.getKeyCategory();
    }

    /** The keys in 26.4's order. */
    static KeyBinding[] sorted(KeyBinding[] keys) {
        List<String> others = new ArrayList<>();
        for (KeyBinding k : keys) {
            String c = category(k);
            if (!Arrays.asList(ORDER)
                .contains(c) && !others.contains(c)) {
                others.add(c);
            }
        }
        KeyBinding[] out = keys.clone();
        Arrays.sort(out, (a, b) -> {
            String ca = category(a), cb = category(b);
            if (ca.equals(cb)) {
                return I18n.format(a.getKeyDescription())
                    .compareTo(I18n.format(b.getKeyDescription()));
            }
            return Integer.compare(rank(ca, others), rank(cb, others));
        });
        return out;
    }

    private static int rank(String category, List<String> others) {
        int i = Arrays.asList(ORDER)
            .indexOf(category);
        return i >= 0 ? i : ORDER.length + others.indexOf(category);
    }

    @Override
    protected List26 newList() {
        return new List26(340, 20);
    }

    @Override
    protected void addOptions() {
        String previous = null;
        for (KeyBinding k : sorted(this.mc.gameSettings.keyBindings)) {
            String c = category(k);
            if (!c.equals(previous)) {
                previous = c;
                this.list.rows.add(new CategoryRow(I18n.format(c)));
            }
            KeyRow row = new KeyRow(k, this.id(), this.id());
            this.buttons.addAll(row.widgets);
            this.list.rows.add(row);
        }
    }

    /** The footer: 1.7.10's Reset Keys and Done, 26.4's (150 each, 8 apart). */
    @Override
    protected void addFooter() {
        int y = this.height - FOOTER + 6;
        for (int i = 0; i < this.buttons.size(); i++) {
            GuiButton b = this.buttons.get(i);
            if (b.getClass() == GuiButton.class && (b.id == 200 || b.id == 201)) {
                Button26 n = Button26.of(b, b.id == 201 ? this.width / 2 - 154 : this.width / 2 + 4, y, 150);
                this.buttons.set(i, n);
                if (b.id == 201) {
                    this.resetAll = n;
                } else {
                    this.done = n;
                }
            }
        }
        if (this.resetAll != null) {
            this.footer.add(this.resetAll);
        }
        if (this.done != null) {
            this.footer.add(this.done);
        }
    }

    /** GuiControls' Reset Keys button (its field points at the copy). */
    public GuiButton resetAll() {
        return this.resetAll;
    }

    private class CategoryRow extends List26.Row {

        private final String name;

        CategoryRow(String name) {
            super(20);
            this.name = "\u00a7l\u00a7n" + name;
        }

        @Override
        protected void place(List26 list, int left, int top) {}

        /** FocusableTextWidget (padding 4) on the content's bottom: the text 5 under the row's top. */
        @Override
        protected void draw(List26 list, int left, int top, int mouseX, int mouseY) {
            int w = KeyBinds26.this.font()
                .getStringWidth(this.name);
            Menu26.text(KeyBinds26.this.font(), this.name, list.width / 2 - w / 2, top + 5, 0xFFFFFF, 1.0F);
        }
    }

    private class KeyRow extends List26.Row {

        private final KeyBinding key;
        private final String name;
        private final Button26 change, reset;
        private boolean collision;

        KeyRow(KeyBinding key, int changeId, int resetId) {
            super(20);
            this.key = key;
            this.name = I18n.format(key.getKeyDescription());
            this.change = new Button26(changeId, 0, 0, 75, 20, "");
            this.reset = new Button26(resetId, 0, 0, 50, 20, I18n.format("controls.reset"));
            this.widgets.add(this.change);
            this.widgets.add(this.reset);
        }

        /** refreshEntry, and the buttons 10 left of the scroll bar. */
        @Override
        protected void place(List26 list, int left, int top) {
            int resetX = list.scrollbarX() - 50 - 10;
            this.reset.xPosition = resetX;
            this.reset.yPosition = top;
            this.change.xPosition = resetX - 5 - 75;
            this.change.yPosition = top;
            this.reset.enabled = this.key.getKeyCode() != this.key.getKeyCodeDefault();
            this.collision = false;
            StringBuilder others = new StringBuilder();
            if (this.key.getKeyCode() != 0) {
                for (KeyBinding k : KeyBinds26.this.mc.gameSettings.keyBindings) {
                    if (k != this.key && k.getKeyCode() == this.key.getKeyCode()
                        && (k.getKeyCode() != k.getKeyCodeDefault()
                            || this.key.getKeyCode() != this.key.getKeyCodeDefault())) {
                        if (this.collision) {
                            others.append(", ");
                        }
                        this.collision = true;
                        others.append(I18n.format(k.getKeyDescription()));
                    }
                }
            }
            this.change.tooltip = this.collision
                ? I18n.format("controls.keybinds.duplicateKeybinds", others.toString())
                    .replace("\\n", "\n") // the lang file keeps 26.4's line break as \n
                : null;
            String message = GameSettings.getKeyDisplayString(this.key.getKeyCode());
            if (this.collision) {
                message = "\u00a7e[ \u00a7f" + message + "\u00a7e ]";
            }
            if (KeyBinds26.this.controls.buttonId == this.key) {
                message = "\u00a7e> \u00a7f\u00a7n" + message + "\u00a7r\u00a7e <";
            }
            this.change.displayString = message;
        }

        @Override
        protected void draw(List26 list, int left, int top, int mouseX, int mouseY) {
            Menu26.text(KeyBinds26.this.font(), this.name, left + 2, top + 2 + 8 - 4, 0xFFFFFF, 1.0F);
            if (this.collision) {
                int stripeLeft = this.change.xPosition - 6;
                Menu26.fill(stripeLeft, top + 1, stripeLeft + 3, top + 18, 0xFFFFFF00);
            }
        }
    }

    @Override
    public void action(GuiButton button) {
        for (List26.Row r : this.list.rows) {
            if (r instanceof KeyRow) {
                KeyRow k = (KeyRow) r;
                if (button == k.change) {
                    this.controls.buttonId = k.key;
                    return;
                }
                if (button == k.reset) {
                    this.mc.gameSettings.setOptionKeyBinding(k.key, k.key.getKeyCodeDefault());
                    KeyBinding.resetKeyBindingArrayAndHash();
                    return;
                }
            }
        }
    }

    /** Whether a press is the list's (GuiControls' own actionPerformed then does not see it). */
    public boolean isListButton(GuiButton button) {
        return this.list.widgets()
            .contains(button);
    }

    @Override
    public void draw(int mouseX, int mouseY) {
        boolean all = true;
        for (KeyBinding k : this.mc.gameSettings.keyBindings) {
            if (k.getKeyCode() != k.getKeyCodeDefault()) {
                all = false;
                break;
            }
        }
        if (this.resetAll != null) {
            this.resetAll.enabled = !all;
        }
        super.draw(mouseX, mouseY);
    }

    /** Escape: as Done (1.7.10's: the screen before). */
    @Override
    protected void onEscape() {
        if (this.done != null) {
            this.press(this.done);
        } else {
            super.onEscape();
        }
    }
}
