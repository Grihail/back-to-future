package com.futureold.waterlog.data;

import java.util.Locale;
import java.util.regex.Pattern;

/** A config block list entry: {@code modid:name} or {@code modid:name:meta}, with {@code *} as a wildcard. */
public final class BlockPattern {

    public static final int ALL_META = 0xFFFF;

    private final String text;
    private final Pattern modid;
    private final Pattern name;
    private final int metaMask;

    private BlockPattern(String text, Pattern modid, Pattern name, int metaMask) {
        this.text = text;
        this.modid = modid;
        this.name = name;
        this.metaMask = metaMask;
    }

    /** Parses an entry; throws {@link IllegalArgumentException} with a readable message if it is malformed. */
    public static BlockPattern parse(String entry) {
        String text = entry.trim();
        String[] parts = text.split(":", -1);
        if (parts.length < 2 || parts.length > 3) {
            throw new IllegalArgumentException("Expected modid:name or modid:name:meta, got \"" + entry + "\"");
        }
        if (parts[0].isEmpty() || parts[1].isEmpty()) {
            throw new IllegalArgumentException("Empty modid or name in \"" + entry + "\"");
        }
        int mask = ALL_META;
        if (parts.length == 3 && !parts[2].equals("*")) {
            int meta;
            try {
                meta = Integer.parseInt(parts[2]);
            } catch (NumberFormatException e) {
                throw new IllegalArgumentException(
                    "Metadata must be 0..15 or *, got \"" + parts[2] + "\" in \"" + entry + "\"");
            }
            if (meta < 0 || meta > 15) {
                throw new IllegalArgumentException(
                    "Metadata must be 0..15 or *, got " + meta + " in \"" + entry + "\"");
            }
            mask = 1 << meta;
        }
        return new BlockPattern(text, glob(parts[0]), glob(parts[1]), mask);
    }

    private static Pattern glob(String part) {
        StringBuilder regex = new StringBuilder();
        StringBuilder literal = new StringBuilder();
        for (char c : part.toLowerCase(Locale.ROOT)
            .toCharArray()) {
            if (c == '*') {
                if (literal.length() > 0) {
                    regex.append(Pattern.quote(literal.toString()));
                    literal.setLength(0);
                }
                regex.append(".*");
            } else {
                literal.append(c);
            }
        }
        if (literal.length() > 0) {
            regex.append(Pattern.quote(literal.toString()));
        }
        return Pattern.compile(regex.toString());
    }

    /** The metadata values (bit per value) this pattern selects for the block, 0 if the block does not match. */
    public int metaMask(String modid, String name) {
        return this.modid.matcher(modid.toLowerCase(Locale.ROOT))
            .matches()
            && this.name.matcher(name.toLowerCase(Locale.ROOT))
                .matches() ? this.metaMask : 0;
    }

    @Override
    public String toString() {
        return this.text;
    }
}
