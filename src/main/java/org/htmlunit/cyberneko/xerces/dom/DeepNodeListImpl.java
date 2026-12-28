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

import org.w3c.dom.Node;
import org.w3c.dom.NodeList;

/**
 * Live {@link NodeList} scanning descendant elements of {@link #rootNode_} on demand and caching
 * results until the owning document's change counter advances.
 */
public class DeepNodeListImpl implements NodeList {

    protected final NodeImpl rootNode_;
    protected final String tagName_;

    private final boolean enableNS_;
    private final String nsName_;
    private int changes_;
    private List<Node> nodes_;

    public DeepNodeListImpl(final NodeImpl rootNode, final String tagName) {
        rootNode_ = rootNode;
        tagName_ = tagName;
        enableNS_ = false;
        nsName_ = null;
    }

    public DeepNodeListImpl(final NodeImpl rootNode, final String nsName, final String tagName) {
        this(rootNode, tagName, true, nsName);
    }

    private DeepNodeListImpl(final NodeImpl rootNode, final String tagName,
            final boolean enableNS, final String nsName) {
        rootNode_ = rootNode;
        tagName_ = tagName;
        enableNS_ = enableNS;
        nsName_ = (nsName != null && nsName.isEmpty()) ? null : nsName;
    }

    @Override
    public int getLength() {
        item(Integer.MAX_VALUE);
        return nodes_.size();
    }

    @Override
    public Node item(final int index) {
        if (rootNode_.changes() != changes_ || nodes_ == null) {
            nodes_ = new ArrayList<>();
            changes_ = rootNode_.changes();
        }
        if (index < 0) {
            return null;
        }
        if (index < nodes_.size()) {
            return nodes_.get(index);
        }
        Node current = nodes_.isEmpty() ? rootNode_ : nodes_.get(nodes_.size() - 1);
        while (nodes_.size() <= index) {
            current = nextMatchingElementAfter(current);
            if (current == null) {
                break;
            }
            nodes_.add(current);
        }
        return index < nodes_.size() ? nodes_.get(index) : null;
    }

    protected Node nextMatchingElementAfter(Node current) {
        while (current != null) {
            if (current.hasChildNodes()) {
                current = current.getFirstChild();
            }
            else if (current != rootNode_ && current.getNextSibling() != null) {
                current = current.getNextSibling();
            }
            else {
                Node next = null;
                while (current != rootNode_) {
                    next = current.getNextSibling();
                    if (next != null) {
                        break;
                    }
                    current = current.getParentNode();
                }
                current = next;
            }
            if (current != rootNode_ && current != null && current.getNodeType() == Node.ELEMENT_NODE) {
                if (matches(current)) {
                    return current;
                }
            }
        }
        return null;
    }

    private boolean matches(final Node node) {
        if (tagName_ == null) {
            return false;
        }
        if (!enableNS_) {
            return "*".equals(tagName_) || tagName_.equals(node.getNodeName());
        }
        final boolean nsMatch = "*".equals(nsName_)
                || (nsName_ == null ? node.getNamespaceURI() == null : nsName_.equals(node.getNamespaceURI()));
        if (!nsMatch) {
            return false;
        }
        if ("*".equals(tagName_)) {
            return true;
        }
        final String local = node.getLocalName();
        return local != null ? tagName_.equals(local) : (nsName_ == null && tagName_.equals(node.getNodeName()));
    }
}
