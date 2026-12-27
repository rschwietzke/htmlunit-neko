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
 * XML 1.1 character classification backed by a compact 64 KiB bitmask table for O(1) lookups.
 */
public final class XML11Char {

    /** Mask indicating an XML 1.1 {@code NameStartChar}. */
    public static final int MASK_XML11_NAME_START = 0x04;

    /** Mask indicating an XML 1.1 {@code NameChar}. */
    public static final int MASK_XML11_NAME = 0x08;

    /** Mask indicating an XML 1.1 {@code NCNameStartChar}. */
    public static final int MASK_XML11_NCNAME_START = 0x40;

    /** Mask indicating an XML 1.1 {@code NCNameChar}. */
    public static final int MASK_XML11_NCNAME = 0x80;

    private static final byte[] CHARS = new byte[1 << 16];

    static {
        final int[] nameStartRanges = {
            'A', 'Z', '_', '_', 'a', 'z',
            0x00C0, 0x00D6, 0x00D8, 0x00F6, 0x00F8, 0x02FF,
            0x0370, 0x037D, 0x037F, 0x1FFF, 0x200C, 0x200D,
            0x2070, 0x218F, 0x2C00, 0x2FEF, 0x3001, 0xD7FF,
            0xF900, 0xFDCF, 0xFDF0, 0xFFFD
        };
        setRanges(nameStartRanges,
                MASK_XML11_NAME_START | MASK_XML11_NAME | MASK_XML11_NCNAME_START | MASK_XML11_NCNAME);
        CHARS[':'] |= MASK_XML11_NAME_START | MASK_XML11_NAME;

        final int[] extraNameRanges = {
            '-', '-', '.', '.', '0', '9', 0x00B7, 0x00B7,
            0x0300, 0x036F, 0x203F, 0x2040
        };
        setRanges(extraNameRanges, MASK_XML11_NAME | MASK_XML11_NCNAME);
    }

    private XML11Char() {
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
     * Returns {@code true} if valid XML 1.1 NameStartChar.
     *
     * @param c code point
     * @return {@code true} if valid XML 1.1 NameStartChar
     */
    public static boolean isXML11NameStart(final int c) {
        return (c >= 0 && c < 0x10000)
                ? (CHARS[c] & MASK_XML11_NAME_START) != 0
                : (c >= 0x10000 && c <= 0xEFFFF);
    }

    /**
     * Returns {@code true} if valid XML 1.1 NameChar.
     *
     * @param c code point
     * @return {@code true} if valid XML 1.1 NameChar
     */
    public static boolean isXML11Name(final int c) {
        return (c >= 0 && c < 0x10000)
                ? (CHARS[c] & MASK_XML11_NAME) != 0
                : (c >= 0x10000 && c <= 0xEFFFF);
    }

    /**
     * Returns {@code true} if valid XML 1.1 NCNameStartChar.
     *
     * @param c code point
     * @return {@code true} if valid XML 1.1 NCNameStartChar
     */
    public static boolean isXML11NCNameStart(final int c) {
        return (c >= 0 && c < 0x10000)
                ? (CHARS[c] & MASK_XML11_NCNAME_START) != 0
                : (c >= 0x10000 && c <= 0xEFFFF);
    }

    /**
     * Returns {@code true} if valid XML 1.1 NCNameChar.
     *
     * @param c code point
     * @return {@code true} if valid XML 1.1 NCNameChar
     */
    public static boolean isXML11NCName(final int c) {
        return (c >= 0 && c < 0x10000)
                ? (CHARS[c] & MASK_XML11_NCNAME) != 0
                : (c >= 0x10000 && c <= 0xEFFFF);
    }

    /**
     * Returns {@code true} if {@code c} is a high surrogate that can begin an XML 1.1 name char
     * (code points {@code U+10000..U+EFFFF}).
     *
     * @param c UTF-16 code unit
     * @return {@code true} if in {@code 0xD800..0xDB7F}
     */
    public static boolean isXML11NameHighSurrogate(final int c) {
        return c >= 0xD800 && c <= 0xDB7F;
    }

    /**
     * Returns {@code true} if {@code name} is a valid non-empty XML 1.1 {@code Name}.
     *
     * @param name candidate name
     * @return {@code true} when valid
     */
    public static boolean isXML11ValidName(final String name) {
        if (name == null || name.isEmpty()) {
            return false;
        }
        final int len = name.length();
        char ch = name.charAt(0);
        int i = 1;
        if (isXML11NameHighSurrogate(ch)) {
            if (i >= len || !XMLChar.isLowSurrogate(name.charAt(i))) {
                return false;
            }
            i++;
        }
        else if (!isXML11NameStart(ch)) {
            return false;
        }
        while (i < len) {
            ch = name.charAt(i++);
            if (isXML11NameHighSurrogate(ch)) {
                if (i >= len || !XMLChar.isLowSurrogate(name.charAt(i))) {
                    return false;
                }
                i++;
            }
            else if (!isXML11Name(ch)) {
                return false;
            }
        }
        return true;
    }

    /**
     * Returns {@code true} if {@code ncName} is a valid non-empty XML 1.1 {@code NCName}.
     *
     * @param ncName candidate non-colonized name
     * @return {@code true} when valid
     */
    public static boolean isXML11ValidNCName(final String ncName) {
        if (ncName == null || ncName.isEmpty()) {
            return false;
        }
        final int len = ncName.length();
        char ch = ncName.charAt(0);
        int i = 1;
        if (isXML11NameHighSurrogate(ch)) {
            if (i >= len || !XMLChar.isLowSurrogate(ncName.charAt(i))) {
                return false;
            }
            i++;
        }
        else if (!isXML11NCNameStart(ch)) {
            return false;
        }
        while (i < len) {
            ch = ncName.charAt(i++);
            if (isXML11NameHighSurrogate(ch)) {
                if (i >= len || !XMLChar.isLowSurrogate(ncName.charAt(i))) {
                    return false;
                }
                i++;
            }
            else if (!isXML11NCName(ch)) {
                return false;
            }
        }
        return true;
    }
}
