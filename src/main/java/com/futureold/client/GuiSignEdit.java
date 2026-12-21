package com.futureold.client;

import net.minecraft.client.gui.GuiButton;
import net.minecraft.client.gui.GuiScreen;
import net.minecraft.client.renderer.Tessellator;
import net.minecraft.client.renderer.texture.TextureMap;
import net.minecraft.client.resources.I18n;
import net.minecraft.util.ChatAllowedCharacters;
import net.minecraft.util.IIcon;
import net.minecraft.util.ResourceLocation;

import org.lwjgl.input.Keyboard;
import org.lwjgl.opengl.GL11;

import com.futureold.FutureOld;
import com.futureold.block.BakedModels;
import com.futureold.block.BlockModSign;
import com.futureold.block.TileModSign;
import com.futureold.network.SignNet;

/** Sign editor: the sign shown big, multi-line text editing with mouse, keys, selection and clipboard. */
final class GuiSignEdit extends GuiScreen {

    /** 26.3's text scales of the editors, and where the text's middle is. */
    private static final float SIGN_TEXT_SCALE = 0.9765628F;
    private static final float HANGING_SCALE = 4.5F;
    private static final int TEXT_Y = 90;

    private final TileModSign sign;
    private final BlockModSign block;
    private final boolean front;
    private final String[] lines = new String[4];
    /** The caret (line, letter) and the selection's other end (the same place: none). */
    private int line;
    private int pos;
    private int selLine;
    private int selPos;
    private int frame;

    GuiSignEdit(TileModSign sign, BlockModSign block, boolean front) {
        this.sign = sign;
        this.block = block;
        this.front = front;
        System.arraycopy(sign.side(front).lines, 0, this.lines, 0, 4);
        moveTo(0, this.lines[0].length(), false);
    }

    private boolean hanging() {
        return this.block.isHanging();
    }

    private int lineHeight() {
        return hanging() ? 9 : 10;
    }

    private int maxWidth() {
        return hanging() ? 60 : 90;
    }

    @Override
    @SuppressWarnings("unchecked")
    public void initGui() {
        Keyboard.enableRepeatEvents(true);
        this.buttonList.clear();
        this.buttonList.add(new GuiButton(0, this.width / 2 - 100, this.height / 4 + 144, I18n.format("gui.done")));
    }

    @Override
    public void onGuiClosed() {
        Keyboard.enableRepeatEvents(false);
        SignNet.sendText(this.sign.xCoord, this.sign.yCoord, this.sign.zCoord, this.front, this.lines);
    }

    @Override
    public void updateScreen() {
        this.frame++;
    }

    @Override
    protected void actionPerformed(GuiButton button) {
        if (button.id == 0) {
            this.mc.displayGuiScreen(null);
        }
    }

    // ------------------------------------------------------------------ the caret and the selection

    private boolean selecting() {
        return this.line != this.selLine || this.pos != this.selPos;
    }

    /** The selection's start and end, as {line, letter, line, letter}. */
    private int[] selection() {
        boolean caretFirst = this.line < this.selLine || this.line == this.selLine && this.pos < this.selPos;
        return caretFirst ? new int[] { this.line, this.pos, this.selLine, this.selPos }
            : new int[] { this.selLine, this.selPos, this.line, this.pos };
    }

    /** Moves the caret; with shift held the selection grows, else it goes. */
    private void moveTo(int line, int pos, boolean shift) {
        this.line = Math.max(0, Math.min(3, line));
        this.pos = Math.max(0, Math.min(this.lines[this.line].length(), pos));
        if (!shift) {
            this.selLine = this.line;
            this.selPos = this.pos;
        }
        this.frame = 0;
    }

    /** The letter of a line nearest to a place (in the text's pixels, from the line's middle). */
    private int letterAt(int line, float x) {
        String s = this.lines[line];
        float left = -this.fontRendererObj.getStringWidth(s) / 2.0F;
        int best = 0;
        float dist = Float.MAX_VALUE;
        for (int i = 0; i <= s.length(); i++) {
            float d = Math.abs(left + this.fontRendererObj.getStringWidth(s.substring(0, i)) - x);
            if (d < dist) {
                dist = d;
                best = i;
            }
        }
        return best;
    }

