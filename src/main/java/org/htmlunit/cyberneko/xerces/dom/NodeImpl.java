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

import java.util.Collections;
import java.util.HashMap;
import java.util.Map;
import java.util.Objects;
import java.util.WeakHashMap;

import org.htmlunit.cyberneko.xerces.util.DOMMessageFormatter;
import org.w3c.dom.DOMException;
import org.w3c.dom.Document;
import org.w3c.dom.Element;
import org.w3c.dom.NamedNodeMap;
import org.w3c.dom.Node;
import org.w3c.dom.NodeList;
import org.w3c.dom.UserDataHandler;
import org.w3c.dom.events.Event;
import org.w3c.dom.events.EventListener;
import org.w3c.dom.events.EventTarget;

/**
 * Abstract base class for all DOM nodes. Packs node boolean properties into a single {@code short}
 * bitfield and delegates rare user-data storage to {@link CoreDocumentImpl} so every DOM node
 * saves an object reference field (8 bytes per node under CompressedOops alignment).
 */
public abstract class NodeImpl implements Node, NodeList, EventTarget, Cloneable {

    /** Document position flag: disconnected. */
    public static final short DOCUMENT_POSITION_DISCONNECTED = 0x01;
    /** Document position flag: preceding. */
    public static final short DOCUMENT_POSITION_PRECEDING = 0x02;
    /** Document position flag: following. */
    public static final short DOCUMENT_POSITION_FOLLOWING = 0x04;
    /** Document position flag: contains. */
    public static final short DOCUMENT_POSITION_CONTAINS = 0x08;
    /** Document position flag: contained by. */
    public static final short DOCUMENT_POSITION_IS_CONTAINED = 0x10;
    /** Document position flag: implementation-specific order. */
    public static final short DOCUMENT_POSITION_IMPLEMENTATION_SPECIFIC = 0x20;

    /** Flag bit: read-only node. */
    protected static final int READONLY = 0x0001;
    /** Flag bit: children require lazy synchronization. */
    protected static final int SYNCCHILDREN = 0x0004;
    /** Flag bit: node has an owning parent or element. */
    protected static final int OWNED = 0x0008;
    /** Flag bit: node is the first child of its parent. */
    protected static final int FIRSTCHILD = 0x0010;
    /** Flag bit: attribute was explicitly specified. */
    protected static final int SPECIFIED = 0x0020;
    /** Flag bit: attribute stores a single String value directly. */
    protected static final int HASSTRING = 0x0080;
    /** Flag bit: node's children are normalized. */
    protected static final int NORMALIZED = 0x0100;
    /** Flag bit: attribute is an ID attribute. */
    protected static final int ID = 0x0200;
    /** Private flag bit: node has entries in document or orphan user-data table. */
    private static final int HASUSERDATA = 0x0400;

    /** Fallback user-data storage for standalone nodes without an owning document (e.g. unattached DocumentType). */
    private static final Map<Node, Map<String, Object>> ORPHAN_USER_DATA =
            Collections.synchronizedMap(new WeakHashMap<>());

    /** Parent node when {@link #isOwned()}, otherwise owning {@link CoreDocumentImpl}. */
    protected NodeImpl ownerNode_;

    /** Packed boolean flags (see constants above). */
    private short flags_;

    /**
     * Creates a node belonging to {@code ownerDocument}.
     *
     * @param ownerDocument owning document (may be {@code null} for document itself)
     */
    protected NodeImpl(final CoreDocumentImpl ownerDocument) {
        ownerNode_ = ownerDocument;
    }

    @Override
    public abstract short getNodeType();

    @Override
    public abstract String getNodeName();

    @Override
    public String getNodeValue() throws DOMException {
        return null;
    }

    @Override
    public void setNodeValue(final String nodeValue) throws DOMException {
        // default no-op for nodes whose value is null per DOM spec
    }

    @Override
    public Node appendChild(final Node newChild) throws DOMException {
        return insertBefore(newChild, null);
    }

    @Override
    public Node cloneNode(final boolean deep) {
        final NodeImpl clone;
        try {
            clone = (NodeImpl) clone();
        }
        catch (final CloneNotSupportedException e) {
            throw new DOMException(DOMException.NOT_SUPPORTED_ERR, e.getMessage());
        }
        clone.ownerNode_ = ownerDocument();
        clone.isOwned(false);
        clone.flags_ &= ~HASUSERDATA;
        return clone;
    }

