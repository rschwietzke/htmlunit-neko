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

import java.util.ArrayList;
import java.util.Objects;

import org.htmlunit.cyberneko.xerces.xni.QName;
import org.htmlunit.cyberneko.xerces.xni.XMLAttributes;

/**
 * Reusable {@link XMLAttributes} implementation that pools {@link Attribute} instances across
 * elements to eliminate per-tag allocations in steady-state scanning.
 */
public class XMLAttributesImpl implements XMLAttributes {

    private static final int MAX_POOLED_ATTRIBUTES = 64;

    private final ArrayList<Attribute> attributes_;
    private int length_;

    /**
     * Creates an empty attribute list.
     */
    public XMLAttributesImpl() {
        attributes_ = new ArrayList<>();
    }

    /**
     * Deep-copies the active attributes from {@code other}.
     *
     * @param other source attribute list
     */
    public XMLAttributesImpl(final XMLAttributesImpl other) {
        final int count = other.length_;
        attributes_ = new ArrayList<>(count);
        for (int i = 0; i < count; i++) {
            attributes_.add(other.attributes_.get(i).clone());
        }
        length_ = count;
    }

    /**
     * Copies all active attributes from {@code other} into this instance in place, reusing pooled
     * {@link Attribute} and {@link QName} slots without heap allocations in steady state.
     *
     * @param other source attributes (may be {@code null})
     */
    public void copyFrom(final XMLAttributes other) {
        removeAllAttributes();
        if (other == null) {
            return;
        }
        if (other instanceof XMLAttributesImpl impl) {
            final int count = impl.length_;
            attributes_.ensureCapacity(count);
            for (int i = 0; i < count; i++) {
                final Attribute src = impl.attributes_.get(i);
                final boolean isExt = src instanceof AttributeExt;
                final Attribute dst = acquireSlot(i, isExt);
                dst.name_.setValues(src.name_);
                dst.type_ = src.type_;
                dst.value_ = src.value_;
                dst.specified_ = src.specified_;
                if (isExt) {
                    ((AttributeExt) dst).nonNormalizedValue_ = ((AttributeExt) src).nonNormalizedValue_;
                }
            }
            length_ = count;
        }
        else {
            final int count = other.getLength();
            attributes_.ensureCapacity(count);
            for (int i = 0; i < count; i++) {
                final Attribute dst = acquireSlot(i, true);
                other.getName(i, dst.name_);
                dst.type_ = other.getType(i);
                dst.value_ = other.getValue(i);
                ((AttributeExt) dst).nonNormalizedValue_ = other.getNonNormalizedValue(i);
                dst.specified_ = other.isSpecified(i);
            }
            length_ = count;
        }
    }

    @Override
    public int addAttribute(final QName attrName, final String attrType, final String attrValue) {
        final int index = length_++;
        final Attribute attr = acquireSlot(index, false);
        attr.name_.setValues(attrName);
        attr.type_ = attrType;
        attr.value_ = attrValue;
        attr.specified_ = false;
        return index;
    }

    /**
     * Adds an attribute with an explicit {@code specified} flag.
     *
     * @param attrName attribute name
     * @param attrType attribute type
     * @param attrValue attribute value
     * @param specified whether explicitly present in markup
     */
    public void addAttribute(final QName attrName, final String attrType,
            final String attrValue, final boolean specified) {
        final int index = length_++;
        final Attribute attr = acquireSlot(index, false);
        attr.name_.setValues(attrName);
        attr.type_ = attrType;
        attr.value_ = attrValue;
        attr.specified_ = specified;
    }

    /**
     * Adds an attribute preserving both normalized and raw non-normalized values.
     *
     * @param attrName attribute name
     * @param attrType attribute type
     * @param attrValue normalized value
     * @param nonNormalizedValue original raw value
     * @param specified whether explicitly present in markup
     */
    public void addAttribute(final QName attrName, final String attrType, final String attrValue,
            final String nonNormalizedValue, final boolean specified) {
        final int index = length_++;
        final AttributeExt attr = (AttributeExt) acquireSlot(index, true);
        attr.name_.setValues(attrName);
        attr.type_ = attrType;
        attr.value_ = attrValue;
        attr.nonNormalizedValue_ = nonNormalizedValue;
        attr.specified_ = specified;
    }

    @Override
    public void removeAllAttributes() {
        final int prev = length_;
        length_ = 0;
        for (int i = 0; i < prev; i++) {
            clearSlot(attributes_.get(i));
        }
        if (attributes_.size() > MAX_POOLED_ATTRIBUTES) {
            attributes_.subList(MAX_POOLED_ATTRIBUTES, attributes_.size()).clear();
            attributes_.trimToSize();
        }
    }

    @Override
    public void removeAttributeAt(final int attrIndex) {
        if (attrIndex < 0 || attrIndex >= length_) {
            return;
        }
        final int last = --length_;
        if (attrIndex < last) {
            // Rotate removed slot to the end so it stays in the reusable pool without reallocation.
            final Attribute removed = attributes_.remove(attrIndex);
            clearSlot(removed);
            attributes_.add(removed);
        }
        else {
            clearSlot(attributes_.get(attrIndex));
        }
    }

