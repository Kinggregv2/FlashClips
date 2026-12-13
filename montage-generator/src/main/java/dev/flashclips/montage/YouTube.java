package dev.flashclips.montage;

import java.io.IOException;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.stream.Stream;

/** Gets the audio track of a YouTube video with yt-dlp, which is downloaded next to the generator on first use. */
final class YouTube {
    private YouTube() {}

    private static final String RELEASES = "https://github.com/yt-dlp/yt-dlp/releases/latest/download/";

    static Path downloadAudio(String url, Path appDir, Path tempDir) throws IOException, InterruptedException {
        Path ytdlp = ensureYtDlp(appDir);
        try (Stream<Path> old = Files.list(tempDir)) {
            for (Path p : old.filter(p -> p.getFileName().toString().startsWith("youtube.")).toList()) Files.delete(p);
        }
        List<String> cmd = new ArrayList<>(List.of(ytdlp.toString(), "--no-playlist", "--no-progress",
                "-f", "bestaudio/best", "-o", tempDir.resolve("youtube.%(ext)s").toString(), url));
        Process p = new ProcessBuilder(cmd).redirectErrorStream(true).start();
        String output = new String(p.getInputStream().readAllBytes(), StandardCharsets.UTF_8);
        int code = p.waitFor();
        Main.log("yt-dlp: " + output.strip());
        Path result;
        try (Stream<Path> files = Files.list(tempDir)) {
            result = files.filter(f -> f.getFileName().toString().startsWith("youtube.")
                    && !f.getFileName().toString().endsWith(".part")).findFirst().orElse(null);
        }
        if (code != 0 || result == null) {
            String last = output.strip();
            int nl = last.lastIndexOf('\n');
            throw new IOException("couldn't get the YouTube audio: " + (nl >= 0 ? last.substring(nl + 1) : last));
        }
        return result;
    }

    private static Path ensureYtDlp(Path appDir) throws IOException, InterruptedException {
        String os = System.getProperty("os.name", "").toLowerCase(Locale.ROOT);
        String asset = os.contains("win") ? "yt-dlp.exe" : os.contains("mac") ? "yt-dlp_macos" : "yt-dlp_linux";
        Files.createDirectories(appDir);
        Path exe = appDir.resolve(asset);
        if (Files.isRegularFile(exe)) return exe;

        Main.log("Downloading " + asset);
        HttpClient http = HttpClient.newBuilder().followRedirects(HttpClient.Redirect.ALWAYS).build();
        Path tmp = appDir.resolve(asset + ".download");
        HttpResponse<Path> r = http.send(HttpRequest.newBuilder(URI.create(RELEASES + asset)).build(),
                HttpResponse.BodyHandlers.ofFile(tmp));
        if (r.statusCode() != 200) {
            Files.deleteIfExists(tmp);
            throw new IOException("couldn't download yt-dlp (HTTP " + r.statusCode() + ")");
        }
        Files.move(tmp, exe, StandardCopyOption.REPLACE_EXISTING);
        exe.toFile().setExecutable(true);
        return exe;
    }
}
