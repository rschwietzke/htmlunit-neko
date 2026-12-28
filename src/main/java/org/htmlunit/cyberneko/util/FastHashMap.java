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
package org.htmlunit.cyberneko.util;

import java.io.Serializable;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;

/**
 * Compact open-addressing hash map storing keys and values in parallel arrays without entry node
 * allocations. Uses linear probing with Fibonacci hash mixing and backward-shift deletion so
 * tombstones never accumulate or degrade lookup latency.
 *
 * @param <K> key type (must be non-null)
 * @param <V> value type
 */
public class FastHashMap<K, V> implements Serializable {

    private static final int DEFAULT_EXPECTED_SIZE = 16;
    private static final float DEFAULT_FILL_FACTOR = 0.5f;
    private static final int MAX_ARRAY_SIZE = 1 << 30;
    private static final int GOLDEN_MIX = 0x9E3779B9;

    /** Parallel key array; length is always a power of two. */
    private Object[] keys_;
    /** Parallel value array aligned with {@link #keys_}. */
    private Object[] values_;
    /** Bitmask equal to {@code keys_.length - 1}. */
    private int mask_;
    /** Number of live key-value mappings. */
    private int size_;
    /** Maximum number of mappings before resizing. */
    private int maxFill_;
    /** Target load factor in (0, 1). */
    private final float fillFactor_;

    /**
     * Creates a map with default capacity and load factor.
     */
    public FastHashMap() {
        this(DEFAULT_EXPECTED_SIZE, DEFAULT_FILL_FACTOR);
    }

    /**
     * Creates a map sized for the given expected entry count and fill factor.
     *
     * @param expected expected number of entries (must be non-negative)
     * @param fillFactor load factor in {@code (0, 1)}
     */
    public FastHashMap(final int expected, final float fillFactor) {
        if (!(fillFactor > 0.0f && fillFactor < 1.0f)) {
            throw new IllegalArgumentException("Fill factor must be greater than 0 and less than 1");
        }
        if (expected < 0) {
            throw new IllegalArgumentException("Expected size must be non-negative");
        }
        fillFactor_ = fillFactor;
        final int capacity = arraySize(expected, fillFactor);
        keys_ = new Object[capacity];
        values_ = new Object[capacity];
        mask_ = capacity - 1;
        maxFill_ = computeMaxFill(capacity, fillFactor);
    }

    /**
     * Looks up the value mapped to {@code key}, or {@code null} if absent.
     *
     * @param key non-null key to search for
     * @return the mapped value, or {@code null}
     */
    @SuppressWarnings("unchecked")
    public V get(final K key) {
        final Object[] keys = keys_;
        final int mask = mask_;
        int pos = mix(key.hashCode()) & mask;
        while (true) {
            final Object existing = keys[pos];
            if (existing == null) {
                return null;
            }
            if (existing == key || key.equals(existing)) {
                return (V) values_[pos];
            }
            pos = (pos + 1) & mask;
        }
    }

    /**
     * Associates {@code value} with {@code key}, returning the previous value or {@code null}.
     *
     * @param key non-null key
     * @param value value to store
     * @return previous value mapped to {@code key}, or {@code null}
     */
    @SuppressWarnings("unchecked")
    public V put(final K key, final V value) {
        if (size_ >= maxFill_) {
            if (keys_.length >= MAX_ARRAY_SIZE) {
                throw new IllegalStateException("FastHashMap reached maximum capacity: " + MAX_ARRAY_SIZE);
            }
            rehash(keys_.length << 1);
        }
        final Object[] keys = keys_;
        final Object[] values = values_;
        final int mask = mask_;
        int pos = mix(key.hashCode()) & mask;
        while (true) {
            final Object existing = keys[pos];
            if (existing == null) {
                keys[pos] = key;
                values[pos] = value;
                size_++;
                return null;
            }
            if (existing == key || key.equals(existing)) {
                final V previous = (V) values[pos];
                values[pos] = value;
                return previous;
            }
            pos = (pos + 1) & mask;
        }
    }

    /**
     * Removes {@code key} from the map if present, returning its previous value or {@code null}.
     *
     * @param key non-null key to remove
     * @return removed value, or {@code null} if absent
     */
    @SuppressWarnings("unchecked")
    public V remove(final K key) {
        final Object[] keys = keys_;
        final Object[] values = values_;
        final int mask = mask_;
        int pos = mix(key.hashCode()) & mask;
        while (true) {
            final Object existing = keys[pos];
            if (existing == null) {
                return null;
            }
            if (existing == key || key.equals(existing)) {
                final V previous = (V) values[pos];
                size_--;
                shiftBack(pos);
                return previous;
            }
            pos = (pos + 1) & mask;
        }
    }

