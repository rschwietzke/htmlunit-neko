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

import java.util.ArrayList;

import org.htmlunit.cyberneko.xerces.util.DOMMessageFormatter;
import org.w3c.dom.DOMException;
import org.w3c.dom.Node;

/**
 * Attribute map owned by an {@link ElementImpl}, maintaining attribute ownership and ID tracking.
 */
public class AttributeMap extends NamedNodeMapImpl {

    protected AttributeMap(final ElementImpl ownerNode) {
        super(ownerNode);
    }

    @Override
    public Node setNamedItem(final Node arg) throws DOMException {
        final AttrImpl attr = validateAndPrepare(arg);
        final String attrName = attr.getNodeName();
        markNameCase(attrName);
        final CoreDocumentImpl doc = ownerNode.ownerDocument();
        AttrImpl previous = null;
        if (nodes == null) {
            nodes = new ArrayList<>(4);
            nodes.add(attr);
        }
        else {
            final int sz = nodes.size();
            if (sz == 0) {
                nodes.add(attr);
            }
            else {
                final int cmpLast = attrName.compareTo(nodes.get(sz - 1).getNodeName());
                if (cmpLast > 0) {
                    nodes.add(attr);
                }
                else if (cmpLast == 0) {
                    previous = replaceAt(sz - 1, attr, doc);
                }
                else if (sz == 1) {
                    nodes.add(0, attr);
                }
                else {
                    final int idx = findNamePoint(attrName);
                    if (idx >= 0) {
                        previous = replaceAt(idx, attr, doc);
                    }
                    else {
                        nodes.add(-1 - idx, attr);
                    }
                }
            }
        }
        attr.ownerNode_ = ownerNode;
        attr.isOwned(true);
        if (attr.isIdAttribute() && doc != null) {
            doc.putIdentifier(attr.getValue(), (org.w3c.dom.Element) ownerNode);
        }
        changed(true);
        return previous;
    }

    @Override
    public Node setNamedItemNS(final Node arg) throws DOMException {
        final AttrImpl attr = validateAndPrepare(arg);
        final String attrName = attr.getNodeName();
        markNameCase(attrName);
        final CoreDocumentImpl doc = ownerNode.ownerDocument();
        AttrImpl previous = null;
        if (nodes == null) {
            nodes = new ArrayList<>(4);
            nodes.add(attr);
        }
        else if (nodes.isEmpty()) {
            nodes.add(attr);
        }
        else {
            final int idx = findNamePoint(attr.getNamespaceURI(), attr.getLocalName());
            if (idx >= 0) {
                previous = replaceAt(idx, attr, doc);
            }
            else {
                final int sz = nodes.size();
                final int cmpLast = attrName.compareTo(nodes.get(sz - 1).getNodeName());
                if (cmpLast > 0) {
                    nodes.add(attr);
                }
                else if (sz == 1 && cmpLast < 0) {
                    nodes.add(0, attr);
                }
                else {
                    final int p = findNamePoint(attrName);
                    nodes.add(p >= 0 ? p : -1 - p, attr);
                }
            }
        }
        attr.ownerNode_ = ownerNode;
        attr.isOwned(true);
        if (attr.isIdAttribute() && doc != null) {
            doc.putIdentifier(attr.getValue(), (org.w3c.dom.Element) ownerNode);
        }
        changed(true);
        return previous;
    }

    private AttrImpl replaceAt(final int idx, final AttrImpl attr, final CoreDocumentImpl doc) {
        final AttrImpl previous = (AttrImpl) nodes.set(idx, attr);
        if (previous != attr) {
            previous.isOwned(false);
            previous.ownerNode_ = doc;
            if (previous.isIdAttribute() && doc != null) {
                doc.removeIdentifier(previous.getValue(), ownerNode);
            }
        }
        return previous;
    }

    @Override
    public Node removeNamedItem(final String name) throws DOMException {
        return internalRemoveNamedItem(name, true);
    }

    protected Node removeItem(final Node item) throws DOMException {
        if (nodes == null) {
            throw new DOMException(DOMException.NOT_FOUND_ERR,
                    DOMMessageFormatter.formatMessage("NOT_FOUND_ERR", null));
        }
        final int idx = nodes.indexOf(item);
        if (idx < 0) {
            throw new DOMException(DOMException.NOT_FOUND_ERR,
                    DOMMessageFormatter.formatMessage("NOT_FOUND_ERR", null));
        }
        return detachAt(idx);
    }

