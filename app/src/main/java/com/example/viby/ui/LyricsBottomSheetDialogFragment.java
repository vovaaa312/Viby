package com.example.viby.ui;

import android.app.Dialog;
import android.content.Context;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.os.SystemClock;
import android.util.Log;
import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;
import android.widget.ProgressBar;
import android.widget.TextView;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;
import androidx.core.widget.NestedScrollView;
import androidx.lifecycle.ViewModelProvider;
import androidx.media3.common.MediaItem;
import androidx.media3.common.Player;
import androidx.recyclerview.widget.LinearLayoutManager;
import androidx.recyclerview.widget.LinearSmoothScroller;
import androidx.recyclerview.widget.RecyclerView;

import com.example.viby.R;
import com.example.viby.lyrics.TimedLine;
import com.example.viby.lyrics.YoutubeLyricsRepository;
import com.google.android.material.bottomsheet.BottomSheetBehavior;
import com.google.android.material.bottomsheet.BottomSheetDialog;
import com.google.android.material.bottomsheet.BottomSheetDialogFragment;

import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

/**
 * Pull-up sheet with the playing track's lyrics. Synced lyrics follow the song like karaoke:
 * the sung line is highlighted and kept in view, and a tap on a line seeks there. When the
 * next track starts, the sheet loads its lyrics.
 */
public class LyricsBottomSheetDialogFragment extends BottomSheetDialogFragment {

    private static final String TAG = "LyricsSheet";
    private static final String ARG_MEDIA_ID = "media_id";
    private static final String ARG_VIDEO_ID = "video_id";
    private static final String ARG_SOURCE_URL = "source_url";
    private static final String ARG_TITLE = "title";
    private static final long FOLLOW_TICK_MS = 150L;
    /** After the user scrolls the lines, the sheet stops following the song this long. */
    private static final long MANUAL_SCROLL_PAUSE_MS = 4_000L;

    private final ExecutorService worker = Executors.newSingleThreadExecutor();
    private final Handler mainHandler = new Handler(Looper.getMainLooper());
    private int requestGeneration;

    private ProgressBar progress;
    private TextView status;
    private TextView source;
    private TextView title;
    private TextView lyricsText;
    private NestedScrollView scroll;
    private RecyclerView lines;
    private LyricsLinesAdapter adapter;

    /** Media id whose lyrics are shown (or loading). */
    @Nullable
    private String shownMediaId;
    @Nullable
    private YoutubeLyricsRepository.Lyrics shownLyrics;
    private long followPausedUntil;

    private final Runnable follow = new Runnable() {
        @Override
        public void run() {
            followSong();
            mainHandler.postDelayed(this, FOLLOW_TICK_MS);
        }
    };

    static LyricsBottomSheetDialogFragment newInstance(MediaItem item) {
        LyricsBottomSheetDialogFragment fragment = new LyricsBottomSheetDialogFragment();
        fragment.setArguments(arguments(item));
        return fragment;
    }

    private static Bundle arguments(MediaItem item) {
        Bundle arguments = new Bundle();
        arguments.putString(ARG_MEDIA_ID, item.mediaId);
        if (item.mediaMetadata.title != null) {
            arguments.putString(ARG_TITLE, item.mediaMetadata.title.toString());
        }
        Bundle extras = item.mediaMetadata.extras;
        if (extras != null) {
            arguments.putString(ARG_VIDEO_ID,
                    extras.getString(PlaybackQueueController.METADATA_VIDEO_ID));
            arguments.putString(ARG_SOURCE_URL,
                    extras.getString(PlaybackQueueController.METADATA_SOURCE_URL));
        }
        return arguments;
    }

    @Nullable
    @Override
    public View onCreateView(@NonNull LayoutInflater inflater,
                             @Nullable ViewGroup container,
                             @Nullable Bundle savedInstanceState) {
        return inflater.inflate(R.layout.fragment_lyrics, container, false);
    }

