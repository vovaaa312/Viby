package com.example.viby.ui;

import android.graphics.Typeface;
import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;
import android.widget.TextView;

import androidx.annotation.NonNull;
import androidx.recyclerview.widget.RecyclerView;

import com.example.viby.R;
import com.example.viby.lyrics.TimedLine;

import java.util.ArrayList;
import java.util.List;

/** Synced lyrics, karaoke style: the sung line is bright and bold, a tap seeks to a line. */
final class LyricsLinesAdapter extends RecyclerView.Adapter<LyricsLinesAdapter.Holder> {

    interface Listener {
        void onLineClick(TimedLine line);
    }

    /** Lines already sung and lines to come are dimmed; the sung line stands out. */
    private static final float PAST_ALPHA = 0.45f;
    private static final float NEXT_ALPHA = 0.7f;

    private final List<TimedLine> lines = new ArrayList<>();
    private final Listener listener;
    private int active = -1;

    LyricsLinesAdapter(Listener listener) {
        this.listener = listener;
    }

    void submit(List<TimedLine> newLines) {
        lines.clear();
        lines.addAll(newLines);
        active = -1;
        notifyDataSetChanged(); // a whole new song
    }

    /** @return whether the highlighted line changed */
    boolean setActive(int index) {
        if (index == active) {
            return false;
        }
        active = index;
        // the dimming of every line depends on the active one; a payload rebinds only the look
        notifyItemRangeChanged(0, lines.size(), PAYLOAD_ACTIVE);
        return true;
    }

    private static final Object PAYLOAD_ACTIVE = new Object();

    @NonNull
    @Override
    public Holder onCreateViewHolder(@NonNull ViewGroup parent, int viewType) {
        View view = LayoutInflater.from(parent.getContext())
                .inflate(R.layout.item_lyrics_line, parent, false);
        return new Holder(view);
    }

    @Override
    public void onBindViewHolder(@NonNull Holder holder, int position) {
        TimedLine line = lines.get(position);
        // an empty line is an instrumental pause
        holder.text.setText(line.text.isEmpty() ? "♪" : line.text);
        holder.itemView.setOnClickListener(v -> {
            int at = holder.getBindingAdapterPosition();
            if (at != RecyclerView.NO_POSITION) {
                listener.onLineClick(lines.get(at));
            }
        });
        bindState(holder, position);
    }

    @Override
    public void onBindViewHolder(@NonNull Holder holder, int position,
                                 @NonNull List<Object> payloads) {
        if (payloads.contains(PAYLOAD_ACTIVE)) {
            bindState(holder, position);
        } else {
            onBindViewHolder(holder, position);
        }
    }

    private void bindState(Holder holder, int position) {
        boolean current = position == active;
        holder.text.setTypeface(null, current ? Typeface.BOLD : Typeface.NORMAL);
        holder.text.setAlpha(current ? 1f : position < active ? PAST_ALPHA : NEXT_ALPHA);
    }

    @Override
    public int getItemCount() {
        return lines.size();
    }

    static final class Holder extends RecyclerView.ViewHolder {
        final TextView text;

        Holder(View itemView) {
            super(itemView);
            text = itemView.findViewById(R.id.lyricsLine);
        }
    }
}
