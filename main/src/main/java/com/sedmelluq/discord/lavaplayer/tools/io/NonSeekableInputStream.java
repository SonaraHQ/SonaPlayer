package com.sedmelluq.discord.lavaplayer.tools.io;

import com.sedmelluq.discord.lavaplayer.tools.Units;
import com.sedmelluq.discord.lavaplayer.track.info.AudioTrackInfoProvider;

import java.io.IOException;
import java.io.InputStream;
import java.util.Collections;
import java.util.List;

public class NonSeekableInputStream extends SeekableInputStream {
    private final InputStream delegate;
    private long position;

    public NonSeekableInputStream(InputStream delegate) {
        super(Units.CONTENT_LENGTH_UNKNOWN, 0);
        this.delegate = delegate;
    }

    @Override
    public long getPosition() {
        return position;
    }

    @Override
    protected void seekHard(long position) {
        throw new UnsupportedOperationException();
    }

    @Override
    public boolean canSeekHard() {
        return false;
    }

    @Override
    public List<AudioTrackInfoProvider> getTrackInfoProviders() {
        return Collections.emptyList();
    }

    @Override
    public int read() throws IOException {
        int value = delegate.read();

        if (value >= 0) {
            position++;
        }

        return value;
    }

    @Override
    public int read(byte[] buffer, int offset, int length) throws IOException {
        int count = delegate.read(buffer, offset, length);

        if (count > 0) {
            position += count;
        }

        return count;
    }

    @Override
    public void close() throws IOException {
        delegate.close();
    }
}
