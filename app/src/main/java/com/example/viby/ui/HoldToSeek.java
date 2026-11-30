package com.example.viby.ui;

import android.annotation.SuppressLint;
import android.os.Handler;
import android.os.Looper;
import android.view.HapticFeedbackConstants;
import android.view.MotionEvent;
import android.view.View;

import androidx.media3.common.Player;

import java.util.function.Supplier;

/**
 * Holding "next" or "previous" winds the track forward or back while the music keeps playing,
 * like on an MP3 player; a short tap still skips the track. The longer the button is held,
 * the faster it winds.
 */
final class HoldToSeek {

    private static final long TICK_MS = 200L;

    private final Handler handler = new Handler(Looper.getMainLooper());
    private final Supplier<Player> player;
    private final int direction;
    private long startedAt;
    private boolean winding;

    private final Runnable tick = new Runnable() {
        @Override
        public void run() {
            Player current = player.get();
            if (!winding || current == null) {
                return;
            }
            long target = target(current.getCurrentPosition(), current.getDuration(),
                    direction, System.currentTimeMillis() - startedAt);
            current.seekTo(target);
            handler.postDelayed(this, TICK_MS);
        }
    };

    private HoldToSeek(Supplier<Player> player, int direction) {
        this.player = player;
        this.direction = direction;
    }

    /** @param direction 1 winds forward, -1 back */
    @SuppressLint("ClickableViewAccessibility") // the click itself stays with the button
    static void attach(View button, Supplier<Player> player, int direction) {
        HoldToSeek seek = new HoldToSeek(player, direction);
        button.setOnLongClickListener(v -> {
            if (player.get() == null) {
                return false;
            }
            v.performHapticFeedback(HapticFeedbackConstants.LONG_PRESS);
            seek.start();
            return true; // the skip does not follow
        });
        button.setOnTouchListener((v, event) -> {
            int action = event.getActionMasked();
            if (action == MotionEvent.ACTION_UP || action == MotionEvent.ACTION_CANCEL) {
                seek.stop();
            }
            return false;
        });
        button.addOnAttachStateChangeListener(new View.OnAttachStateChangeListener() {
            @Override
            public void onViewAttachedToWindow(View v) {
            }

            @Override
            public void onViewDetachedFromWindow(View v) {
                seek.stop();
            }
        });
    }

    private void start() {
        winding = true;
        startedAt = System.currentTimeMillis();
        handler.removeCallbacks(tick);
        handler.post(tick);
    }

    private void stop() {
        winding = false;
        handler.removeCallbacks(tick);
    }

    /**
     * Next position after one tick: 1 s per tick (5x) at first, 2 s after 2 s of holding,
     * 4 s after 5 s. Never runs past the end, so holding does not skip to the next track.
     */
    static long target(long position, long duration, int direction, long heldMs) {
        long step = heldMs >= 5_000 ? 4_000 : heldMs >= 2_000 ? 2_000 : 1_000;
        long next = Math.max(0, position + direction * step);
        if (duration > 0) {
            next = Math.min(next, Math.max(0, duration - 1_000));
        }
        return next;
    }
}
