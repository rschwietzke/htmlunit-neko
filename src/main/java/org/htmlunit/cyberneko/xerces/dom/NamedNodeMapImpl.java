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
import java.util.List;
import java.util.Objects;

import org.htmlunit.cyberneko.xerces.util.DOMMessageFormatter;
import org.w3c.dom.DOMException;
import org.w3c.dom.NamedNodeMap;
import org.w3c.dom.Node;

/**
 * Compact {@link NamedNodeMap} implementation backed by a lazily allocated {@link ArrayList}.
 */
public class NamedNodeMapImpl implements NamedNodeMap {

    protected static final short READONLY = 0x01;
    protected static final short CHANGED = 0x02;
    protected static final short HASDEFAULTS = 0x04;
    static final short HAS_NON_LOWER_NAMES = 0x08;

    protected short flags;
    protected List<Node> nodes;
    protected final NodeImpl ownerNode;

    protected NamedNodeMapImpl(final NodeImpl ownerNode) {
        this.ownerNode = ownerNode;
    }

    public final void ensureCapacity(final int minCapacity) {
        if (minCapacity <= 0) {
            return;
        }
        if (nodes == null) {
            nodes = new ArrayList<>(minCapacity);
        }
        else if (nodes instanceof ArrayList<Node> list) {
            list.ensureCapacity(minCapacity);
        }
    }

    public final boolean hasNonLowerNames() {
        return (flags & HAS_NON_LOWER_NAMES) != 0;
    }

    public final void markNameCase(final String name) {
        if ((flags & HAS_NON_LOWER_NAMES) == 0 && name != null) {
            for (int i = 0, len = name.length(); i < len; i++) {
                final char c = name.charAt(i);
                if ((c >= 'A' && c <= 'Z') || c >= 128) {
                    flags |= HAS_NON_LOWER_NAMES;
                    return;
                }
            }
        }
    }

    @Override
    public int getLength() {
        return nodes != null ? nodes.size() : 0;
    }

    @Override
    public Node item(final int index) {
        return (nodes != null && index >= 0 && index < nodes.size()) ? nodes.get(index) : null;
    }

    @Override
    public Node getNamedItem(final String name) {
        final int idx = findNamePoint(name);
        return idx >= 0 ? nodes.get(idx) : null;
    }

    @Override
    public Node getNamedItemNS(final String namespaceURI, final String localName) {
        final int idx = findNamePoint(namespaceURI, localName);
        return idx >= 0 ? nodes.get(idx) : null;
    }

    @Override
    public Node setNamedItem(final Node arg) throws DOMException {
        if (nodes == null) {
            nodes = new ArrayList<>(4);
        }
        final String name = arg.getNodeName();
        markNameCase(name);
        final int idx = findNamePoint(name);
        if (idx >= 0) {
            return nodes.set(idx, arg);
        }
        nodes.add(-1 - idx, arg);
        return null;
    }

    @Override
    public Node setNamedItemNS(final Node arg) throws DOMException {
        if (nodes == null) {
            nodes = new ArrayList<>(4);
        }
        final String name = arg.getNodeName();
        markNameCase(name);
        final int idx = findNamePoint(arg.getNamespaceURI(), arg.getLocalName());
        if (idx >= 0) {
            return nodes.set(idx, arg);
        }
        final int p = findNamePoint(name);
        nodes.add(p >= 0 ? p : -1 - p, arg);
        return null;
    }

    @Override
    public Node removeNamedItem(final String name) throws DOMException {
        final int idx = findNamePoint(name);
        if (idx < 0) {
            throw new DOMException(DOMException.NOT_FOUND_ERR,
                    DOMMessageFormatter.formatMessage("NOT_FOUND_ERR", null));
        }
        return nodes.remove(idx);
    }

    @Override
    public Node removeNamedItemNS(final String namespaceURI, final String localName) throws DOMException {
        final int idx = findNamePoint(namespaceURI, localName);
        if (idx < 0) {
            throw new DOMException(DOMException.NOT_FOUND_ERR,
                    DOMMessageFormatter.formatMessage("NOT_FOUND_ERR", null));
        }
        return nodes.remove(idx);
    }

    public NamedNodeMapImpl cloneMap(final NodeImpl ownerNode) {
        final NamedNodeMapImpl copy = new NamedNodeMapImpl(ownerNode);
        copy.hasDefaults(hasDefaults());
        copy.cloneContent(this);
        return copy;
    }

    protected void cloneContent(final NamedNodeMapImpl srcmap) {
        flags = (short) ((flags & ~HAS_NON_LOWER_NAMES) | (srcmap.flags & HAS_NON_LOWER_NAMES));
        final List<Node> srcnodes = srcmap.nodes;
        if (srcnodes != null && !srcnodes.isEmpty()) {
            nodes = new ArrayList<>(srcnodes.size());
            for (final Node node : srcnodes) {
                nodes.add(node.cloneNode(true));
            }
        }
    }

    protected void setOwnerDocument(final CoreDocumentImpl doc) {
        if (nodes != null) {
            for (final Node node : nodes) {
                ((NodeImpl) node).setOwnerDocument(doc);
            }
        }
    }

    final boolean changed() {
        return (flags & CHANGED) != 0;
    }

    final void changed(final boolean value) {
        flags = value ? (short) (flags | CHANGED) : (short) (flags & ~CHANGED);
    }

    final boolean hasDefaults() {
        return (flags & HASDEFAULTS) != 0;
    }

    final void hasDefaults(final boolean value) {
        flags = value ? (short) (flags | HASDEFAULTS) : (short) (flags & ~HASDEFAULTS);
    }

    protected int findNamePoint(final String name) {
        if (nodes == null || name == null) {
            return -1;
        }
        int first = 0;
        int last = nodes.size() - 1;
        while (first <= last) {
            final int mid = (first + last) >>> 1;
            final int test = name.compareTo(nodes.get(mid).getNodeName());
            if (test == 0) {
                return mid;
            }
            if (test < 0) {
                last = mid - 1;
            }
            else {
                first = mid + 1;
            }
        }
        return -1 - first;
    }

    protected int findNamePoint(final String namespaceURI, final String localName) {
        if (nodes == null || localName == null) {
            return -1;
        }
        final String normUri = (namespaceURI != null && namespaceURI.isEmpty()) ? null : namespaceURI;
        final int size = nodes.size();
        for (int i = 0; i < size; i++) {
            final Node node = nodes.get(i);
            final String nodeLocal = node.getLocalName();
            if (localName.equals(nodeLocal) && Objects.equals(normUri, node.getNamespaceURI())) {
                return i;
            }
        }
        return -1;
    }

    protected boolean precedes(final Node a, final Node b) {
        if (nodes == null) {
            return false;
        }
        for (final Node node : nodes) {
            if (node == a) {
                return true;
            }
            if (node == b) {
                return false;
            }
        }
        return false;
    }

    public void removeAll() {
        if (nodes != null) {
            nodes.clear();
        }
        flags &= ~HAS_NON_LOWER_NAMES;
    }
}
