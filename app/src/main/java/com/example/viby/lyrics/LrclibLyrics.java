package com.example.viby.lyrics;

import androidx.annotation.Nullable;

import org.json.JSONArray;
import org.json.JSONObject;

import java.io.ByteArrayOutputStream;
import java.io.InputStream;
import java.net.HttpURLConnection;
import java.net.URL;
import java.net.URLEncoder;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.Collections;
import java.util.Comparator;
import java.util.List;
import java.util.Locale;
import java.util.Objects;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * Synced lyrics from LRCLIB (lrclib.net), an open lyrics database used by many open-source
 * players. Only the artist, title and length of the track are sent. YouTube titles carry noise
 * ("Artist - Song (Official Video) [4K]"), so the query is cleaned first. Ported from the
 * desktop Viby.
 */
public final class LrclibLyrics {

    private static final String API = "https://lrclib.net/api/";
    private static final String USER_AGENT = "Viby (https://github.com/vovaaa312/Viby)";
    /** A music video is often a little longer or shorter than the recording. */
    private static final long DURATION_TOLERANCE_SEC = 4;
    private static final int MAX_RESPONSE_BYTES = 4_000_000;

    /** What LRCLIB has for a track; {@code synced} is empty when it has only plain text. */
    public static final class Result {
        public final String plain;
        public final List<TimedLine> synced;

        Result(String plain, List<TimedLine> synced) {
            this.plain = plain;
            this.synced = Collections.unmodifiableList(new ArrayList<>(synced));
        }
    }

    static final class Query {
        final String artist;
        final String title;
        final long durationSec;

        Query(String artist, String title, long durationSec) {
            this.artist = artist;
            this.title = title;
            this.durationSec = durationSec;
        }

        @Override
        public boolean equals(Object other) {
            if (!(other instanceof Query)) {
                return false;
            }
            Query query = (Query) other;
            return durationSec == query.durationSec && artist.equals(query.artist)
                    && title.equals(query.title);
        }

        @Override
        public int hashCode() {
            return Objects.hash(artist, title, durationSec);
        }

        @Override
        public String toString() {
            return artist + " / " + title + " / " + durationSec;
        }
    }

    private LrclibLyrics() {
    }

    /** Null when LRCLIB does not know the track. Network failures are thrown. */
    @Nullable
    public static Result find(@Nullable String uploader, String title, long durationMs)
            throws Exception {
        Query query = query(uploader, title, durationMs);
        if (query.title.isEmpty()) {
            return null;
        }
        Result exact = null;
        if (!query.artist.isEmpty()) {
            String body = get("get?" + params("artist_name", query.artist,
                    "track_name", query.title, "duration", String.valueOf(query.durationSec)));
            if (body != null) {
                exact = result(new JSONObject(body));
                if (exact != null && !exact.synced.isEmpty()) {
                    return exact;
                }
            }
        }
        // the exact lookup misses other spellings and versions: search, prefer synced of a close length
        String body = get("search?" + params("q", (query.artist + " " + query.title).trim()));
        Result found = body != null ? bestMatch(new JSONArray(body), query) : null;
        if (found == null || found.synced.isEmpty()) {
            // the artist may be written differently there (Улица Восток / Ulitsa Vostok): by title alone
            String byTitle = query.artist.isEmpty() ? null
                    : get("search?" + params("track_name", query.title));
            Result other = byTitle != null ? bestMatch(new JSONArray(byTitle), query) : null;
            if (other != null && (found == null || !other.synced.isEmpty())) {
                found = other;
            }
        }
        if (found != null && (!found.synced.isEmpty() || exact == null)) {
            return found;
        }
        return exact;
    }

    @Nullable
    static Result bestMatch(JSONArray results, Query query) {
        List<JSONObject> candidates = new ArrayList<>();
        for (int i = 0; i < results.length(); i++) {
            JSONObject item = results.optJSONObject(i);
            if (item == null || item.optBoolean("instrumental")) {
                continue;
            }
            long duration = Math.round(item.optDouble("duration", 0));
            boolean closeLength = query.durationSec <= 0
                    || Math.abs(duration - query.durationSec) <= DURATION_TOLERANCE_SEC;
            if (closeLength && matches(item, query)) {
                candidates.add(item);
            }
        }
        candidates.sort(Comparator
                .comparing((JSONObject item) -> !hasRealTiming(item))
                .thenComparingDouble(item ->
                        Math.abs(item.optDouble("duration", 0) - query.durationSec)));
        return candidates.isEmpty() ? null : result(candidates.get(0));
    }

    /**
     * The search also returns other songs: the title must be in the result's title and the
     * artist must be the same, possibly in another alphabet (Улица Восток / Ulitsa Vostok). A
     * song of another artist with the same title and length is a different song (Истерика:
     * Cream Soda and Агата Кристи).
     */
    private static boolean matches(JSONObject item, Query query) {
        String title = latin(item.optString("trackName", ""));
        String artist = latin(item.optString("artistName", ""));
        String wantedTitle = latin(query.title);
        String wantedArtist = latin(query.artist);
        boolean titleOk = !title.isEmpty()
                && (title.contains(wantedTitle) || wantedTitle.contains(title));
        boolean artistOk = wantedArtist.isEmpty() || (!artist.isEmpty()
                && (artist.contains(wantedArtist) || wantedArtist.contains(artist)))
                || title.contains(wantedArtist);
        return titleOk && artistOk;
    }

