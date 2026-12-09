package com.sedmelluq.discord.lavaplayer.source.soundcloud

import com.sedmelluq.discord.lavaplayer.player.AudioPlayer
import com.sedmelluq.discord.lavaplayer.player.DefaultAudioPlayerManager
import com.sedmelluq.discord.lavaplayer.player.event.AudioEventAdapter
import com.sedmelluq.discord.lavaplayer.tools.FriendlyException
import com.sedmelluq.discord.lavaplayer.track.AudioPlaylist
import com.sedmelluq.discord.lavaplayer.track.AudioTrack
import spock.lang.AutoCleanup
import spock.lang.Requires
import spock.lang.Shared
import spock.lang.Specification
import spock.lang.Timeout

import java.util.concurrent.CopyOnWriteArrayList
import java.util.concurrent.TimeUnit

@Requires({ env.SONAPLAYER_LIVE_TESTS })
@Timeout(120)
class SoundCloudLiveSpec extends Specification {
    @Shared
    @AutoCleanup("shutdown")
    DefaultAudioPlayerManager manager = new DefaultAudioPlayerManager()

    def setupSpec() {
        manager.registerSourceManager(SoundCloudAudioSourceManager.createDefault())
    }

    def "loads, plays and seeks #identifier"() {
        given:
        def item = manager.loadItemSync(identifier)
        def track = (item instanceof AudioPlaylist ? item.tracks[0] : item) as AudioTrack
        def player = manager.createPlayer()
        def errors = new CopyOnWriteArrayList<FriendlyException>()
        player.addListener(new AudioEventAdapter() {
            @Override
            void onTrackException(AudioPlayer p, AudioTrack t, FriendlyException e) {
                errors << e
            }
        })
        def seekTo = Math.min(60_000L, track.duration.intdiv(2))

        when:
        player.playTrack(track)
        def framesBeforeSeek = pull(player, 250)
        player.playingTrack.position = seekTo
        def framesAfterSeek = pull(player, 100)
        def position = player.playingTrack.position

        then:
        errors.empty
        framesBeforeSeek == 250
        framesAfterSeek == 100
        position >= seekTo && position < seekTo + 10_000

        cleanup:
        player?.destroy()

        where:
        identifier << ["https://soundcloud.com/forss/flickermood", "scsearch:lofi"]
    }

    private static int pull(AudioPlayer player, int wanted) {
        def count = 0
        def deadline = System.currentTimeMillis() + 20_000
        while (count < wanted && System.currentTimeMillis() < deadline && player.playingTrack != null) {
            def frame = player.provide(500, TimeUnit.MILLISECONDS)
            if (frame != null && frame.dataLength > 0) {
                count++
            }
        }
        return count
    }
}