    /** Where a letter of a line is, from the line's middle. */
    private float xOf(int line, int pos) {
        String s = this.lines[line];
        return -this.fontRendererObj.getStringWidth(s) / 2.0F
            + this.fontRendererObj.getStringWidth(s.substring(0, pos));
    }

    /** Takes the selected text out; the caret at its start. */
    private void deleteSelection() {
        int[] sel = selection();
        if (sel[0] == sel[2]) {
            String s = this.lines[sel[0]];
            this.lines[sel[0]] = s.substring(0, sel[1]) + s.substring(sel[3]);
        } else {
            this.lines[sel[0]] = this.lines[sel[0]].substring(0, sel[1]);
            for (int l = sel[0] + 1; l < sel[2]; l++) {
                this.lines[l] = "";
            }
            this.lines[sel[2]] = this.lines[sel[2]].substring(sel[3]);
        }
        moveTo(sel[0], sel[1], false);
    }

    private String selectedText() {
        int[] sel = selection();
        if (sel[0] == sel[2]) {
            return this.lines[sel[0]].substring(sel[1], sel[3]);
        }
        StringBuilder b = new StringBuilder(this.lines[sel[0]].substring(sel[1]));
        for (int l = sel[0] + 1; l < sel[2]; l++) {
            b.append('\n')
                .append(this.lines[l]);
        }
        return b.append('\n')
            .append(this.lines[sel[2]], 0, sel[3])
            .toString();
    }

    /** Text put in at the caret (over the selection): a new line goes on to the next line; what does not fit, not. */
    private void insert(String text) {
        if (selecting()) {
            deleteSelection();
        }
        for (char c : text.toCharArray()) {
            if (c == '\n') {
                if (this.line < 3) {
                    moveTo(this.line + 1, this.lines[this.line + 1].length(), false);
                }
                continue;
            }
            if (!ChatAllowedCharacters.isAllowedCharacter(c)) {
                continue;
            }
            String s = this.lines[this.line];
            String t = s.substring(0, this.pos) + c + s.substring(this.pos);
            if (this.fontRendererObj.getStringWidth(t) <= maxWidth()) {
                this.lines[this.line] = t;
                moveTo(this.line, this.pos + 1, false);
            }
        }
    }

    @Override
    protected void keyTyped(char c, int key) {
        boolean shift = isShiftKeyDown();
        if (isCtrlKeyDown()) {
            if (key == Keyboard.KEY_A) {
                this.selLine = 0;
                this.selPos = 0;
                moveTo(3, this.lines[3].length(), true);
                return;
            }
            if (key == Keyboard.KEY_C || key == Keyboard.KEY_X) {
                if (selecting()) {
                    setClipboardString(selectedText());
                    if (key == Keyboard.KEY_X) {
                        deleteSelection();
                    }
                }
                return;
            }
            if (key == Keyboard.KEY_V) {
                insert(getClipboardString());
                return;
            }
        }
        switch (key) {
            case Keyboard.KEY_ESCAPE:
                this.mc.displayGuiScreen(null);
                return;
            case Keyboard.KEY_LEFT:
                if (selecting() && !shift) {
                    int[] sel = selection();
                    moveTo(sel[0], sel[1], false);
                } else if (this.pos > 0) {
                    moveTo(this.line, this.pos - 1, shift);
                } else if (this.line > 0) {
                    moveTo(this.line - 1, this.lines[this.line - 1].length(), shift);
                }
                return;
            case Keyboard.KEY_RIGHT:
                if (selecting() && !shift) {
                    int[] sel = selection();
                    moveTo(sel[2], sel[3], false);
                } else if (this.pos < this.lines[this.line].length()) {
                    moveTo(this.line, this.pos + 1, shift);
                } else if (this.line < 3) {
                    moveTo(this.line + 1, 0, shift);
                }
                return;
            case Keyboard.KEY_UP:
                if (this.line > 0) {
                    moveTo(this.line - 1, letterAt(this.line - 1, xOf(this.line, this.pos)), shift);
                }
                return;
            case Keyboard.KEY_DOWN:
                if (this.line < 3) {
                    moveTo(this.line + 1, letterAt(this.line + 1, xOf(this.line, this.pos)), shift);
                }
                return;
            case Keyboard.KEY_RETURN:
            case Keyboard.KEY_NUMPADENTER:
                moveTo((this.line + 1) & 3, this.lines[(this.line + 1) & 3].length(), false);
                return;
            case Keyboard.KEY_HOME:
                moveTo(this.line, 0, shift);
                return;
            case Keyboard.KEY_END:
                moveTo(this.line, this.lines[this.line].length(), shift);
                return;
            case Keyboard.KEY_BACK:
                if (selecting()) {
                    deleteSelection();
                } else if (this.pos > 0) {
                    String s = this.lines[this.line];
                    this.lines[this.line] = s.substring(0, this.pos - 1) + s.substring(this.pos);
                    moveTo(this.line, this.pos - 1, false);
                }
                return;
            case Keyboard.KEY_DELETE:
                if (selecting()) {
                    deleteSelection();
                } else if (this.pos < this.lines[this.line].length()) {
                    String s = this.lines[this.line];
                    this.lines[this.line] = s.substring(0, this.pos) + s.substring(this.pos + 1);
                }
                return;
            default:
                if (ChatAllowedCharacters.isAllowedCharacter(c)) {
                    insert(String.valueOf(c));
                }
        }
    }

