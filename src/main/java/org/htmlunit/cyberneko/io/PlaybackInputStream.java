/*
 * Copyright (c) 2017-2026 Ronald Brill
 *
 * Licensed under the Apache License, Version 2.0 (the "License");
 * you may not use this file except in compliance with the License.
 * You may obtain a copy of the License at
 * https://www.apache.org/licenses/LICENSE-2.0
 *
 * Unless required by applicable law or agreed to in writing, software
 * distributed under the License is distributed on an "AS IS" BASIS,
 * WITHOUT WARRANTIES OR CONDITIONS OF ANY KIND, either express or implied.
 * See the License for the specific language governing permissions and
 * limitations under the License.
 */
package org.htmlunit.cyberneko.io;

import java.io.IOException;
import java.io.InputStream;
import java.util.Arrays;
import java.util.Objects;

/**
 * {@link InputStream} wrapper that inspects the leading bytes for a Unicode BOM and optionally
 * records bytes read from the underlying stream up to a configurable limit so the parser can rewind
 * and re-decode when a {@code <meta>} charset or XML declaration specifies a different encoding.
 * <p>Once {@link #clear()} is called or the recording limit is exceeded, reads pass directly through
 * to the wrapped stream with minimal overhead while still draining any pushed-back BOM probe bytes.</p>
 */
public final class PlaybackInputStream extends InputStream {

    /** Default maximum number of bytes recorded for charset re-decoding (64 KiB). */
    public static final int DEFAULT_MAX_PLAYBACK_BYTES = 65_536;

    private static final int INITIAL_BUFFER_SIZE = 512;

    private final InputStream in_;
    private final int maxPlaybackBytes_;

    /** Recorded bytes (starting after any detected BOM). */
    private byte[] buffer_;
    /** Number of valid bytes stored in {@link #buffer_}. */
    private int length_;
    /** Current read offset into {@link #buffer_}. */
    private int offset_;
    /** Byte index after a detected BOM (replayed start offset). */
    private int pushbackEnd_;
    /** Whether we are actively recording bytes read from {@link #in_}. */
    private boolean recording_ = true;
    /** Whether playback is still possible (recording not cleared and limit not exceeded). */
    private boolean canPlayback_ = true;
    /** True when the underlying stream is drained after BOM detection with recording disabled. */
    private boolean cleared_;
    /** Pushback bytes left over when {@link #clear()} discards a non-trivial playback buffer. */
    private byte[] pushback_;
    private int pushbackOffset_;
    private int pushbackLength_;
    /** Zero-allocation inline BOM probe pushback bytes (at most 3 bytes). */
    private byte probe0_;
    private byte probe1_;
    private byte probe2_;
    private int probeOffset_;
    private int probeLength_;

    /**
     * Wraps {@code in} with {@link #DEFAULT_MAX_PLAYBACK_BYTES}.
     *
     * @param in underlying byte stream
     */
    public PlaybackInputStream(final InputStream in) {
        this(in, DEFAULT_MAX_PLAYBACK_BYTES);
    }

    /**
     * Wraps {@code in} with the given maximum playback buffer size.
     *
     * @param in underlying byte stream
     * @param maxPlaybackBytes maximum number of bytes to retain ({@code 0} disables recording)
     */
    public PlaybackInputStream(final InputStream in, final int maxPlaybackBytes) {
        if (in == null) {
            throw new IllegalArgumentException("InputStream must not be null");
        }
        in_ = in;
        maxPlaybackBytes_ = Math.max(0, maxPlaybackBytes);
        if (maxPlaybackBytes_ == 0) {
            canPlayback_ = false;
            recording_ = false;
        }
    }

    /**
     * Reads up to three leading bytes to detect a UTF-8 or UTF-16 BOM. If a BOM is found, writes
     * {@code [ianaEncoding, javaEncoding]} into {@code encoding} and consumes the BOM bytes; any
     * non-BOM bytes read during probing are pushed back so subsequent reads return them unchanged.
     *
     * @param encoding two-element output array receiving {@code [IANA name, Java name]}
     * @throws IOException if reading the underlying stream fails
     */
    public void detectBomEncoding(final String[] encoding) throws IOException {
        final int b1 = in_.read();
        if (b1 == -1) {
            return;
        }
        final int b2 = in_.read();
        if (b2 == -1) {
            storeProbe1((byte) b1);
            return;
        }
        if (b1 == 0xFF && b2 == 0xFE) {
            encoding[0] = "UTF-16";
            encoding[1] = "UnicodeLittleUnmarked";
            return;
        }
        if (b1 == 0xFE && b2 == 0xFF) {
            encoding[0] = "UTF-16";
            encoding[1] = "UnicodeBigUnmarked";
            return;
        }
        if (b1 == 0xEF && b2 == 0xBB) {
            final int b3 = in_.read();
            if (b3 == 0xBF) {
                encoding[0] = "UTF-8";
                encoding[1] = "UTF8";
                return;
            }
            if (b3 == -1) {
                storeProbe2((byte) b1, (byte) b2);
            }
            else {
                storeProbe3((byte) b1, (byte) b2, (byte) b3);
            }
            return;
        }
        storeProbe2((byte) b1, (byte) b2);
    }

