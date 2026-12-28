package com.sedmelluq.discord.lavaplayer.source.local

import com.sedmelluq.discord.lavaplayer.format.StandardAudioDataFormats
import com.sedmelluq.discord.lavaplayer.player.DefaultAudioPlayerManager
import com.sedmelluq.discord.lavaplayer.track.AudioReference
import com.sedmelluq.discord.lavaplayer.track.AudioTrack
import spock.lang.AutoCleanup
import spock.lang.Shared
import spock.lang.Specification
import spock.lang.Unroll

import java.nio.ByteBuffer
import java.nio.ByteOrder
import java.util.concurrent.TimeUnit

class LocalAudioSourceManagerSpec extends Specification {
    @Shared
    @AutoCleanup("shutdown")
    DefaultAudioPlayerManager manager = new DefaultAudioPlayerManager()

    @Shared
    LocalAudioSourceManager sourceManager = new LocalAudioSourceManager()

    private AudioTrack load(String path, String title) {
        def file = new File(getClass().getResource(path).toURI())
        return sourceManager.loadItem(manager, new AudioReference(file.path, title)) as AudioTrack
    }

    def "uses the file name as the title when the file has no title tag"() {
        expect:
        load("/ogg/no-tags.opus", null).info.title == "no-tags"
    }

    def "keeps a title that was given with the reference"() {
        expect:
        load("/ogg/no-tags.opus", "Given title").info.title == "Given title"
    }

    def "prefers the title tag over the file name"() {
        expect:
        load("/ogg/tagged.opus", null).info.title == "Tagged title"
    }

    @Unroll
    def "decodes the 440 Hz tone of #fileName at 48 kHz"() {
        given:
        manager.configuration.outputFormat = StandardAudioDataFormats.DISCORD_PCM_S16_LE
        def player = manager.createPlayer()
        def left = []

        when:
        player.playTrack(load("/tone/$fileName", null))

        75.times {
            def samples = ByteBuffer.wrap(player.provide(5, TimeUnit.SECONDS).data).order(ByteOrder.LITTLE_ENDIAN).asShortBuffer()
            (0..<960).each { index -> left << (samples.get(index * 2) as int) }
        }

        def second = left.drop(24_000)

        then:
        (1..<second.size()).count { index -> second[index - 1] < 0 && second[index] >= 0 } in 438..442
        second.max() in 10_500..12_500

        cleanup:
        player.destroy()

        where:
        fileName << ["tone.mp3", "tone.aac", "tone.ogg"]
    }
}
