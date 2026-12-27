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

/**
 * Source-location metadata attached to XNI events when the augmentations feature is enabled.
 */
public interface Augmentations {

    /**
     * Returns the 1-based starting line number, or {@code -1} if unavailable.
     *
     * @return starting line number
     */
    int getBeginLineNumber();

    /**
     * Returns the 1-based starting column number, or {@code -1} if unavailable.
     *
     * @return starting column number
     */
    int getBeginColumnNumber();

    /**
     * Returns the 0-based starting character offset, or {@code -1} if unavailable.
     *
     * @return starting character offset
     */
    int getBeginCharacterOffset();

    /**
     * Returns the 1-based ending line number, or {@code -1} if unavailable.
     *
     * @return ending line number
     */
    int getEndLineNumber();

    /**
     * Returns the 1-based ending column number, or {@code -1} if unavailable.
     *
     * @return ending column number
     */
    int getEndColumnNumber();

    /**
     * Returns the 0-based ending character offset, or {@code -1} if unavailable.
     *
     * @return ending character offset
     */
    int getEndCharacterOffset();

    /**
     * Returns {@code true} if the event was synthesized by the tag balancer rather than scanned.
     *
     * @return whether the event is synthesized
     */
    boolean isSynthesized();

    /**
     * Returns a detached copy of this augmentation instance.
     *
     * @return cloned augmentations
     */
    Augmentations clone();
}
