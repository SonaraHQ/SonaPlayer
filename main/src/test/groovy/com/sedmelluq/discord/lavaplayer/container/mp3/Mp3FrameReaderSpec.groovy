package com.sedmelluq.discord.lavaplayer.container.mp3

import com.sedmelluq.discord.lavaplayer.natives.mp3.Mp3Decoder
import com.sedmelluq.discord.lavaplayer.source.local.LocalSeekableInputStream
import spock.lang.AutoCleanup
import spock.lang.Specification
import spock.lang.TempDir

class Mp3FrameReaderSpec extends Specification {
    private static final byte[] FRAME_44100 = [0xFF, 0xFB, 0x90, 0x00] + [0] * 413
    private static final byte[] FRAME_48000 = [0xFF, 0xFB, 0x94, 0x00] + [0] * 380

    @TempDir
    File directory

    @AutoCleanup
    LocalSeekableInputStream stream

    byte[] frame = new byte[Mp3Decoder.maximumFrameSize]

    private Mp3FrameReader readerOf(List<byte[]> parts) {
        def file = new File(directory, "track.mp3")
        parts.each { file << it }
        stream = new LocalSeekableInputStream(file)
        return new Mp3FrameReader(stream, frame)
    }

    def "ignores audio data that looks like a header of another format after a seek"() {
        given: "a seek to the middle of a frame"
        def reader = readerOf([new byte[50], FRAME_48000[0..<200] as byte[], FRAME_44100, FRAME_44100])

        when:
        reader.nextFrameAfterSeek(44100)

        then:
        reader.fillFrameBuffer()
        reader.frameStartPosition == 250
        Mp3Decoder.getFrameSampleRate(frame, 0) == 44100
    }

    def "still plays a file that really changes its format"() {
        given:
        def reader = readerOf([FRAME_48000] * 20)

        when:
        reader.nextFrameAfterSeek(44100)

        then:
        reader.fillFrameBuffer()
        reader.frameStartPosition <= 3 * Mp3Decoder.maximumFrameSize
        Mp3Decoder.getFrameSampleRate(frame, 0) == 48000
    }
}
