package com.sedmelluq.discord.lavaplayer.track.playback

import com.sedmelluq.discord.lavaplayer.player.AudioPlayer
import com.sedmelluq.discord.lavaplayer.player.DefaultAudioPlayerManager
import com.sedmelluq.discord.lavaplayer.player.event.AudioEventAdapter
import com.sedmelluq.discord.lavaplayer.tools.FriendlyException
import com.sedmelluq.discord.lavaplayer.track.AudioTrack
import com.sedmelluq.discord.lavaplayer.track.AudioTrackEndReason
import com.sedmelluq.discord.lavaplayer.track.AudioTrackInfo
import com.sedmelluq.discord.lavaplayer.track.BaseAudioTrack
import spock.lang.AutoCleanup
import spock.lang.Shared
import spock.lang.Specification

import java.util.concurrent.CopyOnWriteArrayList
import java.util.concurrent.CountDownLatch
import java.util.concurrent.TimeUnit

class LocalAudioTrackExecutorSpec extends Specification {
    @Shared
    @AutoCleanup("shutdown")
    DefaultAudioPlayerManager manager = new DefaultAudioPlayerManager()

    def "reports a track that fails before any audio as failed, after its exception"() {
        given:
        def player = manager.createPlayer()
        def events = new CopyOnWriteArrayList<Object>()
        def ended = new CountDownLatch(1)

        // the player asks for a frame as soon as the buffer is told to end
        manager.configuration.frameBufferFactory = { duration, format, stopping ->
            new AllocatingAudioFrameBuffer(duration, format, stopping) {
                @Override
                void setTerminateOnEmpty() {
                    super.setTerminateOnEmpty()
                    player.provide()
                }
            }
        } as AudioFrameBufferFactory

        player.addListener(new AudioEventAdapter() {
            @Override
            void onTrackException(AudioPlayer source, AudioTrack track, FriendlyException exception) {
                events << exception.message
            }

            @Override
            void onTrackEnd(AudioPlayer source, AudioTrack track, AudioTrackEndReason endReason) {
                events << endReason
                ended.countDown()
            }
        })

        def track = new BaseAudioTrack(new AudioTrackInfo("title", "author", 1000, "id", false, "uri")) {
            @Override
            void process(LocalAudioTrackExecutor executor) {
                throw new FriendlyException("No media", FriendlyException.Severity.COMMON, null)
            }
        }

        when:
        player.playTrack(track)

        then:
        ended.await(5, TimeUnit.SECONDS)
        events == ["No media", AudioTrackEndReason.LOAD_FAILED]
    }
}
