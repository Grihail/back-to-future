package com.futureold.client;

import java.awt.image.BufferedImage;
import java.io.IOException;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.io.Reader;
import java.lang.reflect.Method;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Random;

import javax.imageio.ImageIO;

import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.FontRenderer;
import net.minecraft.client.resources.IResourceManager;
import net.minecraft.client.resources.LanguageManager;
import net.minecraft.util.ResourceLocation;

import org.apache.logging.log4j.LogManager;
import org.lwjgl.opengl.GL11;

import com.futureold.ModConfig;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import com.gtnewhorizons.angelica.config.FontConfig;

/**
 * 26.4's default font in 1.7.10's FontRenderer (MixinFontRenderer26): a letter comes from 26.4's sheets (Latin with
 * accents, Greek, Cyrillic and so on; font/default.json says where), and only what they do not have from Unifont, which
 * lies in 1.7.10's unicode pages (tools/blocks/fonts.py). Bold, slanted, struck and underlined as 26.4's
 * BakedSheetGlyph. Angelica draws text itself with the same sheets and pages; its renderer is left alone.
 */
public final class Fonts26 {

    private static final ResourceLocation DEFAULT = new ResourceLocation("futureold", "font/default.json");
    private static final String PAGE = "textures/font/unicode_page_";
    private static final String CODES = "0123456789abcdefklmnor";
    /** 1.7.10 stops short of the edge of a glyph, so that the next cell never shows. */
    private static final float INSET = 0.01F;

    /** What the mixin gives of its FontRenderer. */
    public interface Canvas {

        void futureold$bind(ResourceLocation texture);

        void futureold$color(float r, float g, float b, float a);

        int futureold$colorCode(int index);

        /** The columns of a Unifont glyph: left << 4 | right; 0 if there is none. */
        int futureold$columns(char c);
    }

    private static final class Glyph {

        final ResourceLocation texture;
        /** In the texture, 0..1. */
        final float u0, v0, u1, v1;
        final float width, height, top;
        final int advance;

        Glyph(ResourceLocation texture, float u0, float v0, float u1, float v1, float width, float height, float top,
            int advance) {
            this.texture = texture;
            this.u0 = u0;
            this.v0 = v0;
            this.u1 = u1;
            this.v1 = v1;
            this.width = width;
            this.height = height;
            this.top = top;
            this.advance = advance;
        }
    }

    /** The sheets' letters, and those of each width for the obfuscated text. */
    private static final class Table {

        final Glyph[] glyphs = new Glyph[65536];
        final Map<Integer, List<Glyph>> byAdvance = new HashMap<>();
    }

    private static final Table NONE = new Table();
    private static final ResourceLocation[] PAGES = new ResourceLocation[256];
    private static final Map<ResourceLocation, ResourceLocation> JAPANESE = new HashMap<>();
    private static final Map<Class<?>, Boolean> PLAIN = new HashMap<>();
    private static Table table;
    private static Boolean angelica;

    private Fonts26() {}

    /** Angelica's own text renderer is on (a setting of its own). */
    private static boolean angelica() {
        if (angelica == null) {
            boolean found = false;
            for (Class<?> c : FontRenderer.class.getInterfaces()) {
                found |= c.getName()
                    .endsWith("angelica.mixins.interfaces.FontRendererAccessor");
            }
            angelica = found;
        }
        return angelica;
    }

    /**
     * Are letters beyond ASCII drawn from 26.4's sheets? Then a language does not turn the whole game to Unifont, as
     * 1.7.10 did with Russian, Greek, Chinese..: only the option "Force Unicode Font" does.
     */
    public static boolean modern() {
        return angelica() ? Angelica.modernFont() : table() != NONE;
    }

    /** Angelica's classes: loaded only with it. */
    private static final class Angelica {

        static boolean modernFont() {
            return FontConfig.enableModernFont;
        }
    }

    /** Does this renderer draw the default font, with no letters of its own (other mods' subclasses)? */
    private static boolean isDefault(FontRenderer font, ResourceLocation texture) {
        return "textures/font/ascii.png".equals(texture.getResourcePath()) && plain(font.getClass());
    }

    private static boolean plain(Class<?> type) {
        if (type == FontRenderer.class) {
            return true;
        }
        synchronized (PLAIN) {
            return PLAIN.computeIfAbsent(type, Fonts26::inherits);
        }
    }

    /** The loading screen's renderer (FML, another thread) and those that draw or measure a letter themselves: no. */
    private static boolean inherits(Class<?> type) {
        if (type.getName()
            .contains("Splash")) {
            return false;
        }
        try {
            for (Class<?> c = type; c != FontRenderer.class; c = c.getSuperclass()) {
                for (Method m : c.getDeclaredMethods()) {
                    Class<?>[] p = m.getParameterTypes();
                    if (p.length == 2 && p[1] == boolean.class && m.getReturnType() == float.class
                        || p.length == 1 && p[0] == char.class) {
                        return false;
                    }
                }
            }
            return true;
        } catch (LinkageError e) {
            return false;
        }
    }

