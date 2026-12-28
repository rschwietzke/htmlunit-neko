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

import java.io.IOException;
import java.io.InputStream;
import java.util.Arrays;
import java.util.HashMap;
import java.util.Map;
import java.util.Properties;

/**
 * Trie-based HTML5 named character reference decoder loaded once from
 * {@code html_entities.properties}. Uses a direct ASCII jump table at the root level
 * ({@code 'A'..'z'}) and sorted compact child arrays for deeper nodes so lookups run with zero
 * heap allocation.
 */
public final class HTMLNamedEntitiesParser {

    private static final HTMLNamedEntitiesParser INSTANCE = new HTMLNamedEntitiesParser();

    private final RootState root_ = new RootState();
    private final Map<String, String> reverseMap_ = new HashMap<>(2048);

    private HTMLNamedEntitiesParser() {
        final Properties props = new Properties();
        try (InputStream in = HTMLNamedEntitiesParser.class.getResourceAsStream("html_entities.properties")) {
            if (in != null) {
                props.load(in);
            }
        }
        catch (final IOException ex) {
            throw new IllegalStateException("Failed to load html_entities.properties", ex);
        }

        // Insert all entities sorted so semicolon-terminated and legacy prefix entities coexist cleanly.
        final String[] keys = props.keySet().toArray(new String[0]);
        Arrays.sort(keys);
        for (final String key : keys) {
            final String trimmed = key.trim();
            if (trimmed.isEmpty()) {
                continue;
            }
            final String value = props.getProperty(key);
            root_.add(trimmed, value);
            if (trimmed.endsWith(";")) {
                final String ref = "&" + trimmed;
                final String prev = reverseMap_.get(value);
                if (prev == null || isBetterReverseRef(ref, prev)) {
                    reverseMap_.put(value, ref);
                }
            }
        }
        root_.optimize();
        root_.freeze();
    }

    private static boolean isBetterReverseRef(final String candidate, final String current) {
        final boolean candAllCaps = isAllCapsEntity(candidate);
        final boolean currAllCaps = isAllCapsEntity(current);
        if (candAllCaps != currAllCaps) {
            return !candAllCaps;
        }
        if (candidate.length() != current.length()) {
            return candidate.length() > current.length();
        }
        return candidate.compareTo(current) < 0;
    }

    private static boolean isAllCapsEntity(final String ref) {
        final int end = ref.length() - 1;
        boolean hasLetter = false;
        for (int i = 1; i < end; i++) {
            final char c = ref.charAt(i);
            if (Character.isLetter(c)) {
                hasLetter = true;
                if (Character.isLowerCase(c)) {
                    return false;
                }
            }
        }
        return hasLetter;
    }

    /**
     * Returns the shared singleton parser instance.
     *
     * @return singleton named-entity parser
     */
    public static HTMLNamedEntitiesParser get() {
        return INSTANCE;
    }

    /**
     * Looks up the longest matching entity prefix starting at index 0 of {@code text}.
     *
     * @param text entity candidate (without leading {@code '&'})
     * @return deepest matched {@link State} (or root state when the first char has no match)
     */
    public State lookup(final String text) {
        final int len = text.length();
        State current = root_;
        State lastMatch = null;
        for (int i = 0; i < len; i++) {
            final State next = current.lookup(text.charAt(i));
            if (next == null) {
                break;
            }
            current = next;
            if (current.isMatch_) {
                lastMatch = current;
            }
        }
        return lastMatch != null ? lastMatch : current;
    }

    /**
     * Single-character incremental trie step used by {@link HTMLScanner}.
     *
     * @param c next character code unit
     * @param previous previous state (or {@code null} to start at root)
     * @return next state, or {@code null} if no transition exists
     */
    public State lookup(final int c, final State previous) {
        return previous == null ? root_.lookup(c) : previous.lookup(c);
    }

    /**
     * Returns a semicolon-terminated entity reference (e.g. {@code "&auml;"}) for the given
     * decoded string value, or {@code null} if none exists.
     *
     * @param value decoded character sequence
     * @return entity reference or {@code null}
     */
    public String lookupEntityRefFor(final String value) {
        return reverseMap_.get(value);
    }

    /**
     * Root trie node accelerating the first character lookup with a direct ASCII table.
     */
    public static class RootState extends State {

        private static final int FIRST_CHAR = 'A';
        private static final int LAST_CHAR = 'z';
        private State[] fastTable_;

        protected RootState() {
            super();
        }

