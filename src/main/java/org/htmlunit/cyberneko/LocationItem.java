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

import org.htmlunit.cyberneko.xerces.xni.Augmentations;

/**
 * Mutable source-location augmentation reused by {@link HTMLScanner} when augmentations are enabled.
 */
final class LocationItem implements Augmentations {

    private int beginLine_;
    private int beginColumn_;
    private int beginOffset_;
    private int endLine_;
    private int endColumn_;
    private int endOffset_;

    LocationItem() {
        // default zeroed coordinates
    }

    public void setValues(final int beginLine, final int beginColumn, final int beginOffset,
            final int endLine, final int endColumn, final int endOffset) {
        beginLine_ = beginLine;
        beginColumn_ = beginColumn;
        beginOffset_ = beginOffset;
        endLine_ = endLine;
        endColumn_ = endColumn;
        endOffset_ = endOffset;
    }

    @Override
    public Augmentations clone() {
        final LocationItem copy = new LocationItem();
        copy.setValues(beginLine_, beginColumn_, beginOffset_, endLine_, endColumn_, endOffset_);
        return copy;
    }

    @Override
    public int getBeginLineNumber() {
        return beginLine_;
    }

    @Override
    public int getBeginColumnNumber() {
        return beginColumn_;
    }

    @Override
    public int getBeginCharacterOffset() {
        return beginOffset_;
    }

    @Override
    public int getEndLineNumber() {
        return endLine_;
    }

    @Override
    public int getEndColumnNumber() {
        return endColumn_;
    }

    @Override
    public int getEndCharacterOffset() {
        return endOffset_;
    }

    @Override
    public boolean isSynthesized() {
        return false;
    }

    @Override
    public String toString() {
        return beginLine_ + ":" + beginColumn_ + ":" + beginOffset_
                + ":" + endLine_ + ":" + endColumn_ + ":" + endOffset_;
    }
}