    /** The mouse over the text: the line and the letter under it, or null away from it. */
    private int[] textAt(int mouseX, int mouseY) {
        float scale = hanging() ? 1.0F : SIGN_TEXT_SCALE;
        float tx = (mouseX - this.width / 2.0F) / scale;
        float ty = (mouseY - TEXT_Y) / scale;
        int h = lineHeight();
        int l = (int) Math.floor((ty + h * 2) / h);
        if (l < 0 || l > 3 || Math.abs(tx) > maxWidth() / 2.0F + 8) {
            return null;
        }
        return new int[] { l, letterAt(l, tx) };
    }

    @Override
    protected void mouseClicked(int mouseX, int mouseY, int button) {
        super.mouseClicked(mouseX, mouseY, button);
        int[] at = button == 0 ? textAt(mouseX, mouseY) : null;
        if (at != null) {
            moveTo(at[0], at[1], isShiftKeyDown());
        }
    }

    @Override
    protected void mouseClickMove(int mouseX, int mouseY, int button, long time) {
        int[] at = button == 0 ? textAt(mouseX, mouseY) : null;
        if (at != null) {
            moveTo(at[0], at[1], true);
        }
    }

    // ------------------------------------------------------------------ drawing

    @Override
    public void drawScreen(int mouseX, int mouseY, float partial) {
        drawDefaultBackground();
        drawCenteredString(this.fontRendererObj, I18n.format("sign.edit"), this.width / 2, 40, 0xFFFFFF);
        if (hanging()) {
            drawHanging();
        } else {
            drawSign();
        }
        drawText();
        super.drawScreen(mouseX, mouseY, partial);
    }

    /** The sign's 26.3 model (standing, or on a wall), front on, its text's middle at TEXT_Y. */
    private void drawSign() {
        int meta = this.block.isWall() ? this.block.variants()
            .withVariant(
                this.block.variants()
                    .index(this.sign.getBlockMetadata()),
                0)
            : 0;
        float s = SIGN_TEXT_SCALE / 0.010416667F;
        // The text's origin is 0.8333 up the block (5/6 lower on a wall sign)
        float originY = this.block.isWall() ? 0.8333333F - 0.3125F : 0.8333333F;
        GL11.glPushMatrix();
        GL11.glTranslatef(this.width / 2.0F, TEXT_Y, 50.0F);
        GL11.glScalef(s, -s, s);
        GL11.glTranslatef(-0.5F, -originY, this.block.isWall() ? -0.0625F : -0.5F);
        GL11.glDisable(GL11.GL_CULL_FACE);
        GL11.glColor4f(1.0F, 1.0F, 1.0F, 1.0F);
        this.mc.getTextureManager()
            .bindTexture(TextureMap.locationBlocksTexture);
        Tessellator t = Tessellator.instance;
        t.startDrawingQuads();
        for (float[] q : BakedModels.quads(this.block.modelName(), meta)) {
            IIcon icon = BakedModels.icon((int) q[0]);
            for (int i = 0; i < 4; i++) {
                int o = 3 + i * 5;
                t.addVertexWithUV(
                    q[o],
                    q[o + 1],
                    q[o + 2],
                    icon.getInterpolatedU(q[o + 3]),
                    icon.getInterpolatedV(q[o + 4]));
            }
        }
        t.draw();
        GL11.glEnable(GL11.GL_CULL_FACE);
        GL11.glPopMatrix();
    }