    @Override
    public void onViewCreated(@NonNull View view, @Nullable Bundle savedInstanceState) {
        progress = view.findViewById(R.id.lyricsProgress);
        status = view.findViewById(R.id.lyricsStatus);
        source = view.findViewById(R.id.lyricsSource);
        title = view.findViewById(R.id.lyricsTitle);
        lyricsText = view.findViewById(R.id.lyricsText);
        scroll = view.findViewById(R.id.lyricsScroll);
        lines = view.findViewById(R.id.lyricsLines);

        adapter = new LyricsLinesAdapter(this::seekTo);
        lines.setLayoutManager(new LinearLayoutManager(requireContext()));
        lines.setAdapter(adapter);
        lines.setItemAnimator(null); // the highlight moves without a cross-fade flicker
        lines.addOnScrollListener(new RecyclerView.OnScrollListener() {
            @Override
            public void onScrollStateChanged(@NonNull RecyclerView view, int state) {
                if (state == RecyclerView.SCROLL_STATE_DRAGGING) {
                    // reading ahead: do not pull the list back while the finger is on it
                    followPausedUntil = Long.MAX_VALUE;
                } else if (state == RecyclerView.SCROLL_STATE_IDLE
                        && followPausedUntil == Long.MAX_VALUE) {
                    followPausedUntil = SystemClock.uptimeMillis() + MANUAL_SCROLL_PAUSE_MS;
                }
            }
        });

        loadLyrics(requireArguments());
    }

    @Override
    public void onStart() {
        super.onStart();
        Dialog dialog = getDialog();
        if (dialog instanceof BottomSheetDialog) {
            View sheet = ((BottomSheetDialog) dialog)
                    .findViewById(com.google.android.material.R.id.design_bottom_sheet);
            if (sheet != null) {
                int height = (int) (getResources().getDisplayMetrics().heightPixels * 0.82f);
                sheet.getLayoutParams().height = height;
                sheet.requestLayout();
                BottomSheetBehavior<View> behavior = BottomSheetBehavior.from(sheet);
                behavior.setSkipCollapsed(true);
                behavior.setState(BottomSheetBehavior.STATE_EXPANDED);
            }
        }
        mainHandler.post(follow);
    }

    @Override
    public void onStop() {
        mainHandler.removeCallbacks(follow);
        super.onStop();
    }

    @Nullable
    private Player player() {
        if (!isAdded()) {
            return null;
        }
        return new ViewModelProvider(requireActivity()).get(PlayerViewModel.class)
                .controller.getValue();
    }

    private void loadLyrics(Bundle arguments) {
        int generation = ++requestGeneration;
        String mediaId = arguments.getString(ARG_MEDIA_ID, "");
        String videoId = arguments.getString(ARG_VIDEO_ID);
        String sourceUrl = arguments.getString(ARG_SOURCE_URL);
        String trackTitle = arguments.getString(ARG_TITLE);
        shownMediaId = mediaId;
        shownLyrics = null;
        title.setText(trackTitle != null && !trackTitle.isEmpty()
                ? trackTitle : getString(R.string.lyrics_title));
        source.setText("");
        status.setText(R.string.lyrics_loading);
        status.setVisibility(View.VISIBLE);
        progress.setVisibility(View.VISIBLE);
        scroll.setVisibility(View.GONE);
        lines.setVisibility(View.GONE);

        Context app = requireContext().getApplicationContext();
        worker.execute(() -> {
            try {
                YoutubeLyricsRepository.Lyrics lyrics = YoutubeLyricsRepository.load(
                        app, mediaId, videoId, sourceUrl);
                mainHandler.post(() -> showLyrics(generation, lyrics));
            } catch (YoutubeLyricsRepository.MissingLyricsException missing) {
                mainHandler.post(() -> showMissing(generation, missing.reason));
            } catch (Exception error) {
                mainHandler.post(() -> showError(generation, error));
            }
        });
    }

    private void showLyrics(int generation, YoutubeLyricsRepository.Lyrics lyrics) {
        if (!canUpdate(generation)) {
            return;
        }
        shownLyrics = lyrics;
        progress.setVisibility(View.GONE);
        status.setVisibility(View.GONE);
        source.setText(sourceLabel(lyrics));
        if (lyrics.isSynced()) {
            adapter.submit(lyrics.lines);
            scroll.setVisibility(View.GONE);
            lines.setVisibility(View.VISIBLE);
            followPausedUntil = 0;
            followSong();
        } else {
            lyricsText.setText(lyrics.text);
            lines.setVisibility(View.GONE);
            scroll.setVisibility(View.VISIBLE);
            scroll.scrollTo(0, 0);
        }
    }

