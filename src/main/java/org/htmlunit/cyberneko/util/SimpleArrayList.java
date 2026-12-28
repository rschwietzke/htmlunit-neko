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

import java.util.AbstractList;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collection;
import java.util.Iterator;
import java.util.List;
import java.util.ListIterator;
import java.util.NoSuchElementException;
import java.util.Objects;
import java.util.RandomAccess;

/**
 * Lightweight array-backed {@link List} without {@code modCount} tracking, supporting zero-copy
 * {@link #partition(int)} views.
 *
 * @param <T> element type
 */
public class SimpleArrayList<T> implements List<T> {

    private static final int DEFAULT_CAPACITY = 10;
    private static final Object[] EMPTY = new Object[0];

    private Object[] data_;
    private int size_;

    /**
     * Creates an empty list with the specified initial capacity.
     *
     * @param initialCapacity initial backing array length
     */
    public SimpleArrayList(final int initialCapacity) {
        if (initialCapacity < 0) {
            throw new IllegalArgumentException("Capacity must be non-negative: " + initialCapacity);
        }
        data_ = initialCapacity == 0 ? EMPTY : new Object[initialCapacity];
    }

    /**
     * Creates an empty list with default capacity.
     */
    public SimpleArrayList() {
        this(DEFAULT_CAPACITY);
    }

    @Override
    public boolean add(final T element) {
        ensureCapacity(size_ + 1);
        data_[size_++] = element;
        return true;
    }

    @Override
    public void add(final int index, final T element) {
        if (index < 0 || index > size_) {
            throw new IndexOutOfBoundsException("Index: " + index + ", size: " + size_);
        }
        ensureCapacity(size_ + 1);
        System.arraycopy(data_, index, data_, index + 1, size_ - index);
        data_[index] = element;
        size_++;
    }

    @Override
    @SuppressWarnings("unchecked")
    public T get(final int index) {
        return (T) data_[index];
    }

    @Override
    public int size() {
        return size_;
    }

    @Override
    public Object[] toArray() {
        return Arrays.copyOf(data_, size_);
    }

    @Override
    @SuppressWarnings("unchecked")
    public <T> T[] toArray(final T[] target) {
        if (target.length < size_) {
            return (T[]) Arrays.copyOf(data_, size_, target.getClass());
        }
        System.arraycopy(data_, 0, target, 0, size_);
        if (target.length > size_) {
            target[size_] = null;
        }
        return target;
    }

    @Override
    public void clear() {
        size_ = 0;
    }

    /**
     * Splits this list into up to {@code count} contiguous read-only view partitions.
     *
     * @param count requested number of partitions (must be positive)
     * @return list of partition views
     */
    public List<List<T>> partition(final int count) {
        if (count <= 0) {
            throw new IllegalArgumentException("Partition count must be positive: " + count);
        }
        final int total = size();
        final List<List<T>> result = new ArrayList<>(Math.min(count, Math.max(1, total)));
        if (total == 0) {
            return result;
        }
        final int actualCount = Math.min(count, total);
        final int base = total / actualCount;
        final int rem = total % actualCount;
        int offset = 0;
        for (int i = 0; i < actualCount; i++) {
            final int partSize = base + (i < rem ? 1 : 0);
            result.add(new Partition<>(this, offset, partSize));
            offset += partSize;
        }
        return result;
    }

    @Override
    public boolean isEmpty() {
        return size_ == 0;
    }

    @Override
    public boolean contains(final Object o) {
        return indexOf(o) >= 0;
    }

    @Override
    public Iterator<T> iterator() {
        return listIterator(0);
    }

    @Override
    public boolean remove(final Object o) {
        final int idx = indexOf(o);
        if (idx < 0) {
            return false;
        }
        remove(idx);
        return true;
    }

    @Override
    public boolean containsAll(final Collection<?> c) {
        for (final Object o : c) {
            if (!contains(o)) {
                return false;
            }
        }
        return true;
    }

    @Override
    public boolean addAll(final Collection<? extends T> c) {
        return addAll(size_, c);
    }

    @Override
    public boolean addAll(final int index, final Collection<? extends T> c) {
        if (index < 0 || index > size_) {
            throw new IndexOutOfBoundsException("Index: " + index + ", size: " + size_);
        }
        final Object[] incoming = c.toArray();
        final int incomingLen = incoming.length;
        if (incomingLen == 0) {
            return false;
        }
        ensureCapacity(size_ + incomingLen);
        final int moved = size_ - index;
        if (moved > 0) {
            System.arraycopy(data_, index, data_, index + incomingLen, moved);
        }
        System.arraycopy(incoming, 0, data_, index, incomingLen);
        size_ += incomingLen;
        return true;
    }

    @Override
    public boolean removeAll(final Collection<?> c) {
        return batchRemove(c, false);
    }

    @Override
    public boolean retainAll(final Collection<?> c) {
        return batchRemove(c, true);
    }

    @Override
    @SuppressWarnings("unchecked")
    public T set(final int index, final T element) {
        checkBounds(index);
        final T old = (T) data_[index];
        data_[index] = element;
        return old;
    }

    @Override
    @SuppressWarnings("unchecked")
    public T remove(final int index) {
        checkBounds(index);
        final T old = (T) data_[index];
        final int moved = size_ - index - 1;
        if (moved > 0) {
            System.arraycopy(data_, index + 1, data_, index, moved);
        }
        data_[--size_] = null;
        return old;
    }

