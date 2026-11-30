package com.example.viby.lyrics;

import androidx.annotation.NonNull;

import java.util.Objects;

/** A lyrics line and the moment it is sung, from the start of the track. Empty text = a pause. */
public final class TimedLine {

    public final long timeMs;
    @NonNull
    public final String text;

    public TimedLine(long timeMs, @NonNull String text) {
        this.timeMs = timeMs;
        this.text = text;
    }

    @Override
    public boolean equals(Object other) {
        if (this == other) {
            return true;
        }
        if (!(other instanceof TimedLine)) {
            return false;
        }
        TimedLine line = (TimedLine) other;
        return timeMs == line.timeMs && text.equals(line.text);
    }

    @Override
    public int hashCode() {
        return Objects.hash(timeMs, text);
    }

    @NonNull
    @Override
    public String toString() {
        return timeMs + " " + text;
    }

    /**
     * Index of the line being sung at {@code positionMs}: the last line that has started, or
     * -1 before the first one. Lines must be sorted by time.
     */
    public static int indexAt(java.util.List<TimedLine> lines, long positionMs) {
        int low = 0;
        int high = lines.size() - 1;
        int found = -1;
        while (low <= high) {
            int middle = (low + high) >>> 1;
            if (lines.get(middle).timeMs <= positionMs) {
                found = middle;
                low = middle + 1;
            } else {
                high = middle - 1;
            }
        }
        return found;
    }
}
