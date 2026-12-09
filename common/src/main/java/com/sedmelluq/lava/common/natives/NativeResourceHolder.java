package com.sedmelluq.lava.common.natives;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import java.lang.ref.Cleaner;
import java.util.concurrent.atomic.AtomicBoolean;

/**
 * Abstract instance of a class which holds native resources that must be freed.
 */
public abstract class NativeResourceHolder {
    private static final Logger log = LoggerFactory.getLogger(NativeResourceHolder.class);
    private static final Cleaner cleaner = Cleaner.create();

    private final AtomicBoolean released = new AtomicBoolean();

    /**
     * Assert that the native resources have not been freed.
     */
    protected void checkNotReleased() {
        if (released.get()) {
            throw new IllegalStateException("Cannot use the decoder after closing it.");
        }
    }

    /**
     * Free up native resources of the decoder. Using other methods after this will throw IllegalStateException.
     */
    public void close() {
        if (released.compareAndSet(false, true)) {
            freeResources();
        }
    }

    /**
     * Free the native resources.
     */
    protected abstract void freeResources();

    /**
     * Free the native resources with the given action if this holder becomes unreachable without being closed. The
     * action must not reference this holder, or it is never collected.
     *
     * @param release Action that frees the same native resources as {@link #freeResources()}
     */
    protected final void registerCleanup(Runnable release) {
        AtomicBoolean released = this.released;
        String name = getClass().getName();

        cleaner.register(this, () -> {
            if (released.compareAndSet(false, true)) {
                log.warn("Should have been closed before being garbage collected ({}).", name);
                release.run();
            }
        });
    }
}