        @Override
        public State lookup(final int c) {
            if (fastTable_ != null) {
                final int idx = c - FIRST_CHAR;
                return (idx >= 0 && idx < fastTable_.length) ? fastTable_[idx] : null;
            }
            return super.lookup(c);
        }

        protected void optimize() {
            checkNotFrozen();
            final State[] table = new State[LAST_CHAR - FIRST_CHAR + 1];
            if (characters_ != null) {
                for (int i = 0; i < characters_.length; i++) {
                    final int idx = characters_[i] - FIRST_CHAR;
                    if (idx >= 0 && idx < table.length) {
                        table[idx] = nextState_[i];
                    }
                }
            }
            fastTable_ = table;
        }
    }

    /**
     * Single node in the named-entity trie.
     */
    public static class State {
        int[] characters_;
        State[] nextState_;
        private boolean frozen_;
        public final String entityOrFragment_;
        public String resolvedValue_;
        public final int length_;
        public final boolean endsWithSemicolon_;
        public boolean isMatch_;
        public boolean endNode_;

        protected State() {
            entityOrFragment_ = "";
            length_ = 0;
            endsWithSemicolon_ = false;
        }

        protected State(final int length, final String entityOrFragment, final String resolvedValue) {
            length_ = length;
            entityOrFragment_ = entityOrFragment;
            resolvedValue_ = resolvedValue;
            endsWithSemicolon_ = entityOrFragment.endsWith(";");
            isMatch_ = resolvedValue != null;
            endNode_ = endsWithSemicolon_;
        }

        void freeze() {
            frozen_ = true;
            if (nextState_ != null) {
                for (final State child : nextState_) {
                    if (child != null && !child.frozen_) {
                        child.freeze();
                    }
                }
            }
        }

        void checkNotFrozen() {
            if (frozen_) {
                throw new UnsupportedOperationException("Shared HTMLNamedEntitiesParser trie is immutable");
            }
        }

        protected void updateNonSemicolonEntity(final String entityOrFragment, final String resolvedValue) {
            checkNotFrozen();
            resolvedValue_ = resolvedValue;
            isMatch_ = true;
            endNode_ = false;
        }

        protected void add(final String entity, final String resolvedValue) {
            checkNotFrozen();
            State current = this;
            final int len = entity.length();
            for (int i = 0; i < len; i++) {
                final char ch = entity.charAt(i);
                final boolean last = i == len - 1;
                State child = current.lookup(ch);
                if (child == null) {
                    final String frag = entity.substring(0, i + 1);
                    child = new State(i + 1, frag, last ? resolvedValue : null);
                    current.addChild(ch, child);
                }
                else if (last) {
                    if (ch == ';') {
                        child.checkNotFrozen();
                        child.resolvedValue_ = resolvedValue;
                        child.isMatch_ = true;
                        child.endNode_ = true;
                    }
                    else {
                        child.updateNonSemicolonEntity(entity, resolvedValue);
                    }
                }
                current = child;
            }
        }

        protected State lookup(final int c) {
            final int[] chars = characters_;
            if (chars == null) {
                return null;
            }
            final int len = chars.length;
            if (len <= 8) {
                for (int i = 0; i < len; i++) {
                    if (chars[i] == c) {
                        return nextState_[i];
                    }
                }
                return null;
            }
            int lo = 0;
            int hi = len - 1;
            while (lo <= hi) {
                final int mid = (lo + hi) >>> 1;
                final int mc = chars[mid];
                if (mc < c) {
                    lo = mid + 1;
                }
                else if (mc > c) {
                    hi = mid - 1;
                }
                else {
                    return nextState_[mid];
                }
            }
            return null;
        }

        private void addChild(final char ch, final State child) {
            if (characters_ == null) {
                characters_ = new int[] {ch};
                nextState_ = new State[] {child};
                return;
            }
            final int len = characters_.length;
            int insertPos = len;
            for (int i = 0; i < len; i++) {
                if (ch < characters_[i]) {
                    insertPos = i;
                    break;
                }
            }
            final int[] newChars = new int[len + 1];
            final State[] newStates = new State[len + 1];
            System.arraycopy(characters_, 0, newChars, 0, insertPos);
            System.arraycopy(nextState_, 0, newStates, 0, insertPos);
            newChars[insertPos] = ch;
            newStates[insertPos] = child;
            System.arraycopy(characters_, insertPos, newChars, insertPos + 1, len - insertPos);
            System.arraycopy(nextState_, insertPos, newStates, insertPos + 1, len - insertPos);
            characters_ = newChars;
            nextState_ = newStates;
        }
    }
}
