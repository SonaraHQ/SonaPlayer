package com.sedmelluq.discord.lavaplayer.container.ogg

import com.sedmelluq.discord.lavaplayer.player.DefaultAudioPlayerManager
import com.sedmelluq.discord.lavaplayer.source.local.LocalAudioSourceManager
import com.sedmelluq.discord.lavaplayer.track.AudioReference
import com.sedmelluq.discord.lavaplayer.track.AudioTrack
import spock.lang.AutoCleanup
import spock.lang.Shared
import spock.lang.Specification
import spock.lang.Unroll

import java.util.concurrent.TimeUnit

class OggVideoStreamSpec extends Specification {
    @Shared
    @AutoCleanup("shutdown")
    DefaultAudioPlayerManager manager = new DefaultAudioPlayerManager()

    @Shared
    LocalAudioSourceManager sourceManager = new LocalAudioSourceManager()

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
}
