package com.sedmelluq.discord.lavaplayer.track

import com.sedmelluq.discord.lavaplayer.player.DefaultAudioPlayerManager
import com.sedmelluq.discord.lavaplayer.source.local.LocalAudioSourceManager
import spock.lang.AutoCleanup
import spock.lang.Shared
import spock.lang.Specification

import java.util.concurrent.CopyOnWriteArrayList
import java.util.concurrent.TimeUnit

import static com.sedmelluq.discord.lavaplayer.track.TrackMarkerHandler.MarkerState

class SeekAwareTrackMarkerHandlerSpec extends Specification {
    @Shared
    @AutoCleanup("shutdown")
    DefaultAudioPlayerManager manager = new DefaultAudioPlayerManager()

    def setupSpec() {
        // a small buffer so the track is still being decoded when it is seeked
        manager.setFrameBufferDuration(500)
    }

    def "tells the handler about a backwards seek and keeps its marker"() {
        given:
        def file = new File(getClass().getResource("/ogg/no-tags.opus").toURI())
        def track = new LocalAudioSourceManager().loadItem(manager, new AudioReference(file.path, null)) as AudioTrack
        def player = manager.createPlayer()

        def seeks = new CopyOnWriteArrayList<Long>()
        def states = new CopyOnWriteArrayList<MarkerState>()
        def addedStates = new CopyOnWriteArrayList<MarkerState>()

        def handler = new SeekAwareTrackMarkerHandler() {
            @Override
            void handle(MarkerState state) {
                states << state
            }

            @Override
            void handleSeek(long position) {
                seeks << position
                // compared against the seek target, not the position from before the seek
                track.addMarker(new TrackMarker(position + 200, { addedStates << it } as TrackMarkerHandler))
            }
        }

        when:
        player.playTrack(track)
        track.setMarker(new TrackMarker(2500, handler))

        while (track.position < 2000) {
            assert player.provide(5, TimeUnit.SECONDS) != null
        }

        track.position = 500

        while (player.provide(5, TimeUnit.SECONDS) != null) {
        }

        then:
        seeks == [500L]
        states == [MarkerState.REACHED]
        addedStates == [MarkerState.REACHED]
    }
}
