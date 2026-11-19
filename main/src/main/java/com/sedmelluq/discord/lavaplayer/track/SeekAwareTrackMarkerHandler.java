package com.sedmelluq.discord.lavaplayer.track;

/**
 * A track marker handler which is also told about seeks while its marker is still set. A plain {@link TrackMarkerHandler}
 * only learns about a seek that jumps over its marker, so it can't tell when the track was seeked back to before an
 * earlier marker.
 */
public interface SeekAwareTrackMarkerHandler extends TrackMarkerHandler {
    /**
     * Called after every seek for which the marker of this handler was not triggered, so its position is still after the
     * new position. The marker stays set, and this can be called any number of times before
     * {@link #handle(MarkerState)}. While this is called, the position of the track is already the new position, so
     * markers added from here are compared against it.
     *
     * @param position The position the track was seeked to in milliseconds
     */
    void handleSeek(long position);
}
