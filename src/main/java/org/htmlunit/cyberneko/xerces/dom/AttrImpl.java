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
package org.htmlunit.cyberneko.xerces.dom;

import java.util.Objects;

import org.htmlunit.cyberneko.xerces.util.DOMMessageFormatter;
import org.w3c.dom.Attr;
import org.w3c.dom.DOMException;
import org.w3c.dom.Element;
import org.w3c.dom.Node;
import org.w3c.dom.NodeList;
import org.w3c.dom.TypeInfo;

/**
 * DOM {@link Attr} implementation storing plain string attribute values directly (no child
 * {@link TextImpl} allocation unless explicitly accessed via child DOM APIs).
 */
public class AttrImpl extends NodeImpl implements Attr, TypeInfo {

    /** DTD type namespace URI. */
    protected static final String DTD_URI = "http://www.w3.org/TR/REC-xml";

    /** Attribute qualified name. */
    protected String name;

    /** Attribute type (optional). */
    protected String type;

    /** Either a {@link String} (when {@link #hasStringValue()}) or the first {@link ChildNode}. */
    private Object value_;

    protected AttrImpl(final CoreDocumentImpl ownerDocument, final String name) {
        super(ownerDocument);
        this.name = name;
        isSpecified(true);
        hasStringValue(true);
    }

    void rename(final String name) {
        this.name = name;
        changed();
    }

    protected void makeChildNode() {
        if (hasStringValue()) {
            if (value_ != null) {
                final TextImpl text = (TextImpl) ownerDocument().createTextNode((String) value_);
                value_ = text;
                text.ownerNode_ = this;
                text.isOwned(true);
                text.isFirstChild(true);
                text.previousSibling_ = text;
            }
            hasStringValue(false);
        }
    }

    @Override
    protected void setOwnerDocument(final CoreDocumentImpl doc) {
        super.setOwnerDocument(doc);
        if (!hasStringValue()) {
            for (ChildNode child = (ChildNode) value_; child != null; child = child.nextSibling_) {
                child.setOwnerDocument(doc);
            }
        }
    }

    @Override
    public boolean isId() {
        return isIdAttribute();
    }

    @Override
    public Node cloneNode(final boolean deep) {
        final AttrImpl clone = (AttrImpl) super.cloneNode(deep);
        if (!hasStringValue()) {
            clone.value_ = null;
            clone.hasStringValue(false);
            for (ChildNode child = (ChildNode) value_; child != null; child = child.nextSibling_) {
                clone.appendChild(child.cloneNode(true));
            }
        }
        else {
            clone.hasStringValue(true);
        }
        clone.isSpecified(true);
        return clone;
    }

    @Override
    public short getNodeType() {
        return ATTRIBUTE_NODE;
    }

    @Override
    public String getNodeName() {
        return name;
    }

    @Override
    public void setNodeValue(final String value) throws DOMException {
        setValue(value);
    }

    @Override
    public String getTypeName() {
        return type;
    }

    @Override
    public String getTypeNamespace() {
        return type != null ? DTD_URI : null;
    }

    @Override
    public TypeInfo getSchemaTypeInfo() {
        return this;
    }

    @Override
    public String getNodeValue() {
        return getValue();
    }

    @Override
    public String getName() {
        return name;
    }

    @Override
    public void setValue(final String newValue) {
        final CoreDocumentImpl doc = ownerDocument();
        final Element owner = getOwnerElement();
        final String oldValue = isIdAttribute() ? getValue() : null;
        if (isIdAttribute() && oldValue != null && !oldValue.isEmpty() && doc != null && owner != null) {
            doc.removeIdentifier(oldValue, owner);
        }
        // Keep the common single-string representation to avoid allocating a TextImpl node.
        if (!hasStringValue() && value_ != null) {
            for (ChildNode child = (ChildNode) value_; child != null; child = child.nextSibling_) {
                child.isOwned(false);
                child.ownerNode_ = doc;
            }
        }
        value_ = newValue;
        hasStringValue(true);
        isSpecified(true);
        if (isIdAttribute() && newValue != null && !newValue.isEmpty() && doc != null && owner != null) {
            doc.putIdentifier(newValue, owner);
        }
        changed();
    }

