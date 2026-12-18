package com.futureold.client.menu;

import java.io.BufferedReader;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.Calendar;
import java.util.List;
import java.util.Locale;
import java.util.Random;

import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.FontRenderer;
import net.minecraft.client.gui.GuiButton;
import net.minecraft.client.gui.GuiButtonLanguage;
import net.minecraft.client.resources.I18n;
import net.minecraft.util.ResourceLocation;

import org.lwjgl.input.Keyboard;
import org.lwjgl.opengl.GL11;

import com.futureold.FutureOld;
import com.google.common.base.Strings;
import com.google.common.collect.Lists;

import cpw.mods.fml.common.FMLCommonHandler;

/**
 * 26.4's title screen (TitleScreen, LogoRenderer, SplashRenderer, SplashManager) over 1.7.10's GuiMainMenu
 * (MixinGuiMainMenu: its buttons and actions, Forge's and other mods' stay): the panorama (Panorama26), the logo and
 * Java Edition below it, the splash of 26.4's texts/splashes.txt, and the buttons where 26.4 puts them — Singleplayer,
 * Multiplayer, then Minecraft Realms with Forge's Mods beside it, a row of icon buttons with the language one
 * (26.4's friends and accessibility buttons are not 1.7.10's and are left out: the language one keeps its middle
 * place), Options and Quit Game. The first title screen after the start fades its logo and widgets in (2 s, from
 * the second); the copyright stays text (26.4's opens a credits screen 1.7.10 does not have); bottom left are
 * Forge's brandings in place of 26.4's version line. Tab and the arrows move a keyboard focus over the buttons,
 * Enter and Space press the focused one, as 26.4.
 */
public final class TitleScreen26 {

    private static final ResourceLocation LOGO = title("minecraft");
    private static final ResourceLocation EASTER_EGG_LOGO = title("minceraft");
    private static final ResourceLocation EDITION = title("edition");
    private static final ResourceLocation SPLASHES = new ResourceLocation(FutureOld.MOD_ID, "texts/splashes.txt");
    private static final Random RANDOM = new Random();
    /** Gui: the first title screen after the game starts is TitleScreen(true): it fades in. */
    private static boolean started;

    private final boolean showEasterEgg = RANDOM.nextFloat() < 1.0E-4F;
    private boolean fading;
    private long fadeInStart;
    private String splash;
    private boolean splashChosen;
    private float widgetFade = 1.0F;
    private Button26 focused;

    public TitleScreen26() {
        this.fading = !started;
        started = true;
    }

    private static ResourceLocation title(String name) {
        return new ResourceLocation(FutureOld.MOD_ID, "textures/gui/title/" + name + ".png");
    }

    /**
     * init: 1.7.10's buttons, made 26.4's at 26.4's places. Returns the new reset-demo button (the screen keeps it) or
     * null.
     */
    @SuppressWarnings("unchecked")
    public GuiButton init(List<GuiButton> buttons, int width, int height, boolean demo) {
        if (!this.splashChosen) {
            this.splashChosen = true;
            this.splash = chooseSplash();
        }
        this.focused = null;
        int top = height / 4 + 48;
        // createNormalMenuOptions / createDemoMenuOptions return the last row of the top buttons
        int lastRow = demo ? top + 24 : top + 48;
        int icons = lastRow + 24;
        int options = icons + 24;
        GuiButton resetDemo = null;
        // Realms hidden (Hodgepodge's disableRealmsButton): Forge's Mods takes its whole row, as Realms in 26.4
        boolean realms = false;
        for (GuiButton b : buttons) {
            realms |= b.id == 14 && b.visible && b.getClass() == GuiButton.class;
        }
        for (int i = 0; i < buttons.size(); i++) {
            GuiButton b = buttons.get(i);
            Button26 n = null;
            if (b instanceof GuiButtonLanguage) {
                // the middle one of 26.4's three icon buttons
                n = Button26.Icon.language(b, horizontal(width, 2, 3, 20), icons);
            } else if (b.getClass() == GuiButton.class) {
                switch (b.id) {
                    case 1: // Singleplayer
                    case 11: // Play Demo World
                        n = Button26.of(b, width / 2 - 100, top, 200);
                        break;
                    case 2: // Multiplayer
                    case 12: // Reset Demo World
                        n = Button26.of(b, width / 2 - 100, top + 24, 200);
                        break;
                    case 14: // Minecraft Realms, with Forge's Mods on its right as 1.7.10's Forge puts it
                        n = Button26.of(b, width / 2 - 100, top + 48, 98);
                        break;
                    case 6: // Forge's Mods
                        n = realms ? Button26.of(b, width / 2 + 2, top + 48, 98)
                            : Button26.of(b, width / 2 - 100, top + 48, 200);
                        break;
                    case 0: // Options...
                        n = Button26.of(b, width / 2 - 100, options, 98);
                        break;
                    case 4: // Quit Game
                        n = Button26.of(b, width / 2 + 2, options, 98);
                        break;
                    default:
                        break;
                }
            }
            if (n != null) {
                buttons.set(i, n);
                if (n.id == 12) {
                    resetDemo = n;
                }
            }
        }
        return resetDemo;
    }

