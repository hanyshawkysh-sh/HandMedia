package com.handmedia.app;

public class MediaItem {
    public final String title;
    public final String duration;
    public final String videoUrl;
    public final String audioUrl;

    public MediaItem(String title, String duration, String videoUrl, String audioUrl) {
        this.title = title;
        this.duration = duration;
        this.videoUrl = videoUrl;
        this.audioUrl = audioUrl;
    }
}
