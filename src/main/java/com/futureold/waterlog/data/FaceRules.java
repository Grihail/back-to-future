package com.futureold.waterlog.data;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Locale;

/** The {@code faceOverrides} config list: {@code modid:name[:meta]=faces}; first match wins, else collision boxes. */
public final class FaceRules {

    /** Open-face mask of {@link #openFaces}: no entry for the block. */
    public static final int NO_RULE = -1;
    public static final int ALL = 0x3F;

    private static final String LETTERS = "dunswe";

    private final List<BlockPattern> patterns;
    private final List<Integer> faces;
    private final List<String> errors;

    private FaceRules(List<BlockPattern> patterns, List<Integer> faces, List<String> errors) {
        this.patterns = patterns;
        this.faces = faces;
        this.errors = errors;
    }

    public static FaceRules parse(List<String> entries) {
        List<BlockPattern> patterns = new ArrayList<>();
        List<Integer> faces = new ArrayList<>();
        List<String> errors = new ArrayList<>();
        for (String raw : entries) {
            String entry = raw.trim();
            if (entry.isEmpty() || entry.startsWith("#")) {
                continue;
            }
            int eq = entry.indexOf('=');
            if (eq < 0) {
                errors.add("Expected modid:name[:meta]=faces, got \"" + entry + "\"");
                continue;
            }
            try {
                BlockPattern pattern = BlockPattern.parse(entry.substring(0, eq));
                int mask = parseFaces(entry.substring(eq + 1));
                patterns.add(pattern);
                faces.add(mask);
            } catch (IllegalArgumentException e) {
                errors.add(e.getMessage());
            }
        }
        return new FaceRules(patterns, faces, Collections.unmodifiableList(errors));
    }

    static int parseFaces(String text) {
        String t = text.trim()
            .toLowerCase(Locale.ROOT);
        if (t.equals("all")) {
            return ALL;
        }
        if (t.equals("none") || t.isEmpty()) {
            return 0;
        }
        int mask = 0;
        for (char c : t.toCharArray()) {
            int side = LETTERS.indexOf(c);
            if (side < 0) {
                throw new IllegalArgumentException(
                    "Faces must be letters of \"" + LETTERS + "\", all or none, got \"" + text + "\"");
            }
            mask |= 1 << side;
        }
        return mask;
    }

    /** Bit per side (0 down .. 5 east) of the faces open for the block, or {@link #NO_RULE}. */
    public int openFaces(String modid, String name, int meta) {
        for (int i = 0; i < this.patterns.size(); i++) {
            if ((this.patterns.get(i)
                .metaMask(modid, name) & 1 << (meta & 15)) != 0) {
                return this.faces.get(i);
            }
        }
        return NO_RULE;
    }

    public boolean isEmpty() {
        return this.patterns.isEmpty();
    }

    public List<String> errors() {
        return this.errors;
    }
}
