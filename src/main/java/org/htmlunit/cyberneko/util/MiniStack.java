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

import java.util.Arrays;

/**
 * Minimal array-backed LIFO stack that avoids {@link java.util.Stack} synchronization overhead and
 * returns {@code null} when popping or peeking an empty stack. Vacated slots are nulled promptly so
 * popped elements are eligible for garbage collection.
 *
 * @param <E> element type
 */
public class MiniStack<E> {

    private static final int INITIAL_CAPACITY = 8;

    private Object[] data_ = new Object[INITIAL_CAPACITY];
    private int size_;

    /**
     * Removes all elements and nulls their references, retaining the current backing array.
     */
    public void clear() {
        if (size_ > 0) {
            Arrays.fill(data_, 0, size_, null);
            size_ = 0;
        }
    }

    /**
     * Clears the stack and shrinks the backing array back to the initial capacity.
     */
    public void reset() {
        if (data_.length > INITIAL_CAPACITY) {
            data_ = new Object[INITIAL_CAPACITY];
            size_ = 0;
        }
        else {
            clear();
        }
    }

    /**
     * Removes and returns the top element, or {@code null} if empty.
     *
     * @return top element or {@code null}
     */
    @SuppressWarnings("unchecked")
    public E pop() {
        if (size_ == 0) {
            return null;
        }
        final int top = --size_;
        final E value = (E) data_[top];
        data_[top] = null;
        return value;
    }

    /**
     * Returns the top element without removing it, or {@code null} if empty.
     *
     * @return top element or {@code null}
     */
    @SuppressWarnings("unchecked")
    public E peek() {
        if (size_ == 0) {
            return null;
        }
        return (E) data_[size_ - 1];
    }

    /**
     * Pushes an element onto the top of the stack.
     *
     * @param element element to push
     */
    public void push(final E element) {
        if (size_ == data_.length) {
            data_ = Arrays.copyOf(data_, data_.length << 1);
        }
        data_[size_++] = element;
    }

    /**
     * Returns {@code true} if the stack contains no elements.
     *
     * @return {@code true} when empty
     */
    public boolean isEmpty() {
        return size_ == 0;
    }

    /**
     * Returns the number of elements on the stack.
     *
     * @return stack depth
     */
    public int size() {
        return size_;
    }
}