    /** The resources were loaded anew. */
    public static void reset(FontRenderer font) {
        if (plain(font.getClass())) {
            table = null;
            JAPANESE.clear();
        }
    }

    private static Table table() {
        if (!ModConfig.modernInterface) {
            return NONE; // 1.7.10's interface, its font too
        }
        if (table == null) {
            try {
                table = load(
                    Minecraft.getMinecraft()
                        .getResourceManager());
            } catch (IOException | RuntimeException e) {
                LogManager.getLogger("futureold")
                    .warn("No 26.4 font, 1.7.10's is used", e);
                table = NONE;
            }
        }
        return table;
    }

    /** 26.4's BitmapProvider: a letter is as wide as its ink, the first sheet that has it wins. */
    private static Table load(IResourceManager resources) throws IOException {
        JsonObject json;
        try (Reader in = new InputStreamReader(
            resources.getResource(DEFAULT)
                .getInputStream(),
            StandardCharsets.UTF_8)) {
            json = new JsonParser().parse(in)
                .getAsJsonObject();
        }
        Table t = new Table();
        for (JsonElement e : json.getAsJsonArray("providers")) {
            JsonObject p = e.getAsJsonObject();
            ResourceLocation file = new ResourceLocation(
                p.get("file")
                    .getAsString());
            ResourceLocation texture = new ResourceLocation(
                file.getResourceDomain(),
                "textures/" + file.getResourcePath());
            BufferedImage img;
            try (InputStream in = resources.getResource(texture)
                .getInputStream()) {
                img = ImageIO.read(in);
            }
            int w = img.getWidth();
            int h = img.getHeight();
            int[] argb = img.getRGB(0, 0, w, h, null, 0, w);
            int rows = p.getAsJsonArray("chars")
                .size();
            int cellW = w / p.getAsJsonArray("chars")
                .get(0)
                .getAsString()
                .codePoints()
                .toArray().length;
            int cellH = h / rows;
            float scale = (p.has("height") ? p.get("height")
                .getAsInt() : 8) / (float) cellH;
            int ascent = p.get("ascent")
                .getAsInt();
            for (int row = 0; row < rows; row++) {
                int[] line = p.getAsJsonArray("chars")
                    .get(row)
                    .getAsString()
                    .codePoints()
                    .toArray();
                for (int col = 0; col < line.length; col++) {
                    int c = line[col];
                    // 1.7.10 draws a string char by char: no letters above U+FFFF
                    if (c == 0 || c == ' ' || c > 0xFFFF || t.glyphs[c] != null) {
                        continue;
                    }
                    int x = col * cellW;
                    int y = row * cellH;
                    int ink = ink(argb, w, x, y, cellW, cellH);
                    Glyph g = new Glyph(
                        texture,
                        x / (float) w,
                        y / (float) h,
                        (x + cellW - INSET) / w,
                        (y + cellH - INSET) / h,
                        (cellW - INSET) * scale,
                        (cellH - INSET) * scale,
                        7 - ascent,
                        (int) (0.5D + ink * scale) + 1);
                    t.glyphs[c] = g;
                    t.byAdvance.computeIfAbsent(g.advance, k -> new ArrayList<>())
                        .add(g);
                }
            }
        }
        return t;
    }

    private static int ink(int[] argb, int w, int x, int y, int cellW, int cellH) {
        for (int i = cellW - 1; i >= 0; i--) {
            for (int j = 0; j < cellH; j++) {
                if (argb[(y + j) * w + x + i] >>> 24 != 0) {
                    return i + 1;
                }
            }
        }
        return 0;
    }

    /** Is this letter drawn from Unifont (its outline and shadow are half as far)? */
    public static boolean isUnifont(FontRenderer font, char c) {
        return c != ' ' && (font.getUnicodeFlag() || table() != NONE && table().glyphs[c] == null);
    }

    /** The width of a letter as drawn here, or -1: 1.7.10's (or Angelica's) own. */
    public static int width(FontRenderer font, ResourceLocation texture, char c) {
        if (c == 167 || angelica() || !isDefault(font, texture) || table() == NONE) {
            return -1;
        }
        if (c == ' ') {
            return 4;
        }
        if (c == 0x200C) {
            return 0;
        }
        Glyph g = font.getUnicodeFlag() ? null : table().glyphs[c];
        return g != null ? g.advance : unifontAdvance(((Canvas) font).futureold$columns(c));
    }