    private String sourceLabel(YoutubeLyricsRepository.Lyrics lyrics) {
        String label;
        switch (lyrics.source) {
            case LRCLIB:
                label = getString(R.string.lyrics_source_lrclib);
                break;
            case YOUTUBE_MUSIC:
                label = lyrics.detail == null || lyrics.detail.isEmpty()
                        ? getString(R.string.lyrics_source_music)
                        : getString(R.string.lyrics_source_music_attributed, lyrics.detail);
                break;
            case AUTOMATIC_SUBTITLES:
                label = getString(R.string.lyrics_source_automatic, lyrics.detail);
                break;
            default:
                label = getString(R.string.lyrics_source_manual, lyrics.detail);
                break;
        }
        return lyrics.isSynced() ? getString(R.string.lyrics_synced_hint, label) : label;
    }

    /** Highlights the sung line, keeps it in view, and loads the next track's lyrics. */
    private void followSong() {
        Player player = player();
        if (player == null || lines == null) {
            return;
        }
        MediaItem item = player.getCurrentMediaItem();
        if (item != null && shownMediaId != null && !item.mediaId.equals(shownMediaId)) {
            loadLyrics(arguments(item)); // the next track started
            return;
        }
        YoutubeLyricsRepository.Lyrics lyrics = shownLyrics;
        if (lyrics == null || !lyrics.isSynced()) {
            return;
        }
        int index = TimedLine.indexAt(lyrics.lines, player.getCurrentPosition());
        if (adapter.setActive(index) && index >= 0
                && SystemClock.uptimeMillis() >= followPausedUntil) {
            centerLine(index);
        }
    }

    /** Scrolls so that the line sits a third from the top, where the eye expects it. */
    private void centerLine(int index) {
        RecyclerView.LayoutManager manager = lines.getLayoutManager();
        if (manager == null) {
            return;
        }
        LinearSmoothScroller scroller = new LinearSmoothScroller(requireContext()) {
            @Override
            public int calculateDtToFit(int viewStart, int viewEnd, int boxStart, int boxEnd,
                                        int snapPreference) {
                int target = boxStart + (boxEnd - boxStart) / 3;
                return target - (viewStart + viewEnd) / 2;
            }

            @Override
            protected float calculateSpeedPerPixel(android.util.DisplayMetrics metrics) {
                return 60f / metrics.densityDpi; // calm, like a karaoke screen
            }
        };
        scroller.setTargetPosition(index);
        manager.startSmoothScroll(scroller);
    }

    private void seekTo(TimedLine line) {
        Player player = player();
        if (player == null) {
            return;
        }
        player.seekTo(line.timeMs);
        if (!player.isPlaying()) {
            player.play();
        }
        followPausedUntil = 0; // jump to the tapped line right away
        followSong();
    }

    private void showMissing(int generation,
                             YoutubeLyricsRepository.MissingReason reason) {
        if (!canUpdate(generation)) {
            return;
        }
        progress.setVisibility(View.GONE);
        source.setText("");
        status.setText(reason == YoutubeLyricsRepository.MissingReason.NO_YOUTUBE_SOURCE
                ? R.string.lyrics_local_track : R.string.lyrics_not_found);
    }

    private void showError(int generation, Exception error) {
        if (!canUpdate(generation)) {
            return;
        }
        Log.e(TAG, "Could not load lyrics", error);
        progress.setVisibility(View.GONE);
        source.setText("");
        status.setText(R.string.lyrics_load_failed);
    }

    private boolean canUpdate(int generation) {
        return generation == requestGeneration && isAdded() && status != null;
    }

    @Override
    public void onDestroyView() {
        requestGeneration++;
        mainHandler.removeCallbacks(follow);
        progress = null;
        status = null;
        source = null;
        title = null;
        lyricsText = null;
        scroll = null;
        lines = null;
        super.onDestroyView();
    }

    @Override
    public void onDestroy() {
        worker.shutdownNow();
        super.onDestroy();
    }
}