    @Override
    public Document getOwnerDocument() {
        if (isOwned()) {
            return ownerNode_.ownerDocument();
        }
        return (Document) ownerNode_;
    }

    CoreDocumentImpl ownerDocument() {
        if (isOwned()) {
            return ownerNode_.ownerDocument();
        }
        return (CoreDocumentImpl) ownerNode_;
    }

    protected void setOwnerDocument(final CoreDocumentImpl doc) {
        if ((flags_ & HASUSERDATA) != 0) {
            transferUserDataTo(doc);
        }
        if (!isOwned()) {
            ownerNode_ = doc;
        }
    }

    protected int getNodeNumber() {
        final CoreDocumentImpl doc = ownerDocument();
        return doc != null ? doc.getNodeNumber(this) : 0;
    }

    @Override
    public Node getParentNode() {
        return null;
    }

    NodeImpl parentNode() {
        return null;
    }

    @Override
    public Node getNextSibling() {
        return null;
    }

    @Override
    public Node getPreviousSibling() {
        return null;
    }

    ChildNode previousSibling() {
        return null;
    }

    @Override
    public NamedNodeMap getAttributes() {
        return null;
    }

    @Override
    public boolean hasAttributes() {
        return false;
    }

    @Override
    public boolean hasChildNodes() {
        return false;
    }

    @Override
    public NodeList getChildNodes() {
        return this;
    }

    @Override
    public Node getFirstChild() {
        return null;
    }

    @Override
    public Node getLastChild() {
        return null;
    }

    @Override
    public Node insertBefore(final Node newChild, final Node refChild) throws DOMException {
        throw new DOMException(DOMException.HIERARCHY_REQUEST_ERR,
                DOMMessageFormatter.formatMessage("HIERARCHY_REQUEST_ERR", null));
    }

    @Override
    public Node removeChild(final Node oldChild) throws DOMException {
        throw new DOMException(DOMException.NOT_FOUND_ERR,
                DOMMessageFormatter.formatMessage("NOT_FOUND_ERR", null));
    }

    @Override
    public Node replaceChild(final Node newChild, final Node oldChild) throws DOMException {
        throw new DOMException(DOMException.HIERARCHY_REQUEST_ERR,
                DOMMessageFormatter.formatMessage("HIERARCHY_REQUEST_ERR", null));
    }

    @Override
    public int getLength() {
        return 0;
    }

    @Override
    public Node item(final int index) {
        return null;
    }

    @Override
    public void normalize() {
        normalizeNode();
    }

    void normalizeNode() {
        // leaf nodes are already normalized
    }

    @Override
    public boolean isSupported(final String feature, final String version) {
        final CoreDocumentImpl doc = ownerDocument();
        return doc != null && doc.getImplementation().hasFeature(feature, version);
    }

    @Override
    public String getNamespaceURI() {
        return null;
    }

    @Override
    public String getPrefix() {
        return null;
    }

    @Override
    public void setPrefix(final String prefix) throws DOMException {
        throw new DOMException(DOMException.NAMESPACE_ERR,
                DOMMessageFormatter.formatMessage("NAMESPACE_ERR", null));
    }

    @Override
    public String getLocalName() {
        return null;
    }

    @Override
    public void addEventListener(final String type, final EventListener listener, final boolean useCapture) {
        final CoreDocumentImpl doc = ownerDocument();
        if (doc != null) {
            doc.addEventListener(this, type, listener, useCapture);
        }
    }

    @Override
    public void removeEventListener(final String type, final EventListener listener, final boolean useCapture) {
        final CoreDocumentImpl doc = ownerDocument();
        if (doc != null) {
            doc.removeEventListener(this, type, listener, useCapture);
        }
    }

    @Override
    public boolean dispatchEvent(final Event event) {
        return true;
    }

    @Override
    public String getBaseURI() {
        return null;
    }

