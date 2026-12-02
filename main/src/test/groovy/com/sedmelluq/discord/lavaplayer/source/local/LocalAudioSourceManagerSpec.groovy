package com.sedmelluq.discord.lavaplayer.source.local

import com.sedmelluq.discord.lavaplayer.player.DefaultAudioPlayerManager
import com.sedmelluq.discord.lavaplayer.track.AudioReference
import com.sedmelluq.discord.lavaplayer.track.AudioTrack
import spock.lang.AutoCleanup
import spock.lang.Shared
import spock.lang.Specification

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
}