    @Override
    public String getValue() {
        if (hasStringValue()) {
            return value_ != null ? (String) value_ : "";
        }
        if (value_ == null) {
            return "";
        }
        final ChildNode first = (ChildNode) value_;
        if (first.nextSibling_ == null) {
            final String v = first.getNodeValue();
            return v != null ? v : "";
        }
        final StringBuilder sb = new StringBuilder();
        for (ChildNode child = first; child != null; child = child.nextSibling_) {
            final String v = child.getNodeValue();
            if (v != null) {
                sb.append(v);
            }
        }
        return sb.toString();
    }

    @Override
    public boolean getSpecified() {
        return isSpecified();
    }

    @Override
    public Element getOwnerElement() {
        return (Element) (isOwned() ? ownerNode_ : null);
    }

    public void setSpecified(final boolean arg) {
        isSpecified(arg);
    }

    public void setType(final String type) {
        this.type = type;
    }

    @Override
    public String toString() {
        return name + "=\"" + getValue() + '"';
    }

    @Override
    public boolean hasChildNodes() {
        if (hasStringValue()) {
            return value_ != null;
        }
        return value_ != null;
    }

    @Override
    public NodeList getChildNodes() {
        makeChildNode();
        return this;
    }

    @Override
    public Node getFirstChild() {
        makeChildNode();
        return (Node) value_;
    }

    @Override
    public Node getLastChild() {
        makeChildNode();
        return lastChild();
    }

    final ChildNode lastChild() {
        return value_ != null ? ((ChildNode) value_).previousSibling_ : null;
    }

    @Override
    public Node insertBefore(final Node newChild, final Node refChild) throws DOMException {
        return internalInsertBefore(newChild, refChild, false);
    }

    Node internalInsertBefore(final Node newChild, final Node refChild, final boolean replace) throws DOMException {
        final CoreDocumentImpl doc = ownerDocument();
        final boolean errorChecking = doc != null && doc.errorChecking;
        if (errorChecking) {
            if (newChild.getOwnerDocument() != doc) {
                throw new DOMException(DOMException.WRONG_DOCUMENT_ERR,
                        DOMMessageFormatter.formatMessage("WRONG_DOCUMENT_ERR", null));
            }
            if (newChild == this) {
                throw new DOMException(DOMException.HIERARCHY_REQUEST_ERR,
                        DOMMessageFormatter.formatMessage("HIERARCHY_REQUEST_ERR", null));
            }
            if (refChild != null && refChild.getParentNode() != this) {
                throw new DOMException(DOMException.NOT_FOUND_ERR,
                        DOMMessageFormatter.formatMessage("NOT_FOUND_ERR", null));
            }
        }
        makeChildNode();
        Node effectiveRef = refChild;
        if (effectiveRef == newChild) {
            effectiveRef = newChild.getNextSibling();
            if (effectiveRef == null && newChild.getParentNode() == this && lastChild() == newChild) {
                return newChild;
            }
        }
        if (newChild.getNodeType() == DOCUMENT_FRAGMENT_NODE) {
            while (newChild.hasChildNodes()) {
                insertBefore(newChild.getFirstChild(), effectiveRef);
            }
            return newChild;
        }
        final short type = newChild.getNodeType();
        if (type != TEXT_NODE && type != ENTITY_REFERENCE_NODE) {
            throw new DOMException(DOMException.HIERARCHY_REQUEST_ERR,
                    DOMMessageFormatter.formatMessage("HIERARCHY_REQUEST_ERR", null));
        }
        final String oldValue = isIdAttribute() ? getValue() : null;
        if (isIdAttribute() && oldValue != null && !oldValue.isEmpty() && doc != null) {
            doc.removeIdentifier(oldValue, getOwnerElement());
        }
        final ChildNode child = (ChildNode) newChild;
        final Node oldParent = child.parentNode();
        if (oldParent != null) {
            oldParent.removeChild(child);
        }
        final ChildNode first = (ChildNode) value_;
        final ChildNode ref = (ChildNode) effectiveRef;
        if (ref == null) {
            if (first == null) {
                value_ = child;
                child.isFirstChild(true);
                child.previousSibling_ = child;
                child.nextSibling_ = null;
            }
            else {
                final ChildNode last = first.previousSibling_;
                last.nextSibling_ = child;
                child.previousSibling_ = last;
                child.nextSibling_ = null;
                child.isFirstChild(false);
                first.previousSibling_ = child;
            }
        }
        else if (ref == first) {
            child.isFirstChild(true);
            child.nextSibling_ = first;
            child.previousSibling_ = first.previousSibling_;
            first.previousSibling_ = child;
            first.isFirstChild(false);
            value_ = child;
        }
        else {
            final ChildNode prev = ref.previousSibling_;
            child.nextSibling_ = ref;
            prev.nextSibling_ = child;
            ref.previousSibling_ = child;
            child.previousSibling_ = prev;
            child.isFirstChild(false);
        }
        child.ownerNode_ = this;
        child.isOwned(true);
        if (isIdAttribute() && doc != null) {
            final Element owner = getOwnerElement();
            if (owner != null) {
                doc.putIdentifier(getValue(), owner);
            }
        }
        changed();
        return newChild;
    }