    @Override
    public short compareDocumentPosition(final Node other) throws DOMException {
        if (this == other) {
            return 0;
        }
        if (!(other instanceof NodeImpl otherImpl)) {
            return DOCUMENT_POSITION_DISCONNECTED | DOCUMENT_POSITION_IMPLEMENTATION_SPECIFIC
                    | DOCUMENT_POSITION_PRECEDING;
        }
        final CoreDocumentImpl thisDoc = getNodeType() == DOCUMENT_NODE
                ? (CoreDocumentImpl) this : ownerDocument();
        final CoreDocumentImpl otherDoc = other.getNodeType() == DOCUMENT_NODE
                ? (CoreDocumentImpl) other : otherImpl.ownerDocument();
        if (thisDoc != otherDoc) {
            final int d1 = thisDoc != null ? thisDoc.documentNumber() : 0;
            final int d2 = otherDoc != null ? otherDoc.documentNumber() : 0;
            return (short) (DOCUMENT_POSITION_DISCONNECTED | DOCUMENT_POSITION_IMPLEMENTATION_SPECIFIC
                    | (d1 > d2 ? DOCUMENT_POSITION_PRECEDING : DOCUMENT_POSITION_FOLLOWING));
        }

        // Resolve outermost tree roots, stepping from Attr nodes through getOwnerElement().
        Node thisRoot = this;
        int thisDepth = 0;
        for (Node cur = containerOf(this); cur != null; cur = containerOf(cur)) {
            thisDepth++;
            thisRoot = cur;
            if (cur == other && getNodeType() != ATTRIBUTE_NODE) {
                return DOCUMENT_POSITION_CONTAINS | DOCUMENT_POSITION_PRECEDING;
            }
        }
        Node otherRoot = other;
        int otherDepth = 0;
        for (Node cur = containerOf(other); cur != null; cur = containerOf(cur)) {
            otherDepth++;
            otherRoot = cur;
            if (cur == this && other.getNodeType() != ATTRIBUTE_NODE) {
                return DOCUMENT_POSITION_IS_CONTAINED | DOCUMENT_POSITION_FOLLOWING;
            }
        }
        if (thisRoot != otherRoot) {
            return (short) (DOCUMENT_POSITION_DISCONNECTED | DOCUMENT_POSITION_IMPLEMENTATION_SPECIFIC
                    | (getNodeNumber() > otherImpl.getNodeNumber()
                            ? DOCUMENT_POSITION_PRECEDING : DOCUMENT_POSITION_FOLLOWING));
        }

        // Handle attribute relationships on the same or related elements.
        if (getNodeType() == ATTRIBUTE_NODE && other.getNodeType() == ATTRIBUTE_NODE) {
            final Element e1 = ((org.w3c.dom.Attr) this).getOwnerElement();
            final Element e2 = ((org.w3c.dom.Attr) other).getOwnerElement();
            if (e1 == e2 && e1 instanceof ElementImpl elImpl && elImpl.attributes_ != null) {
                return (short) (DOCUMENT_POSITION_IMPLEMENTATION_SPECIFIC
                        | (elImpl.attributes_.precedes(this, other)
                                ? DOCUMENT_POSITION_FOLLOWING : DOCUMENT_POSITION_PRECEDING));
            }
        }
        if (getNodeType() == ATTRIBUTE_NODE) {
            final Element owner = ((org.w3c.dom.Attr) this).getOwnerElement();
            if (owner == other) {
                return DOCUMENT_POSITION_CONTAINS | DOCUMENT_POSITION_PRECEDING;
            }
            if (owner != null) {
                final short rel = ((NodeImpl) owner).compareDocumentPosition(other);
                if ((rel & DOCUMENT_POSITION_IS_CONTAINED) != 0) {
                    return DOCUMENT_POSITION_FOLLOWING;
                }
                return rel;
            }
        }
        if (other.getNodeType() == ATTRIBUTE_NODE) {
            final Element owner = ((org.w3c.dom.Attr) other).getOwnerElement();
            if (owner == this) {
                return DOCUMENT_POSITION_IS_CONTAINED | DOCUMENT_POSITION_FOLLOWING;
            }
            if (owner != null) {
                final short rel = compareDocumentPosition(owner);
                if ((rel & DOCUMENT_POSITION_CONTAINS) != 0) {
                    return DOCUMENT_POSITION_PRECEDING;
                }
                return rel;
            }
        }

        Node n1 = this;
        Node n2 = other;
        while (thisDepth > otherDepth) {
            n1 = n1.getParentNode();
            thisDepth--;
        }
        while (otherDepth > thisDepth) {
            n2 = n2.getParentNode();
            otherDepth--;
        }
        while (n1.getParentNode() != n2.getParentNode()) {
            n1 = n1.getParentNode();
            n2 = n2.getParentNode();
        }
        // Scan siblings from n1 forward: if n2 is found, n1 precedes n2.
        for (Node sib = n1.getNextSibling(); sib != null; sib = sib.getNextSibling()) {
            if (sib == n2) {
                return DOCUMENT_POSITION_FOLLOWING;
            }
        }
        return DOCUMENT_POSITION_PRECEDING;
    }