    private static void clearSlot(final Attribute attr) {
        attr.name_.setValues(null, null, null, null);
        attr.type_ = null;
        attr.value_ = null;
        attr.specified_ = false;
        if (attr instanceof AttributeExt ext) {
            ext.nonNormalizedValue_ = null;
        }
    }

    @Override
    public void setName(final int attrIndex, final QName attrName) {
        if (attrIndex >= 0 && attrIndex < length_) {
            attributes_.get(attrIndex).name_.setValues(attrName);
        }
    }

    @Override
    public void getName(final int attrIndex, final QName attrName) {
        if (attrIndex >= 0 && attrIndex < length_) {
            attrName.setValues(attributes_.get(attrIndex).name_);
        }
    }

    @Override
    public void setValue(final int attrIndex, final String attrValue) {
        if (attrIndex >= 0 && attrIndex < length_) {
            attributes_.get(attrIndex).value_ = attrValue;
        }
    }

    @Override
    public void setSpecified(final int attrIndex, final boolean specified) {
        if (attrIndex >= 0 && attrIndex < length_) {
            attributes_.get(attrIndex).specified_ = specified;
        }
    }

    @Override
    public boolean isSpecified(final int attrIndex) {
        return attrIndex >= 0 && attrIndex < length_ && attributes_.get(attrIndex).specified_;
    }

    @Override
    public int getLength() {
        return length_;
    }

    private static String normalizeType(final String type) {
        return type != null && type.startsWith("(") ? "NMTOKEN" : type;
    }

    @Override
    public String getType(final int attrIndex) {
        return (attrIndex >= 0 && attrIndex < length_) ? normalizeType(attributes_.get(attrIndex).type_) : null;
    }

    @Override
    public String getType(final String qName) {
        final int idx = getIndex(qName);
        return idx >= 0 ? normalizeType(attributes_.get(idx).type_) : null;
    }

    @Override
    public String getValue(final int attrIndex) {
        return (attrIndex >= 0 && attrIndex < length_) ? attributes_.get(attrIndex).value_ : null;
    }

    @Override
    public String getValue(final String qName) {
        final int idx = getIndex(qName);
        return idx >= 0 ? attributes_.get(idx).value_ : null;
    }

    /**
     * Returns the rawname of the attribute at {@code attrIndex}, or {@code null} if out of range.
     *
     * @param attrIndex 0-based index
     * @return rawname or {@code null}
     */
    public String getNameRawName(final int attrIndex) {
        return (attrIndex >= 0 && attrIndex < length_) ? attributes_.get(attrIndex).name_.getRawname() : null;
    }

    @Override
    public QName getName(final int attrIndex) {
        return (attrIndex >= 0 && attrIndex < length_) ? attributes_.get(attrIndex).name_ : null;
    }

    @Override
    public int getIndex(final String qName) {
        if (qName == null) {
            return -1;
        }
        final int len = length_;
        for (int i = 0; i < len; i++) {
            final String raw = attributes_.get(i).name_.getRawname();
            if (qName.equals(raw)) {
                return i;
            }
        }
        return -1;
    }

    @Override
    public int getIndex(final String uri, final String localPart) {
        if (localPart == null) {
            return -1;
        }
        final int len = length_;
        for (int i = 0; i < len; i++) {
            final QName name = attributes_.get(i).name_;
            if (localPart.equals(name.getLocalpart()) && Objects.equals(uri, name.getUri())) {
                return i;
            }
        }
        return -1;
    }

    @Override
    public String getLocalName(final int attrIndex) {
        return (attrIndex >= 0 && attrIndex < length_) ? attributes_.get(attrIndex).name_.getLocalpart() : null;
    }

    @Override
    public String getQName(final int attrIndex) {
        if (attrIndex < 0 || attrIndex >= length_) {
            return null;
        }
        final String raw = attributes_.get(attrIndex).name_.getRawname();
        return raw != null ? raw : "";
    }

    @Override
    public String getType(final String uri, final String localName) {
        final int idx = getIndex(uri, localName);
        return idx >= 0 ? normalizeType(attributes_.get(idx).type_) : null;
    }

    @Override
    public String getURI(final int attrIndex) {
        return (attrIndex >= 0 && attrIndex < length_) ? attributes_.get(attrIndex).name_.getUri() : null;
    }

    @Override
    public String getValue(final String uri, final String localName) {
        final int idx = getIndex(uri, localName);
        return idx >= 0 ? attributes_.get(idx).value_ : null;
    }

    @Override
    public String getNonNormalizedValue(final int attrIndex) {
        return (attrIndex >= 0 && attrIndex < length_) ? attributes_.get(attrIndex).getNonNormalizedValue() : null;
    }

    @Override
    public boolean isDeclared(final int index) {
        if (index < 0 || index >= length_) {
            throw new ArrayIndexOutOfBoundsException(index);
        }
        return false;
    }

    @Override
    public boolean isDeclared(final String qName) {
        final int idx = getIndex(qName);
        if (idx < 0) {
            throw new IllegalArgumentException(qName);
        }
        return false;
    }

