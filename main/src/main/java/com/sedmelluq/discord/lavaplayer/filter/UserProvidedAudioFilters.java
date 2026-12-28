package com.sedmelluq.discord.lavaplayer.filter;

import com.sedmelluq.discord.lavaplayer.filter.volume.PcmVolumeProcessor;
import com.sedmelluq.discord.lavaplayer.format.AudioDataFormat;
import com.sedmelluq.discord.lavaplayer.format.transcoder.AudioChunkDecoder;
import com.sedmelluq.discord.lavaplayer.format.transcoder.AudioChunkEncoder;
import com.sedmelluq.discord.lavaplayer.track.playback.AudioFrame;
import com.sedmelluq.discord.lavaplayer.track.playback.AudioProcessingContext;
import com.sedmelluq.discord.lavaplayer.track.playback.ImmutableAudioFrame;

import java.nio.ByteBuffer;
import java.nio.ByteOrder;
import java.nio.ShortBuffer;
import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Collections;
import java.util.Iterator;
import java.util.List;

/**
 * An composite audio filter for filters provided by a {@link PcmFilterFactory}. Automatically rebuilds the chain
 * whenever the filter factory is changed. New filters replace the audio that is still in the frame buffer instead of
 * only applying after it. Without filters, that audio is recovered from the frame buffer itself. With filters, their
 * input is kept encoded in the output format for as long as its result is in the frame buffer.
 */
public class UserProvidedAudioFilters extends CompositeAudioFilter {
    private static final double MAXIMUM_KEPT_SPEED = 3.0;
    private static final int EXTRA_KEPT_FRAMES = 25;
    private static final int WARM_UP_FRAMES = 5;

    private final AudioProcessingContext context;
    private final AudioDataFormat format;
    private final UniversalPcmAudioFilter nextFilter;
    private final boolean hotSwapEnabled;
    private AudioFilterChain chain;

    /* positions count samples of all channels from the start of the track */
    private final short[] recentInput;
    private long inputPosition;

    private final PcmVolumeProcessor volumeProcessor = new PcmVolumeProcessor(100);
    private final ArrayDeque<AudioFrame> keptInput = new ArrayDeque<>();
    private ShortBuffer keptChunk;
    private long keptPosition;
    private AudioChunkEncoder keptInputEncoder;

    private Iterator<AudioFrame> replay;
    private AudioChunkDecoder replayDecoder;
    private ShortBuffer replayChunk;
    private int replaySkip;

    /**
     * @param context    Configuration and output information for processing
     * @param nextFilter The next filter that should be processed after this one.
     */
    public UserProvidedAudioFilters(AudioProcessingContext context, UniversalPcmAudioFilter nextFilter) {
        this.context = context;
        this.format = context.outputFormat;
        this.nextFilter = nextFilter;
        this.hotSwapEnabled = context.filterHotSwapEnabled;
        this.chain = buildFragment(context, nextFilter);
        this.recentInput = new short[hotSwapEnabled ? format.totalSampleCount() * 2 : 0];

        if (hotSwapEnabled && chain.context != null) {
            startKeepingInput();
        }
    }

    private static AudioFilterChain buildFragment(AudioProcessingContext context,
                                                  UniversalPcmAudioFilter nextFilter) {

        PcmFilterFactory factory = context.playerOptions.filterFactory.get();
        nextFilter.speedChanged(factory == null ? 1.0 : factory.getSpeed());

        if (factory == null) {
            return new AudioFilterChain(nextFilter, Collections.emptyList(), null);
        } else {
            FilterChainBuilder builder = new FilterChainBuilder();

            List<AudioFilter> filters = new ArrayList<>(factory.buildChain(null, context.outputFormat, nextFilter));

            if (filters.isEmpty()) {
                return new AudioFilterChain(nextFilter, Collections.emptyList(), factory);
            }

            Collections.reverse(filters);

            for (AudioFilter filter : filters) {
                builder.addFirst(filter);
            }

            return builder.build(factory, context.outputFormat.channelCount);
        }
    }

    @Override
    protected List<AudioFilter> getFilters() {
        return chain.filters;
    }

    @Override
    public void seekPerformed(long requestedTime, long providedTime) {
        inputPosition = toPosition(providedTime);
        keptPosition = inputPosition;
        keptInput.clear();
        endReplay();

        if (chain.context == null) {
            stopKeepingInput();
        } else if (keptInputEncoder != null) {
            keptChunk.clear();
        }

        super.seekPerformed(requestedTime, providedTime);
    }

    @Override
    public void close() {
        super.close();
        endReplay();
        stopKeepingInput();
    }

    @Override
    public void process(float[][] input, int offset, int length) throws InterruptedException {
        if (hotSwapEnabled) {
            applyFilterChanges();

            for (int i = offset; i < offset + length; i++) {
                for (int channel = 0; channel < format.channelCount; channel++) {
                    remember((short) Math.min(Math.max((int) (input[channel][i] * 32768.f), -32768), 32767));
                }
            }
        }

        chain.input.process(input, offset, length);
    }

    @Override
    public void process(short[] input, int offset, int length) throws InterruptedException {
        if (hotSwapEnabled) {
            applyFilterChanges();

            for (int i = offset; i < offset + length; i++) {
                remember(input[i]);
            }
        }

        chain.input.process(input, offset, length);
    }

    @Override
    public void process(ShortBuffer buffer) throws InterruptedException {
        if (hotSwapEnabled) {
            applyFilterChanges();

            for (int i = buffer.position(); i < buffer.limit(); i++) {
                remember(buffer.get(i));
            }
        }

        chain.input.process(buffer);
    }

