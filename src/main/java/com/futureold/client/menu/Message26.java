package com.futureold.client.menu;

import java.util.ArrayList;
import java.util.List;

import net.minecraft.client.gui.GuiButton;
import net.minecraft.client.gui.GuiScreen;

/**
 * 26.4's ConfirmScreen and AlertScreen over a 1.7.10 message screen with one or two buttons (the stream's
 * GuiStreamUnavailable, from the end of its initGui). Two buttons, as ConfirmScreen: the title, the message and the
 * row of buttons in a block in the middle of the screen, the action (id 1, yes) left of Cancel (id 0, no). One
 * button, as AlertScreen: the title at 70, the message from 90, the button under it. The buttons keep 1.7.10's ids,
 * texts and actions.
 */
public class Message26 extends Screen26 {

    /** ConfirmScreen's message lines at most. */
    private static final int MAX_LINES = 15;

    private final String title;
    private final List<String> lines;
    private GuiButton yes, no;

    public Message26(GuiScreen screen, String title, List<String> lines) {
        super(screen);
        this.title = title;
        this.lines = lines;
    }

    /** initGui's end: 1.7.10's buttons (id 0 and, if any, id 1) made 26.4's at 26.4's places. */
    public void init(List<GuiButton> buttons, int width, int height) {
        this.buttons = buttons;
        this.width = width;
        this.height = height;
        this.yes = null;
        this.no = null;
        int yesAt = -1, noAt = -1;
        for (int i = 0; i < buttons.size(); i++) {
            GuiButton b = buttons.get(i);
            if (b.getClass() != GuiButton.class) {
                continue;
            }
            if (b.id == 0) {
                noAt = i;
            } else if (b.id == 1) {
                yesAt = i;
            }
        }
        if (yesAt >= 0 && noAt >= 0) {
            int rowY = this.confirmTop() + 9 + 8 + this.confirmLines() * 9 + 24;
            this.yes = Button26.of(buttons.get(yesAt), width / 2 - 152, rowY, 150);
            this.no = Button26.of(buttons.get(noAt), width / 2 + 2, rowY, 150);
            buttons.set(yesAt, this.yes);
            buttons.set(noAt, this.no);
        } else if (noAt >= 0) {
            int y = Math.max(height / 6 + 96, Math.min(90 + this.lines.size() * 9 + 12, height - 24));
            this.no = Button26.of(buttons.get(noAt), (width - 150) / 2, y, 150);
            buttons.set(noAt, this.no);
        }
        this.initFocus();
    }

    private boolean confirm() {
        return this.yes != null;
    }

    private int confirmLines() {
        return Math.min(this.lines.size(), MAX_LINES);
    }

    /** The top of ConfirmScreen's block: the title, 8, the message, 24, the row of buttons. */
    private int confirmTop() {
        int block = 9 + 8 + this.confirmLines() * 9 + 24 + 20;
        return (this.height - block) / 2;
    }

    @Override
    protected List<Object> order() {
        List<Object> order = new ArrayList<>();
        if (this.yes != null) {
            order.add(this.yes);
        }
        if (this.no != null) {
            order.add(this.no);
        }
        return order;
    }

    @Override
    public void draw(int mouseX, int mouseY) {
        Menu26.trackMouse(mouseX, mouseY);
        Menu26.background(this.width, this.height, 0);
        int y;
        int count;
        if (this.confirm()) {
            y = this.confirmTop();
            this.title(this.title, y);
            y += 9 + 8;
            count = this.confirmLines();
        } else {
            this.title(this.title, 70);
            y = 90;
            count = this.lines.size();
        }
        for (int i = 0; i < count; i++, y += 9) {
            String line = this.lines.get(i);
            Menu26.text(this.font(), line, (this.width - this.font().getStringWidth(line)) / 2, y, 0xFFFFFF, 1.0F);
        }
    }

    /** Escape: Cancel (1.7.10 goes back). */
    @Override
    protected void onEscape() {
        if (this.no != null) {
            this.press(this.no);
        } else {
            this.mc.displayGuiScreen(null);
        }
    }
}