    /** 26.3's hanging sign picture (16 x 16, 4.5 times), its board under the text. */
    private void drawHanging() {
        String wood = this.block.woodOf(this.sign.getBlockMetadata());
        this.mc.getTextureManager()
            .bindTexture(new ResourceLocation(FutureOld.MOD_ID, "textures/gui/hanging_signs/" + wood + ".png"));
        GL11.glColor4f(1.0F, 1.0F, 1.0F, 1.0F);
        float size = 16 * HANGING_SCALE;
        float x0 = this.width / 2.0F - size / 2;
        float y0 = TEXT_Y + 4.5F - 11 * HANGING_SCALE;
        Tessellator t = Tessellator.instance;
        t.startDrawingQuads();
        t.addVertexWithUV(x0, y0 + size, 0, 0, 1);
        t.addVertexWithUV(x0 + size, y0 + size, 0, 1, 1);
        t.addVertexWithUV(x0 + size, y0, 0, 1, 0);
        t.addVertexWithUV(x0, y0, 0, 0, 0);
        t.draw();
    }

    /** Draws the lines, the blinking caret and the selection. */
    private void drawText() {
        int color = TileModSign.TEXT_COLORS[this.sign.side(this.front).color];
        int h = lineHeight();
        float scale = hanging() ? 1.0F : SIGN_TEXT_SCALE;
        GL11.glPushMatrix();
        GL11.glTranslatef(this.width / 2.0F, TEXT_Y, 100.0F);
        GL11.glScalef(scale, scale, 1.0F);
        for (int i = 0; i < 4; i++) {
            String s = this.lines[i];
            int w = this.fontRendererObj.getStringWidth(s);
            this.fontRendererObj.drawString(s, -w / 2, i * h - h * 2, color);
        }
        if (this.frame / 6 % 2 == 0) {
            int cx = (int) xOf(this.line, this.pos);
            int cy = this.line * h - h * 2;
            if (this.pos == this.lines[this.line].length()) {
                this.fontRendererObj.drawString("_", cx, cy, color);
            } else {
                drawRect(cx, cy - 1, cx + 1, cy + 9, 0xFF000000 | color);
            }
        }
        if (selecting()) {
            int[] sel = selection();
            for (int l = sel[0]; l <= sel[2]; l++) {
                int from = l == sel[0] ? sel[1] : 0;
                int to = l == sel[2] ? sel[3] : this.lines[l].length();
                if (from != to) {
                    invert((int) xOf(l, from), l * h - h * 2 - 1, (int) xOf(l, to), l * h - h * 2 + 9);
                }
            }
        }
        GL11.glPopMatrix();
    }

    /** Vanilla's text field selection: a blue box inverting what is under it. */
    private static void invert(int x0, int y0, int x1, int y1) {
        Tessellator t = Tessellator.instance;
        GL11.glColor4f(0.0F, 0.0F, 255.0F, 255.0F);
        GL11.glDisable(GL11.GL_TEXTURE_2D);
        GL11.glEnable(GL11.GL_COLOR_LOGIC_OP);
        GL11.glLogicOp(GL11.GL_OR_REVERSE);
        t.startDrawingQuads();
        t.addVertex(x0, y1, 0.0D);
        t.addVertex(x1, y1, 0.0D);
        t.addVertex(x1, y0, 0.0D);
        t.addVertex(x0, y0, 0.0D);
        t.draw();
        GL11.glDisable(GL11.GL_COLOR_LOGIC_OP);
        GL11.glEnable(GL11.GL_TEXTURE_2D);
        GL11.glColor4f(1.0F, 1.0F, 1.0F, 1.0F);
    }

}
