package dev.flashclips.montage;

import com.sun.net.httpserver.HttpExchange;
import com.sun.net.httpserver.HttpServer;

import java.awt.Desktop;
import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;
import java.net.InetAddress;
import java.net.InetSocketAddress;
import java.net.URI;
import java.net.URLDecoder;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.Executors;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import java.util.stream.Stream;

/**
 * Montage generator: a tiny local web app. Double-click montage-generator.jar in the Minecraft instance folder; it
 * serves a page on 127.0.0.1 and opens it in the browser. Montages go to "montage clips/montages".
 */
public final class Main {
    private static Path clipsDir;
    private static Path outDir;
    private static Path tempDir;
    private static Path appDir;
    private static volatile Path music;
    private static volatile long lastPing = System.currentTimeMillis();

    private static volatile String state = "idle";
    private static volatile double progress = 0;
    private static volatile String message = "";
    private static volatile Path lastOutput;

    private record Cached(long modified, ClipInfo info) {}

    private static final Map<String, Cached> probeCache = new ConcurrentHashMap<>();

    public static void main(String[] args) throws Exception {
        Path gameDir = (args.length > 0 ? Path.of(args[0]) : jarFolder()).toAbsolutePath();
        clipsDir = gameDir.resolve("montage clips");
        outDir = clipsDir.resolve("montages");
        Files.createDirectories(outDir);
        tempDir = Files.createTempDirectory("montage-generator");
        appDir = gameDir.resolve("montage-generator");
        readModConfig(gameDir.resolve("config").resolve("clips.json"));

        HttpServer server = HttpServer.create(new InetSocketAddress(InetAddress.getLoopbackAddress(), 0), 0);
        server.createContext("/", Main::index);
        server.createContext("/api/clips", Main::listClips);
        server.createContext("/api/music", Main::uploadMusic);
        server.createContext("/api/generate", Main::startGenerate);
        server.createContext("/api/status", ex -> sendJson(ex, status()));
        server.createContext("/api/defaults", ex -> sendJson(ex, "{\"before\":" + Json.num(configBefore) + ",\"after\":" + Json.num(ClipInfo.defaultAfter) + "}"));
        server.createContext("/api/reveal", Main::reveal);
        server.createContext("/api/ping", ex -> {
            lastPing = System.currentTimeMillis();
            sendJson(ex, "{\"ok\":true}");
        });
        server.createContext("/api/quit", ex -> {
            sendJson(ex, "{\"ok\":true}");
            System.exit(0);
        });
        server.setExecutor(Executors.newCachedThreadPool());
        server.start();

        String url = "http://127.0.0.1:" + server.getAddress().getPort() + "/";
        log("Montage generator at " + url + " (clips: " + clipsDir + ")");
        if (!Boolean.getBoolean("clips.noBrowser")) openBrowser(url);

        // Quit on its own once the page has been closed for a while (and nothing is exporting).
        Thread watchdog = new Thread(() -> {
            while (true) {
                try {
                    Thread.sleep(5000);
                } catch (InterruptedException e) {
                    return;
                }
                if (!"running".equals(state) && System.currentTimeMillis() - lastPing > 120_000) System.exit(0);
            }
        }, "watchdog");
        watchdog.setDaemon(true);
        watchdog.start();
    }

    /** The folder montage-generator.jar is in (the Minecraft instance folder). */
    private static Path jarFolder() {
        try {
            Path jar = Path.of(Main.class.getProtectionDomain().getCodeSource().getLocation().toURI());
            return Files.isRegularFile(jar) ? jar.getParent() : Path.of("");
        } catch (Exception e) {
            return Path.of("");
        }
    }

    /** Picks up the mod's before/after settings (shown as the generator defaults). */
    static volatile double configBefore = 1.0;

    private static void readModConfig(Path file) {
        try {
            String json = Files.readString(file);
            Matcher b = Pattern.compile("\"screenSecondsBefore\"\\s*:\\s*([0-9.]+)").matcher(json);
            Matcher a = Pattern.compile("\"screenSecondsAfter\"\\s*:\\s*([0-9.]+)").matcher(json);
            if (b.find()) configBefore = Double.parseDouble(b.group(1));
            if (a.find()) ClipInfo.defaultAfter = Double.parseDouble(a.group(1));
        } catch (Exception ignored) {
            // no config yet: keep defaults
        }
    }

    static void log(String s) {
        System.out.println("[Montage generator] " + s);
    }

    private static void openBrowser(String url) {
        try {
            if (Desktop.isDesktopSupported() && Desktop.getDesktop().isSupported(Desktop.Action.BROWSE)) {
                Desktop.getDesktop().browse(URI.create(url));
                return;
            }
        } catch (Exception ignored) {
        }
        try {
            new ProcessBuilder("rundll32", "url.dll,FileProtocolHandler", url).start();
        } catch (IOException e) {
            log("Open " + url + " in your browser");
        }
    }