    @Override
    public boolean isDeclared(final String uri, final String localName) {
        final int idx = getIndex(uri, localName);
        if (idx < 0) {
            throw new IllegalArgumentException(localName);
        }
        return false;
    }

    @Override
    public boolean isSpecified(final String qName) {
        final int idx = getIndex(qName);
        if (idx < 0) {
            throw new IllegalArgumentException(qName);
        }
        return attributes_.get(idx).specified_;
    }

    @Override
    public boolean isSpecified(final String uri, final String localName) {
        final int idx = getIndex(uri, localName);
        if (idx < 0) {
            throw new IllegalArgumentException(localName);
        }
        return attributes_.get(idx).specified_;
    }

    /**
     * Returns the backing list of pooled {@link Attribute} entries. Only indices
     * {@code [0, getLength())} represent active attributes.
     *
     * @return backing attribute list
     */
    public ArrayList<Attribute> getAttributes() {
        return attributes_;
    }

    private Attribute acquireSlot(final int index, final boolean needExt) {
        if (index < attributes_.size()) {
            final Attribute existing = attributes_.get(index);
            if (!needExt) {
                if (existing instanceof AttributeExt ext) {
                    ext.nonNormalizedValue_ = null;
                }
                return existing;
            }
            if (existing instanceof AttributeExt) {
                return existing;
            }
            final AttributeExt replacement = new AttributeExt();
            attributes_.set(index, replacement);
            return replacement;
        }
        final Attribute created = needExt ? new AttributeExt() : new Attribute();
        attributes_.add(created);
        return created;
    }

    /**
     * Pooled attribute entry holding name, type, value, and specified flag.
     */
    public static class Attribute {
        final QName name_ = new QName();
        String type_;
        String value_;
        boolean specified_;

        /**
         * Creates an empty attribute slot.
         */
        public Attribute() {
            // empty slot
        }

        /**
         * Returns the attribute qualified name.
         *
         * @return the attribute qualified name
         */
        public QName getQName() {
            return name_;
        }

        /**
         * Returns the attribute value.
         *
         * @return the attribute value
         */
        public String getValue() {
            return value_;
        }

        String getNonNormalizedValue() {
            return value_;
        }

        @Override
        public Attribute clone() {
            final Attribute copy = new Attribute();
            copy.name_.setValues(name_);
            copy.type_ = type_;
            copy.value_ = value_;
            copy.specified_ = specified_;
            return copy;
        }
    }

    /**
     * Extended attribute slot allocated only when preserving a distinct non-normalized value.
     */
    static class AttributeExt extends Attribute {
        String nonNormalizedValue_;

        AttributeExt() {
            super();
        }

        @Override
        String getNonNormalizedValue() {
            return nonNormalizedValue_ != null ? nonNormalizedValue_ : value_;
        }

        @Override
        public Attribute clone() {
            final AttributeExt copy = new AttributeExt();
            copy.name_.setValues(name_);
            copy.type_ = type_;
            copy.value_ = value_;
            copy.nonNormalizedValue_ = nonNormalizedValue_;
            copy.specified_ = specified_;
            return copy;
        }
    }

    /**
     * Immutable singleton empty {@link XMLAttributes} instance.
     */
    public static final class EmptyXMLAttributesImpl extends XMLAttributesImpl {

        /** Shared singleton empty attribute list. */
        public static final EmptyXMLAttributesImpl INSTANCE = new EmptyXMLAttributesImpl();

        private EmptyXMLAttributesImpl() {
            super();
        }

        @Override
        public int addAttribute(final QName attrName, final String attrType, final String attrValue) {
            throw new UnsupportedOperationException("EmptyXMLAttributesImpl is immutable");
        }

        @Override
        public void addAttribute(final QName attrName, final String attrType,
                final String attrValue, final boolean specified) {
            throw new UnsupportedOperationException("EmptyXMLAttributesImpl is immutable");
        }

        @Override
        public void addAttribute(final QName attrName, final String attrType, final String attrValue,
                final String nonNormalizedValue, final boolean specified) {
            throw new UnsupportedOperationException("EmptyXMLAttributesImpl is immutable");
        }

        @Override
        public void removeAllAttributes() {
            throw new UnsupportedOperationException("EmptyXMLAttributesImpl is immutable");
        }

        @Override
        public void removeAttributeAt(final int attrIndex) {
            throw new UnsupportedOperationException("EmptyXMLAttributesImpl is immutable");
        }

        @Override
        public void setName(final int attrIndex, final QName attrName) {
            throw new UnsupportedOperationException("EmptyXMLAttributesImpl is immutable");
        }

        @Override
        public void setValue(final int attrIndex, final String attrValue) {
            throw new UnsupportedOperationException("EmptyXMLAttributesImpl is immutable");
        }

        @Override
        public void setSpecified(final int attrIndex, final boolean specified) {
            throw new UnsupportedOperationException("EmptyXMLAttributesImpl is immutable");
        }

        @Override
        public ArrayList<Attribute> getAttributes() {
            return new ArrayList<>(0);
        }
    }
}