    @Override
    public Node removeChild(final Node oldChild) throws DOMException {
        return internalRemoveChild(oldChild, false);
    }

    Node internalRemoveChild(final Node oldChild, final boolean replace) throws DOMException {
        if (oldChild == null || oldChild.getParentNode() != this) {
            throw new DOMException(DOMException.NOT_FOUND_ERR,
                    DOMMessageFormatter.formatMessage("NOT_FOUND_ERR", null));
        }
        final CoreDocumentImpl doc = ownerDocument();
        final String oldValue = isIdAttribute() ? getValue() : null;
        if (isIdAttribute() && oldValue != null && !oldValue.isEmpty() && doc != null) {
            doc.removeIdentifier(oldValue, getOwnerElement());
        }
        final ChildNode child = (ChildNode) oldChild;
        final ChildNode first = (ChildNode) value_;
        if (child == first) {
            final ChildNode next = child.nextSibling_;
            if (next != null) {
                next.previousSibling_ = child.previousSibling_;
                next.isFirstChild(true);
            }
            value_ = next;
            child.isFirstChild(false);
        }
        else {
            final ChildNode prev = child.previousSibling_;
            final ChildNode next = child.nextSibling_;
            prev.nextSibling_ = next;
            if (next == null) {
                first.previousSibling_ = prev;
            }
            else {
                next.previousSibling_ = prev;
            }
        }
        child.ownerNode_ = doc;
        child.isOwned(false);
        child.nextSibling_ = null;
        child.previousSibling_ = null;
        if (isIdAttribute() && doc != null) {
            final Element owner = getOwnerElement();
            if (owner != null) {
                doc.putIdentifier(getValue(), owner);
            }
        }
        changed();
        return oldChild;
    }

    @Override
    public Node replaceChild(final Node newChild, final Node oldChild) throws DOMException {
        if (newChild == oldChild) {
            return oldChild;
        }
        internalInsertBefore(newChild, oldChild, true);
        return internalRemoveChild(oldChild, true);
    }

    @Override
    public int getLength() {
        makeChildNode();
        int count = 0;
        for (ChildNode child = (ChildNode) value_; child != null; child = child.nextSibling_) {
            count++;
        }
        return count;
    }

    @Override
    public Node item(final int index) {
        if (index < 0) {
            return null;
        }
        makeChildNode();
        ChildNode child = (ChildNode) value_;
        for (int i = 0; i < index && child != null; i++) {
            child = child.nextSibling_;
        }
        return child;
    }

    @Override
    public boolean isEqualNode(final Node arg) {
        return super.isEqualNode(arg) && Objects.equals(getValue(), arg.getNodeValue());
    }

    @Override
    public boolean isDerivedFrom(final String typeNamespaceArg, final String typeNameArg, final int derivationMethod) {
        return false;
    }

    @Override
    void normalizeNode() {
        if (hasStringValue()) {
            isNormalized(true);
            return;
        }
        for (ChildNode kid = (ChildNode) value_; kid != null;) {
            final ChildNode next = kid.nextSibling_;
            if (kid.getNodeType() == TEXT_NODE) {
                if (next != null && next.getNodeType() == TEXT_NODE) {
                    ((TextImpl) kid).appendData(next.getNodeValue());
                    removeChild(next);
                    continue;
                }
                final String val = kid.getNodeValue();
                if (val == null || val.isEmpty()) {
                    removeChild(kid);
                }
            }
            kid = next;
        }
        isNormalized(true);
    }

    void checkNormalizationAfterInsert(final ChildNode insertedChild) {
        // lightweight hook
    }

    void checkNormalizationAfterRemove(final ChildNode previousSibling) {
        // lightweight hook
    }
}