    @Override
    public void process(short[][] input, int offset, int length) throws InterruptedException {
        if (hotSwapEnabled) {
            applyFilterChanges();

            for (int i = offset; i < offset + length; i++) {
                for (int channel = 0; channel < format.channelCount; channel++) {
                    remember(input[channel][i]);
                }
            }
        }

        chain.input.process(input, offset, length);
    }

    private long toPosition(long timecode) {
        return timecode * format.sampleRate / 1000 * format.channelCount;
    }

    private void remember(short sample) {
        recentInput[(int) (inputPosition++ % recentInput.length)] = sample;

        if (keptInputEncoder != null) {
            keep(sample);
        }
    }

    private void keep(short sample) {
        keptChunk.put(sample);

        if (!keptChunk.hasRemaining()) {
            long timecode = keptPosition / format.channelCount * 1000 / format.sampleRate;

            keptChunk.clear();
            keptInput.add(new ImmutableAudioFrame(timecode, keptInputEncoder.encode(keptChunk), 100, format));
            keptChunk.clear();
            keptPosition += format.totalSampleCount();

            double speed = Math.max(1.0, Math.min(speed(), MAXIMUM_KEPT_SPEED));

            while (keptInput.size() > context.frameBuffer.getFullCapacity() * speed + EXTRA_KEPT_FRAMES) {
                keptInput.remove();
            }
        }
    }

    private void startKeepingInput() {
        keptInputEncoder = format.createEncoder(context.configuration);
        keptChunk = createChunk();
        keptPosition = inputPosition;
    }

    private void stopKeepingInput() {
        if (keptInputEncoder != null) {
            keptInputEncoder.close();
            keptInputEncoder = null;
            keptChunk = null;
            keptInput.clear();
        }
    }

    private void keepBuffered(List<AudioFrame> frames) {
        startReplay();
        keptPosition = toPosition(frames.get(0).getTimecode());

        for (AudioFrame frame : frames) {
            keepAll(decode(frame));
        }

        keepAll(recentInputFrom(keptPosition + keptChunk.position()));
    }

    private void keepAll(ShortBuffer samples) {
        while (samples.hasRemaining()) {
            keep(samples.get());
        }
    }

    private ShortBuffer recentInputFrom(long position) {
        ShortBuffer samples = ShortBuffer.allocate(recentInput.length);

        for (long i = Math.max(position, inputPosition - recentInput.length); i < inputPosition; i++) {
            samples.put(recentInput[(int) (i % recentInput.length)]);
        }

        samples.flip();
        return samples;
    }

    private void startReplay() {
        endReplay();
        replayDecoder = format.createDecoder();
        replayChunk = createChunk();
        replaySkip = keptInputEncoder.getDelay() * format.channelCount;
    }

    private void endReplay() {
        if (replayDecoder != null) {
            replayDecoder.close();
            replayDecoder = null;
            replayChunk = null;
            replay = null;
        }
    }

    private ShortBuffer decode(AudioFrame frame) {
        replayDecoder.decode(frame.getData(), replayChunk);
        volumeProcessor.applyVolume(frame.getVolume(), 100, replayChunk);

        int skipped = Math.min(replaySkip, replayChunk.remaining());
        replayChunk.position(skipped);
        replaySkip -= skipped;
        return replayChunk;
    }

    private ShortBuffer createChunk() {
        return ByteBuffer.allocateDirect(format.totalSampleCount() * 2).order(ByteOrder.nativeOrder()).asShortBuffer();
    }

    private void applyFilterChanges() throws InterruptedException {
        while (true) {
            if (context.playerOptions.filterFactory.get() != chain.context) {
                rebuildChain();
            }

            if (replay == null) {
                return;
            }

            if (replay.hasNext()) {
                chain.input.process(decode(replay.next()));
            } else {
                ShortBuffer samples = recentInputFrom(keptPosition - keptInputEncoder.getDelay() * format.channelCount);
                endReplay();

                if (chain.context == null) {
                    stopKeepingInput();
                }

                chain.input.process(samples);
            }
        }
    }

    private void rebuildChain() throws InterruptedException {
        boolean inputKept = keptInputEncoder != null;
        long earliestTimecode = !inputKept ? 0 : keptInput.isEmpty() ? Long.MAX_VALUE : keptInput.element().getTimecode();
        List<AudioFrame> frames = new ArrayList<>();
        Long replacedTimecode = context.frameBuffer.takeFrom(earliestTimecode, frames);

        if (replacedTimecode == null) {
            flush();
        }

        super.close();
        chain = buildFragment(context, nextFilter);

        if (!inputKept) {
            startKeepingInput();

            if (replacedTimecode != null) {
                keepBuffered(frames);
            }
        }

        if (replacedTimecode != null) {
            long keptTimecode = keptInput.element().getTimecode();
            double frameDuration = format.frameDuration() * speed();
            int warmUpFrames = (int) Math.min(WARM_UP_FRAMES, (replacedTimecode - keptTimecode) / frameDuration);
            long timecode = replacedTimecode - (long) (warmUpFrames * frameDuration);

            nextFilter.seekPerformed(timecode, timecode);
            startReplay();
            replay = keptInput.iterator();
            replaySkip += (int) (toPosition(timecode) - toPosition(keptTimecode));
        } else if (replay == null && chain.context == null) {
            stopKeepingInput();
        }
    }

    private double speed() {
        PcmFilterFactory factory = (PcmFilterFactory) chain.context;
        return factory == null ? 1.0 : factory.getSpeed();
    }
}
