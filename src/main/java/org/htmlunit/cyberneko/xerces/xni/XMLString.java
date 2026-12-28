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
package org.htmlunit.cyberneko.xerces.xni;

import java.util.Arrays;
import java.util.Locale;

import org.htmlunit.cyberneko.util.FastHashMap;
import org.xml.sax.ContentHandler;
import org.xml.sax.SAXException;
import org.xml.sax.ext.LexicalHandler;

/**
 * Reusable mutable {@code char[]}-backed character buffer passed through the XNI pipeline to avoid
 * intermediate {@link String} allocations during scanning, balancing, and SAX forwarding.
 */
public class XMLString implements CharSequence {

    /** Default minimum capacity increment when growing the buffer. */
    public static final int CAPACITY_GROWTH = 32;

    /** Default initial backing array capacity. */
    public static final int INITIAL_CAPACITY = 20;

    /** Shared immutable empty instance (length 0). */
    public static final XMLString EMPTY = new EmptyXMLString();

    private static final char[] EMPTY_CHARS = new char[0];
    private static final int MAX_RETAINED_CAPACITY = 65_536;
    private static final int SHRUNK_CAPACITY = 1024;

    private char[] chars_;
    private int length_;
    private final int growBy_;

    /**
     * Creates an empty buffer with {@link #INITIAL_CAPACITY} and {@link #CAPACITY_GROWTH}.
     */
    public XMLString() {
        this(INITIAL_CAPACITY, CAPACITY_GROWTH);
    }

    /**
     * Creates an empty buffer with the given initial capacity and default growth step.
     *
     * @param initialCapacity initial array length
     */
    public XMLString(final int initialCapacity) {
        this(initialCapacity, CAPACITY_GROWTH);
    }

    /**
     * Creates an empty buffer with explicit initial capacity and minimum growth step.
     *
     * @param initialCapacity initial array length
     * @param growBy minimum growth increment (clamped to at least 1)
     */
    public XMLString(final int initialCapacity, final int growBy) {
        chars_ = initialCapacity == 0 ? EMPTY_CHARS : new char[initialCapacity];
        growBy_ = Math.max(1, growBy);
    }

    /**
     * Copies {@code other} into a tightly sized buffer.
     *
     * @param other source buffer
     */
    public XMLString(final XMLString other) {
        this(other, 0);
    }

    /**
     * Copies {@code other} into a new buffer with {@code extraCapacity} spare characters.
     *
     * @param other source buffer
     * @param extraCapacity extra slots beyond {@code other.length()}
     */
    public XMLString(final XMLString other, final int extraCapacity) {
        final int total = other.length_ + extraCapacity;
        chars_ = total == 0 ? EMPTY_CHARS : new char[total];
        if (other.length_ > 0) {
            System.arraycopy(other.chars_, 0, chars_, 0, other.length_);
            length_ = other.length_;
        }
        growBy_ = CAPACITY_GROWTH;
    }

    /**
     * Initializes a tightly sized buffer with the characters of {@code s}.
     *
     * @param s source string
     */
    public XMLString(final String s) {
        final int len = s.length();
        chars_ = len == 0 ? EMPTY_CHARS : s.toCharArray();
        length_ = len;
        growBy_ = CAPACITY_GROWTH;
    }

    /**
     * Copies {@code length} characters starting at {@code offset} from {@code chars}.
     *
     * @param chars source array
     * @param offset start index
     * @param length character count
     */
    public XMLString(final char[] chars, final int offset, final int length) {
        chars_ = length == 0 ? EMPTY_CHARS : Arrays.copyOfRange(chars, offset, offset + length);
        length_ = length;
        growBy_ = CAPACITY_GROWTH;
    }

    /**
     * Returns current backing array capacity.
     *
     * @return current backing array capacity
     */
    public int capacity() {
        return chars_.length;
    }

    /**
     * Appends a single character.
     *
     * @param c character to append
     * @return {@code this}
     */
    public XMLString append(final char c) {
        final int len = length_;
        if (len >= chars_.length) {
            grow(len + 1);
        }
        chars_[len] = c;
        length_ = len + 1;
        return this;
    }

