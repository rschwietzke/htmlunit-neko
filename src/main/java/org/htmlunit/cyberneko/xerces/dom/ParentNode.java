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

import org.htmlunit.cyberneko.xerces.util.DOMMessageFormatter;
import org.w3c.dom.DOMException;
import org.w3c.dom.Document;
import org.w3c.dom.Node;
import org.w3c.dom.NodeList;

/**
 * Base class for DOM nodes that own children stored in an intrusive circular doubly-linked list
 * ({@code firstChild.previousSibling_ == lastChild}) for O(1) append and minimal memory footprint.
 */
public abstract class ParentNode extends ChildNode {

    /** Owning document (never overloaded with parent pointer). */
    protected CoreDocumentImpl ownerDocument;

    /** First child node, or {@code null} when childless. */
    protected ChildNode firstChild;

    /** Optional cursor cache for {@code getChildNodes().item(i)}. */
    protected NodeListCache fNodeListCache;

    protected ParentNode(final CoreDocumentImpl ownerDocument) {
        super(ownerDocument);
        this.ownerDocument = ownerDocument;
    }

    @Override
    public Node cloneNode(final boolean deep) {
        if (needsSyncChildren()) {
            synchronizeChildren();
        }
        final ParentNode clone = (ParentNode) super.cloneNode(deep);
        clone.ownerDocument = ownerDocument;
        clone.firstChild = null;
        clone.fNodeListCache = null;
        if (deep) {
            for (ChildNode child = firstChild; child != null; child = child.nextSibling_) {
                clone.appendChild(child.cloneNode(true));
            }
        }
        return clone;
    }

    @Override
    public Document getOwnerDocument() {
        return ownerDocument;
    }

    @Override
    CoreDocumentImpl ownerDocument() {
        return ownerDocument;
    }

    @Override
    protected void setOwnerDocument(final CoreDocumentImpl doc) {
        if (needsSyncChildren()) {
            synchronizeChildren();
        }
        super.setOwnerDocument(doc);
        ownerDocument = doc;
        for (ChildNode child = firstChild; child != null; child = child.nextSibling_) {
            child.setOwnerDocument(doc);
        }
    }

    @Override
    public boolean hasChildNodes() {
        if (needsSyncChildren()) {
            synchronizeChildren();
        }
        return firstChild != null;
    }

    @Override
    public NodeList getChildNodes() {
        if (needsSyncChildren()) {
            synchronizeChildren();
        }
        return this;
    }

    @Override
    public Node getFirstChild() {
        if (needsSyncChildren()) {
            synchronizeChildren();
        }
        return firstChild;
    }

    @Override
    public Node getLastChild() {
        if (needsSyncChildren()) {
            synchronizeChildren();
        }
        return lastChild();
    }

    final ChildNode lastChild() {
        return firstChild != null ? firstChild.previousSibling_ : null;
    }

    @Override
    public Node insertBefore(final Node newChild, final Node refChild) throws DOMException {
        return internalInsertBefore(newChild, refChild, false);
    }

