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
package org.htmlunit.cyberneko;

import java.util.Arrays;

import org.htmlunit.cyberneko.xerces.xni.XMLString;

/**
 * Stateful numeric HTML character reference decoder ({@code &#123;} / {@code &#x7B;}).
 * Uses a flat ASCII hex digit lookup table, pre-allocated ASCII single-char strings, and the
 * HTML5 Windows-1252 C1 replacement table ({@code 0x80..0x9F}) for zero-allocation hot paths.
 */
public class HTMLUnicodeEntitiesParser {

    /** Initial state before inspecting {@code 'x'/'X'} or the first decimal digit. */
    public static final int STATE_START = 0;

    private static final int STATE_HEX_START = 1;
    private static final int STATE_HEX = 2;
    private static final int STATE_DECIMAL = 3;
    private static final int MAX_CODEPOINT = 0x10FFFF;

    private static final String REPLACEMENT = "\uFFFD";

    /** Cached single-character strings for ASCII {@code 0..127}. */
    private static final String[] ASCII_STRINGS = new String[128];

    /** Maps characters {@code 0x00..0x7F} to numeric hex digit value or {@code -1}. */
    private static final int[] HEX_VALUE = new int[128];

    /** HTML5 numeric character reference C1 control replacement table ({@code 0x80..0x9F}). */
    private static final char[] C1_REPLACEMENTS = {
        0x20AC, 0x0081, 0x201A, 0x0192, 0x201E, 0x2026, 0x2020, 0x2021,
        0x02C6, 0x2030, 0x0160, 0x2039, 0x0152, 0x008D, 0x017D, 0x008F,
        0x0090, 0x2018, 0x2019, 0x201C, 0x201D, 0x2022, 0x2013, 0x2014,
        0x02DC, 0x2122, 0x0161, 0x203A, 0x0153, 0x009D, 0x017E, 0x0178
    };

    static {
        for (int i = 0; i < 128; i++) {
            ASCII_STRINGS[i] = String.valueOf((char) i);
        }
        Arrays.fill(HEX_VALUE, -1);
        for (int d = '0'; d <= '9'; d++) {
            HEX_VALUE[d] = d - '0';
        }
        for (int a = 'a'; a <= 'f'; a++) {
            HEX_VALUE[a] = 10 + (a - 'a');
        }
        for (int a = 'A'; a <= 'F'; a++) {
            HEX_VALUE[a] = 10 + (a - 'A');
        }
    }

    private int state_ = STATE_START;
    private int code_;
    private int consumedCount_;
    private int matchLength_;
    private String match_;

    public HTMLUnicodeEntitiesParser() {
        // default state
    }

    public String getMatch() {
        return match_;
    }

    public int getRewindCount() {
        return consumedCount_ - matchLength_;
    }

    public void reset() {
        state_ = STATE_START;
        code_ = 0;
        consumedCount_ = 0;
        matchLength_ = 0;
        match_ = null;
    }

    public void setMatchFromCode() {
        final int code = code_;
        if (code == 0 || code > MAX_CODEPOINT || (code >= 0xD800 && code <= 0xDFFF)) {
            match_ = REPLACEMENT;
        }
        else if (code >= 0x80 && code <= 0x9F) {
            match_ = String.valueOf(C1_REPLACEMENTS[code - 0x80]);
        }
        else if (code < 128) {
            match_ = ASCII_STRINGS[code];
        }
        else if (code <= 0xFFFF) {
            match_ = String.valueOf((char) code);
        }
        else {
            match_ = new String(Character.toChars(code));
        }
    }

    /**
     * Feeds the next character after {@code "&#"}.
     *
     * @param c next code unit
     * @return {@code true} if more characters should be supplied, {@code false} when complete
     */
    public boolean parseNumeric(final int c) {
        consumedCount_++;
        return switch (state_) {
            case STATE_START -> {
                if (c == 'x' || c == 'X') {
                    state_ = STATE_HEX_START;
                    yield true;
                }
                if (c >= '0' && c <= '9') {
                    code_ = c - '0';
                    state_ = STATE_DECIMAL;
                    yield true;
                }
                yield false;
            }
            case STATE_HEX_START -> {
                final int digit = hexDigit(c);
                if (digit >= 0) {
                    code_ = digit;
                    state_ = STATE_HEX;
                    yield true;
                }
                yield false;
            }
            case STATE_HEX -> {
                final int digit = hexDigit(c);
                if (digit >= 0) {
                    if (code_ <= MAX_CODEPOINT) {
                        code_ = (code_ << 4) | digit;
                    }
                    yield true;
                }
                if (c == ';') {
                    matchLength_ = consumedCount_;
                }
                else {
                    matchLength_ = consumedCount_ - 1;
                }
                setMatchFromCode();
                yield false;
            }
            case STATE_DECIMAL -> {
                if (c >= '0' && c <= '9') {
                    if (code_ <= MAX_CODEPOINT) {
                        code_ = code_ * 10 + (c - '0');
                    }
                    yield true;
                }
                if (c == ';') {
                    matchLength_ = consumedCount_;
                }
                else {
                    matchLength_ = consumedCount_ - 1;
                }
                setMatchFromCode();
                yield false;
            }
            default -> false;
        };
    }

    /**
     * Finalizes any in-progress numeric reference when end-of-input is reached.
     */
    public void finalizeNumericAtEOF() {
        if (state_ == STATE_HEX || state_ == STATE_DECIMAL) {
            matchLength_ = consumedCount_;
            setMatchFromCode();
        }
    }

    /**
     * Appends the decoded replacement character(s) for {@code code} directly to {@code out}
     * without allocating an intermediate {@link String}.
     *
     * @param code parsed numeric character reference code point
     * @param out target buffer
     */
    static void appendCodePoint(final int code, final XMLString out) {
        if (code == 0 || code > MAX_CODEPOINT || (code >= 0xD800 && code <= 0xDFFF)) {
            out.append('\uFFFD');
        }
        else if (code >= 0x80 && code <= 0x9F) {
            out.append(C1_REPLACEMENTS[code - 0x80]);
        }
        else if (code <= 0xFFFF) {
            out.append((char) code);
        }
        else {
            out.append(Character.highSurrogate(code), Character.lowSurrogate(code));
        }
    }

    /**
     * Returns the numeric hex value ({@code 0..15}) of {@code c}, or {@code -1} if not a hex digit.
     *
     * @param c character code unit
     * @return hex value or {@code -1}
     */
    static int hexDigitValue(final int c) {
        return hexDigit(c);
    }

    /**
     * Appends the matched code point directly to {@code out} when {@link #state_} finalized
     * a numeric reference, avoiding {@link String} allocation.
     *
     * @param out target buffer
     * @return {@code true} if a valid match was appended
     */
    boolean appendMatchTo(final XMLString out) {
        if (matchLength_ <= 0) {
            return false;
        }
        appendCodePoint(code_, out);
        return true;
    }

    private static int hexDigit(final int c) {
        return (c >= 0 && c < 128) ? HEX_VALUE[c] : -1;
    }
}