    /**
     * Appends two characters in a single capacity check.
     *
     * @param c1 first character
     * @param c2 second character
     * @return {@code this}
     */
    public XMLString append(final char c1, final char c2) {
        final int len = length_;
        if (len + 2 > chars_.length) {
            grow(len + 2);
        }
        final char[] chars = chars_;
        chars[len] = c1;
        chars[len + 1] = c2;
        length_ = len + 2;
        return this;
    }

    /**
     * Appends all characters of {@code s}.
     *
     * @param s string to append (ignored when empty)
     * @return {@code this}
     */
    public XMLString append(final String s) {
        final int add = s.length();
        if (add == 0) {
            return this;
        }
        final int len = length_;
        if (len + add > chars_.length) {
            grow(len + add);
        }
        s.getChars(0, add, chars_, len);
        length_ = len + add;
        return this;
    }

    /**
     * Appends the contents of {@code other} (safe for self-append).
     *
     * @param other source buffer
     * @return {@code this}
     */
    public XMLString append(final XMLString other) {
        final int add = other.length_;
        if (add == 0) {
            return this;
        }
        final int len = length_;
        if (len + add > chars_.length) {
            grow(len + add);
        }
        System.arraycopy(other.chars_, 0, chars_, len, add);
        length_ = len + add;
        return this;
    }

    /**
     * Appends {@code length} characters from {@code src} starting at {@code offset}.
     *
     * @param src source character array
     * @param offset start offset
     * @param length number of characters to copy
     * @return {@code this}
     */
    public XMLString append(final char[] src, final int offset, final int length) {
        if (length == 0) {
            return this;
        }
        final int len = length_;
        if (len + length > chars_.length) {
            grow(len + length);
        }
        System.arraycopy(src, offset, chars_, len, length);
        length_ = len + length;
        return this;
    }

    /**
     * Inserts {@code c} at index 0, shifting existing content right by one slot.
     *
     * @param c character to prepend
     * @return {@code this}
     */
    public XMLString prepend(final char c) {
        final int len = length_;
        if (len + 1 > chars_.length) {
            grow(len + 1);
        }
        if (len > 0) {
            System.arraycopy(chars_, 0, chars_, 1, len);
        }
        chars_[0] = c;
        length_ = len + 1;
        return this;
    }

    @Override
    public int length() {
        return length_;
    }

    /**
     * Returns minimum capacity growth increment.
     *
     * @return minimum capacity growth increment
     */
    public int getGrowBy() {
        return growBy_;
    }

    /**
     * Resets length to 0 while keeping the allocated backing array.
     *
     * @return {@code this}
     */
    public XMLString clear() {
        length_ = 0;
        if (chars_.length > MAX_RETAINED_CAPACITY) {
            chars_ = new char[SHRUNK_CAPACITY];
        }
        return this;
    }

    /**
     * Resets length to 0 and appends {@code c}.
     *
     * @param c character to store
     * @return {@code this}
     */
    public XMLString clearAndAppend(final char c) {
        length_ = 0;
        return append(c);
    }

    /**
     * Returns {@code true} if this buffer ends with {@code suffix}.
     *
     * @param suffix expected trailing text
     * @return {@code true} on suffix match
     */
    public boolean endsWith(final String suffix) {
        final int slen = suffix.length();
        final int start = length_ - slen;
        if (start < 0) {
            return false;
        }
        final char[] chars = chars_;
        for (int i = 0; i < slen; i++) {
            if (chars[start + i] != suffix.charAt(i)) {
                return false;
            }
        }
        return true;
    }

