package com.futureold.item;

import java.io.BufferedInputStream;
import java.io.DataInputStream;
import java.io.IOException;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.net.URL;
import java.util.Enumeration;

import net.minecraft.util.ResourceLocation;

import com.futureold.FutureOld;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;

/** Length of a sound from its Ogg Vorbis file, on the client or a dedicated server. */
final class OggLength {

    private OggLength() {}

    /** The first file of a sound event (sounds.json of its mod) in seconds, or 0 if not found. */
    static float ofSound(ResourceLocation event) {
        try (InputStream in = FutureOld.proxy.soundFile(event)) {
            float seconds = in == null ? 0.0F : seconds(in);
            if (seconds > 0.0F) {
                return seconds;
            }
        } catch (IOException | RuntimeException e) {
            // not there: the jar's
        }
        return ofJar(event);
    }

    private static float ofJar(ResourceLocation event) {
        ClassLoader loader = OggLength.class.getClassLoader();
        try {
            Enumeration<URL> all = loader.getResources("assets/" + event.getResourceDomain() + "/sounds.json");
            while (all.hasMoreElements()) {
                String file = file(all.nextElement(), event);
                InputStream in = file == null ? null : loader.getResourceAsStream(file);
                if (in != null) {
                    try (InputStream closed = in) {
                        return seconds(closed);
                    }
                }
            }
        } catch (IOException | RuntimeException e) {
            FutureOld.LOGGER.warn("The length of the sound " + event, e);
        }
        return 0.0F;
    }

    private static String file(URL soundsJson, ResourceLocation event) throws IOException {
        JsonObject sound;
        try (InputStreamReader in = new InputStreamReader(soundsJson.openStream(), "UTF-8")) {
            sound = new JsonParser().parse(in)
                .getAsJsonObject()
                .getAsJsonObject(event.getResourcePath());
        }
        if (sound == null || !sound.has("sounds")
            || sound.getAsJsonArray("sounds")
                .size() == 0) {
            return null;
        }
        JsonElement first = sound.getAsJsonArray("sounds")
            .get(0);
        String name = first.isJsonObject() ? first.getAsJsonObject()
            .get("name")
            .getAsString() : first.getAsString();
        // 1.7.10's sounds without a domain are of their sounds.json's
        int colon = name.indexOf(':');
        return "assets/" + (colon < 0 ? event.getResourceDomain() : name.substring(0, colon))
            + "/sounds/"
            + name.substring(colon + 1)
            + ".ogg";
    }

    /** The last page's granule position (samples) over the sample rate of the first page's Vorbis header. */
    private static float seconds(InputStream file) throws IOException {
        DataInputStream in = new DataInputStream(new BufferedInputStream(file));
        byte[] header = new byte[27];
        byte[] segments = new byte[255];
        long samples = 0L;
        int rate = 0;
        while (readPageHeader(in, header)) {
            int count = header[26] & 255;
            in.readFully(segments, 0, count);
            int size = 0;
            for (int i = 0; i < count; i++) {
                size += segments[i] & 255;
            }
            byte[] page = new byte[size];
            in.readFully(page);
            if (rate == 0) {
                // the identification header: 1, "vorbis", the version (4), the channels (1), the rate (4)
                if (size < 16 || page[0] != 1 || page[1] != 'v') {
                    return 0.0F;
                }
                rate = (int) littleEndian(page, 12, 4);
            }
            // -1: no packet ends on the page
            samples = Math.max(samples, littleEndian(header, 6, 8));
        }
        return rate <= 0 ? 0.0F : (float) samples / rate;
    }

    private static boolean readPageHeader(DataInputStream in, byte[] header) throws IOException {
        int first = in.read();
        if (first != 'O') {
            return false;
        }
        header[0] = (byte) first;
        in.readFully(header, 1, header.length - 1);
        return header[1] == 'g' && header[2] == 'g' && header[3] == 'S';
    }

    private static long littleEndian(byte[] b, int at, int bytes) {
        long v = 0L;
        for (int i = bytes - 1; i >= 0; i--) {
            v = v << 8 | b[at + i] & 255L;
        }
        return v;
    }
}