    private static Node containerOf(final Node node) {
        if (node.getNodeType() == ATTRIBUTE_NODE) {
            return ((org.w3c.dom.Attr) node).getOwnerElement();
        }
        return node.getParentNode();
    }

    @Override
    public String getTextContent() throws DOMException {
        return getNodeValue();
    }

    void getTextContent(final StringBuilder buf) throws DOMException {
        final String content = getNodeValue();
        if (content != null) {
            buf.append(content);
        }
    }

    @Override
    public void setTextContent(final String textContent) throws DOMException {
        setNodeValue(textContent);
    }

    @Override
    public boolean isSameNode(final Node other) {
        return this == other;
    }

    @Override
    public boolean isDefaultNamespace(final String namespaceURI) {
        final short type = getNodeType();
        return switch (type) {
            case ELEMENT_NODE -> {
                final String ns = getNamespaceURI();
                final String prefix = getPrefix();
                if (prefix == null || prefix.isEmpty()) {
                    yield namespaceURI == null ? ns == null : namespaceURI.equals(ns);
                }
                if (hasAttributes()) {
                    final NamedNodeMap attrs = getAttributes();
                    final Node xmlnsAttr = attrs.getNamedItemNS(AttrNSImpl.XMLNS_URI, "xmlns");
                    final Node fallback = xmlnsAttr != null ? xmlnsAttr : attrs.getNamedItem("xmlns");
                    if (fallback != null) {
                        final String val = fallback.getNodeValue();
                        if (val == null || val.isEmpty()) {
                            yield namespaceURI == null;
                        }
                        yield val.equals(namespaceURI);
                    }
                }
                final Node ancestor = getElementAncestor(this);
                yield ancestor != null && ancestor.isDefaultNamespace(namespaceURI);
            }
            case DOCUMENT_NODE -> {
                final Element root = ((Document) this).getDocumentElement();
                yield root != null && root.isDefaultNamespace(namespaceURI);
            }
            case ENTITY_NODE, NOTATION_NODE, DOCUMENT_FRAGMENT_NODE, DOCUMENT_TYPE_NODE -> false;
            case ATTRIBUTE_NODE -> {
                final Element owner = ((AttrImpl) this).getOwnerElement();
                yield owner != null && owner.isDefaultNamespace(namespaceURI);
            }
            default -> {
                final Node ancestor = getElementAncestor(this);
                yield ancestor != null && ancestor.isDefaultNamespace(namespaceURI);
            }
        };
    }

    @Override
    public String lookupPrefix(final String namespaceURI) {
        if (namespaceURI == null || namespaceURI.isEmpty()) {
            return null;
        }
        return switch (getNodeType()) {
            case ELEMENT_NODE -> lookupNamespacePrefix(namespaceURI, (ElementImpl) this);
            case DOCUMENT_NODE -> {
                final Element root = ((Document) this).getDocumentElement();
                yield root != null ? root.lookupPrefix(namespaceURI) : null;
            }
            case ENTITY_NODE, NOTATION_NODE, DOCUMENT_FRAGMENT_NODE, DOCUMENT_TYPE_NODE -> null;
            case ATTRIBUTE_NODE -> {
                final Element owner = ((AttrImpl) this).getOwnerElement();
                yield owner != null ? owner.lookupPrefix(namespaceURI) : null;
            }
            default -> {
                final Node ancestor = getElementAncestor(this);
                yield ancestor != null ? ancestor.lookupPrefix(namespaceURI) : null;
            }
        };
    }