    /**
     * Strips leading/trailing whitespace and removes enclosing {@code startMarker} and {@code endMarker}
     * if both are present without overlapping. Leaves the buffer unchanged otherwise.
     *
     * @param startMarker opening delimiter (e.g. {@code "<!--"})
     * @param endMarker closing delimiter (e.g. {@code "-->"})
     * @return {@code this}
     */
    public XMLString trimToContent(final String startMarker, final String endMarker) {
        final int startMarkerLen = startMarker.length();
        final int endMarkerLen = endMarker.length();
        final int len = length_;
        if (len < startMarkerLen + endMarkerLen) {
            return this;
        }
        final char[] chars = chars_;
        int start = 0;
        while (start < len && chars[start] <= ' ') {
            start++;
        }
        int end = len;
        while (end > start && chars[end - 1] <= ' ') {
            end--;
        }
        if (end - start < startMarkerLen + endMarkerLen) {
            return this;
        }
        for (int i = 0; i < startMarkerLen; i++) {
            if (chars[start + i] != startMarker.charAt(i)) {
                return this;
            }
        }
        final int endStart = end - endMarkerLen;
        for (int i = 0; i < endMarkerLen; i++) {
            if (chars[endStart + i] != endMarker.charAt(i)) {
                return this;
            }
        }
        final int contentStart = start + startMarkerLen;
        final int contentLen = endStart - contentStart;
        if (contentLen > 0) {
            System.arraycopy(chars, contentStart, chars, 0, contentLen);
        }
        length_ = contentLen;
        return this;
    }

    /**
     * Returns {@code true} if all characters are whitespace according to {@link Character#isWhitespace(char)}.
     *
     * @return {@code true} when empty or all whitespace
     */
    public boolean isWhitespace() {
        final char[] chars = chars_;
        final int len = length_;
        for (int i = 0; i < len; i++) {
            if (!Character.isWhitespace(chars[i])) {
                return false;
            }
        }
        return true;
    }

    /**
     * Removes leading and trailing ASCII whitespace ({@code <= ' '}).
     *
     * @return {@code this}
     */
    public XMLString trim() {
        return trimTrailing().trimLeading();
    }

    /**
     * Removes leading ASCII whitespace ({@code <= ' '}).
     *
     * @return {@code this}
     */
    public XMLString trimLeading() {
        final char[] chars = chars_;
        final int len = length_;
        int start = 0;
        while (start < len && chars[start] <= ' ') {
            start++;
        }
        if (start > 0) {
            final int newLen = len - start;
            if (newLen > 0) {
                System.arraycopy(chars, start, chars, 0, newLen);
            }
            length_ = newLen;
        }
        return this;
    }

    /**
     * Removes trailing ASCII whitespace ({@code <= ' '}).
     *
     * @return {@code this}
     */
    public XMLString trimTrailing() {
        final char[] chars = chars_;
        int end = length_;
        while (end > 0 && chars[end - 1] <= ' ') {
            end--;
        }
        length_ = end;
        return this;
    }

    /**
     * Removes {@code count} characters from the end (clamped to 0).
     *
     * @param count number of trailing characters to drop
     * @return {@code this}
     */
    public XMLString shortenBy(final int count) {
        if (count > 0) {
            length_ = Math.max(0, length_ - count);
        }
        return this;
    }

    /**
     * Returns a copy of the active characters {@code [0, length())}.
     *
     * @return char array of exact length {@link #length()}
     */
    public char[] getChars() {
        return length_ == 0 ? EMPTY_CHARS : Arrays.copyOf(chars_, length_);
    }

    @Override
    public String toString() {
        return length_ == 0 ? "" : new String(chars_, 0, length_);
    }

    /**
     * Null-safe {@link #toString()}.
     *
     * @param s buffer or {@code null}
     * @return string value or {@code null}
     */
    public static String toString(final XMLString s) {
        return s == null ? null : s.toString();
    }

    /**
     * Converts this buffer to a {@link String}, caching repeated values in {@code cache}.
     *
     * @param cache intern map
     * @return cached or newly allocated string
     */
    public String toString(final FastHashMap<XMLString, String> cache) {
        final String cached = cache.get(this);
        if (cached != null) {
            return cached;
        }
        final String created = toString();
        cache.put(clone(), created);
        return created;
    }

    /**
     * Null-safe cached string conversion.
     *
     * @param s buffer or {@code null}
     * @param cache intern map
     * @return cached string or {@code null}
     */
    public static String toString(final XMLString s, final FastHashMap<XMLString, String> cache) {
        return s == null ? null : s.toString(cache);
    }

