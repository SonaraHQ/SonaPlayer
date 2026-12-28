package com.sedmelluq.discord.lavaplayer.filter

import com.sedmelluq.discord.lavaplayer.format.AudioDataFormat
import com.sedmelluq.discord.lavaplayer.format.StandardAudioDataFormats
import com.sedmelluq.discord.lavaplayer.player.AudioPlayer
import com.sedmelluq.discord.lavaplayer.player.DefaultAudioPlayerManager
import com.sedmelluq.discord.lavaplayer.source.local.LocalAudioSourceManager
import com.sedmelluq.discord.lavaplayer.track.AudioReference
import com.sedmelluq.discord.lavaplayer.track.AudioTrack
import com.sedmelluq.discord.lavaplayer.track.AudioTrackInfo
import com.sedmelluq.discord.lavaplayer.track.BaseAudioTrack
import com.sedmelluq.discord.lavaplayer.track.DelegatedAudioTrack
import com.sedmelluq.discord.lavaplayer.track.playback.AudioFrame
import com.sedmelluq.discord.lavaplayer.track.playback.LocalAudioTrackExecutor
import spock.lang.AutoCleanup
import spock.lang.Specification
import spock.lang.TempDir

import java.nio.ByteBuffer
import java.util.concurrent.CompletableFuture
import java.util.concurrent.TimeUnit

class PlaybackPositionSpec extends Specification {
    @AutoCleanup("shutdown")
    DefaultAudioPlayerManager manager = new DefaultAudioPlayerManager()

    @TempDir
    File directory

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

    def "answers and seeks without waiting for the thread that plays the track"() {
        given:
        def track = new DelegatedAudioTrack(new AudioTrackInfo("", "", 90_000, "", false, "")) {
            @Override
            void process(LocalAudioTrackExecutor executor) {
            }
        }
        def answer = null

        when:
        synchronized (track) {
            answer = CompletableFuture.supplyAsync {
                track.position = 60_000
                [track.duration, track.position]
            }.get(5, TimeUnit.SECONDS)
        }

        then:
        answer == [90_000, 60_000]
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

    def "applies new filters to the audio that is already buffered, from speed #before to #after"() {
        given:
        manager.frameBufferDuration = 5000
        player.filterFactory = before == 1 ? null : new SpeedFactory(before)
        player.playTrack(new TellingTrack())
        play(100)
        sleep(200)

        when:
        player.filterFactory = after == 1 ? null : new SpeedFactory(after)
        def positions = playInRealTime(30).collect { heard(it) }
        positions += play(400).collect { heard(it) }

        def steps = (1..<positions.size()).collect { index -> positions[index] - positions[index - 1] }
        def change = steps.findIndexOf { it == 20 * after }

        then:
        change in 0..15
        steps.take(change).every { it == 20 * before }
        steps.drop(change + 1).every { it == 20 * after }

        where:
        before | after
        1      | 2
        2      | 1
        2      | 3
        3      | 1
    }

    def "follows the track when the filters are removed and added again at once"() {
        given:
        def track = new TellingTrack()
        manager.frameBufferDuration = 5000
        track.readDelay = 5
        player.filterFactory = new SpeedFactory(3)
        player.playTrack(track)
        sleep(1500)

        when:
        player.filterFactory = null
        sleep(50)
        player.filterFactory = new SpeedFactory(2)
        sleep(50)
        track.readDelay = 0
        def frames = play(300)

        then:
        frames.every { Math.abs(it.timecode - heard(it)) <= 40 }
    }

    def "keeps playing while a slow seek follows a filter change"() {
        given:
        manager.frameBufferDuration = 5000
        player.playTrack(new TellingTrack(0, 400))
        play(100)
        sleep(200)

        when:
        player.filterFactory = new SpeedFactory(2)
        player.provide()
        sleep(delay)
        player.playingTrack.position = 60_000

        def frames = (1..60).collect {
            sleep(20)
            player.provide()
        }

        then:
        frames.every { it != null }
        frames.last().timecode > 60_000

        where:
        delay << [0, 1, 3, 10, 30]
    }

    def "seeks back while slow input follows a filter change, seek ghosting #ghosting"() {
        given:
        def track = new TellingTrack()
        manager.useSeekGhosting = ghosting
        manager.frameBufferDuration = 5000
        player.playTrack(track)
        play(500)
        sleep(200)

        when:
        track.readDelay = 5
        player.filterFactory = new SpeedFactory(2)
        player.provide()
        sleep(200)
        player.playingTrack.position = 1000
        sleep(200)
        track.readDelay = 0
        def frames = play(50)

        then:
        frames.any { it.timecode >= 1000 && it.timecode <= 1100 }

        where:
        ghosting << [true, false]
    }

    def "plays every song of an ogg radio when the filters change around the end of one, from speed #before to #after"() {
        given: "six songs of three seconds in a row, the way a radio sends them"
        def radio = new File(directory, "radio.ogg")
        6.times { radio << getClass().getResource("/ogg/tagged.opus").bytes }

        manager.frameBufferDuration = 5000
        player.filterFactory = before == 0 ? null : new SpeedFactory(before)
        player.playTrack(new LocalAudioSourceManager().loadItem(manager, new AudioReference(radio.path, null)) as AudioTrack)
        def frames = play(played)
        sleep(200)

        when:
        player.filterFactory = after == 0 ? null : new SpeedFactory(after)
        def frame

        while ((frame = player.provide(5, TimeUnit.SECONDS)) != null) {
            frames << frame
        }

        def steps = (1..<frames.size()).collect { index -> frames[index].timecode - frames[index - 1].timecode }

        then:
        steps.every { it > 0 && it <= 80 }
        frames.last().timecode > 17_000

        where:
        before | after | played
        1      | 1     | 40
        1      | 1     | 130
        1      | 2     | 40
        0      | 2     | 40
        0      | 1     | 130
        2      | 0     | 40
    }

    private List<AudioFrame> playInRealTime(int count) {
        (1..count).collect {
            sleep(20)
            player.provide(5, TimeUnit.SECONDS)
        }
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
        private final long seekDelay
        volatile long readDelay

        TellingTrack(long seekError = 0, long seekDelay = 0) {
            super(new AudioTrackInfo("title", "author", 300_000, "id", false, "uri"))
            this.seekError = seekError
            this.seekDelay = seekDelay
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

                    if (readDelay > 0) {
                        Thread.sleep(readDelay)
                    }
                }
            }, { long requested ->
                sleep(seekDelay)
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
