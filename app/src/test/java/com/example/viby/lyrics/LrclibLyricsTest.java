package com.example.viby.lyrics;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertTrue;

import org.json.JSONArray;
import org.json.JSONObject;
import org.junit.Test;

import java.util.Arrays;
import java.util.Collections;
import java.util.List;
import java.util.Locale;

public class LrclibLyricsTest {

    @Test
    public void lrcLinesBecomeTimedLines() {
        List<TimedLine> lines = LrclibLyrics.parseLrc(
                "[00:44.91] Скажи, кукушка, пропой\n"
                        + "[01:06.38][02:10.5] Hast viel geweint\n"
                        + "[ar: Kino]\n"
                        + "[03:00.123]\n");
        assertEquals(Arrays.asList(
                new TimedLine(44_910, "Скажи, кукушка, пропой"),
                new TimedLine(66_380, "Hast viel geweint"),
                new TimedLine(130_500, "Hast viel geweint"),
                new TimedLine(180_123, "")), lines);
    }

    @Test
    public void youtubeTitlesAreCleanedForTheSearch() {
        assertEquals(new LrclibLyrics.Query("Улица Восток", "Запомню", 186),
                LrclibLyrics.query("Улица Восток",
                        "Улица Восток - Запомню (Directed by Max Balter x Mishka)", 186_000));
        assertEquals(new LrclibLyrics.Query("Kino", "Кукушка", 400),
                LrclibLyrics.query("Kino - Topic", "Кукушка", 399_600));
        // a label uploaded it: the artist comes from the title
        assertEquals(new LrclibLyrics.Query("Armin van Buuren", "In And Out Of Love", 300),
                LrclibLyrics.query("Armada Music TV", "Armin van Buuren feat. Sharon den Adel"
                        + " - In And Out Of Love [Official Video]", 300_000));
        assertEquals(new LrclibLyrics.Query("Rammstein", "Ich Will", 217),
                LrclibLyrics.query("Rammstein Official",
                        "Rammstein - Ich Will (Official Video)", 217_000));
        // Topic titles are already clean
        assertEquals(new LrclibLyrics.Query("Eminem", "Lose Yourself - Remastered", 320),
                LrclibLyrics.query("Eminem - Topic", "Lose Yourself - Remastered", 320_000));
    }

    @Test
    public void searchPrefersSyncedLyricsOfACloseLength() throws Exception {
        JSONArray results = new JSONArray()
                .put(item("Король и Шут", "Кукла колдуна (Из сериала)", 154, "short",
                        "[00:01.00] short"))
                .put(item("Король и Шут", "Кукла колдуна", 202, "plain", ""))
                .put(item("Король и Шут", "Кукла колдуна (Из сериала «Король и Шут»)", 206,
                        "full", "[00:10.00] Тёмный, мрачный коридор"))
                .put(item("Someone", "Other song", 204, "x", "[00:01.00] x"));
        LrclibLyrics.Result result = LrclibLyrics.bestMatch(results,
                new LrclibLyrics.Query("Король и Шут", "Кукла колдуна", 204));
        assertEquals(Collections.singletonList(
                new TimedLine(10_000, "Тёмный, мрачный коридор")), result.synced);
        assertNull(LrclibLyrics.bestMatch(results,
                new LrclibLyrics.Query("Король и Шут", "Другая песня", 204)));
        // another spelling of the artist: accepted only for the same title and length
        JSONArray latin = new JSONArray().put(item("Ulitsa Vostok", "Запомню", 187, "x",
                "[00:42.39] Позабыл всё, что берег"));
        assertEquals(1, LrclibLyrics.bestMatch(latin,
                new LrclibLyrics.Query("Улица Восток", "Запомню", 186)).synced.size());
        assertNull(LrclibLyrics.bestMatch(latin,
                new LrclibLyrics.Query("Улица Восток", "Запомню", 180)));
    }

    @Test
    public void noiseAfterTheBracketsIsDropped() {
        assertEquals(new LrclibLyrics.Query("SadSvit", "Силуети", 188),
                LrclibLyrics.query("SadSvit",
                        "SadSvit - Силуети (feat. СТРУКТУРА ЩАСТЯ) Lyric video", 188_000));
        assertEquals("Love Me Not", LrclibLyrics.query("R&BHype",
                "Ravyn Lenae - Love Me Not | Official Music Video", 214_000).title);
        // a word that only ends like the noise stays
        assertEquals("Supervideo",
                LrclibLyrics.query("Band", "Band - Supervideo", 200_000).title);
    }