    // ---------------------------------------------------------------- handlers

    private static void index(HttpExchange ex) throws IOException {
        if (!ex.getRequestURI().getPath().equals("/")) {
            send(ex, 404, "text/plain", "not found".getBytes());
            return;
        }
        try (InputStream in = Main.class.getResourceAsStream("/montage/index.html")) {
            send(ex, 200, "text/html; charset=utf-8", in.readAllBytes());
        }
    }

    private static List<Path> clipFiles() throws IOException {
        if (!Files.isDirectory(clipsDir)) return List.of();
        try (Stream<Path> list = Files.list(clipsDir)) {
            return list.filter(Files::isRegularFile)
                    .filter(p -> {
                        String n = p.getFileName().toString().toLowerCase(Locale.ROOT);
                        return n.endsWith(".mp4") || n.endsWith(".mkv");
                    })
                    .sorted()
                    .toList();
        }
    }

    private static ClipInfo probeCached(Path f) throws IOException {
        String name = f.getFileName().toString();
        long modified = Files.getLastModifiedTime(f).toMillis();
        Cached c = probeCache.get(name);
        if (c == null || c.modified() != modified) {
            ClipInfo info = ClipInfo.probe(f);
            if (info == null) return null;
            c = new Cached(modified, info);
            probeCache.put(name, c);
        }
        return c.info();
    }

    private static void listClips(HttpExchange ex) throws IOException {
        List<String> json = new ArrayList<>();
        for (Path f : clipFiles()) {
            ClipInfo info = probeCached(f);
            if (info != null) json.add(info.toJson());
        }
        sendJson(ex, "[" + String.join(",", json) + "]");
    }

    private static Path clipFile(String name) {
        if (name == null || name.contains("/") || name.contains("\\") || name.contains("..")) return null;
        Path p = clipsDir.resolve(name).normalize();
        return p.getParent().equals(clipsDir.normalize()) && Files.isRegularFile(p) ? p : null;
    }

    private static void uploadMusic(HttpExchange ex) throws IOException {
        if (!"POST".equals(ex.getRequestMethod())) {
            send(ex, 405, "text/plain", new byte[0]);
            return;
        }
        String name = query(ex).getOrDefault("name", "music.mp3");
        String ext = name.contains(".") ? name.substring(name.lastIndexOf('.')).replaceAll("[^A-Za-z0-9.]", "") : ".mp3";
        Path target = tempDir.resolve("music" + ext);
        try (InputStream in = ex.getRequestBody()) {
            Files.copy(in, target, StandardCopyOption.REPLACE_EXISTING);
        }
        music = target;
        sendJson(ex, "{\"ok\":true}");
    }

    static final double MUSIC_VOLUME = 0.8, GAME_VOLUME = 0.4;
    /** Videos shorter than this come out vertical (9:16), for Shorts/TikTok. */
    static final double VERTICAL_BELOW = 180;

