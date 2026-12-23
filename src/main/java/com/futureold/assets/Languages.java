package com.futureold.assets;

import java.io.ByteArrayInputStream;
import java.io.IOException;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;

/** Lang files of 1.7.10 out of 26.4's file of a language: the keys' table and the mod's own texts are in languages/ (tools/blocks/langs.py). */
public final class Languages {

    /** Opens a file of the mod's languages/ folder; null if there is none. */
    public interface Files {

        InputStream open(String name) throws IOException;
    }

    private static final Pattern ARGUMENT = Pattern.compile("%%|%(?:(\\d+)\\$)?s");
    private static final Pattern NAME_FIRST = Pattern
        .compile("[^\\p{L}\\p{N}_]*%(?:1\\$)?s[^\\p{L}\\p{N}_]*\\s+(?=\\S)", Pattern.UNICODE_CHARACTER_CLASS);

    private final Files files;
    private final JsonObject table;
    private final Map<Integer, Integer> moved = new LinkedHashMap<>();

    public Languages(Files files) throws IOException {
        this.files = files;
        this.table = read("languages.json");
        for (JsonElement e : table.getAsJsonArray("moved")) {
            JsonArray pair = e.getAsJsonArray();
            moved.put(
                pair.get(0)
                    .getAsInt(),
                pair.get(1)
                    .getAsInt());
        }
    }

    private JsonObject read(String name) throws IOException {
        try (InputStream in = files.open(name)) {
            if (in == null) {
                throw new IOException("The mod has no languages/" + name);
            }
            return parse(in);
        }
    }

    private static JsonObject parse(InputStream in) {
        return new JsonParser().parse(new InputStreamReader(in, StandardCharsets.UTF_8))
            .getAsJsonObject();
    }

    /** The languages by 1.7.10's codes: "obj" and "size" of 26.4's file; "name", "region" and "bidirectional" of one 1.7.10 lacks. */
    public JsonObject all() {
        return table.getAsJsonObject("languages");
    }

    /** The lang files by domain; without 26.4's file (null) only the mod's own texts. */
    public Map<String, byte[]> build(String code, byte[] file) throws IOException {
        Map<String, String> mod = new LinkedHashMap<>(), game = new LinkedHashMap<>();
        if (file != null) {
            JsonObject source = parse(new ByteArrayInputStream(file));
            mod(source, mod);
            game(source, all().getAsJsonObject(code), game);
        }
        JsonObject patch = read(code + ".json");
        Map<String, byte[]> out = new LinkedHashMap<>();
        out.put("futureold", lines(mod, patch.getAsJsonObject("futureold")));
        out.put("minecraft", lines(game, patch.getAsJsonObject("minecraft")));
        return out;
    }

    private static byte[] lines(Map<String, String> texts, JsonObject patch) {
        for (Map.Entry<String, JsonElement> e : patch.entrySet()) {
            if (e.getValue()
                .isJsonNull()) {
                texts.remove(e.getKey());
            } else {
                texts.put(
                    e.getKey(),
                    e.getValue()
                        .getAsString());
            }
        }
        StringBuilder s = new StringBuilder();
        for (Map.Entry<String, String> e : texts.entrySet()) {
            s.append(e.getKey())
                .append('=')
                .append(e.getValue())
                .append('\n');
        }
        return s.toString()
            .getBytes(StandardCharsets.UTF_8);
    }

    private void mod(JsonObject source, Map<String, String> out) {
        for (Map.Entry<String, JsonElement> e : table.getAsJsonObject("texts")
            .entrySet()) {
            JsonArray from = e.getValue()
                .getAsJsonArray();
            String t = text(
                source,
                from.get(0)
                    .getAsString());
            if (t != null) {
                boolean breaks = from.get(2)
                    .getAsBoolean();
                out.put(
                    e.getKey(),
                    t.replace("\n", breaks ? "\\n" : " ") + from.get(1)
                        .getAsString());
            }
        }
    }

    /** 1.7.10's own texts: all of them in a language it lacks, else those it left in English ("fill"). */
    private void game(JsonObject source, JsonObject language, Map<String, String> out) {
        JsonObject entries = table.getAsJsonObject("vanilla");
        if (language.has("fill")) {
            for (JsonElement k : language.getAsJsonArray("fill")) {
                game(source, k.getAsString(), entries.getAsJsonObject(k.getAsString()), out);
            }
        } else {
            for (Map.Entry<String, JsonElement> e : entries.entrySet()) {
                game(
                    source,
                    e.getKey(),
                    e.getValue()
                        .getAsJsonObject(),
                    out);
            }
        }
    }

    private void game(JsonObject source, String key, JsonObject entry, Map<String, String> out) {
        String t = text(
            source,
            entry.get("key")
                .getAsString());
        if (t == null || t.equals(
            entry.get("en")
                .getAsString())) {
            return;
        }
        if (entry.has("order")) {
            t = reorder(t, entry.getAsJsonArray("order"));
        }
        if (entry.has("named")) {
            // 1.7.10 puts the name before it itself
            Matcher m = NAME_FIRST.matcher(t);
            if (!m.lookingAt() || t.indexOf('%', m.end()) >= 0) {
                return;
            }
            t = t.substring(m.end());
        }
        if (entry.has("colon") && !t.trim()
            .endsWith(":")
            && !t.trim()
                .endsWith("\uff1a")) {
            t += ":";
        }
        out.put(key, t.replace("\n", " "));
    }

    /** The arguments numbered by their places in 1.7.10's call. */
    private static String reorder(String text, JsonArray order) {
        Matcher m = ARGUMENT.matcher(text);
        StringBuffer s = new StringBuffer();
        int n = 0;
        while (m.find()) {
            String to = "%%";
            if (!"%%".equals(m.group())) {
                int i = m.group(1) == null ? ++n : Integer.parseInt(m.group(1));
                to = "%" + order.get(i - 1)
                    .getAsInt() + "$s";
            }
            m.appendReplacement(s, Matcher.quoteReplacement(to));
        }
        return m.appendTail(s)
            .toString();
    }

    /** A text of 26.4 with the letters above U+FFFF where the mod's font has them; null if there is none. */
    private String text(JsonObject source, String key) {
        JsonElement e = source.get(key);
        String t = e == null ? "" : e.getAsString();
        if (t.trim()
            .isEmpty()) {
            return null;
        }
        StringBuilder s = null;
        for (int i = 0; i < t.length();) {
            int c = t.codePointAt(i), to = c > 0xFFFF ? moved.getOrDefault(c, c) : c;
            if (to != c && s == null) {
                s = new StringBuilder(t.substring(0, i));
            }
            if (s != null) {
                s.appendCodePoint(to);
            }
            i += Character.charCount(c);
        }
        return s == null ? t : s.toString();
    }
}
