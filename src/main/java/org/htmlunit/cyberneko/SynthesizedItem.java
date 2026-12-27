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
 * Immutable singleton augmentation marking synthesized tag-balancer events.
 */
final class SynthesizedItem implements Augmentations {

    public static final SynthesizedItem INSTANCE = new SynthesizedItem();

    private SynthesizedItem() {
        // singleton
    }

    @Override
    public int getBeginLineNumber() {
        return -1;
    }

    @Override
    public int getBeginColumnNumber() {
        return -1;
    }

    @Override
    public int getBeginCharacterOffset() {
        return -1;
    }

    @Override
    public int getEndLineNumber() {
        return -1;
    }

    @Override
    public int getEndColumnNumber() {
        return -1;
    }

    @Override
    public int getEndCharacterOffset() {
        return -1;
    }

    @Override
    public boolean isSynthesized() {
        return true;
    }

    @Override
    public Augmentations clone() {
        return this;
    }

    @Override
    public String toString() {
        return "synthesized";
    }
}