    private static final String[][] CYRILLIC = {
            {"щ", "s"}, {"ш", "s"}, {"ч", "c"}, {"ц", "c"}, {"ж", "z"}, {"х", "h"}, {"ю", "u"},
            {"я", "a"}, {"ё", "o"}, {"е", "e"}, {"э", "e"}, {"й", "i"}, {"ы", "i"}, {"и", "i"},
            {"і", "i"}, {"ї", "i"}, {"є", "e"}, {"а", "a"}, {"б", "b"}, {"в", "v"}, {"г", "g"},
            {"ґ", "g"}, {"д", "d"}, {"з", "z"}, {"к", "k"}, {"л", "l"}, {"м", "m"}, {"н", "n"},
            {"о", "o"}, {"п", "p"}, {"р", "r"}, {"с", "s"}, {"т", "t"}, {"у", "u"}, {"ф", "f"},
            {"ъ", ""}, {"ь", ""},
    };
    private static final String[][] LATIN = {
            {"shch", "s"}, {"sch", "s"}, {"sh", "s"}, {"ch", "c"}, {"ts", "c"}, {"tz", "c"},
            {"zh", "z"}, {"kh", "h"}, {"yu", "u"}, {"ju", "u"}, {"ya", "a"}, {"ja", "a"},
            {"yo", "o"}, {"jo", "o"}, {"ye", "e"}, {"je", "e"}, {"y", "i"}, {"j", "i"}, {"w", "v"},
    };

    /** One spelling for Cyrillic and its Latin transliterations: "Улица Восток" = "Ulitsa Vostok". */
    static String latin(String text) {
        String result = normalize(text);
        for (String[] pair : CYRILLIC) {
            result = result.replace(pair[0], pair[1]);
        }
        for (String[] pair : LATIN) {
            result = result.replace(pair[0], pair[1]);
        }
        return result;
    }

    @Nullable
    private static Result result(JSONObject item) {
        String synced = item.optString("syncedLyrics", "");
        String plain = item.optString("plainLyrics", "");
        if ("null".equals(synced)) {
            synced = "";
        }
        if ("null".equals(plain)) {
            plain = "";
        }
        List<TimedLine> lines = synced.isEmpty()
                ? Collections.emptyList() : parseLrc(synced);
        if (looksGenerated(lines)) {
            // not a real timing: such text runs ahead of the song; the plain text is still right
            lines = Collections.emptyList();
        }
        if (plain.trim().isEmpty() && !lines.isEmpty()) {
            StringBuilder text = new StringBuilder();
            for (TimedLine line : lines) {
                text.append(line.text).append('\n');
            }
            plain = text.toString();
        }
        return plain.trim().isEmpty() && lines.isEmpty()
                ? null : new Result(plain.trim(), lines);
    }

    private static boolean hasRealTiming(JSONObject item) {
        String synced = item.optString("syncedLyrics", "");
        return !synced.isEmpty() && !"null".equals(synced)
                && !looksGenerated(parseLrc(synced));
    }

    /**
     * Timing typed in without listening to the song: the first line at exactly 0:00 and round
     * times (0.00, 5.20, 10.40, 33.00 …). Timing made while listening starts with the voice and
     * has arbitrary hundredths (16.91, 40.51); round times appear there one in ten.
     */
    static boolean looksGenerated(List<TimedLine> lines) {
        List<Long> times = new ArrayList<>();
        for (TimedLine line : lines) {
            if (!line.text.trim().isEmpty()) {
                times.add(line.timeMs);
            }
        }
        if (times.size() < 8 || times.get(0) != 0) {
            return false;
        }
        long round = 0;
        for (long time : times) {
            if (time % 100 == 0) {
                round++;
            }
        }
        return round >= times.size() * 0.8;
    }

    // ---------------------------------------------------------------- query cleaning

    /** "Lyric video", "Official Audio", "| Lyrics" … after the song name, outside of brackets. */
    private static final Pattern NOISE = Pattern.compile(
            "(?iu)(?:\\s*[|•/]\\s*|\\s+)(?:official\\s+)?(?:music\\s+|lyrics?\\s+|hd\\s+|4k\\s+)?"
                    + "(?:video|audio|visuali[sz]er|lyrics?|clip|mv|клип|текст(?:\\s+песни)?)\\s*$");

    private static final Pattern BRACKETS = Pattern.compile("\\s*[(\\[【][^)\\]】]*[)\\]】]");
    private static final Pattern FEAT = Pattern.compile("(?i)\\s+(feat\\.?|ft\\.?|featuring)\\s.*$");
    private static final Pattern DASH = Pattern.compile("\\s+[-–—]\\s+");

