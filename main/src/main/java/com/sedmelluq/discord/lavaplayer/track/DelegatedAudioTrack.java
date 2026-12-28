package com.sedmelluq.discord.lavaplayer.track;

import com.sedmelluq.discord.lavaplayer.track.playback.LocalAudioTrackExecutor;

/**
 * Audio track which delegates its processing to another track. The delegate does not have to be known when the
 * track is created, but is passed when processDelegate() is called.
 */
public abstract class DelegatedAudioTrack extends BaseAudioTrack {
    private volatile InternalAudioTrack delegate;

    /**
     * @param trackInfo Track info
     */
    public DelegatedAudioTrack(AudioTrackInfo trackInfo) {
        super(trackInfo);
    }

    protected void processDelegate(InternalAudioTrack delegate, LocalAudioTrackExecutor localExecutor)
        throws Exception {

        delegate.assignExecutor(localExecutor, false);
        this.delegate = delegate;

        delegate.process(localExecutor);
    }

    @Override
    public void setPosition(long position) {
        if (delegate != null) {
            delegate.setPosition(position);
        } else {
            super.setPosition(position);
        }
    }

    @Override
    public long getDuration() {
        return delegate != null ? delegate.getDuration() : super.getDuration();
    }

    @Override
    public long getPosition() {
        return delegate != null ? delegate.getPosition() : super.getPosition();
    }
}