    protected final Node internalRemoveNamedItem(final String name, final boolean raiseEx) {
        final int idx = findNamePoint(name);
        if (idx < 0) {
            if (raiseEx) {
                throw new DOMException(DOMException.NOT_FOUND_ERR,
                        DOMMessageFormatter.formatMessage("NOT_FOUND_ERR", null));
            }
            return null;
        }
        return detachAt(idx);
    }

    @Override
    public Node removeNamedItemNS(final String namespaceURI, final String localName) throws DOMException {
        return internalRemoveNamedItemNS(namespaceURI, localName, true);
    }

    protected final Node internalRemoveNamedItemNS(final String namespaceURI, final String localName,
            final boolean raiseEx) {
        final int idx = findNamePoint(namespaceURI, localName);
        if (idx < 0) {
            if (raiseEx) {
                throw new DOMException(DOMException.NOT_FOUND_ERR,
                        DOMMessageFormatter.formatMessage("NOT_FOUND_ERR", null));
            }
            return null;
        }
        return detachAt(idx);
    }

    @Override
    public NamedNodeMapImpl cloneMap(final NodeImpl ownerNode) {
        final AttributeMap copy = new AttributeMap((ElementImpl) ownerNode);
        copy.hasDefaults(hasDefaults());
        copy.cloneContent(this);
        return copy;
    }

    @Override
    protected void cloneContent(final NamedNodeMapImpl srcmap) {
        flags = (short) ((flags & ~HAS_NON_LOWER_NAMES) | (srcmap.flags & HAS_NON_LOWER_NAMES));
        if (srcmap.nodes != null && !srcmap.nodes.isEmpty()) {
            nodes = new ArrayList<>(srcmap.nodes.size());
            for (final Node node : srcmap.nodes) {
                final AttrImpl clone = (AttrImpl) node.cloneNode(true);
                clone.ownerNode_ = ownerNode;
                clone.isOwned(true);
                nodes.add(clone);
            }
        }
    }

    void moveSpecifiedAttributes(final AttributeMap srcmap) {
        if (srcmap == null || srcmap.nodes == null) {
            return;
        }
        for (int i = srcmap.nodes.size() - 1; i >= 0; i--) {
            final AttrImpl attr = (AttrImpl) srcmap.nodes.get(i);
            if (attr.isSpecified()) {
                srcmap.removeItem(attr);
                if (attr.getLocalName() != null) {
                    setNamedItemNS(attr);
                }
                else {
                    setNamedItem(attr);
                }
            }
        }
    }

    private AttrImpl validateAndPrepare(final Node arg) {
        final CoreDocumentImpl doc = ownerNode.ownerDocument();
        if (doc != null && doc.errorChecking) {
            if (arg.getOwnerDocument() != doc) {
                throw new DOMException(DOMException.WRONG_DOCUMENT_ERR,
                        DOMMessageFormatter.formatMessage("WRONG_DOCUMENT_ERR", null));
            }
            if (arg.getNodeType() != Node.ATTRIBUTE_NODE) {
                throw new DOMException(DOMException.HIERARCHY_REQUEST_ERR,
                        DOMMessageFormatter.formatMessage("HIERARCHY_REQUEST_ERR", null));
            }
        }
        final AttrImpl attr = (AttrImpl) arg;
        if (attr.isOwned() && attr.ownerNode_ != ownerNode) {
            throw new DOMException(DOMException.INUSE_ATTRIBUTE_ERR,
                    DOMMessageFormatter.formatMessage("INUSE_ATTRIBUTE_ERR", null));
        }
        return attr;
    }

    private Node detachAt(final int idx) {
        final AttrImpl removed = (AttrImpl) nodes.remove(idx);
        removed.isOwned(false);
        removed.ownerNode_ = ownerNode.ownerDocument();
        if (removed.isIdAttribute() && ownerNode.ownerDocument() != null) {
            ownerNode.ownerDocument().removeIdentifier(removed.getValue());
        }
        changed(true);
        return removed;
    }
}
