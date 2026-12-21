package com.futureold.client.advancement;

import java.util.ArrayList;
import java.util.List;

import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.FontRenderer;
import net.minecraft.client.resources.I18n;
import net.minecraft.item.ItemStack;
import net.minecraft.util.MathHelper;

import com.futureold.advancement.Advancement;
import com.futureold.advancement.Progress;

/** An advancement's frame and icon, lines to its parent, and its title bar and description on hover. */
final class AdvancementWidget {

    private static final int[] TEST_SPLIT_OFFSETS = { 0, 10, -10, 25, -25 };
    final Advancement advancement;
    private final Advancement.Display display;
    private final ItemStack icon;
    private final List<String> titleLines;
    private final int width;
    private final List<String> description;
    private AdvancementWidget parent;
    private final List<AdvancementWidget> children = new ArrayList<>();
    private Progress progress;
    final int x;
    final int y;

    AdvancementWidget(Advancement advancement) {
        FontRenderer font = Minecraft.getMinecraft().fontRenderer;
        this.advancement = advancement;
        this.display = advancement.display;
        this.titleLines = split(font, I18n.format(this.display.title), 163);
        this.x = MathHelper.floor_float(advancement.x() * 28.0F);
        this.y = MathHelper.floor_float(advancement.y() * 27.0F);
        int titleWidth = 80;
        for (String line : this.titleLines) {
            titleWidth = Math.max(titleWidth, font.getStringWidth(line));
        }
        int longestDescLine = 29 + titleWidth + maxProgressWidth(font);
        this.description = findOptimalLines(
            font,
            this.display.frame.color + I18n.format(this.display.description),
            longestDescLine);
        for (String line : this.description) {
            longestDescLine = Math.max(longestDescLine, font.getStringWidth(line));
        }
        this.width = longestDescLine + 3 + 5;
        this.icon = this.display.icon();
    }

    @SuppressWarnings("unchecked")
    private static List<String> split(FontRenderer font, String s, int width) {
        return font.listFormattedStringToWidth(s, width);
    }

    private int maxProgressWidth(FontRenderer font) {
        int max = this.advancement.requirements.size();
        return max <= 1 ? 0 : font.getStringWidth(I18n.format("advancements.progress", max, max)) + 8;
    }

    private static float maxWidth(FontRenderer font, List<String> lines) {
        int max = 0;
        for (String line : lines) {
            max = Math.max(max, font.getStringWidth(line));
        }
        return max;
    }

    private static List<String> findOptimalLines(FontRenderer font, String input, int preferredWidth) {
        List<String> best = null;
        float bestDistance = Float.MAX_VALUE;
        for (int margin : TEST_SPLIT_OFFSETS) {
            List<String> test = split(font, input, preferredWidth - margin);
            float distance = Math.abs(maxWidth(font, test) - preferredWidth);
            if (distance <= 10.0F) {
                return test;
            }
            if (distance < bestDistance) {
                bestDistance = distance;
                best = test;
            }
        }
        return best;
    }

    void renderConnectivity(int xo, int yo, boolean background) {
        if (this.parent != null) {
            int depX = xo + this.parent.x + 13;
            int splitX = xo + this.parent.x + 26 + 4;
            int depY = yo + this.parent.y + 13;
            int myX = xo + this.x + 13;
            int myY = yo + this.y + 13;
            int col = background ? 0xFF000000 : 0xFFFFFFFF;
            if (background) {
                GuiDraw.horizontalLine(splitX, depX, depY - 1, col);
                GuiDraw.horizontalLine(splitX + 1, depX, depY, col);
                GuiDraw.horizontalLine(splitX, depX, depY + 1, col);
                GuiDraw.horizontalLine(myX, splitX - 1, myY - 1, col);
                GuiDraw.horizontalLine(myX, splitX - 1, myY, col);
                GuiDraw.horizontalLine(myX, splitX - 1, myY + 1, col);
                GuiDraw.verticalLine(splitX - 1, myY, depY, col);
                GuiDraw.verticalLine(splitX + 1, myY, depY, col);
            } else {
                GuiDraw.horizontalLine(splitX, depX, depY, col);
                GuiDraw.horizontalLine(myX, splitX, myY, col);
                GuiDraw.verticalLine(splitX, myY, depY, col);
            }
        }
        for (AdvancementWidget child : this.children) {
            child.renderConnectivity(xo, yo, background);
        }
    }

    private boolean shown() {
        return !this.display.hidden || this.progress != null && this.progress.isDone();
    }

    private float percent() {
        return this.progress == null ? 0.0F : this.progress.percent();
    }

    private String frameSprite(boolean obtained) {
        return this.display.frame.name + "_frame_" + (obtained ? "obtained" : "unobtained");
    }

    void render(int xo, int yo) {
        if (shown()) {
            GuiDraw.sprite(frameSprite(percent() >= 1.0F), xo + this.x + 3, yo + this.y, 26, 26);
            GuiDraw.item(this.icon, xo + this.x + 8, yo + this.y + 5);
        }
        for (AdvancementWidget child : this.children) {
            child.render(xo, yo);
        }
    }

