package com.futureold.client;

import java.io.File;
import java.io.IOException;
import java.io.RandomAccessFile;
import java.lang.management.ManagementFactory;
import java.net.ProtocolFamily;
import java.net.SocketAddress;
import java.net.StandardProtocolFamily;
import java.nio.ByteBuffer;
import java.nio.ByteOrder;
import java.nio.channels.SocketChannel;
import java.nio.charset.StandardCharsets;
import java.util.UUID;

import org.apache.logging.log4j.LogManager;
import org.apache.logging.log4j.Logger;

import com.futureold.ModConfig;
import com.futureold.Tags;

/** "Playing Back to Future" with the mod's icon in Discord: its local IPC, so in any launcher. */
public final class DiscordPresence {

    /** The Discord application "Back to Future": its name and icon are what Discord shows. */
    private static final String APP_ID = "1584639036876791924";
    /** The mod's icon: Discord takes an image's link in place of an art asset. */
    private static final String ICON = "https://raw.githubusercontent.com/Grihail/back-to-future/main/src/main/resources/pack.png";

    private static final Logger LOG = LogManager.getLogger("futureold-discord");
    private static final int HANDSHAKE = 0, FRAME = 1, CLOSE = 2, PING = 3, PONG = 4;

    private static final long START = System.currentTimeMillis() / 1000L;

    private DiscordPresence() {}

    public static void start() {
        if (!ModConfig.discordPresence || APP_ID.isEmpty()) {
            return;
        }
        Thread t = new Thread(DiscordPresence::run, "futureold-discord");
        t.setDaemon(true);
        t.start();
    }

    private static void run() {
        boolean warned = false;
        while (true) {
            Pipe pipe = Pipe.open();
            if (pipe == null && !warned) {
                LOG.info("Discord is not running or its pipe was not found");
                warned = true;
            }
            if (pipe != null) {
                try {
                    session(pipe);
                } catch (IOException e) {
                    if (!warned) {
                        LOG.info("Discord presence lost: {}", e.toString());
                        warned = true;
                    }
                } finally {
                    pipe.close();
                }
            }
            try {
                Thread.sleep(20000L);
            } catch (InterruptedException e) {
                return;
            }
        }
    }

    /** Handshake, the activity, then pings answered until Discord closes the pipe. */
    private static void session(Pipe pipe) throws IOException {
        write(pipe, HANDSHAKE, "{\"v\":1,\"client_id\":\"" + APP_ID + "\"}");
        if ((Integer) read(pipe)[0] == CLOSE) {
            throw new IOException("Discord refused the application " + APP_ID);
        }
        write(
            pipe,
            FRAME,
            "{\"cmd\":\"SET_ACTIVITY\",\"nonce\":\"" + UUID.randomUUID()
                + "\",\"args\":{\"pid\":"
                + pid()
                + ",\"activity\":{\"timestamps\":{\"start\":"
                + START
                + "},\"assets\":{\"large_image\":\""
                + ICON
                + "\",\"large_text\":\"Back to Future "
                + Tags.VERSION
                + "\"}}}}");
        LOG.info("Discord presence set");
        while (true) {
            Object[] frame = read(pipe);
            int op = (Integer) frame[0];
            if (op == PING) {
                write(pipe, PONG, (String) frame[1]);
            } else if (op == CLOSE) {
                throw new IOException("Discord closed the pipe: " + frame[1]);
            }
        }
    }

    private static void write(Pipe pipe, int op, String json) throws IOException {
        byte[] body = json.getBytes(StandardCharsets.UTF_8);
        ByteBuffer buf = ByteBuffer.allocate(8 + body.length)
            .order(ByteOrder.LITTLE_ENDIAN);
        buf.putInt(op)
            .putInt(body.length)
            .put(body);
        pipe.write(buf.array());
    }

