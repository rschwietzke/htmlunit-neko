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
package org.htmlunit.cyberneko.xerces.util;

/**
 * XML 1.0 character classification backed by a compact 64 KiB bitmask table for O(1) lookups.
 */
public final class XMLChar {

    /** Mask indicating an XML 1.0 {@code NameStartChar} (with {@code ':'}). */
    public static final int MASK_NAME_START = 0x04;

    /** Mask indicating an XML 1.0 {@code NameChar} (with {@code ':'}). */
    public static final int MASK_NAME = 0x08;

    /** Mask indicating an XML 1.0 {@code NCNameStartChar}. */
    public static final int MASK_NCNAME_START = 0x40;

    /** Mask indicating an XML 1.0 {@code NCNameChar}. */
    public static final int MASK_NCNAME = 0x80;

    private static final byte[] CHARS = new byte[1 << 16];

    static {
        // NameStartChar ranges per XML 1.0 (Fifth Edition).
        final int[] nameStartRanges = {
            'A', 'Z', '_', '_', 'a', 'z',
            0x00C0, 0x00D6, 0x00D8, 0x00F6, 0x00F8, 0x02FF,
            0x0370, 0x037D, 0x037F, 0x1FFF, 0x200C, 0x200D,
            0x2070, 0x218F, 0x2C00, 0x2FEF, 0x3001, 0xD7FF,
            0xF900, 0xFDCF, 0xFDF0, 0xFFFD
        };
        final int startBits = MASK_NAME_START | MASK_NAME | MASK_NCNAME_START | MASK_NCNAME;
        setRanges(nameStartRanges, startBits);
        CHARS[':'] |= MASK_NAME_START | MASK_NAME;

        // Additional NameChar ranges beyond NameStartChar.
        final int[] extraNameRanges = {
            '-', '-', '.', '.', '0', '9', 0x00B7, 0x00B7,
            0x0300, 0x036F, 0x203F, 0x2040
        };
        setRanges(extraNameRanges, MASK_NAME | MASK_NCNAME);
    }

    private XMLChar() {
        // utility class
    }

    private static void setRanges(final int[] ranges, final int bits) {
        for (int i = 0; i < ranges.length; i += 2) {
            final int from = ranges[i];
            final int to = ranges[i + 1];
            for (int c = from; c <= to; c++) {
                CHARS[c] |= bits;
            }
        }
    }

    /**
     * Combines a UTF-16 surrogate pair into a supplementary Unicode code point.
     *
     * @param high high surrogate
     * @param low low surrogate
     * @return supplementary code point
     */
    public static int supplemental(final char high, final char low) {
        return ((high - 0xD800) << 10) + (low - 0xDC00) + 0x10000;
    }

    /**
     * Returns {@code true} if {@code c} is a UTF-16 low surrogate.
     *
     * @param c code unit
     * @return {@code true} if in {@code 0xDC00..0xDFFF}
     */
    public static boolean isLowSurrogate(final int c) {
        return c >= 0xDC00 && c <= 0xDFFF;
    }

    /**
     * Returns {@code true} if valid XML 1.0 NameStartChar.
     *
     * @param c code point
     * @return {@code true} if valid XML 1.0 NameStartChar
     */
    public static boolean isNameStart(final int c) {
        return (c >= 0 && c < 0x10000) ? (CHARS[c] & MASK_NAME_START) != 0 : (c >= 0x10000 && c <= 0xEFFFF);
    }

    /**
     * Returns {@code true} if valid XML 1.0 NameChar.
     *
     * @param c code point
     * @return {@code true} if valid XML 1.0 NameChar
     */
    public static boolean isName(final int c) {
        return (c >= 0 && c < 0x10000) ? (CHARS[c] & MASK_NAME) != 0 : (c >= 0x10000 && c <= 0xEFFFF);
    }

    /**
     * Returns {@code true} if valid XML 1.0 NCNameStartChar.
     *
     * @param c code point
     * @return {@code true} if valid XML 1.0 NCNameStartChar
     */
    public static boolean isNCNameStart(final int c) {
        return (c >= 0 && c < 0x10000) ? (CHARS[c] & MASK_NCNAME_START) != 0 : (c >= 0x10000 && c <= 0xEFFFF);
    }

    /**
     * Returns {@code true} if valid XML 1.0 NCNameChar.
     *
     * @param c code point
     * @return {@code true} if valid XML 1.0 NCNameChar
     */
    public static boolean isNCName(final int c) {
        return (c >= 0 && c < 0x10000) ? (CHARS[c] & MASK_NCNAME) != 0 : (c >= 0x10000 && c <= 0xEFFFF);
    }

    /**
     * Returns {@code true} if {@code name} is a valid non-empty XML 1.0 {@code Name}.
     *
     * @param name candidate name
     * @return {@code true} when valid
     */
    public static boolean isValidName(final String name) {
        if (name == null || name.isEmpty()) {
            return false;
        }
        final int len = name.length();
        char ch = name.charAt(0);
        int i = 1;
        if (Character.isHighSurrogate(ch)) {
            if (i >= len || !isLowSurrogate(name.charAt(i))) {
                return false;
            }
            if (!isNameStart(supplemental(ch, name.charAt(i)))) {
                return false;
            }
            i++;
        }
        else if (!isNameStart(ch)) {
            return false;
        }
        while (i < len) {
            ch = name.charAt(i++);
            if (Character.isHighSurrogate(ch)) {
                if (i >= len || !isLowSurrogate(name.charAt(i))) {
                    return false;
                }
                if (!isName(supplemental(ch, name.charAt(i)))) {
                    return false;
                }
                i++;
            }
            else if (!isName(ch)) {
                return false;
            }
        }
        return true;
    }

    /**
     * Returns {@code true} if {@code ncName} is a valid non-empty XML 1.0 {@code NCName}.
     *
     * @param ncName candidate non-colonized name
     * @return {@code true} when valid
     */
    public static boolean isValidNCName(final String ncName) {
        if (ncName == null || ncName.isEmpty()) {
            return false;
        }
        final int len = ncName.length();
        char ch = ncName.charAt(0);
        int i = 1;
        if (Character.isHighSurrogate(ch)) {
            if (i >= len || !isLowSurrogate(ncName.charAt(i))) {
                return false;
            }
            if (!isNCNameStart(supplemental(ch, ncName.charAt(i)))) {
                return false;
            }
            i++;
        }
        else if (!isNCNameStart(ch)) {
            return false;
        }
        while (i < len) {
            ch = ncName.charAt(i++);
            if (Character.isHighSurrogate(ch)) {
                if (i >= len || !isLowSurrogate(ncName.charAt(i))) {
                    return false;
                }
                if (!isNCName(supplemental(ch, ncName.charAt(i)))) {
                    return false;
                }
                i++;
            }
            else if (!isNCName(ch)) {
                return false;
            }
        }
        return true;
    }
}
