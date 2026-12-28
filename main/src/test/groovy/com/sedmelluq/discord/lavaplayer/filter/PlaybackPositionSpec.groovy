package com.sedmelluq.discord.lavaplayer.filter

import com.sedmelluq.discord.lavaplayer.format.AudioDataFormat
import com.sedmelluq.discord.lavaplayer.format.StandardAudioDataFormats
import com.sedmelluq.discord.lavaplayer.player.AudioPlayer
import com.sedmelluq.discord.lavaplayer.player.DefaultAudioPlayerManager
import com.sedmelluq.discord.lavaplayer.track.AudioTrack
import com.sedmelluq.discord.lavaplayer.track.AudioTrackInfo
import com.sedmelluq.discord.lavaplayer.track.BaseAudioTrack
import com.sedmelluq.discord.lavaplayer.track.playback.AudioFrame
import com.sedmelluq.discord.lavaplayer.track.playback.LocalAudioTrackExecutor
import spock.lang.AutoCleanup
import spock.lang.Specification

import java.nio.ByteBuffer
import java.util.concurrent.TimeUnit

class PlaybackPositionSpec extends Specification {
    @AutoCleanup("shutdown")
    DefaultAudioPlayerManager manager = new DefaultAudioPlayerManager()

    AudioPlayer player

    def setup() {
        manager.configuration.outputFormat = StandardAudioDataFormats.DISCORD_PCM_S16_BE
        manager.configuration.filterHotSwapEnabled = true
        manager.frameBufferDuration = 200

        player = manager.createPlayer()
    }

    def "follows the track at speed #speed"() {
        given:
        player.filterFactory = new SpeedFactory(speed)

        when:
        player.playTrack(new TellingTrack())
        def frames = play(200)

        then:
        (0..<200).every { index -> frames[index].timecode == index * 20 * speed }
        frames.every { it.timecode == heard(it) }

        where:
        speed << [1, 2, 3]
    }

    def "follows the track when the filters change while it plays"() {
        given:
        player.playTrack(new TellingTrack())

        when:
        def frames = play(100)
        player.filterFactory = new SpeedFactory(2)
        frames += play(100)
        player.filterFactory = new SpeedFactory(3)
        frames += play(100)
        player.filterFactory = null
        frames += play(100)

        then:
        frames.every { Math.abs(it.timecode - heard(it)) <= 40 }
        frames.last().timecode > 10_000
    }

    def "follows the track after a seek that lands too early, from speed #before to #after"() {
        given:
        player.filterFactory = before == 1 ? null : new SpeedFactory(before)
        player.playTrack(new TellingTrack(4000))
        play(50)

        when:
        player.playingTrack.position = 60_000
        player.filterFactory = after == 1 ? null : new SpeedFactory(after)
        def frames = play(200).findAll { it.timecode >= 60_000 }

        then:
        frames.size() > 100
        frames.first().timecode == 60_000
        frames.every { Math.abs(it.timecode - heard(it)) <= 40 }

        where:
        before | after
        1      | 1
        2      | 2
        1      | 2
        2      | 1
        3      | 2
    }

    private List<AudioFrame> play(int count) {
        (1..count).collect { player.provide(5, TimeUnit.SECONDS) }
    }

    private static long heard(AudioFrame frame) {
        ByteBuffer.wrap(frame.data).getShort() * 10
    }

    /** A track whose samples hold their own position, in steps of 10 ms. */
    static class TellingTrack extends BaseAudioTrack {
        private final long seekError

        TellingTrack(long seekError = 0) {
            super(new AudioTrackInfo("title", "author", 300_000, "id", false, "uri"))
            this.seekError = seekError
        }

        @Override
        void process(LocalAudioTrackExecutor executor) {
            def pipeline = AudioPipelineFactory.create(executor.processingContext, new PcmFormat(2, 48000))
            long position = 0

            executor.executeProcessingLoop({
                while (position < 300_000) {
                    def samples = new short[960]
                    Arrays.fill(samples, (short) position.intdiv(10))
                    position += 10

                    pipeline.process(samples, 0, samples.length)
                }
            }, { long requested ->
                position = Math.max(0, requested - seekError)
                pipeline.seekPerformed(requested, position)
            })
        }
    }

    static class SpeedFactory implements PcmFilterFactory {
        final double speed

        SpeedFactory(double speed) {
            this.speed = speed
        }

        @Override
        List<AudioFilter> buildChain(AudioTrack track, AudioDataFormat format, UniversalPcmAudioFilter output) {
            [new SkippingFilter(output, (int) speed)]
        }
    }

    /** Plays faster by keeping one sample out of the given number. */
    static class SkippingFilter implements FloatPcmAudioFilter {
        private final UniversalPcmAudioFilter output
        private final int speed
        private long index

        SkippingFilter(UniversalPcmAudioFilter output, int speed) {
            this.output = output
            this.speed = speed
        }

        @Override
        void process(float[][] input, int offset, int length) {
            def kept = new float[2][length]
            int count = 0

            for (int i = offset; i < offset + length; i++) {
                if (index++ % speed == 0) {
                    kept[0][count] = input[0][i]
                    kept[1][count++] = input[1][i]
                }
            }

            output.process(kept, 0, count)
        }

        @Override
        void seekPerformed(long requestedTime, long providedTime) {
        }

        @Override
        void flush() {
        }

        @Override
        void close() {
        }
    }
}