    int getWidth() {
        return this.width;
    }

    void setProgress(Progress progress) {
        this.progress = progress;
    }

    private void addChild(AdvancementWidget widget) {
        this.children.add(widget);
    }

    /** AdvancementProgress.getProgressText: done of the requirements, when there are more than one. */
    private String progressText() {
        if (this.progress == null) {
            return null;
        }
        int total = this.progress.requirementCount();
        return total <= 1 ? null : I18n.format("advancements.progress", this.progress.completedRequirements(), total);
    }

    void renderHover(int xo, int yo, int screenxo, int screenWidth) {
        FontRenderer font = Minecraft.getMinecraft().fontRenderer;
        int titleBarHeight = 9 * this.titleLines.size() + 9 + 8;
        int titleTop = yo + this.y + (26 - titleBarHeight) / 2;
        int titleBarBottom = titleTop + titleBarHeight;
        int descriptionTextHeight = this.description.size() * 9;
        int descriptionHeight = 6 + descriptionTextHeight;
        boolean leftSide = screenxo + xo + this.x + this.width + 26 >= screenWidth;
        String progressText = progressText();
        int progressWidth = progressText == null ? 0 : font.getStringWidth(progressText);
        boolean topSide = titleBarBottom + descriptionHeight >= 113;
        float amount = percent();
        int firstHalfWidth = MathHelper.floor_float(amount * this.width);
        boolean firstHalf, secondHalf, iconFrame;
        if (amount >= 1.0F) {
            firstHalfWidth = this.width / 2;
            firstHalf = secondHalf = iconFrame = true;
        } else if (firstHalfWidth < 2) {
            firstHalfWidth = this.width / 2;
            firstHalf = secondHalf = iconFrame = false;
        } else if (firstHalfWidth > this.width - 2) {
            firstHalfWidth = this.width / 2;
            firstHalf = secondHalf = true;
            iconFrame = false;
        } else {
            firstHalf = true;
            secondHalf = false;
            iconFrame = false;
        }
        int secondBarWidth = this.width - firstHalfWidth;
        int titleLeft = leftSide ? xo + this.x - this.width + 26 + 6 : xo + this.x;
        int backgroundHeight = titleBarHeight + descriptionHeight;
        if (!this.description.isEmpty()) {
            GuiDraw.nineSlice(
                "title_box",
                titleLeft,
                topSide ? titleBarBottom - backgroundHeight : titleTop,
                this.width,
                backgroundHeight);
        }
        if (firstHalf != secondHalf) {
            GuiDraw.nineSlicePart(
                box(firstHalf),
                200,
                titleBarHeight,
                0,
                0,
                titleLeft,
                titleTop,
                firstHalfWidth,
                titleBarHeight);
            GuiDraw.nineSlicePart(
                box(secondHalf),
                200,
                titleBarHeight,
                200 - secondBarWidth,
                0,
                titleLeft + firstHalfWidth,
                titleTop,
                secondBarWidth,
                titleBarHeight);
        } else {
            GuiDraw.nineSlice(box(firstHalf), titleLeft, titleTop, this.width, titleBarHeight);
        }
        GuiDraw.sprite(frameSprite(iconFrame), xo + this.x + 3, yo + this.y, 26, 26);
        int descriptionLeft = titleLeft + 5;
        if (leftSide) {
            lines(font, this.titleLines, descriptionLeft, titleTop + 9, 0xFFFFFF);
            if (progressText != null) {
                font.drawStringWithShadow(progressText, xo + this.x - progressWidth, titleTop + 9, 0xFFFFFF);
            }
        } else {
            lines(font, this.titleLines, xo + this.x + 32, titleTop + 9, 0xFFFFFF);
            if (progressText != null) {
                font.drawStringWithShadow(
                    progressText,
                    xo + this.x + this.width - progressWidth - 5,
                    titleTop + 9,
                    0xFFFFFF);
            }
        }
        lines(
            font,
            this.description,
            descriptionLeft,
            topSide ? titleTop - descriptionTextHeight + 1 : titleBarBottom,
            0x00FF00);
        GuiDraw.item(this.icon, xo + this.x + 8, yo + this.y + 5);
    }

    private static String box(boolean obtained) {
        return obtained ? "box_obtained" : "box_unobtained";
    }

    private static void lines(FontRenderer font, List<String> lines, int x, int y, int color) {
        for (int i = 0; i < lines.size(); i++) {
            font.drawStringWithShadow(lines.get(i), x, y + i * 9, color);
        }
    }

    boolean isMouseOver(int xo, int yo, int mouseX, int mouseY) {
        if (!shown()) {
            return false;
        }
        int x0 = xo + this.x;
        int y0 = yo + this.y;
        return mouseX >= x0 && mouseX <= x0 + 26 && mouseY >= y0 && mouseY <= y0 + 26;
    }

    void attachToParent(AdvancementTab tab) {
        if (this.parent == null && this.advancement.parent() != null) {
            this.parent = tab.getWidget(this.advancement.parent());
            if (this.parent != null) {
                this.parent.addChild(this);
            }
        }
    }
}