    @Override
    public char charAt(final int index) {
        if (index < 0 || index >= length_) {
            throw new IndexOutOfBoundsException("Index: " + index + ", length: " + length_);
        }
        return chars_[index];
    }

    /**
     * Direct unchecked array read for hot loops where {@code index} is guaranteed valid.
     *
     * @param index array index
     * @return character at {@code index}
     */
    public char unsafeCharAt(final int index) {
        return chars_[index];
    }

    /**
     * Returns {@code charAt(index)} or {@code defaultChar} when {@code index} is out of bounds.
     *
     * @param index index to probe
     * @param defaultChar fallback character
     * @return character at {@code index} or {@code defaultChar}
     */
    public char charAt(final int index, final char defaultChar) {
        return (index >= 0 && index < length_) ? chars_[index] : defaultChar;
    }

    @Override
    public XMLString clone() {
        return new XMLString(this);
    }

    @Override
    public CharSequence subSequence(final int start, final int end) {
        if (start < 0 || end > length_ || start > end) {
            throw new IndexOutOfBoundsException("start=" + start + ", end=" + end + ", length=" + length_);
        }
        return new XMLString(chars_, start, end - start);
    }

    @Override
    public boolean equals(final Object obj) {
        if (this == obj) {
            return true;
        }
        if (obj instanceof XMLString other) {
            if (length_ != other.length_) {
                return false;
            }
            return Arrays.equals(chars_, 0, length_, other.chars_, 0, length_);
        }
        if (obj instanceof CharSequence cs) {
            return equals(cs, this);
        }
        return false;
    }

    /**
     * Compares a {@link CharSequence} and an {@link XMLString} character-by-character.
     *
     * @param a character sequence (may be {@code null})
     * @param b buffer (may be {@code null})
     * @return {@code true} if both contain identical characters (or both are {@code null})
     */
    public static boolean equals(final CharSequence a, final XMLString b) {
        if (a == b) {
            return true;
        }
        if (a == null || b == null) {
            return false;
        }
        final int len = b.length_;
        if (a.length() != len) {
            return false;
        }
        final char[] chars = b.chars_;
        for (int i = 0; i < len; i++) {
            if (a.charAt(i) != chars[i]) {
                return false;
            }
        }
        return true;
    }

    @Override
    public int hashCode() {
        int h = 0;
        final char[] chars = chars_;
        final int len = length_;
        for (int i = 0; i < len; i++) {
            h = 31 * h + chars[i];
        }
        return h;
    }

    /**
     * Appends a Unicode code point, encoding supplementary code points as a UTF-16 surrogate pair.
     *
     * @param codePoint Unicode code point
     * @return {@code true} if valid and appended, {@code false} otherwise
     */
    public boolean appendCodePoint(final int codePoint) {
        if (!Character.isValidCodePoint(codePoint)) {
            return false;
        }
        if (Character.isBmpCodePoint(codePoint)) {
            append((char) codePoint);
        }
        else {
            append(Character.highSurrogate(codePoint), Character.lowSurrogate(codePoint));
        }
        return true;
    }

    /**
     * Appends the Unicode replacement character U+FFFD.
     */
    public void appendReplacementChar() {
        append('\uFFFD');
    }

    /**
     * Converts buffer contents to uppercase in place using the given locale (fast-path for ASCII).
     *
     * @param locale conversion locale
     * @return {@code this}
     */
    public XMLString toUpperCase(final Locale locale) {
        if (length_ == 0) {
            return this;
        }
        if (isAsciiOnly()) {
            final boolean turkish = "tr".equals(locale.getLanguage()) || "az".equals(locale.getLanguage());
            if (!turkish) {
                final char[] chars = chars_;
                final int len = length_;
                for (int i = 0; i < len; i++) {
                    final char c = chars[i];
                    if (c >= 'a' && c <= 'z') {
                        chars[i] = (char) (c - 32);
                    }
                }
                return this;
            }
        }
        final String upper = toString().toUpperCase(locale);
        length_ = 0;
        return append(upper);
    }

