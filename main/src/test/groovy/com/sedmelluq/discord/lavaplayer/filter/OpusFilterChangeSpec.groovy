package com.sedmelluq.discord.lavaplayer.filter

import com.sedmelluq.discord.lavaplayer.container.common.OpusPacketRouter
import com.sedmelluq.discord.lavaplayer.format.AudioDataFormat
import com.sedmelluq.discord.lavaplayer.natives.opus.OpusDecoder
import com.sedmelluq.discord.lavaplayer.natives.opus.OpusEncoder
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
import java.nio.ByteOrder
import java.nio.ShortBuffer
import java.util.concurrent.TimeUnit

class OpusFilterChangeSpec extends Specification {
    @AutoCleanup("shutdown")
    DefaultAudioPlayerManager manager = new DefaultAudioPlayerManager()

    @AutoCleanup
    OpusDecoder decoder = new OpusDecoder(48000, 2)

    def "applies filter changes to the opus packets that are already buffered"() {
        given:
        manager.configuration.filterHotSwapEnabled = true

        def player = manager.createPlayer()
        player.playTrack(new ToneTrack())

        def before = play(player, 100)
        sleep(200)

        when: "a filter that mutes the audio is added"
        player.filterFactory = new MutingFactory()
        def muted = play(player, 100)

        and: "the filter is removed"
        player.filterFactory = null
        def restored = play(player, 100)

        then:
        before.drop(5).every { it.loud }
        muted.findIndexOf { !it.loud } in 1..20
        muted.drop(20).every { !it.loud }
        restored.findIndexOf { it.loud } in 1..20
        restored.drop(20).every { it.loud }

        and: "no audio is skipped or repeated"
        def timecodes = (before + muted + restored)*.timecode
        (1..<timecodes.size()).every { index -> timecodes[index] - timecodes[index - 1] == 20 }

        and: "the packets go through untouched again"
        def packets = (1..300).collect { player.provide(5, TimeUnit.SECONDS) }
        packets.last().data == ToneTrack.PACKET
    }

    private List<Map> play(AudioPlayer player, int count) {
        ShortBuffer samples = ByteBuffer.allocateDirect(3840).order(ByteOrder.nativeOrder()).asShortBuffer()

        (1..count).collect {
            sleep(20)

            AudioFrame frame = player.provide(5, TimeUnit.SECONDS)
            ByteBuffer packet = ByteBuffer.allocateDirect(frame.dataLength)
            packet.put(frame.data)
            packet.flip()

            samples.clear()
            decoder.decode(packet, samples)

            [timecode: frame.timecode, loud: (0..<1920).any { index -> Math.abs(samples.get(index)) > 2000 }]
        }
    }

    static class ToneTrack extends BaseAudioTrack {
        static final byte[] PACKET = encodeTone()

        ToneTrack() {
            super(new AudioTrackInfo("title", "author", 60_000, "id", false, "uri"))
        }

        @Override
        void process(LocalAudioTrackExecutor executor) {
            def router = new OpusPacketRouter(executor.processingContext, 48000, 2)

            executor.executeProcessingLoop({
                3000.times { router.process(ByteBuffer.wrap(PACKET)) }
            }, null)
        }

        private static byte[] encodeTone() {
            ShortBuffer samples = ByteBuffer.allocateDirect(3840).order(ByteOrder.nativeOrder()).asShortBuffer()
            (0..<1920).each { index -> samples.put(index, (short) (Math.sin(2 * Math.PI * 1000 * index.intdiv(2) / 48000) * 10000)) }

            def encoder = new OpusEncoder(48000, 2, 10)
            ByteBuffer packet = ByteBuffer.allocateDirect(4000)

            5.times {
                packet.clear()
                encoder.encode(samples, 960, packet)
            }

            encoder.close()

            byte[] bytes = new byte[packet.remaining()]
            packet.get(bytes)
            bytes
        }
    }

    static class MutingFactory implements PcmFilterFactory {
        @Override
        List<AudioFilter> buildChain(AudioTrack track, AudioDataFormat format, UniversalPcmAudioFilter output) {
            [new MutingFilter(output)]
        }
    }

    static class MutingFilter implements FloatPcmAudioFilter {
        private final UniversalPcmAudioFilter output

        MutingFilter(UniversalPcmAudioFilter output) {
            this.output = output
        }

        @Override
        void process(float[][] input, int offset, int length) {
            output.process(new float[2][length], 0, length)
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
