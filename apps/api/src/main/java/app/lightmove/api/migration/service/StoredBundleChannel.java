package app.lightmove.api.migration.service;

import app.lightmove.api.core.storage.service.DocumentStore;
import java.io.IOException;
import java.io.InputStream;
import java.nio.ByteBuffer;
import java.nio.channels.ClosedChannelException;
import java.nio.channels.NonWritableChannelException;
import java.nio.channels.SeekableByteChannel;
import java.util.List;

/**
 * A migration's uploaded bundle read where it is stored, as one seekable file over its parts. Holds one part in memory
 * at a time, so a bundle far larger than an instance's memory is read in place: a zip reader seeks to the central
 * directory at the end, then reads each entry forwards. Every part but the last is {@code partSize} bytes, which the
 * upload enforces, so a position names its part by division. {@code onPartFetched} runs after each part arrives: the
 * check touches its claim there, so a long read never goes stale.
 */
final class StoredBundleChannel implements SeekableByteChannel {

    private final DocumentStore store;
    private final List<String> partKeys;
    private final int partSize;
    private final long size;
    private final Runnable onPartFetched;

    private long position;
    private int heldPart = -1;
    private byte[] held = new byte[0];
    private boolean open = true;

    StoredBundleChannel(DocumentStore store, List<String> partKeys, int partSize, long size, Runnable onPartFetched) {
        this.store = store;
        this.partKeys = List.copyOf(partKeys);
        this.partSize = partSize;
        this.size = size;
        this.onPartFetched = onPartFetched;
    }

    @Override
    public int read(ByteBuffer destination) throws IOException {
        requireOpen();
        if (position >= size) {
            return -1;
        }
        int copied = 0;
        while (destination.hasRemaining() && position < size) {
            int part = (int) (position / partSize);
            byte[] bytes = part(part);
            int offset = (int) (position - (long) part * partSize);
            int length = Math.min(destination.remaining(), bytes.length - offset);
            if (length <= 0) {
                throw new IOException("Part " + part + " of the bundle is shorter than its recorded size");
            }
            destination.put(bytes, offset, length);
            position += length;
            copied += length;
        }
        return copied;
    }

    private byte[] part(int part) throws IOException {
        if (part != heldPart) {
            try (InputStream in = store.open(partKeys.get(part))) {
                held = in.readNBytes(partSize);
            }
            heldPart = part;
            onPartFetched.run();
        }
        return held;
    }

    @Override
    public long position() throws IOException {
        requireOpen();
        return position;
    }

    @Override
    public SeekableByteChannel position(long newPosition) throws IOException {
        requireOpen();
        if (newPosition < 0) {
            throw new IllegalArgumentException("A position is never negative");
        }
        position = newPosition;
        return this;
    }

    @Override
    public long size() throws IOException {
        requireOpen();
        return size;
    }

    @Override
    public int write(ByteBuffer source) {
        throw new NonWritableChannelException();
    }

    @Override
    public SeekableByteChannel truncate(long newSize) {
        throw new NonWritableChannelException();
    }

    @Override
    public boolean isOpen() {
        return open;
    }

    @Override
    public void close() {
        open = false;
        held = new byte[0];
    }

    private void requireOpen() throws ClosedChannelException {
        if (!open) {
            throw new ClosedChannelException();
        }
    }
}
