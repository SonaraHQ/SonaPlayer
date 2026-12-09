package com.sedmelluq.discord.lavaplayer.source.soundcloud

import com.sedmelluq.discord.lavaplayer.tools.FriendlyException
import spock.lang.Specification

class DefaultSoundCloudFormatHandlerSpec extends Specification {
    def handler = new DefaultSoundCloudFormatHandler()

    static format(String protocol, String mimeType) {
        new DefaultSoundCloudTrackFormat("1", protocol, mimeType, "https://api-v2.soundcloud.com/media/" + protocol)
    }

    def "picks the AAC HLS format SoundCloud now serves"() {
        given:
        def formats = [
            format("hls", "audio/mpegurl"),
            format("hls", 'audio/mp4; codecs="mp4a.40.2"')
        ]

        when:
        def identifier = handler.buildFormatIdentifier(handler.chooseBestFormat(formats))

        then:
        identifier == "A:https://api-v2.soundcloud.com/media/hls"
        handler.getM3uInfo(identifier).decoderFactory != null
    }

    def "still prefers MP3 when SoundCloud serves it"() {
        expect:
        handler.chooseBestFormat([
            format("hls", 'audio/mp4; codecs="mp4a.40.2"'),
            format("hls", "audio/mpeg")
        ]).mimeType == "audio/mpeg"
    }

    def "does not take an HLS playlist for MP3"() {
        when:
        handler.chooseBestFormat([format("hls", "audio/mpegurl")])

        then:
        thrown(RuntimeException)
    }

    def "reports a track with only encrypted formats as DRM-protected"() {
        when:
        handler.chooseBestFormat([
            format("ctr-encrypted-hls", 'audio/mp4; codecs="mp4a.40.2"'),
            format("cbc-encrypted-hls", 'audio/mp4; codecs="mp4a.40.2"')
        ])

        then:
        def e = thrown(FriendlyException)
        e.severity == FriendlyException.Severity.COMMON
    }
}
