package com.sedmelluq.discord.lavaplayer.container.ogg;

import com.sedmelluq.discord.lavaplayer.tools.FriendlyException;
import com.sedmelluq.discord.lavaplayer.tools.io.SeekableInputStream;
import com.sedmelluq.discord.lavaplayer.track.AudioTrackInfo;
import com.sedmelluq.discord.lavaplayer.track.BaseAudioTrack;
import com.sedmelluq.discord.lavaplayer.track.playback.AudioProcessingContext;
import com.sedmelluq.discord.lavaplayer.track.playback.LocalAudioTrackExecutor;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import java.io.IOException;

import static com.sedmelluq.discord.lavaplayer.tools.FriendlyException.Severity.SUSPICIOUS;

/**
 * Audio track which handles an OGG stream.
 */
public class OggAudioTrack extends BaseAudioTrack {
    private static final Logger log = LoggerFactory.getLogger(OggAudioTrack.class);

    private final SeekableInputStream inputStream;
    private OggPacketInputStream packetInputStream;
    private OggTrackHandler handler;

    /**
     * @param trackInfo   Track info
     * @param inputStream Input stream for the OGG stream
     */
    public OggAudioTrack(AudioTrackInfo trackInfo, SeekableInputStream inputStream) {
        super(trackInfo);

        this.inputStream = inputStream;
    }

    @Override
    public void process(final LocalAudioTrackExecutor localExecutor) throws IOException {
        inputStream.setReportRestarts(true);
        packetInputStream = new OggPacketInputStream(inputStream, false);
        OggTrackBlueprint blueprint = OggTrackLoader.loadTrackBlueprint(packetInputStream);

        log.debug("Starting to play an OGG track {}", getIdentifier());

        if (blueprint == null) {
            throw new IOException("Stream terminated before the first packet.");
        }

        handler = blueprint.loadTrackHandler(packetInputStream);

        try {
            handler.initialise(localExecutor.getProcessingContext(), 0, 0);

            localExecutor.executeProcessingLoop(() -> {
                try {
                    processTrackLoop(localExecutor.getProcessingContext());
                } catch (IOException e) {
                    throw new FriendlyException("Stream broke when playing OGG track.", SUSPICIOUS, e);
                }
            }, timecode -> handler.seekToTimecode(timecode), true);
        } finally {
            handler.close();
        }
    }

    private void processTrackLoop(AudioProcessingContext context) throws IOException, InterruptedException {
        while (true) {
            OggTrackBlueprint blueprint;

            try {
                handler.provideFrames();
                blueprint = OggTrackLoader.loadTrackBlueprint(packetInputStream);
            } catch (SeekableInputStream.RestartedException e) {
                log.debug("OGG track {} starts again after a lost connection.", getIdentifier());
                packetInputStream = new OggPacketInputStream(inputStream, false);
                blueprint = OggTrackLoader.loadTrackBlueprint(packetInputStream);
            }

            if (blueprint == null) {
                return;
            }

            handler.close();
            handler = blueprint.loadTrackHandler(packetInputStream);

            /* the next song of a radio continues the timecodes, as the end of the previous one is still buffered */
            Long lastTimecode = context.frameBuffer.getLastInputTimecode();
            long timecode = lastTimecode == null ? getPosition() : lastTimecode + context.outputFormat.frameDuration();
            handler.initialise(context, timecode, timecode);
        }
    }
}