    /**
     * Returns {@code true} if the bytes read so far can still be replayed via {@link #playback()}.
     *
     * @return whether playback is available
     */
    public boolean canPlayback() {
        return canPlayback_;
    }

    /**
     * Rewinds the read cursor back to the beginning of the recorded stream (immediately after any
     * detected BOM).
     */
    public void playback() {
        offset_ = pushbackEnd_;
    }

    /**
     * Stops recording and discards the playback buffer while preserving any unread BOM-probe bytes.
     */
    public void clear() {
        if (!cleared_) {
            cleared_ = true;
            recording_ = false;
            canPlayback_ = false;
            if (offset_ < length_) {
                final int remaining = length_ - offset_;
                if (remaining <= 3 && probeOffset_ >= probeLength_) {
                    probeOffset_ = 0;
                    probeLength_ = remaining;
                    probe0_ = buffer_[offset_];
                    if (remaining > 1) {
                        probe1_ = buffer_[offset_ + 1];
                    }
                    if (remaining > 2) {
                        probe2_ = buffer_[offset_ + 2];
                    }
                }
                else {
                    pushback_ = Arrays.copyOfRange(buffer_, offset_, length_);
                    pushbackOffset_ = 0;
                    pushbackLength_ = remaining;
                }
            }
            buffer_ = null;
            length_ = 0;
            offset_ = 0;
        }
    }

    @Override
    public int available() throws IOException {
        int avail = probeLength_ - probeOffset_;
        if (pushback_ != null) {
            avail += Math.max(0, pushbackLength_ - pushbackOffset_);
        }
        if (!cleared_ && offset_ < length_) {
            avail += length_ - offset_;
        }
        final int streamAvail = in_.available();
        if (streamAvail > 0) {
            avail = (avail > Integer.MAX_VALUE - streamAvail) ? Integer.MAX_VALUE : avail + streamAvail;
        }
        return avail;
    }

    @Override
    public int read() throws IOException {
        if (probeOffset_ < probeLength_) {
            return nextProbeByte() & 0xFF;
        }
        if (pushback_ != null) {
            if (pushbackOffset_ < pushbackLength_) {
                return pushback_[pushbackOffset_++] & 0xFF;
            }
            pushback_ = null;
        }
        if (!cleared_ && offset_ < length_) {
            return buffer_[offset_++] & 0xFF;
        }
        if (!recording_) {
            return in_.read();
        }
        final int b = in_.read();
        if (b == -1) {
            return -1;
        }
        if (length_ >= maxPlaybackBytes_) {
            disableRecording();
            return b;
        }
        ensureBufferCapacity(length_ + 1);
        buffer_[length_++] = (byte) b;
        offset_ = length_;
        return b;
    }

    @Override
    public int read(final byte[] array) throws IOException {
        return read(array, 0, array.length);
    }

