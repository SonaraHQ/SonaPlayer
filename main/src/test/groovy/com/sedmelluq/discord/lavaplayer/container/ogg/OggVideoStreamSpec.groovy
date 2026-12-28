package com.sedmelluq.discord.lavaplayer.container.ogg

import com.sedmelluq.discord.lavaplayer.filter.PcmFilterFactory
import com.sedmelluq.discord.lavaplayer.filter.UniversalPcmAudioFilter
import com.sedmelluq.discord.lavaplayer.filter.FloatPcmAudioFilter
import com.sedmelluq.discord.lavaplayer.player.DefaultAudioPlayerManager
import com.sedmelluq.discord.lavaplayer.player.event.AudioEventListener
import com.sedmelluq.discord.lavaplayer.player.event.TrackExceptionEvent
import com.sedmelluq.discord.lavaplayer.source.http.HttpAudioSourceManager
import com.sedmelluq.discord.lavaplayer.source.local.LocalAudioSourceManager
import com.sedmelluq.discord.lavaplayer.track.AudioReference
import com.sedmelluq.discord.lavaplayer.track.AudioTrack
import spock.lang.AutoCleanup
import spock.lang.Shared
import spock.lang.Specification
import spock.lang.TempDir
import spock.lang.Unroll
import spock.util.concurrent.PollingConditions

import java.util.concurrent.CopyOnWriteArrayList
import java.util.concurrent.TimeUnit
import java.util.concurrent.atomic.AtomicInteger

class OggVideoStreamSpec extends Specification {
    @Shared
    @AutoCleanup("shutdown")
    DefaultAudioPlayerManager manager = new DefaultAudioPlayerManager()

    @Shared
    LocalAudioSourceManager sourceManager = new LocalAudioSourceManager()

    @TempDir
    File directory

    @Unroll
    def "plays the audio of #fileName that has a video stream first"() {
        given:
        def file = new File(getClass().getResource("/ogg/$fileName").toURI())
        def track = sourceManager.loadItem(manager, new AudioReference(file.path, null)) as AudioTrack
        def player = manager.createPlayer()

        when:
        player.playTrack(track)
        int frames = 0
        while (player.provide(5, TimeUnit.SECONDS) != null) {
            frames++
        }

        then:
        track.duration >= 2900 && track.duration <= 3100
        // 20 ms frames
        frames >= 140

        where:
        fileName << ["video-first-opus.ogg", "video-first-vorbis.ogg"]
    }

    @Unroll
    def "plays #fileName from the position set before the start"() {
        given:
        def file = new File(getClass().getResource("/ogg/$fileName").toURI())
        def track = sourceManager.loadItem(manager, new AudioReference(file.path, null)) as AudioTrack
        def player = manager.createPlayer()

        when:
        track.position = 1500
        player.playTrack(track)
        def first = player.provide(5, TimeUnit.SECONDS)

        then:
        first != null
        first.timecode >= 1480

        where:
        fileName << ["tagged.opus", "video-first-opus.ogg", "video-first-vorbis.ogg"]
    }

    def "closes the filters of every song of an ogg radio"() {
        given:
        def radio = new File(directory, "radio.ogg")
        4.times { radio << getClass().getResource("/ogg/tagged.opus").bytes }

        def opened = new AtomicInteger()
        def closed = new AtomicInteger()
        def player = manager.createPlayer()

        player.filterFactory = { track, format, output ->
            opened.incrementAndGet()
            [new CountingFilter(output, closed)]
        } as PcmFilterFactory

        when:
        player.playTrack(sourceManager.loadItem(manager, new AudioReference(radio.path, null)) as AudioTrack)
        while (player.provide(5, TimeUnit.SECONDS) != null) {
        }

        then:
        new PollingConditions(timeout: 5).eventually {
            assert opened.get() >= 4
            assert closed.get() == opened.get()
        }
    }

    @Unroll
    def "keeps playing a radio that starts #fileName again after a lost connection"() {
        given: "a server that drops the second connection, the one of the playback, in the middle of a packet"
        def song = getClass().getResource("/ogg/$fileName").bytes
        def server = new ServerSocket(0, 50, InetAddress.loopbackAddress)
        def errors = new CopyOnWriteArrayList()

        Thread.startDaemon {
            for (int connection = 1; !server.closed; connection++) {
                def socket = server.accept()
                socket.inputStream.withReader { reader ->
                    while (reader.readLine()) {
                    }

                    socket.outputStream << "HTTP/1.0 200 OK\r\nContent-Type: audio/ogg\r\n\r\n"
                    socket.outputStream.write(song, 0, connection == 2 ? song.length * 4 / 5 as int : song.length)
                    socket.outputStream.flush()

                    if (connection == 2) {
                        sleep(500)
                        socket.setSoLinger(true, 0)
                    }
                    socket.close()
                }
            }
        }

        def player = manager.createPlayer()
        player.addListener({ event ->
            if (event instanceof TrackExceptionEvent) {
                errors << event.exception
            }
        } as AudioEventListener)

        when:
        def reference = new AudioReference("http://127.0.0.1:$server.localPort/radio.ogg", null)
        player.playTrack(new HttpAudioSourceManager().loadItem(manager, reference) as AudioTrack)
        def timecodes = []
        def frame

        while ((frame = player.provide(5, TimeUnit.SECONDS)) != null) {
            timecodes << frame.timecode
        }

        then:
        errors.empty
        timecodes.size() > 160
        (1..<timecodes.size()).every { index -> timecodes[index] - timecodes[index - 1] <= 40 && timecodes[index] >= timecodes[index - 1] }

        cleanup:
        server.close()

        where:
        fileName << ["tagged.opus", "video-first-vorbis.ogg"]
    }

    static class CountingFilter implements FloatPcmAudioFilter {
        private final UniversalPcmAudioFilter output
        private final AtomicInteger closed

        CountingFilter(UniversalPcmAudioFilter output, AtomicInteger closed) {
            this.output = output
            this.closed = closed
        }

        @Override
        void process(float[][] input, int offset, int length) {
            output.process(input, offset, length)
        }

        @Override
        void seekPerformed(long requestedTime, long providedTime) {
        }

        @Override
        void flush() {
        }

        @Override
        void close() {
            closed.incrementAndGet()
        }
    }
}