    @Override
    public String lookupNamespaceURI(final String specifiedPrefix) {
        return switch (getNodeType()) {
            case ELEMENT_NODE -> {
                final String ns = getNamespaceURI();
                final String prefix = getPrefix();
                if (ns != null) {
                    if ((specifiedPrefix == null && prefix == null)
                            || (specifiedPrefix != null && specifiedPrefix.equals(prefix))) {
                        yield ns;
                    }
                }
                if (hasAttributes()) {
                    final NamedNodeMap attrs = getAttributes();
                    final int len = attrs.getLength();
                    for (int i = 0; i < len; i++) {
                        final Node attr = attrs.item(i);
                        final String attrPrefix = attr.getPrefix();
                        final String attrValue = attr.getNodeValue();
                        final String attrNs = attr.getNamespaceURI();
                        if (AttrNSImpl.XMLNS_URI.equals(attrNs)) {
                            if (specifiedPrefix == null && "xmlns".equals(attr.getNodeName())) {
                                yield attrValue.isEmpty() ? null : attrValue;
                            }
                            if ("xmlns".equals(attrPrefix) && attr.getLocalName().equals(specifiedPrefix)) {
                                yield attrValue.isEmpty() ? null : attrValue;
                            }
                        }
                    }
                }
                final Node ancestor = getElementAncestor(this);
                yield ancestor != null ? ancestor.lookupNamespaceURI(specifiedPrefix) : null;
            }
            case DOCUMENT_NODE -> {
                final Element root = ((Document) this).getDocumentElement();
                yield root != null ? root.lookupNamespaceURI(specifiedPrefix) : null;
            }
            case ENTITY_NODE, NOTATION_NODE, DOCUMENT_FRAGMENT_NODE, DOCUMENT_TYPE_NODE -> null;
            case ATTRIBUTE_NODE -> {
                final Element owner = ((AttrImpl) this).getOwnerElement();
                yield owner != null ? owner.lookupNamespaceURI(specifiedPrefix) : null;
            }
            default -> {
                final Node ancestor = getElementAncestor(this);
                yield ancestor != null ? ancestor.lookupNamespaceURI(specifiedPrefix) : null;
            }
        };
    }

    Node getElementAncestor(final Node currentNode) {
        Node parent = currentNode.getParentNode();
        while (parent != null) {
            if (parent.getNodeType() == ELEMENT_NODE) {
                return parent;
            }
            parent = parent.getParentNode();
        }
        return null;
    }

    String lookupNamespacePrefix(final String namespaceURI, final ElementImpl originalElement) {
        final String ns = getNamespaceURI();
        final String prefix = getPrefix();
        if (ns != null && ns.equals(namespaceURI) && prefix != null) {
            final String found = originalElement.lookupNamespaceURI(prefix);
            if (found != null && found.equals(namespaceURI)) {
                return prefix;
            }
        }
        if (hasAttributes()) {
            final NamedNodeMap attrs = getAttributes();
            final int len = attrs.getLength();
            for (int i = 0; i < len; i++) {
                final Node attr = attrs.item(i);
                final String attrNs = attr.getNamespaceURI();
                final String attrPrefix = attr.getPrefix();
                if (AttrNSImpl.XMLNS_URI.equals(attrNs) && "xmlns".equals(attrPrefix)
                        && namespaceURI.equals(attr.getNodeValue())) {
                    final String local = attr.getLocalName();
                    final String found = originalElement.lookupNamespaceURI(local);
                    if (found != null && found.equals(namespaceURI)) {
                        return local;
                    }
                }
            }
        }
        final Node ancestor = getElementAncestor(this);
        return ancestor instanceof NodeImpl impl
                ? impl.lookupNamespacePrefix(namespaceURI, originalElement) : null;
    }

    @Override
    public boolean isEqualNode(final Node arg) {
        if (arg == this) {
            return true;
        }
        if (arg == null) {
            return false;
        }
        if (getNodeType() != arg.getNodeType()) {
            return false;
        }
        return Objects.equals(getNodeName(), arg.getNodeName())
                && Objects.equals(getLocalName(), arg.getLocalName())
                && Objects.equals(getNamespaceURI(), arg.getNamespaceURI())
                && Objects.equals(getPrefix(), arg.getPrefix())
                && Objects.equals(getNodeValue(), arg.getNodeValue());
    }

    @Override
    public Object getFeature(final String feature, final String version) {
        return isSupported(feature, version) ? this : null;
    }

