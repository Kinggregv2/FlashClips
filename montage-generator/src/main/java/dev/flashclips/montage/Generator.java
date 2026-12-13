package dev.flashclips.montage;

import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

/** Picks which clips go into a montage of a given length. */
final class Generator {
    private Generator() {}

    /** The part of a clip that is used: from {@code before} seconds ahead of its first event to {@code after} past its last. */
    static double[] cut(ClipInfo c, double before, double after) {
        double start = Math.max(0, c.firstEvent() - before);
        double end = Math.min(c.duration(), c.lastEvent() + after);
        return new double[]{start, Math.max(start, end)};
    }

    /**
     * Clips stay in recording order. If there is more footage than {@code length}, clips are taken evenly from the
     * whole list until it is long enough, and the last one is shortened so the video is exactly {@code length}.
     * If there is less, every clip is used.
     */
    static List<Exporter.Segment> pick(List<ClipInfo> clips, Path dir, double before, double after, double length) {
        List<Exporter.Segment> all = new ArrayList<>();
        for (ClipInfo c : clips) {
            double[] se = cut(c, before, after);
            if (se[1] - se[0] > 0.05) all.add(new Exporter.Segment(dir.resolve(c.name()), se[0], se[1]));
        }
        int n = all.size();
        List<Exporter.Segment> chosen = all;
        for (int k = 1; k <= n; k++) {
            List<Exporter.Segment> pick = new ArrayList<>(k);
            double sum = 0;
            for (int i = 0; i < n; i++) {
                // take clip i when it starts a new k-th of the list: spreads k picks evenly over all n clips
                if ((long) (i + 1) * k / n > (long) i * k / n) {
                    pick.add(all.get(i));
                    sum += all.get(i).end() - all.get(i).start();
                }
            }
            if (sum >= length) {
                chosen = pick;
                break;
            }
        }
        return trimTo(chosen, length);
    }

    private static List<Exporter.Segment> trimTo(List<Exporter.Segment> segs, double length) {
        List<Exporter.Segment> out = new ArrayList<>();
        double sum = 0;
        for (Exporter.Segment s : segs) {
            double left = length - sum;
            if (left <= 0.05) break;
            double len = s.end() - s.start();
            if (len > left) {
                out.add(new Exporter.Segment(s.file(), s.start(), s.start() + left));
                break;
            }
            out.add(s);
            sum += len;
        }
        return out;
    }

    static String mmss(double seconds) {
        long s = Math.round(seconds);
        return String.format(Locale.ROOT, "%d:%02d", s / 60, s % 60);
    }
}