    @Override
    public int indexOf(final Object o) {
        for (int i = 0; i < size_; i++) {
            if (Objects.equals(o, data_[i])) {
                return i;
            }
        }
        return -1;
    }

    @Override
    public int lastIndexOf(final Object o) {
        for (int i = size_ - 1; i >= 0; i--) {
            if (Objects.equals(o, data_[i])) {
                return i;
            }
        }
        return -1;
    }

    @Override
    public ListIterator<T> listIterator() {
        return listIterator(0);
    }

    @Override
    public ListIterator<T> listIterator(final int index) {
        if (index < 0 || index > size_) {
            throw new IndexOutOfBoundsException("Index: " + index + ", size: " + size_);
        }
        return new SimpleListIterator(index);
    }

    @Override
    public List<T> subList(final int fromIndex, final int toIndex) {
        if (fromIndex < 0 || toIndex > size_ || fromIndex > toIndex) {
            throw new IndexOutOfBoundsException("fromIndex=" + fromIndex + ", toIndex=" + toIndex
                    + ", size=" + size_);
        }
        return new Partition<>(this, fromIndex, toIndex - fromIndex);
    }

    @Override
    public boolean equals(final Object o) {
        if (o == this) {
            return true;
        }
        if (!(o instanceof List<?> other)) {
            return false;
        }
        if (other instanceof RandomAccess) {
            if (size_ != other.size()) {
                return false;
            }
            for (int i = 0; i < size_; i++) {
                if (!Objects.equals(data_[i], other.get(i))) {
                    return false;
                }
            }
            return true;
        }
        final Iterator<?> it = other.iterator();
        for (int i = 0; i < size_; i++) {
            if (!it.hasNext() || !Objects.equals(data_[i], it.next())) {
                return false;
            }
        }
        return !it.hasNext();
    }

    @Override
    public int hashCode() {
        int hashCode = 1;
        for (int i = 0; i < size_; i++) {
            final Object e = data_[i];
            hashCode = 31 * hashCode + (e == null ? 0 : e.hashCode());
        }
        return hashCode;
    }

    private boolean batchRemove(final Collection<?> c, final boolean retain) {
        int write = 0;
        boolean modified = false;
        for (int read = 0; read < size_; read++) {
            final Object elem = data_[read];
            if (c.contains(elem) == retain) {
                data_[write++] = elem;
            }
            else {
                modified = true;
            }
        }
        if (modified) {
            Arrays.fill(data_, write, size_, null);
            size_ = write;
        }
        return modified;
    }

    private void ensureCapacity(final int needed) {
        if (needed <= data_.length) {
            return;
        }
        final int grown = Math.max(needed, (data_.length << 1) + 2);
        data_ = Arrays.copyOf(data_, grown);
    }

    private void checkBounds(final int index) {
        if (index < 0 || index >= size_) {
            throw new IndexOutOfBoundsException("Index: " + index + ", size: " + size_);
        }
    }

    private final class SimpleListIterator implements ListIterator<T> {
        private int cursor_;
        private int lastRet_ = -1;

        SimpleListIterator(final int index) {
            cursor_ = index;
        }

        @Override
        public boolean hasNext() {
            return cursor_ < size_;
        }

        @Override
        public T next() {
            if (cursor_ >= size_) {
                throw new NoSuchElementException();
            }
            lastRet_ = cursor_++;
            return get(lastRet_);
        }

        @Override
        public boolean hasPrevious() {
            return cursor_ > 0;
        }

        @Override
        public T previous() {
            if (cursor_ <= 0) {
                throw new NoSuchElementException();
            }
            lastRet_ = --cursor_;
            return get(lastRet_);
        }

        @Override
        public int nextIndex() {
            return cursor_;
        }

        @Override
        public int previousIndex() {
            return cursor_ - 1;
        }

        @Override
        public void remove() {
            if (lastRet_ < 0) {
                throw new IllegalStateException();
            }
            SimpleArrayList.this.remove(lastRet_);
            cursor_ = lastRet_;
            lastRet_ = -1;
        }

        @Override
        public void set(final T e) {
            if (lastRet_ < 0) {
                throw new IllegalStateException();
            }
            SimpleArrayList.this.set(lastRet_, e);
        }

        @Override
        public void add(final T e) {
            SimpleArrayList.this.add(cursor_++, e);
            lastRet_ = -1;
        }
    }

    /**
     * Read-only slice view backed directly by the parent {@link SimpleArrayList}.
     */
    static class Partition<K> extends AbstractList<K> implements RandomAccess {
        private final SimpleArrayList<K> parent_;
        private final int offset_;
        private final int length_;

        Partition(final SimpleArrayList<K> parent, final int offset, final int length) {
            parent_ = parent;
            offset_ = offset;
            length_ = length;
        }

        @Override
        public K get(final int index) {
            if (index < 0 || index >= length_) {
                throw new IndexOutOfBoundsException("Index: " + index + ", size: " + length_);
            }
            return parent_.get(offset_ + index);
        }

        @Override
        public int size() {
            return length_;
        }

        @Override
        public Object[] toArray() {
            return Arrays.copyOfRange(parent_.data_, offset_, offset_ + length_);
        }
    }
}