    @Override
    public Object setUserData(final String key, final Object data, final UserDataHandler handler) {
        final CoreDocumentImpl doc = ownerDocument();
        if (data == null) {
            if ((flags_ & HASUSERDATA) == 0) {
                return null;
            }
            if (doc != null) {
                return doc.setNodeUserData(this, key, null);
            }
            synchronized (ORPHAN_USER_DATA) {
                final Map<String, Object> map = ORPHAN_USER_DATA.get(this);
                if (map == null) {
                    return null;
                }
                final Object prev = map.remove(key);
                if (map.isEmpty()) {
                    ORPHAN_USER_DATA.remove(this);
                    flags_ &= ~HASUSERDATA;
                }
                return prev;
            }
        }
        flags_ |= HASUSERDATA;
        if (doc != null) {
            return doc.setNodeUserData(this, key, data);
        }
        synchronized (ORPHAN_USER_DATA) {
            return ORPHAN_USER_DATA.computeIfAbsent(this, ignored -> new HashMap<>(4)).put(key, data);
        }
    }

    @Override
    public Object getUserData(final String key) {
        if ((flags_ & HASUSERDATA) == 0) {
            return null;
        }
        final CoreDocumentImpl doc = ownerDocument();
        if (doc != null) {
            return doc.getNodeUserData(this, key);
        }
        synchronized (ORPHAN_USER_DATA) {
            final Map<String, Object> map = ORPHAN_USER_DATA.get(this);
            return map != null ? map.get(key) : null;
        }
    }

    private void transferUserDataTo(final CoreDocumentImpl newDoc) {
        final CoreDocumentImpl oldDoc = ownerDocument();
        if (oldDoc == newDoc) {
            return;
        }
        final Map<String, Object> map;
        if (oldDoc != null) {
            map = oldDoc.removeNodeUserDataMap(this);
        }
        else {
            map = ORPHAN_USER_DATA.remove(this);
        }
        if (map == null || map.isEmpty()) {
            flags_ &= ~HASUSERDATA;
            return;
        }
        if (newDoc != null) {
            newDoc.putNodeUserDataMap(this, map);
        }
        else {
            ORPHAN_USER_DATA.put(this, map);
        }
    }

    final void clearHasUserDataFlag() {
        flags_ &= ~HASUSERDATA;
    }

    protected void changed() {
        final CoreDocumentImpl doc = ownerDocument();
        if (doc != null) {
            doc.changed();
        }
    }

    protected int changes() {
        final CoreDocumentImpl doc = ownerDocument();
        return doc != null ? doc.changes() : 0;
    }

    final boolean needsSyncChildren() {
        return (flags_ & SYNCCHILDREN) != 0;
    }

    public final void needsSyncChildren(final boolean value) {
        flags_ = value ? (short) (flags_ | SYNCCHILDREN) : (short) (flags_ & ~SYNCCHILDREN);
    }

    final boolean isOwned() {
        return (flags_ & OWNED) != 0;
    }

    final void isOwned(final boolean value) {
        flags_ = value ? (short) (flags_ | OWNED) : (short) (flags_ & ~OWNED);
    }

    final boolean isFirstChild() {
        return (flags_ & FIRSTCHILD) != 0;
    }

    final void isFirstChild(final boolean value) {
        flags_ = value ? (short) (flags_ | FIRSTCHILD) : (short) (flags_ & ~FIRSTCHILD);
    }

    final boolean isSpecified() {
        return (flags_ & SPECIFIED) != 0;
    }

    final void isSpecified(final boolean value) {
        flags_ = value ? (short) (flags_ | SPECIFIED) : (short) (flags_ & ~SPECIFIED);
    }

    final boolean hasStringValue() {
        return (flags_ & HASSTRING) != 0;
    }

    final void hasStringValue(final boolean value) {
        flags_ = value ? (short) (flags_ | HASSTRING) : (short) (flags_ & ~HASSTRING);
    }

    final boolean isNormalized() {
        return (flags_ & NORMALIZED) != 0;
    }

    final void isNormalized(final boolean value) {
        flags_ = value ? (short) (flags_ | NORMALIZED) : (short) (flags_ & ~NORMALIZED);
    }

    final boolean isIdAttribute() {
        return (flags_ & ID) != 0;
    }

    final void isIdAttribute(final boolean value) {
        flags_ = value ? (short) (flags_ | ID) : (short) (flags_ & ~ID);
    }

    @Override
    public String toString() {
        return "[" + getNodeName() + ": " + getNodeValue() + "]";
    }
}