    private static int unifontAdvance(int columns) {
        return columns == 0 ? 0 : ((columns & 15) + 1 - (columns >> 4)) / 2 + 1;
    }

    /** Can this renderer's text be drawn here? Without Angelica's renderer, and for what it leaves to 1.7.10's. */
    public static boolean draws(FontRenderer font, ResourceLocation texture) {
        return isDefault(font, texture) && table() != NONE && (!angelica() || Angelica.modernFont());
    }

    /** FontRenderer.renderStringAtPos, at x, y in the color r, g, b; returns where the text ends. */
    public static float draw(FontRenderer font, String text, boolean shadow, float x, float y, float r, float g,
        float b, float a) {
        return new Drawing(font, shadow, y, r, g, b, a).draw(text, x);
    }

    private static final class Drawing {

        private final FontRenderer font;
        private final Canvas canvas;
        private final boolean shadow;
        private final float y;
        private final float r, g, b, a;
        private float cr, cg, cb;
        private boolean random, bold, strike, underline, italic;
        /** The texture of the quads being drawn, null if none are. */
        private ResourceLocation open;
        /** Lines over the text: left, top, right, bottom, red, green, blue. */
        private List<float[]> lines;

        Drawing(FontRenderer font, boolean shadow, float y, float r, float g, float b, float a) {
            this.font = font;
            this.canvas = (Canvas) font;
            this.shadow = shadow;
            this.y = y;
            this.r = this.cr = r;
            this.g = this.cg = g;
            this.b = this.cb = b;
            this.a = a;
        }

        float draw(String text, float x) {
            Table t = table();
            boolean unicode = this.font.getUnicodeFlag();
            boolean first = true;
            for (int i = 0; i < text.length(); i++) {
                char c = text.charAt(i);
                if (c == 167 && i + 1 < text.length()) {
                    style(CODES.indexOf(Character.toLowerCase(text.charAt(++i))));
                    continue;
                }
                int advance;
                if (c == ' ') {
                    advance = 4;
                } else if (c == 0x200C) {
                    advance = 0;
                } else {
                    Glyph glyph = unicode ? null : t.glyphs[c];
                    advance = glyph != null ? sheet(t, glyph, x) : unifont(c, x);
                }
                if (this.bold && advance > 0) {
                    advance++;
                }
                if (advance > 0 && (this.strike || this.underline)) {
                    float left = first ? x - 1.0F : x;
                    if (this.strike) {
                        line(left, this.y + 3.5F, x + advance);
                    }
                    if (this.underline) {
                        line(left, this.y + 8.0F, x + advance);
                    }
                }
                x += advance;
                first = false;
            }
            end();
            drawLines();
            return x;
        }

        private void style(int code) {
            switch (code) {
                case 16:
                    this.random = true;
                    return;
                case 17:
                    this.bold = true;
                    return;
                case 18:
                    this.strike = true;
                    return;
                case 19:
                    this.underline = true;
                    return;
                case 20:
                    this.italic = true;
                    return;
                default:
                    this.random = this.bold = this.strike = this.underline = this.italic = false;
            }
            if (code == 21) {
                this.cr = this.r;
                this.cg = this.g;
                this.cb = this.b;
            } else {
                int rgb = this.canvas.futureold$colorCode((code < 0 ? 15 : code) + (this.shadow ? 16 : 0));
                this.cr = (rgb >> 16 & 255) / 255.0F;
                this.cg = (rgb >> 8 & 255) / 255.0F;
                this.cb = (rgb & 255) / 255.0F;
            }
            end();
            this.canvas.futureold$color(this.cr, this.cg, this.cb, this.a);
        }

        private int sheet(Table t, Glyph glyph, float x) {
            if (this.random) {
                List<Glyph> same = t.byAdvance.get(glyph.advance);
                glyph = same.get(this.font.fontRandom.nextInt(same.size()));
            }
            begin(glyph.texture);
            for (int k = 0; k < (this.bold ? 2 : 1); k++) {
                quad(
                    x + k,
                    this.y + glyph.top,
                    glyph.top,
                    glyph.width,
                    glyph.height,
                    glyph.u0,
                    glyph.v0,
                    glyph.u1,
                    glyph.v1);
            }
            return glyph.advance;
        }