    /**
     * Converts buffer contents to lowercase in place using the given locale (fast-path for ASCII).
     *
     * @param locale conversion locale
     * @return {@code this}
     */
    public XMLString toLowerCase(final Locale locale) {
        if (length_ == 0) {
            return this;
        }
        if (isAsciiOnly()) {
            final boolean turkish = "tr".equals(locale.getLanguage()) || "az".equals(locale.getLanguage());
            if (!turkish) {
                final char[] chars = chars_;
                final int len = length_;
                for (int i = 0; i < len; i++) {
                    final char c = chars[i];
                    if (c >= 'A' && c <= 'Z') {
                        chars[i] = (char) (c + 32);
                    }
                }
                return this;
            }
        }
        final String lower = toString().toLowerCase(locale);
        length_ = 0;
        return append(lower);
    }

    /**
     * Case-insensitive comparison between a {@link CharSequence} and an {@link XMLString}.
     *
     * @param a sequence (may be {@code null})
     * @param b buffer (may be {@code null})
     * @return {@code true} if equal ignoring case
     */
    public static boolean equalsIgnoreCase(final CharSequence a, final XMLString b) {
        if (a == b) {
            return true;
        }
        if (a == null || b == null) {
            return false;
        }
        return b.equalsIgnoreCase(a);
    }

    /**
     * Case-insensitive comparison against {@code other}.
     *
     * @param other character sequence (may be {@code null})
     * @return {@code true} if equal ignoring case
     */
    public boolean equalsIgnoreCase(final CharSequence other) {
        if (other == null || other.length() != length_) {
            return false;
        }
        final char[] chars = chars_;
        final int len = length_;
        for (int i = 0; i < len; i++) {
            final char c1 = chars[i];
            final char c2 = other.charAt(i);
            if (c1 == c2) {
                continue;
            }
            if (c1 < 128 && c2 < 128) {
                if (toLowerAscii(c1) != toLowerAscii(c2)) {
                    return false;
                }
            }
            else if (Character.toUpperCase(c1) != Character.toUpperCase(c2)
                    && Character.toLowerCase(c1) != Character.toLowerCase(c2)) {
                return false;
            }
        }
        return true;
    }

    /**
     * Finds the first occurrence of {@code ch}, or {@code -1} if absent.
     *
     * @param ch character to find
     * @return 0-based index or {@code -1}
     */
    public int indexOf(final char ch) {
        final char[] chars = chars_;
        final int len = length_;
        for (int i = 0; i < len; i++) {
            if (chars[i] == ch) {
                return i;
            }
        }
        return -1;
    }

    /**
     * Finds the first occurrence of {@code needle}, or {@code -1} if absent.
     *
     * @param needle substring to find
     * @return 0-based index or {@code -1}
     */
    public int indexOf(final XMLString needle) {
        if (needle == null) {
            return -1;
        }
        final int nlen = needle.length_;
        if (nlen == 0) {
            return 0;
        }
        final int max = length_ - nlen;
        if (max < 0) {
            return -1;
        }
        final char[] hay = chars_;
        final char[] ndl = needle.chars_;
        final char first = ndl[0];
        for (int i = 0; i <= max; i++) {
            if (hay[i] != first) {
                continue;
            }
            int j = 1;
            while (j < nlen && hay[i + j] == ndl[j]) {
                j++;
            }
            if (j == nlen) {
                return i;
            }
        }
        return -1;
    }

    /**
     * Returns {@code true} if {@code needle} occurs inside this buffer.
     *
     * @param needle substring to search for
     * @return {@code true} when contained
     */
    public boolean contains(final XMLString needle) {
        return indexOf(needle) >= 0;
    }

    /**
     * Forwards this buffer directly to {@link ContentHandler#characters(char[], int, int)}.
     *
     * @param handler target SAX content handler
     * @throws SAXException on handler error
     */
    public void characters(final ContentHandler handler) throws SAXException {
        handler.characters(chars_, 0, length_);
    }

    /**
     * Forwards this buffer directly to {@link ContentHandler#ignorableWhitespace(char[], int, int)}.
     *
     * @param handler target SAX content handler
     * @throws SAXException on handler error
     */
    public void ignorableWhitespace(final ContentHandler handler) throws SAXException {
        handler.ignorableWhitespace(chars_, 0, length_);
    }