    /** One frame: its opcode and its JSON. */
    private static Object[] read(Pipe pipe) throws IOException {
        byte[] head = new byte[8];
        pipe.read(head);
        ByteBuffer h = ByteBuffer.wrap(head)
            .order(ByteOrder.LITTLE_ENDIAN);
        int op = h.getInt();
        int length = h.getInt();
        if (length < 0 || length > 1 << 20) {
            throw new IOException("bad frame length " + length);
        }
        byte[] body = new byte[length];
        pipe.read(body);
        return new Object[] { op, new String(body, StandardCharsets.UTF_8) };
    }

    private static String pid() {
        String name = ManagementFactory.getRuntimeMXBean()
            .getName();
        int at = name.indexOf('@');
        return at > 0 && name.substring(0, at)
            .chars()
            .allMatch(Character::isDigit) ? name.substring(0, at) : "0";
    }

    /** Discord's IPC: a named pipe on Windows, a Unix socket elsewhere (Java 16+, reflection for Java 8). */
    private abstract static class Pipe {

        abstract void write(byte[] b) throws IOException;

        /** Reads exactly b's length. */
        abstract void read(byte[] b) throws IOException;

        abstract void close();

        static Pipe open() {
            boolean windows = System.getProperty("os.name", "")
                .toLowerCase()
                .startsWith("windows");
            for (int i = 0; i < 10; i++) {
                if (windows) {
                    try {
                        return new WindowsPipe(new RandomAccessFile("\\\\.\\pipe\\discord-ipc-" + i, "rw"));
                    } catch (IOException ignored) {}
                } else {
                    String dir = unixDir();
                    for (String sub : new String[] { "", "app/com.discordapp.Discord/", "snap.discord/",
                        ".flatpak/dev.vencord.Vesktop/xdg-run/" }) {
                        File f = new File(dir, sub + "discord-ipc-" + i);
                        if (f.exists()) {
                            Pipe p = UnixPipe.connect(f.getPath());
                            if (p != null) {
                                return p;
                            }
                        }
                    }
                }
            }
            return null;
        }

        private static String unixDir() {
            for (String env : new String[] { "XDG_RUNTIME_DIR", "TMPDIR", "TMP", "TEMP" }) {
                String v = System.getenv(env);
                if (v != null && !v.isEmpty()) {
                    return v;
                }
            }
            return "/tmp";
        }
    }

    private static final class WindowsPipe extends Pipe {

        private final RandomAccessFile file;

        WindowsPipe(RandomAccessFile file) {
            this.file = file;
        }

        @Override
        void write(byte[] b) throws IOException {
            file.write(b);
        }

        @Override
        void read(byte[] b) throws IOException {
            file.readFully(b);
        }

        @Override
        void close() {
            try {
                file.close();
            } catch (IOException ignored) {}
        }
    }

    private static final class UnixPipe extends Pipe {

        private final SocketChannel channel;

        private UnixPipe(SocketChannel channel) {
            this.channel = channel;
        }

        static Pipe connect(String path) {
            try {
                ProtocolFamily unix = Enum.valueOf(StandardProtocolFamily.class, "UNIX");
                SocketChannel ch = (SocketChannel) SocketChannel.class.getMethod("open", ProtocolFamily.class)
                    .invoke(null, unix);
                SocketAddress address = (SocketAddress) Class.forName("java.net.UnixDomainSocketAddress")
                    .getMethod("of", String.class)
                    .invoke(null, path);
                ch.connect(address);
                return new UnixPipe(ch);
            } catch (Exception | LinkageError e) {
                return null;
            }
        }

        @Override
        void write(byte[] b) throws IOException {
            ByteBuffer buf = ByteBuffer.wrap(b);
            while (buf.hasRemaining()) {
                channel.write(buf);
            }
        }

        @Override
        void read(byte[] b) throws IOException {
            ByteBuffer buf = ByteBuffer.wrap(b);
            while (buf.hasRemaining()) {
                if (channel.read(buf) < 0) {
                    throw new IOException("Discord closed the socket");
                }
            }
        }

        @Override
        void close() {
            try {
                channel.close();
            } catch (IOException ignored) {}
        }
    }
}