    /** Body (url-encoded): before, after, length (seconds), useMusic=1 for the uploaded file, youtube=link. */
    private static void startGenerate(HttpExchange ex) throws IOException {
        if (!"POST".equals(ex.getRequestMethod())) {
            send(ex, 405, "text/plain", new byte[0]);
            return;
        }
        if ("running".equals(state)) {
            sendJson(ex, "{\"ok\":false,\"error\":\"A montage is already being generated\"}");
            return;
        }
        Map<String, String> opts = parseQuery(new String(ex.getRequestBody().readAllBytes(), StandardCharsets.UTF_8));
        double before = Math.max(0, num(opts.get("before"), configBefore));
        double after = Math.max(0, num(opts.get("after"), ClipInfo.defaultAfter));
        double length = num(opts.get("length"), 0);
        String youtube = opts.getOrDefault("youtube", "").trim();
        boolean useUpload = "1".equals(opts.get("useMusic")) && music != null;
        if (length <= 0) {
            sendJson(ex, "{\"ok\":false,\"error\":\"Enter a video length\"}");
            return;
        }
        if (!youtube.isEmpty() && !youtube.matches("https?://(www\\.|m\\.|music\\.)?(youtube\\.com|youtu\\.be)/\\S+")) {
            sendJson(ex, "{\"ok\":false,\"error\":\"That doesn't look like a YouTube link\"}");
            return;
        }

        List<ClipInfo> clips = new ArrayList<>();
        for (Path f : clipFiles()) {
            ClipInfo info = probeCached(f);
            if (info != null) clips.add(info);
        }
        List<Exporter.Segment> segments = Generator.pick(clips, clipsDir, before, after, length);
        if (segments.isEmpty()) {
            sendJson(ex, "{\"ok\":false,\"error\":\"No clips found in the montage clips folder\"}");
            return;
        }
        double total = segments.stream().mapToDouble(sg -> sg.end() - sg.start()).sum();
        boolean vertical = length < VERTICAL_BELOW;
        int w, h;
        if (vertical) {
            w = 1080;
            h = 1920;
        } else {
            ClipInfo first = probeCached(segments.get(0).file());
            w = first != null && first.width() > 0 ? first.width() : 1920;
            h = first != null && first.height() > 0 ? first.height() : 1080;
        }
        Path output = outDir.resolve("montage_" + DateTimeFormatter.ofPattern("yyyy-MM-dd_HH-mm-ss").format(LocalDateTime.now()) + ".mp4");
        String shortNote = total < length - 0.05
                ? " (only " + Generator.mmss(total) + " of footage with these settings, so it is shorter than asked)" : "";

        state = "running";
        progress = 0;
        message = "Starting";
        lastOutput = null;
        Thread t = new Thread(() -> {
            try {
                Path track = null;
                if (!youtube.isEmpty()) {
                    message = "Getting the audio from YouTube";
                    track = YouTube.downloadAudio(youtube, appDir, tempDir);
                } else if (useUpload) {
                    track = music;
                }
                Exporter.Settings settings = new Exporter.Settings(segments, w, h, vertical, track, 0,
                        MUSIC_VOLUME, GAME_VOLUME, output);
                Exporter.export(settings, (p, msg) -> {
                    progress = p;
                    message = msg;
                });
                lastOutput = output;
                message = "Saved " + output.getFileName() + " (" + segments.size() + " clips, "
                        + Generator.mmss(total) + (vertical ? ", vertical" : "") + ")" + shortNote;
                state = "done";
            } catch (Throwable e) {
                log("Generating failed: " + e);
                e.printStackTrace();
                message = "Generating failed: " + e.getMessage();
                state = "error";
                try {
                    Files.deleteIfExists(output);
                } catch (IOException ignored) {
                }
            }
        }, "generate");
        t.start();
        sendJson(ex, "{\"ok\":true}");
    }

    private static String status() {
        return "{\"state\":" + Json.str(state) + ",\"progress\":" + Json.num(progress) + ",\"message\":" + Json.str(message)
                + ",\"output\":" + Json.str(lastOutput == null ? null : lastOutput.toString()) + "}";
    }

    private static void reveal(HttpExchange ex) throws IOException {
        Path target = lastOutput != null ? lastOutput : outDir;
        if (System.getProperty("os.name", "").toLowerCase(Locale.ROOT).contains("win")) {
            if (Files.isRegularFile(target)) {
                new ProcessBuilder("explorer.exe", "/select,", target.toString()).start();
            } else {
                new ProcessBuilder("explorer.exe", target.toString()).start();
            }
        } else {
            Path dir = Files.isRegularFile(target) ? target.getParent() : target;
            new ProcessBuilder(System.getProperty("os.name", "").toLowerCase(Locale.ROOT).contains("mac") ? "open" : "xdg-open",
                    dir.toString()).start();
        }
        sendJson(ex, "{\"ok\":true}");
    }

    // ---------------------------------------------------------------- small helpers

    private static double num(String s, double def) {
        try {
            return s == null ? def : Double.parseDouble(s);
        } catch (NumberFormatException e) {
            return def;
        }
    }

    private static Map<String, String> query(HttpExchange ex) {
        String q = ex.getRequestURI().getRawQuery();
        return parseQuery(q == null ? "" : q);
    }

    private static Map<String, String> parseQuery(String q) {
        Map<String, String> map = new HashMap<>();
        for (String part : q.split("&")) {
            if (part.isEmpty()) continue;
            int eq = part.indexOf('=');
            String k = URLDecoder.decode(eq < 0 ? part : part.substring(0, eq), StandardCharsets.UTF_8);
            String v = eq < 0 ? "" : URLDecoder.decode(part.substring(eq + 1), StandardCharsets.UTF_8);
            map.put(k, v);
        }
        return map;
    }

    private static void sendJson(HttpExchange ex, String json) throws IOException {
        send(ex, 200, "application/json; charset=utf-8", json.getBytes(StandardCharsets.UTF_8));
    }

    private static void send(HttpExchange ex, int code, String type, byte[] body) throws IOException {
        ex.getResponseHeaders().set("Content-Type", type);
        ex.getResponseHeaders().set("Cache-Control", "no-store");
        ex.sendResponseHeaders(code, body.length == 0 ? -1 : body.length);
        try (OutputStream out = ex.getResponseBody()) {
            if (body.length > 0) out.write(body);
        }
    }
}