        /** A letter of Unifont: twice as fine, so its shadow and its second, bold print are half a pixel away. */
        private int unifont(char c, float x) {
            int columns = this.canvas.futureold$columns(c);
            if (columns == 0) {
                return 0;
            }
            int advance = unifontAdvance(columns);
            if (this.random) {
                Random rnd = this.font.fontRandom;
                for (int k = 0; k < 64; k++) {
                    char other = (char) (c & 0xFF00 | rnd.nextInt(256));
                    int o = this.canvas.futureold$columns(other);
                    if (o != 0 && unifontAdvance(o) == advance) {
                        c = other;
                        columns = o;
                        break;
                    }
                }
            }
            int page = c >> 8;
            if (PAGES[page] == null) {
                PAGES[page] = new ResourceLocation(String.format("%s%02x.png", PAGE, page));
            }
            begin(PAGES[page]);
            float off = this.shadow ? -0.5F : 0.0F;
            int left = columns >> 4;
            float w = (columns & 15) + 1 - left - 2.0F * INSET;
            float u = (c & 15) * 16 + left;
            float v = (c >> 4 & 15) * 16;
            for (int k = 0; k < (this.bold ? 2 : 1); k++) {
                quad(
                    x + off + k * 0.5F,
                    this.y + off,
                    0.0F,
                    w / 2.0F,
                    8.0F - INSET,
                    u / 256.0F,
                    v / 256.0F,
                    (u + w) / 256.0F,
                    (v + 16.0F - 2.0F * INSET) / 256.0F);
            }
            return advance;
        }

        private void begin(ResourceLocation texture) {
            if (this.open != texture) {
                end();
                this.canvas.futureold$bind(texture);
                GL11.glBegin(GL11.GL_QUADS);
                this.open = texture;
            }
        }

        private void end() {
            if (this.open != null) {
                GL11.glEnd();
                this.open = null;
            }
        }

        /** up: the glyph's top below the line's (26.4 slants a letter by its height over the base line). */
        private void quad(float x, float y, float up, float w, float h, float u0, float v0, float u1, float v1) {
            float top = this.italic ? 1.0F - 0.25F * up : 0.0F;
            float bottom = this.italic ? 1.0F - 0.25F * (up + h) : 0.0F;
            GL11.glTexCoord2f(u0, v0);
            GL11.glVertex3f(x + top, y, 0.0F);
            GL11.glTexCoord2f(u0, v1);
            GL11.glVertex3f(x + bottom, y + h, 0.0F);
            GL11.glTexCoord2f(u1, v1);
            GL11.glVertex3f(x + w + bottom, y + h, 0.0F);
            GL11.glTexCoord2f(u1, v0);
            GL11.glVertex3f(x + w + top, y, 0.0F);
        }

        private void line(float left, float top, float right) {
            if (this.lines == null) {
                this.lines = new ArrayList<>();
            }
            this.lines.add(new float[] { left, top, right, top + 1.0F, this.cr, this.cg, this.cb });
        }

        private void drawLines() {
            if (this.lines == null) {
                return;
            }
            GL11.glDisable(GL11.GL_TEXTURE_2D);
            for (float[] l : this.lines) {
                this.canvas.futureold$color(l[4], l[5], l[6], this.a);
                GL11.glBegin(GL11.GL_QUADS);
                GL11.glVertex3f(l[0], l[1], 0.0F);
                GL11.glVertex3f(l[0], l[3], 0.0F);
                GL11.glVertex3f(l[2], l[3], 0.0F);
                GL11.glVertex3f(l[2], l[1], 0.0F);
                GL11.glEnd();
            }
            GL11.glEnable(GL11.GL_TEXTURE_2D);
            this.canvas.futureold$color(this.cr, this.cg, this.cb, this.a);
        }
    }

    /** A page of Unifont in Japanese: 26.4's forms for Japan (the filter "jp" of include/unifont.json). */
    public static ResourceLocation page(ResourceLocation texture) {
        if (!ModConfig.modernInterface || !texture.getResourcePath()
            .startsWith(PAGE) || !"minecraft".equals(texture.getResourceDomain())) {
            return texture;
        }
        LanguageManager languages = Minecraft.getMinecraft()
            .getLanguageManager();
        if (languages == null || languages.getCurrentLanguage() == null
            || !"ja_JP".equals(
                languages.getCurrentLanguage()
                    .getLanguageCode())) {
            return texture;
        }
        return JAPANESE.computeIfAbsent(texture, Fonts26::japanese);
    }

    private static ResourceLocation japanese(ResourceLocation texture) {
        ResourceLocation own = new ResourceLocation(
            "futureold",
            texture.getResourcePath()
                .replace("textures/font/", "textures/font/jp/"));
        try (InputStream in = Minecraft.getMinecraft()
            .getResourceManager()
            .getResource(own)
            .getInputStream()) {
            return own;
        } catch (IOException e) {
            return texture;
        }
    }

    /** glyph_sizes.bin as a whole: one read of a packed file may stop halfway, and the rest of the letters vanish. */
    public static int readFully(InputStream in, byte[] to) throws IOException {
        int n = 0;
        while (n < to.length) {
            int k = in.read(to, n, to.length - n);
            if (k < 0) {
                break;
            }
            n += k;
        }
        return n;
    }
}
