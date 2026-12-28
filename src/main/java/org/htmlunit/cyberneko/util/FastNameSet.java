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

import java.util.Arrays;

/**
 * Reusable set of attribute/element names compared case-insensitively on ASCII letters only
 * (matching the HTML tokenizer). Uses a tiny linear array with 32-bit fingerprints for typical tags
 * (up to 16 attributes) and promotes to an open-addressing hash table for pathological elements.
 */
public class FastNameSet {

    private static final int LINEAR_CAPACITY = 16;
    private static final int INITIAL_TABLE_CAPACITY = 64;
    private static final int HASH_SEED =
            System.identityHashCode(FastNameSet.class) ^ (int) (System.nanoTime() >>> 17);
    private static final int HASH_MULT = ((int) System.nanoTime() ^ 0x9E3779B9) | 1;

    private final String[] linearNames_ = new String[LINEAR_CAPACITY];
    private final int[] linearFingerprints_ = new int[LINEAR_CAPACITY];
    private String[] table_;
    private int[] tableHashes_;
    private int tableMask_;
    private int size_;

    /**
     * Adds {@code name} if no ASCII-case-insensitive equivalent is already present.
     *
     * @param name non-null name to insert
     * @return {@code true} if the name was newly added, {@code false} if it was a duplicate
     */
    public boolean add(final String name) {
        if (table_ == null) {
            final int fp = fingerprint(name);
            for (int i = 0; i < size_; i++) {
                if (linearFingerprints_[i] == fp && equalsIgnoreAsciiCase(linearNames_[i], name)) {
                    return false;
                }
            }
            if (size_ < LINEAR_CAPACITY) {
                linearNames_[size_] = name;
                linearFingerprints_[size_] = fp;
                size_++;
                return true;
            }
            promoteToTable();
        }

        if ((size_ + 1) * 2 > table_.length) {
            rehashTable(table_.length << 1);
        }
        final int hash = asciiLowerHash(name);
        final String[] table = table_;
        final int[] hashes = tableHashes_;
        final int mask = tableMask_;
        int pos = mix(hash) & mask;
        while (true) {
            final String existing = table[pos];
            if (existing == null) {
                table[pos] = name;
                hashes[pos] = hash;
                size_++;
                return true;
            }
            if (hashes[pos] == hash && equalsIgnoreAsciiCase(existing, name)) {
                return false;
            }
            pos = (pos + 1) & mask;
        }
    }

    /**
     * Returns {@code true} if an ASCII-case-insensitive match for {@code name} is in the set.
     *
     * @param name non-null name to look up
     * @return {@code true} if present
     */
    public boolean contains(final String name) {
        if (size_ == 0) {
            return false;
        }
        if (table_ == null) {
            final int fp = fingerprint(name);
            for (int i = 0; i < size_; i++) {
                if (linearFingerprints_[i] == fp && equalsIgnoreAsciiCase(linearNames_[i], name)) {
                    return true;
                }
            }
            return false;
        }
        final int hash = asciiLowerHash(name);
        final String[] table = table_;
        final int[] hashes = tableHashes_;
        final int mask = tableMask_;
        int pos = mix(hash) & mask;
        while (true) {
            final String existing = table[pos];
            if (existing == null) {
                return false;
            }
            if (hashes[pos] == hash && equalsIgnoreAsciiCase(existing, name)) {
                return true;
            }
            pos = (pos + 1) & mask;
        }
    }

    /**
     * Returns the number of distinct names stored.
     *
     * @return set cardinality
     */
    public int size() {
        return size_;
    }

    /**
     * Resets the set to empty, dropping any promoted hash table so normal tags stay on the small array.
     */
    public void clear() {
        if (size_ == 0 && table_ == null) {
            return;
        }
        final int limit = Math.min(size_, LINEAR_CAPACITY);
        Arrays.fill(linearNames_, 0, limit, null);
        table_ = null;
        tableHashes_ = null;
        tableMask_ = 0;
        size_ = 0;
    }

    /**
     * Compares two strings for equality, folding only ASCII uppercase letters ({@code 'A'..'Z'}) to lowercase.
     *
     * @param a first string
     * @param b second string
     * @return {@code true} if both strings match ignoring ASCII case
     */
    public static boolean equalsIgnoreAsciiCase(final String a, final String b) {
        final int len = a.length();
        if (len != b.length()) {
            return false;
        }
        for (int i = 0; i < len; i++) {
            final char ca = a.charAt(i);
            final char cb = b.charAt(i);
            if (ca != cb && toLowerAscii(ca) != toLowerAscii(cb)) {
                return false;
            }
        }
        return true;
    }

    private void promoteToTable() {
        table_ = new String[INITIAL_TABLE_CAPACITY];
        tableHashes_ = new int[INITIAL_TABLE_CAPACITY];
        tableMask_ = INITIAL_TABLE_CAPACITY - 1;
        final int count = size_;
        for (int i = 0; i < count; i++) {
            final String name = linearNames_[i];
            linearNames_[i] = null;
            insertIntoTable(name, asciiLowerHash(name));
        }
    }

    private void rehashTable(final int newCapacity) {
        final String[] oldTable = table_;
        final int[] oldHashes = tableHashes_;
        table_ = new String[newCapacity];
        tableHashes_ = new int[newCapacity];
        tableMask_ = newCapacity - 1;
        for (int i = 0; i < oldTable.length; i++) {
            final String name = oldTable[i];
            if (name != null) {
                insertIntoTable(name, oldHashes[i]);
            }
        }
    }

    private void insertIntoTable(final String name, final int hash) {
        int pos = mix(hash) & tableMask_;
        while (table_[pos] != null) {
            pos = (pos + 1) & tableMask_;
        }
        table_[pos] = name;
        tableHashes_[pos] = hash;
    }

    private static int fingerprint(final String name) {
        final int len = name.length();
        if (len == 0) {
            return 0;
        }
        final int first = toLowerAscii(name.charAt(0));
        final int last = toLowerAscii(name.charAt(len - 1));
        return (len << 16) ^ (first << 8) ^ last;
    }

    private static int asciiLowerHash(final String name) {
        int h = HASH_SEED;
        final int mult = HASH_MULT;
        final int len = name.length();
        for (int i = 0; i < len; i++) {
            h = mult * h + toLowerAscii(name.charAt(i));
        }
        return h;
    }

    private static int mix(final int h) {
        final int x = h * 0x9E3779B9;
        return x ^ (x >>> 16);
    }

    private static char toLowerAscii(final char c) {
        return (c >= 'A' && c <= 'Z') ? (char) (c + ('a' - 'A')) : c;
    }
}
