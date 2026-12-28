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

import java.util.ArrayList;
import java.util.List;

import org.htmlunit.cyberneko.xerces.xni.Augmentations;
import org.htmlunit.cyberneko.xerces.xni.XMLDocumentHandler;
import org.htmlunit.cyberneko.xerces.xni.XMLString;

/**
 * Buffers text chunks encountered before {@code <body>} opens so they can be re-emitted once the
 * body element starts. Leading whitespace-only chunks are ignored while the buffer is empty.
 */
class LostText {

    private final List<Entry> entries_ = new ArrayList<>(4);
    private int totalChars_;

    LostText() {
        // default constructor
    }

    public void add(final XMLString text, final Augmentations augs) {
        if (entries_.isEmpty() && HTMLScanner.isHtmlWhitespace(text)) {
            return;
        }
        entries_.add(new Entry(text.clone(), augs != null ? augs.clone() : null));
        totalChars_ += text.length();
    }

    public void refeed(final XMLDocumentHandler handler) {
        final int size = entries_.size();
        for (int i = 0; i < size; i++) {
            final Entry entry = entries_.get(i);
            handler.characters(entry.text_, entry.augs_);
        }
        entries_.clear();
        totalChars_ = 0;
    }

    public boolean isEmpty() {
        return entries_.isEmpty();
    }

    int size() {
        return entries_.size();
    }

    int totalChars() {
        return totalChars_;
    }

    public void clear() {
        entries_.clear();
        totalChars_ = 0;
    }

    static final class Entry {
        final XMLString text_;
        final Augmentations augs_;

        Entry(final XMLString text, final Augmentations augs) {
            text_ = text;
            augs_ = augs;
        }
    }
}