    /** TitleScreen.getHorizontalPosition: the place of button {@code current} (from 1) of a centered row. */
    private static int horizontal(int width, int current, int count, int buttonWidth) {
        int total = count * buttonWidth + (count - 1) * 4;
        return width / 2 - total / 2 + (current - 1) * (buttonWidth + 4);
    }

    /** SplashManager.getSplash: the day's, else one of the file's (and 1 in its count: the player IS YOU). */
    private static String chooseSplash() {
        Calendar c = Calendar.getInstance();
        int month = c.get(Calendar.MONTH) + 1, day = c.get(Calendar.DAY_OF_MONTH);
        if (month == 12 && day == 24) {
            return "Merry X-mas!";
        }
        if (month == 1 && day == 1) {
            return "Happy new year!";
        }
        if (month == 10 && day == 31) {
            return "OOoooOOOoooo! Spooky!";
        }
        List<String> splashes = new ArrayList<>();
        Minecraft mc = Minecraft.getMinecraft();
        try (BufferedReader r = new BufferedReader(
            new InputStreamReader(
                mc.getResourceManager()
                    .getResource(SPLASHES)
                    .getInputStream(),
                StandardCharsets.UTF_8))) {
            String line;
            while ((line = r.readLine()) != null) {
                line = line.trim();
                if (line.hashCode() != 125780783) {
                    splashes.add(line);
                }
            }
        } catch (Exception e) {
            return null;
        }
        if (splashes.isEmpty()) {
            return null;
        }
        if (mc.getSession() != null && RANDOM.nextInt(splashes.size()) == 42) {
            return mc.getSession()
                .getUsername()
                .toUpperCase(Locale.ROOT) + " IS YOU";
        }
        return splashes.get(RANDOM.nextInt(splashes.size()));
    }

    /** The fade of this frame (its widgets take it) and the panorama, before the widgets. */
    public void drawBackground(List<GuiButton> buttons, int width, int height, int mouseX, int mouseY) {
        Menu26.trackMouse(mouseX, mouseY);
        if (this.fadeInStart == 0L && this.fading) {
            this.fadeInStart = Minecraft.getSystemTime();
        }
        this.widgetFade = 1.0F;
        if (this.fading) {
            float fade = (Minecraft.getSystemTime() - this.fadeInStart) / 2000.0F;
            if (fade > 1.0F) {
                this.fading = false;
            } else {
                fade = Math.max(0.0F, Math.min(1.0F, fade));
                // Mth.clampedMap(fade, 0.5, 1, 0, 1)
                this.widgetFade = Math.max(0.0F, Math.min(1.0F, (fade - 0.5F) / 0.5F));
            }
        }
        for (GuiButton b : buttons) {
            if (b instanceof Button26) {
                ((Button26) b).alpha = this.widgetFade;
                ((Button26) b).focused = b == this.focused;
            }
        }
        GL11.glDisable(GL11.GL_ALPHA_TEST);
        Panorama26.render(width, height);
        GL11.glEnable(GL11.GL_ALPHA_TEST);
    }