    /**
     * "Улица Восток - Запомню (Directed by …)" by "Улица Восток" → Улица Восток / Запомню;
     * "Кукушка" by "Kino - Topic" → Kino / Кукушка; a label channel keeps the artist from the title.
     */
    static Query query(@Nullable String uploader, String rawTitle, long durationMs) {
        // YouTube Music channels ("Kino - Topic") have clean titles: "Song - Remastered" is one title
        boolean topic = uploader != null
                && uploader.trim().toLowerCase(Locale.ROOT).endsWith("- topic");
        String artist = uploader == null ? "" : uploader.trim()
                .replaceAll("(?i)\\s*-\\s*topic$", "")
                .replaceAll("(?i)vevo$", "")
                .replaceAll("(?i)\\s+official$", "")
                .trim();
        String title = BRACKETS.matcher(rawTitle).replaceAll("").trim();
        if (!topic) {
            // "SadSvit - Силуети (feat. …) Lyric video": the noise is outside the brackets
            for (String cleaned = NOISE.matcher(title).replaceAll("").trim();
                 !cleaned.equals(title) && !cleaned.isEmpty();
                 cleaned = NOISE.matcher(title).replaceAll("").trim()) {
                title = cleaned;
            }
        }
        String[] parts = DASH.split(title, 2);
        if (parts.length == 2 && !topic) {
            String left = parts[0].trim();
            String right = parts[1].trim();
            boolean uploaderIsArtist = !artist.isEmpty()
                    && (normalize(left).contains(normalize(artist))
                    || normalize(artist).contains(normalize(left)));
            // "Artist - Song": the left side names the artist (a label channel uploaded it)
            if (!normalize(right).isEmpty()) {
                artist = uploaderIsArtist ? artist : FEAT.matcher(left).replaceAll("").trim();
                title = right;
            }
        }
        title = FEAT.matcher(title).replaceAll("").replaceAll("[\"«»“”]", "").trim();
        return new Query(artist, title, Math.round(durationMs / 1000.0));
    }

    private static String normalize(String text) {
        return text.toLowerCase(Locale.ROOT).replace('ё', 'е')
                .replaceAll("[^\\p{L}\\p{N}]+", "");
    }

    // ---------------------------------------------------------------- LRC

    private static final Pattern TIME =
            Pattern.compile("\\[(\\d{1,3}):(\\d{2})(?:[.:](\\d{1,3}))?]");

    /** "[01:06.38] Hast viel geweint" lines; a line may carry several timestamps. */
    static List<TimedLine> parseLrc(String lrc) {
        List<TimedLine> lines = new ArrayList<>();
        for (String raw : lrc.split("\\r?\\n")) {
            Matcher matcher = TIME.matcher(raw);
            List<Long> times = new ArrayList<>();
            int textStart = 0;
            while (matcher.find() && matcher.start() == textStart) {
                long minutes = Long.parseLong(matcher.group(1));
                long seconds = Long.parseLong(matcher.group(2));
                String fraction = matcher.group(3);
                long millis = 0;
                if (fraction != null) {
                    millis = Long.parseLong(fraction) * (fraction.length() == 1 ? 100
                            : fraction.length() == 2 ? 10 : 1);
                }
                times.add(minutes * 60_000 + seconds * 1000 + millis);
                textStart = matcher.end();
            }
            String text = raw.substring(textStart).trim();
            for (long time : times) {
                lines.add(new TimedLine(time, text));
            }
        }
        lines.sort(Comparator.comparingLong(line -> line.timeMs));
        return lines;
    }

    // ---------------------------------------------------------------- HTTP

    @Nullable
    private static String get(String path) throws Exception {
        HttpURLConnection connection = (HttpURLConnection) new URL(API + path).openConnection();
        try {
            connection.setConnectTimeout(10_000);
            connection.setReadTimeout(15_000);
            connection.setRequestProperty("User-Agent", USER_AGENT);
            int status = connection.getResponseCode();
            if (status == HttpURLConnection.HTTP_NOT_FOUND) {
                return null;
            }
            if (status / 100 != 2) {
                throw new IllegalStateException("LRCLIB HTTP " + status);
            }
            try (InputStream input = connection.getInputStream()) {
                ByteArrayOutputStream output = new ByteArrayOutputStream();
                byte[] buffer = new byte[16_384];
                int read;
                while ((read = input.read(buffer)) != -1) {
                    output.write(buffer, 0, read);
                    if (output.size() > MAX_RESPONSE_BYTES) {
                        throw new IllegalStateException("LRCLIB response too large");
                    }
                }
                return new String(output.toByteArray(), StandardCharsets.UTF_8);
            }
        } finally {
            connection.disconnect();
        }
    }

    private static String params(String... pairs) throws Exception {
        StringBuilder query = new StringBuilder();
        for (int i = 0; i + 1 < pairs.length; i += 2) {
            if (query.length() > 0) {
                query.append('&');
            }
            query.append(pairs[i]).append('=')
                    .append(URLEncoder.encode(pairs[i + 1], "UTF-8"));
        }
        return query.toString();
    }
}