    @Override
    public int read(final byte[] array, final int off, final int len) throws IOException {
        Objects.checkFromIndexSize(off, len, array.length);
        if (len == 0) {
            return 0;
        }
        if (probeOffset_ < probeLength_) {
            final int avail = probeLength_ - probeOffset_;
            final int toCopy = Math.min(avail, len);
            for (int i = 0; i < toCopy; i++) {
                array[off + i] = nextProbeByte();
            }
            if (toCopy < len && probeOffset_ >= probeLength_ && pushback_ == null && !recording_) {
                try {
                    final int extra = in_.read(array, off + toCopy, len - toCopy);
                    if (extra > 0) {
                        return toCopy + extra;
                    }
                }
                catch (final IOException ignored) {
                    return toCopy;
                }
            }
            return toCopy;
        }
        if (pushback_ != null) {
            final int avail = pushbackLength_ - pushbackOffset_;
            if (avail > 0) {
                final int toCopy = Math.min(avail, len);
                System.arraycopy(pushback_, pushbackOffset_, array, off, toCopy);
                pushbackOffset_ += toCopy;
                if (pushbackOffset_ >= pushbackLength_) {
                    pushback_ = null;
                }
                if (toCopy < len && pushback_ == null && !recording_) {
                    try {
                        final int extra = in_.read(array, off + toCopy, len - toCopy);
                        if (extra > 0) {
                            return toCopy + extra;
                        }
                    }
                    catch (final IOException ignored) {
                        return toCopy;
                    }
                }
                return toCopy;
            }
            pushback_ = null;
        }
        if (!cleared_ && offset_ < length_) {
            final int toCopy = Math.min(length_ - offset_, len);
            System.arraycopy(buffer_, offset_, array, off, toCopy);
            offset_ += toCopy;
            // Avoid returning a tiny 2-3 byte BOM-probe chunk when caller asked for more bytes.
            if (toCopy < len && offset_ == length_ && recording_ && length_ < maxPlaybackBytes_) {
                final int extra;
                try {
                    extra = in_.read(array, off + toCopy, len - toCopy);
                }
                catch (final IOException ignored) {
                    return toCopy;
                }
                if (extra > 0) {
                    if (length_ > maxPlaybackBytes_ - extra) {
                        disableRecording();
                    }
                    else {
                        ensureBufferCapacity(length_ + extra);
                        System.arraycopy(array, off + toCopy, buffer_, length_, extra);
                        length_ += extra;
                        offset_ = length_;
                    }
                    return toCopy + extra;
                }
            }
            return toCopy;
        }
        if (!recording_) {
            return in_.read(array, off, len);
        }
        final int count = in_.read(array, off, len);
        if (count <= 0) {
            return count;
        }
        if (length_ > maxPlaybackBytes_ - count) {
            disableRecording();
            return count;
        }
        ensureBufferCapacity(length_ + count);
        System.arraycopy(array, off, buffer_, length_, count);
        length_ += count;
        offset_ = length_;
        return count;
    }

    @Override
    public void close() throws IOException {
        in_.close();
    }

    private byte nextProbeByte() {
        final int idx = probeOffset_++;
        if (probeOffset_ >= probeLength_) {
            probeOffset_ = 0;
            probeLength_ = 0;
        }
        return switch (idx) {
            case 0 -> probe0_;
            case 1 -> probe1_;
            default -> probe2_;
        };
    }

    private void storeProbe1(final byte b0) {
        if (!recording_ || maxPlaybackBytes_ < 1) {
            if (maxPlaybackBytes_ < 1) {
                disableRecording();
            }
            probe0_ = b0;
            probeOffset_ = 0;
            probeLength_ = 1;
            return;
        }
        ensureBufferCapacity(1);
        buffer_[0] = b0;
        length_ = 1;
        offset_ = 0;
        pushbackEnd_ = 0;
    }

    private void storeProbe2(final byte b0, final byte b1) {
        if (!recording_ || maxPlaybackBytes_ < 2) {
            if (maxPlaybackBytes_ < 2) {
                disableRecording();
            }
            probe0_ = b0;
            probe1_ = b1;
            probeOffset_ = 0;
            probeLength_ = 2;
            return;
        }
        ensureBufferCapacity(2);
        buffer_[0] = b0;
        buffer_[1] = b1;
        length_ = 2;
        offset_ = 0;
        pushbackEnd_ = 0;
    }

    private void storeProbe3(final byte b0, final byte b1, final byte b2) {
        if (!recording_ || maxPlaybackBytes_ < 3) {
            if (maxPlaybackBytes_ < 3) {
                disableRecording();
            }
            probe0_ = b0;
            probe1_ = b1;
            probe2_ = b2;
            probeOffset_ = 0;
            probeLength_ = 3;
            return;
        }
        ensureBufferCapacity(3);
        buffer_[0] = b0;
        buffer_[1] = b1;
        buffer_[2] = b2;
        length_ = 3;
        offset_ = 0;
        pushbackEnd_ = 0;
    }

    private void disableRecording() {
        recording_ = false;
        canPlayback_ = false;
        buffer_ = null;
        length_ = 0;
        offset_ = 0;
    }

    private void ensureBufferCapacity(final int needed) {
        if (buffer_ == null) {
            final int initial = Math.min(maxPlaybackBytes_, Math.max(INITIAL_BUFFER_SIZE, needed));
            buffer_ = new byte[initial];
            return;
        }
        if (needed <= buffer_.length) {
            return;
        }
        final int doubled = buffer_.length > Integer.MAX_VALUE / 2 ? maxPlaybackBytes_ : buffer_.length << 1;
        final int next = Math.min(maxPlaybackBytes_, Math.max(needed, doubled));
        buffer_ = Arrays.copyOf(buffer_, next);
    }
}