    /**
     * Returns the number of mappings currently stored.
     *
     * @return entry count
     */
    public int size() {
        return size_;
    }

    /**
     * Returns a snapshot list of all live keys.
     *
     * @return list containing every key in the map
     */
    @SuppressWarnings("unchecked")
    public List<K> keys() {
        final List<K> result = new ArrayList<>(size_);
        for (final Object key : keys_) {
            if (key != null) {
                result.add((K) key);
            }
        }
        return result;
    }

    /**
     * Returns a snapshot list of all values corresponding to live keys.
     *
     * @return list containing every value in the map
     */
    @SuppressWarnings("unchecked")
    public List<V> values() {
        final List<V> result = new ArrayList<>(size_);
        for (int i = 0; i < keys_.length; i++) {
            if (keys_[i] != null) {
                result.add((V) values_[i]);
            }
        }
        return result;
    }

    /**
     * Removes all mappings and clears array references so entries become eligible for GC.
     */
    public void clear() {
        if (size_ == 0) {
            return;
        }
        Arrays.fill(keys_, null);
        Arrays.fill(values_, null);
        size_ = 0;
    }

    /**
     * Returns the least power of two greater than or equal to {@code x}.
     *
     * @param x input value
     * @return power of two {@code >= x}
     */
    public static long nextPowerOfTwo(final long x) {
        if (x <= 1L) {
            return 1L;
        }
        if (x > (1L << 62)) {
            throw new IllegalArgumentException("Value too large for power of two: " + x);
        }
        final int leading = Long.numberOfLeadingZeros(x - 1L);
        return 1L << (64 - leading);
    }

    /**
     * Computes a power-of-two backing array capacity for {@code expected} entries and {@code fillFactor}.
     *
     * @param expected expected number of entries
     * @param fillFactor target load factor
     * @return power-of-two table length
     */
    public static int arraySize(final int expected, final float fillFactor) {
        if (expected < 0 || !(fillFactor > 0.0f && fillFactor < 1.0f)) {
            throw new IllegalArgumentException("Invalid expected=" + expected + " or fillFactor=" + fillFactor);
        }
        final double raw = Math.ceil(expected / (double) fillFactor);
        if (raw > MAX_ARRAY_SIZE) {
            throw new IllegalArgumentException("Too large: " + expected + " with fill factor " + fillFactor);
        }
        final long min = Math.max(2L, nextPowerOfTwo((long) raw));
        if (min > MAX_ARRAY_SIZE) {
            throw new IllegalArgumentException("Too large: " + expected + " with fill factor " + fillFactor);
        }
        return (int) min;
    }

    private void shiftBack(final int startPos) {
        // Pull subsequent entries within the same probe cluster backward so lookups never stop early.
        final Object[] keys = keys_;
        final Object[] values = values_;
        final int mask = mask_;
        int hole = startPos;
        int scan = (hole + 1) & mask;
        while (true) {
            final Object curr = keys[scan];
            if (curr == null) {
                keys[hole] = null;
                values[hole] = null;
                return;
            }
            final int ideal = mix(curr.hashCode()) & mask;
            final boolean shouldMove;
            if (hole <= scan) {
                shouldMove = hole >= ideal || ideal > scan;
            }
            else {
                shouldMove = hole >= ideal && ideal > scan;
            }
            if (shouldMove) {
                keys[hole] = curr;
                values[hole] = values[scan];
                hole = scan;
            }
            scan = (scan + 1) & mask;
        }
    }

    private void rehash(final int newCapacity) {
        final Object[] oldKeys = keys_;
        final Object[] oldValues = values_;
        final Object[] newKeys = new Object[newCapacity];
        final Object[] newValues = new Object[newCapacity];
        final int newMask = newCapacity - 1;
        for (int i = 0; i < oldKeys.length; i++) {
            final Object key = oldKeys[i];
            if (key != null) {
                int pos = mix(key.hashCode()) & newMask;
                while (newKeys[pos] != null) {
                    pos = (pos + 1) & newMask;
                }
                newKeys[pos] = key;
                newValues[pos] = oldValues[i];
            }
        }
        keys_ = newKeys;
        values_ = newValues;
        mask_ = newMask;
        maxFill_ = computeMaxFill(newCapacity, fillFactor_);
    }

    private static int computeMaxFill(final int capacity, final float fillFactor) {
        return Math.min((int) Math.ceil(capacity * fillFactor), capacity - 1);
    }

    private static int mix(final int h) {
        final int x = h * GOLDEN_MIX;
        return x ^ (x >>> 16);
    }
}
