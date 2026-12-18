package com.handmedia.app;

import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;
import android.widget.ImageButton;
import android.widget.TextView;
import androidx.annotation.NonNull;
import androidx.recyclerview.widget.RecyclerView;
import java.util.List;

public class MediaAdapter extends RecyclerView.Adapter<MediaAdapter.ViewHolder> {

    public interface OnItemActionListener {
        void onPlayClick(MediaItem item);
        void onDownloadClick(MediaItem item);
    }

    private final List<MediaItem> items;
    private final OnItemActionListener listener;

    public MediaAdapter(List<MediaItem> items, OnItemActionListener listener) {
        this.items = items;
        this.listener = listener;
    }

    @NonNull
    @Override
    public ViewHolder onCreateViewHolder(@NonNull ViewGroup parent, int viewType) {
        View view = LayoutInflater.from(parent.getContext())
                .inflate(R.layout.item_video, parent, false);
        return new ViewHolder(view);
    }

    @Override
    public void onBindViewHolder(@NonNull ViewHolder holder, int position) {
        MediaItem item = items.get(position);
        holder.title.setText(item.title);
        holder.meta.setText(item.duration);

        holder.itemView.setOnClickListener(v -> listener.onPlayClick(item));
        holder.downloadBtn.setOnClickListener(v -> listener.onDownloadClick(item));
    }

    @Override
    public int getItemCount() {
        return items.size();
    }

    static class ViewHolder extends RecyclerView.ViewHolder {
        final TextView title;
        final TextView meta;
        final ImageButton downloadBtn;

        ViewHolder(@NonNull View itemView) {
            super(itemView);
            title = itemView.findViewById(R.id.videoTitle);
            meta = itemView.findViewById(R.id.videoMeta);
            downloadBtn = itemView.findViewById(R.id.itemDownloadBtn);
        }
    }
}
