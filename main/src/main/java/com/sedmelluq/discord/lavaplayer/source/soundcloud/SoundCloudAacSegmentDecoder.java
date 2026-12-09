package com.sedmelluq.discord.lavaplayer.source.soundcloud;

import com.sedmelluq.discord.lavaplayer.container.mpeg.MpegAacTrackConsumer;
import com.sedmelluq.discord.lavaplayer.container.mpeg.MpegFileLoader;
import com.sedmelluq.discord.lavaplayer.container.mpeg.MpegTrackInfo;
import com.sedmelluq.discord.lavaplayer.container.mpeg.reader.MpegFileTrackProvider;
import com.sedmelluq.discord.lavaplayer.tools.FriendlyException;
import com.sedmelluq.discord.lavaplayer.tools.io.SeekableInputStream;
import com.sedmelluq.discord.lavaplayer.track.playback.AudioProcessingContext;

import java.io.IOException;
import java.util.function.Supplier;

import static com.sedmelluq.discord.lavaplayer.tools.FriendlyException.Severity.SUSPICIOUS;

public class SoundCloudAacSegmentDecoder implements SoundCloudSegmentDecoder {
    private final Supplier<SeekableInputStream> nextStreamProvider;

    public SoundCloudAacSegmentDecoder(Supplier<SeekableInputStream> nextStreamProvider) {
        this.nextStreamProvider = nextStreamProvider;
    }

    @Override
    public void prepareStream(boolean beginning) {
    }

    @Override
    public void resetStream() {
    }

    @Override
    public void playStream(
        AudioProcessingContext context,
        long startPosition,
        long desiredPosition
    ) throws InterruptedException, IOException {
        try (SeekableInputStream stream = nextStreamProvider.get()) {
            MpegFileLoader file = new MpegFileLoader(stream);
            file.parseHeaders();

            MpegTrackInfo track = file.getTrackList().stream()
                .filter(info -> "soun".equals(info.handler) && "mp4a".equals(info.codecName))
                .findFirst()
                .orElseThrow(() -> new FriendlyException("No AAC audio track in the SoundCloud stream.", SUSPICIOUS, null));
            MpegAacTrackConsumer consumer = new MpegAacTrackConsumer(context, track);

            try {
                MpegFileTrackProvider reader = file.loadReader(consumer);

                if (reader == null) {
                    throw new FriendlyException("Unknown MP4 format in the SoundCloud stream.", SUSPICIOUS, null);
                }

                consumer.seekPerformed(desiredPosition, startPosition);
                reader.provideFrames();
            } finally {
                consumer.close();
            }
        }
    }

    @Override
    public void close() {
    }
}