    /**
     * Forwards this buffer directly to {@link LexicalHandler#comment(char[], int, int)}.
     *
     * @param handler target SAX lexical handler
     * @throws SAXException on handler error
     */
    public void comment(final LexicalHandler handler) throws SAXException {
        handler.comment(chars_, 0, length_);
    }

    /**
     * Returns {@code true} if this buffer starts with {@code lowerPrefix} when ASCII-lowercased.
     *
     * @param lowerPrefix already lowercase prefix string
     * @return {@code true} on prefix match
     */
    public boolean startsWithLowerCase(final String lowerPrefix) {
        final int plen = lowerPrefix.length();
        if (length_ < plen) {
            return false;
        }
        final char[] chars = chars_;
        for (int i = 0; i < plen; i++) {
            if (toLowerAscii(chars[i]) != lowerPrefix.charAt(i)) {
                return false;
            }
        }
        return true;
    }

    private boolean isAsciiOnly() {
        final char[] chars = chars_;
        final int len = length_;
        for (int i = 0; i < len; i++) {
            if (chars[i] >= 128) {
                return false;
            }
        }
        return true;
    }

    private void grow(final int minCapacity) {
        final int grown = Math.max(minCapacity, Math.max(chars_.length + growBy_, chars_.length << 1));
        chars_ = Arrays.copyOf(chars_, grown);
    }

    private static char toLowerAscii(final char c) {
        return (c >= 'A' && c <= 'Z') ? (char) (c + 32) : c;
    }

    private static final class EmptyXMLString extends XMLString {

        private static final String IMMUTABLE_MSG = "XMLString.EMPTY is immutable";

        EmptyXMLString() {
            super(0);
        }

        @Override
        public XMLString append(final char c) {
            throw new UnsupportedOperationException(IMMUTABLE_MSG);
        }

        @Override
        public XMLString append(final char c1, final char c2) {
            throw new UnsupportedOperationException(IMMUTABLE_MSG);
        }

        @Override
        public XMLString append(final String s) {
            throw new UnsupportedOperationException(IMMUTABLE_MSG);
        }

        @Override
        public XMLString append(final XMLString other) {
            throw new UnsupportedOperationException(IMMUTABLE_MSG);
        }

        @Override
        public XMLString append(final char[] src, final int offset, final int length) {
            throw new UnsupportedOperationException(IMMUTABLE_MSG);
        }

        @Override
        public XMLString prepend(final char c) {
            throw new UnsupportedOperationException(IMMUTABLE_MSG);
        }

        @Override
        public XMLString clear() {
            throw new UnsupportedOperationException(IMMUTABLE_MSG);
        }

        @Override
        public XMLString clearAndAppend(final char c) {
            throw new UnsupportedOperationException(IMMUTABLE_MSG);
        }

        @Override
        public XMLString trimToContent(final String startMarker, final String endMarker) {
            throw new UnsupportedOperationException(IMMUTABLE_MSG);
        }

        @Override
        public XMLString trim() {
            throw new UnsupportedOperationException(IMMUTABLE_MSG);
        }

        @Override
        public XMLString trimLeading() {
            throw new UnsupportedOperationException(IMMUTABLE_MSG);
        }

        @Override
        public XMLString trimTrailing() {
            throw new UnsupportedOperationException(IMMUTABLE_MSG);
        }

        @Override
        public XMLString shortenBy(final int count) {
            throw new UnsupportedOperationException(IMMUTABLE_MSG);
        }

        @Override
        public boolean appendCodePoint(final int codePoint) {
            throw new UnsupportedOperationException(IMMUTABLE_MSG);
        }

        @Override
        public void appendReplacementChar() {
            throw new UnsupportedOperationException(IMMUTABLE_MSG);
        }

        @Override
        public XMLString toUpperCase(final Locale locale) {
            throw new UnsupportedOperationException(IMMUTABLE_MSG);
        }

        @Override
        public XMLString toLowerCase(final Locale locale) {
            throw new UnsupportedOperationException(IMMUTABLE_MSG);
        }
    }
}