    Node internalInsertBefore(final Node newChild, final Node refChild, final boolean replace) throws DOMException {
        final boolean errorChecking = ownerDocument != null && ownerDocument.errorChecking;
        if (errorChecking) {
            if (newChild.getOwnerDocument() != ownerDocument && newChild != ownerDocument) {
                throw new DOMException(DOMException.WRONG_DOCUMENT_ERR,
                        DOMMessageFormatter.formatMessage("WRONG_DOCUMENT_ERR", null));
            }
            if (newChild.getNodeType() != DOCUMENT_FRAGMENT_NODE) {
                for (Node anc = this; anc != null; anc = anc.getParentNode()) {
                    if (anc == newChild) {
                        throw new DOMException(DOMException.HIERARCHY_REQUEST_ERR,
                                DOMMessageFormatter.formatMessage("HIERARCHY_REQUEST_ERR", null));
                    }
                }
            }
            if (refChild != null && refChild.getParentNode() != this) {
                throw new DOMException(DOMException.NOT_FOUND_ERR,
                        DOMMessageFormatter.formatMessage("NOT_FOUND_ERR", null));
            }
        }
        if (needsSyncChildren()) {
            synchronizeChildren();
        }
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
        if (errorChecking && ownerDocument != null && !ownerDocument.isKidOK(this, newChild)) {
            throw new DOMException(DOMException.HIERARCHY_REQUEST_ERR,
                    DOMMessageFormatter.formatMessage("HIERARCHY_REQUEST_ERR", null));
        }

        final ChildNode child = (ChildNode) newChild;
        final Node oldParent = child.parentNode();
        if (oldParent != null) {
            oldParent.removeChild(child);
        }
        final ChildNode ref = (ChildNode) effectiveRef;
        if (ref == null) {
            // Fast O(1) append path used during DOM parsing.
            if (firstChild == null) {
                firstChild = child;
                child.isFirstChild(true);
                child.previousSibling_ = child;
                child.nextSibling_ = null;
            }
            else {
                final ChildNode last = firstChild.previousSibling_;
                last.nextSibling_ = child;
                child.previousSibling_ = last;
                child.nextSibling_ = null;
                child.isFirstChild(false);
                firstChild.previousSibling_ = child;
            }
        }
        else if (ref == firstChild) {
            child.isFirstChild(true);
            child.nextSibling_ = firstChild;
            child.previousSibling_ = firstChild.previousSibling_;
            firstChild.previousSibling_ = child;
            firstChild.isFirstChild(false);
            firstChild = child;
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
        if (ownerDocument != null && ownerDocument.hasIdentifiers()) {
            ownerDocument.registerSubtreeIdentifiers(child);
        }
        changed();
        if (fNodeListCache != null) {
            fNodeListCache.fLength = -1;
            fNodeListCache.fChildIndex = -1;
            fNodeListCache.fChild = null;
        }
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
        if (needsSyncChildren()) {
            synchronizeChildren();
        }
        final ChildNode child = (ChildNode) oldChild;
        if (child == firstChild) {
            final ChildNode next = child.nextSibling_;
            if (next != null) {
                next.previousSibling_ = child.previousSibling_;
                next.isFirstChild(true);
            }
            firstChild = next;
            child.isFirstChild(false);
        }
        else {
            final ChildNode prev = child.previousSibling_;
            final ChildNode next = child.nextSibling_;
            prev.nextSibling_ = next;
            if (next == null) {
                firstChild.previousSibling_ = prev;
            }
            else {
                next.previousSibling_ = prev;
            }
        }
        child.ownerNode_ = ownerDocument;
        child.isOwned(false);
        child.nextSibling_ = null;
        child.previousSibling_ = null;
        if (ownerDocument != null) {
            ownerDocument.purgeSubtreeIdentifiers(child);
        }
        changed();
        if (fNodeListCache != null) {
            fNodeListCache.fLength = -1;
            fNodeListCache.fChildIndex = -1;
            fNodeListCache.fChild = null;
        }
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
    public String getTextContent() throws DOMException {
        final Node child = getFirstChild();
        if (child == null) {
            return "";
        }
        if (child.getNextSibling() == null && hasTextContent(child)) {
            return child.getTextContent();
        }
        final StringBuilder buf = new StringBuilder();
        getTextContent(buf);
        return buf.toString();
    }

    @Override
    void getTextContent(final StringBuilder buf) throws DOMException {
        for (Node child = getFirstChild(); child != null; child = child.getNextSibling()) {
            if (hasTextContent(child)) {
                ((NodeImpl) child).getTextContent(buf);
            }
        }
    }

    static boolean hasTextContent(final Node child) {
        final short type = child.getNodeType();
        return type != COMMENT_NODE && type != PROCESSING_INSTRUCTION_NODE;
    }

    @Override
    public void setTextContent(final String textContent) throws DOMException {
        Node child;
        while ((child = getFirstChild()) != null) {
            removeChild(child);
        }
        if (textContent != null && !textContent.isEmpty() && ownerDocument != null) {
            appendChild(ownerDocument.createTextNode(textContent));
        }
    }

    int nodeListGetLength() {
        if (needsSyncChildren()) {
            synchronizeChildren();
        }
        if (fNodeListCache == null && ownerDocument != null) {
            fNodeListCache = ownerDocument.getNodeListCache(this);
        }
        if (fNodeListCache != null && fNodeListCache.fLength != -1) {
            return fNodeListCache.fLength;
        }
        int count = 0;
        for (ChildNode child = firstChild; child != null; child = child.nextSibling_) {
            count++;
        }
        if (fNodeListCache != null) {
            fNodeListCache.fLength = count;
        }
        return count;
    }

    @Override
    public int getLength() {
        return nodeListGetLength();
    }

    Node nodeListItem(final int index) {
        if (needsSyncChildren()) {
            synchronizeChildren();
        }
        if (index < 0 || firstChild == null) {
            return null;
        }
        if (fNodeListCache == null && ownerDocument != null) {
            fNodeListCache = ownerDocument.getNodeListCache(this);
        }
        if (fNodeListCache != null && fNodeListCache.fChild != null) {
            final int cachedIdx = fNodeListCache.fChildIndex;
            ChildNode node = fNodeListCache.fChild;
            if (index == cachedIdx) {
                return node;
            }
            if (index == cachedIdx + 1) {
                node = node.nextSibling_;
                fNodeListCache.fChild = node;
                fNodeListCache.fChildIndex = index;
                return node;
            }
            if (index == cachedIdx - 1) {
                node = node.previousSibling();
                fNodeListCache.fChild = node;
                fNodeListCache.fChildIndex = index;
                return node;
            }
        }
        ChildNode node = firstChild;
        for (int i = 0; i < index && node != null; i++) {
            node = node.nextSibling_;
        }
        if (fNodeListCache != null && node != null) {
            fNodeListCache.fChild = node;
            fNodeListCache.fChildIndex = index;
        }
        return node;
    }

    @Override
    public Node item(final int index) {
        return nodeListItem(index);
    }

    protected final NodeList getChildNodesUnoptimized() {
        if (needsSyncChildren()) {
            synchronizeChildren();
        }
        return new NodeList() {
            @Override
            public int getLength() {
                return nodeListGetLength();
            }

            @Override
            public Node item(final int index) {
                return nodeListItem(index);
            }
        };
    }

    @Override
    public boolean isEqualNode(final Node arg) {
        if (!super.isEqualNode(arg)) {
            return false;
        }
        Node c1 = getFirstChild();
        Node c2 = arg.getFirstChild();
        while (c1 != null && c2 != null) {
            if (!c1.isEqualNode(c2)) {
                return false;
            }
            c1 = c1.getNextSibling();
            c2 = c2.getNextSibling();
        }
        return c1 == c2;
    }

    @Override
    void normalizeNode() {
        if (needsSyncChildren()) {
            synchronizeChildren();
        }
        for (ChildNode kid = firstChild; kid != null;) {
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
            else {
                kid.normalize();
            }
            kid = next;
        }
        isNormalized(true);
    }

    protected void synchronizeChildren() {
        needsSyncChildren(false);
    }

    void checkNormalizationAfterInsert(final ChildNode insertedChild) {
        // lightweight hook
    }

    void checkNormalizationAfterRemove(final ChildNode previousSibling) {
        // lightweight hook
    }
}