    /** After the widgets: the copyright, the logo, the splash and the brandings, faded with the widgets. */
    public void drawForeground(FontRenderer font, int width, int height) {
        String copyright = I18n.format("title.credits");
        Menu26.text(font, copyright, width - font.getStringWidth(copyright) - 2, height - 10, 0xFFFFFF, this.widgetFade);
        // LogoRenderer: the logo 256 by 44 of its 256 by 64 at 30, Java Edition 128 by 14 of 128 by 16 overlapping it by 7
        Menu26.stretch(
            this.showEasterEgg ? EASTER_EGG_LOGO : LOGO,
            width / 2 - 128,
            30,
            256,
            44,
            1.0D,
            44.0D / 64.0D,
            this.widgetFade);
        Menu26.stretch(EDITION, width / 2 - 64, 30 + 44 - 7, 128, 14, 1.0D, 14.0D / 16.0D, this.widgetFade);
        if (this.splash != null) {
            int textWidth = font.getStringWidth(this.splash);
            float phase = 1.8F
                - Math.abs((float) Math.sin((Minecraft.getSystemTime() % 1000L) / 1000.0F * (float) Math.PI * 2.0F) * 0.1F);
            float scale = phase * 100.0F / (textWidth + 32);
            GL11.glPushMatrix();
            GL11.glTranslatef(width / 2.0F + 123.0F, 69.0F, 0.0F);
            GL11.glRotatef(-20.0F, 0.0F, 0.0F, 1.0F);
            GL11.glScalef(scale, scale, scale);
            Menu26.text(font, this.splash, -textWidth / 2, -8, 0xFFFF00, this.widgetFade);
            GL11.glPopMatrix();
        }
        List<String> brandings = Lists.reverse(
            FMLCommonHandler.instance()
                .getBrandings(true));
        for (int i = 0; i < brandings.size(); i++) {
            String brd = brandings.get(i);
            if (!Strings.isNullOrEmpty(brd)) {
                Menu26.text(font, brd, 2, height - (10 + i * (font.FONT_HEIGHT + 1)), 0xFFFFFF, this.widgetFade);
            }
        }
        GL11.glColor4f(1.0F, 1.0F, 1.0F, 1.0F);
    }

    /** The language button's tooltip (options.language.tooltip) while it is highlighted. */
    public void drawTooltips(List<GuiButton> buttons, FontRenderer font, int mouseX, int mouseY, int width, int height) {
        if (this.widgetFade < 1.0F) {
            return;
        }
        for (GuiButton b : buttons) {
            if (b instanceof Button26.Icon && b.visible && ((Button26) b).isHighlighted(mouseX, mouseY)) {
                int x = Menu26.keyboard ? b.xPosition : mouseX, y = Menu26.keyboard ? b.yPosition + b.height + 12 : mouseY;
                Menu26.tooltip(font, I18n.format("options.language.tooltip"), x, y, width, height);
            }
        }
    }

    /**
     * keyPressed: Tab and Shift+Tab, the arrows (the keyboard is then the last input), Enter and Space on the focused
     * button. Returns the button to press, or null.
     */
    public GuiButton key(List<GuiButton> buttons, int keyCode, int width, int height) {
        List<Button26> order = new ArrayList<>();
        List<int[]> rects = new ArrayList<>();
        for (GuiButton b : buttons) {
            if (b instanceof Button26) {
                order.add((Button26) b);
                rects.add(new int[] { b.xPosition, b.yPosition, b.width, b.height });
            }
        }
        boolean[] can = new boolean[order.size()];
        for (int i = 0; i < can.length; i++) {
            can[i] = order.get(i).visible && order.get(i).enabled;
        }
        int current = this.focused == null ? -1 : order.indexOf(this.focused);
        if (keyCode == Keyboard.KEY_TAB) {
            Menu26.keyboard = true;
            int next = Navigation26
                .tab(can, current, Keyboard.isKeyDown(Keyboard.KEY_LSHIFT) || Keyboard.isKeyDown(Keyboard.KEY_RSHIFT));
            this.focused = next < 0 ? null : order.get(next);
        } else if (keyCode == Keyboard.KEY_UP || keyCode == Keyboard.KEY_DOWN
            || keyCode == Keyboard.KEY_LEFT
            || keyCode == Keyboard.KEY_RIGHT) {
                Menu26.keyboard = true;
                int dir = keyCode == Keyboard.KEY_UP ? Navigation26.UP
                    : keyCode == Keyboard.KEY_DOWN ? Navigation26.DOWN
                        : keyCode == Keyboard.KEY_LEFT ? Navigation26.LEFT : Navigation26.RIGHT;
                int next = Navigation26.arrow(rects, can, current, dir, width, height);
                if (next >= 0) {
                    this.focused = order.get(next);
                }
            } else if ((keyCode == Keyboard.KEY_RETURN || keyCode == Keyboard.KEY_NUMPADENTER
                || keyCode == Keyboard.KEY_SPACE) && this.focused != null
                && this.focused.enabled
                && this.focused.visible) {
                    return this.focused;
                }
        return null;
    }

    /** A click: the mouse is the last input, and a button it presses takes the focus (ContainerEventHandler). */
    public void mouseClicked(List<GuiButton> buttons, int x, int y, int button) {
        Menu26.keyboard = false;
        if (button != 0) {
            return;
        }
        for (GuiButton b : buttons) {
            if (b instanceof Button26 && b.enabled && b.visible && ((Button26) b).isMouseOver(x, y)) {
                this.focused = (Button26) b;
                return;
            }
        }
    }
}
