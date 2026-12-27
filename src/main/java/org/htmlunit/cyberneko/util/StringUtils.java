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

/**
 * Small allocation-free string and {@link CharSequence} predicate helpers.
 */
public final class StringUtils {

    private StringUtils() {
        // utility class
    }

    /**
     * Returns {@code true} if {@code s} is non-null and has length zero.
     *
     * @param s character sequence to inspect
     * @return {@code true} only for an empty (non-null) sequence
     */
    public static boolean isEmptyString(final CharSequence s) {
        return s != null && s.isEmpty();
    }

    /**
     * Returns {@code true} if {@code s} is non-null, has length 1, and its single character equals {@code c}.
     *
     * @param c expected character
     * @param s character sequence to compare
     * @return {@code true} when {@code s} consists solely of {@code c}
     */
    public static boolean equalsChar(final char c, final CharSequence s) {
        return s != null && s.length() == 1 && s.charAt(0) == c;
    }
}