    @Test
    public void anotherArtistWithTheSameTitleAndLengthIsAnotherSong() throws Exception {
        JSONArray results = new JSONArray()
                .put(item("Агата Кристи", "Истерика", 178, "x", "[00:11.34] Ты была одна"))
                .put(item("Ulitsa Vostok", "Запомню", 186, "y", "[00:10.12] Запомни ночь"));
        assertNull(LrclibLyrics.bestMatch(results,
                new LrclibLyrics.Query("Cream Soda", "Истерика", 178)));
        // the same artist in another alphabet is still the same artist
        assertEquals(Collections.singletonList(new TimedLine(10_120, "Запомни ночь")),
                LrclibLyrics.bestMatch(results,
                        new LrclibLyrics.Query("Улица Восток", "Запомню", 186)).synced);
        assertEquals(LrclibLyrics.latin("Король и Шут"), LrclibLyrics.latin("Korol i Shut"));
    }

    @Test
    public void roundTimingFromZeroIsNotRealTiming() throws Exception {
        StringBuilder typed = new StringBuilder();
        StringBuilder real = new StringBuilder();
        for (int i = 0; i < 12; i++) {
            typed.append(String.format(Locale.ROOT, "[00:%02d.%02d] line %d%n",
                    i * 5, (i * 20) % 100, i));
            real.append(String.format(Locale.ROOT, "[00:%02d.%02d] line %d%n",
                    16 + i * 4, (i * 37 + 11) % 100, i));
        }
        assertTrue(LrclibLyrics.looksGenerated(LrclibLyrics.parseLrc(typed.toString())));
        assertFalse(LrclibLyrics.looksGenerated(LrclibLyrics.parseLrc(real.toString())));
        // the search skips the typed-in timing for one made while listening
        JSONArray results = new JSONArray()
                .put(item("Ravyn Lenae", "Love Me Not", 214, "p", typed.toString()))
                .put(item("R&BHype", "Ravyn Lenae - Love Me Not", 214, "p", real.toString()));
        assertEquals(16_110, LrclibLyrics.bestMatch(results,
                new LrclibLyrics.Query("Ravyn Lenae", "Love Me Not", 214)).synced.get(0).timeMs);
    }

    @Test
    public void subtitlesKeepTheirTimes() {
        String payload = "{\"events\":[{\"tStartMs\":1200,\"segs\":[{\"utf8\":\"first line\"}]},"
                + "{\"tStartMs\":3400,\"segs\":[{\"utf8\":\"second\\nthird\"}]},"
                + "{\"tStartMs\":5000,\"segs\":[{\"utf8\":\"third\"}]}]}";
        List<TimedLine> lines = YoutubeLyricsRepository.parseJson3Timed(payload);
        assertEquals(Arrays.asList(new TimedLine(1200, "first line"),
                new TimedLine(3400, "second"), new TimedLine(3400, "third")), lines);
        assertTrue(YoutubeLyricsRepository.parseJson3Timed("").isEmpty());
    }

    @Test
    public void theSungLineIsTheLastOneThatStarted() {
        List<TimedLine> lines = Arrays.asList(new TimedLine(1_000, "a"),
                new TimedLine(5_000, "b"), new TimedLine(9_000, "c"));
        assertEquals(-1, TimedLine.indexAt(lines, 500));
        assertEquals(0, TimedLine.indexAt(lines, 1_000));
        assertEquals(1, TimedLine.indexAt(lines, 8_999));
        assertEquals(2, TimedLine.indexAt(lines, 60_000));
        assertEquals(-1, TimedLine.indexAt(Collections.emptyList(), 1_000));
    }

    private static JSONObject item(String artist, String track, int duration, String plain,
                                   String synced) throws Exception {
        return new JSONObject().put("artistName", artist).put("trackName", track)
                .put("duration", duration).put("plainLyrics", plain)
                .put("syncedLyrics", synced);
    }
}
