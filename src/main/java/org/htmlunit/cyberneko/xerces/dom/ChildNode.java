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

import org.w3c.dom.Node;

/**
 * Node that can participate in a parent's intrusive doubly-linked sibling list. The first child's
 * {@link #previousSibling_} points to the last child for O(1) append and {@code getLastChild()}.
 */
public abstract class ChildNode extends NodeImpl {

    /** Previous sibling, or the last sibling when this node is the first child. */
    protected ChildNode previousSibling_;

    /** Next sibling, or {@code null} for the last child. */
    protected ChildNode nextSibling_;

    protected ChildNode(final CoreDocumentImpl ownerDocument) {
        super(ownerDocument);
    }

    @Override
    public Node cloneNode(final boolean deep) {
        final ChildNode clone = (ChildNode) super.cloneNode(deep);
        clone.previousSibling_ = null;
        clone.nextSibling_ = null;
        clone.isFirstChild(false);
        return clone;
    }

    @Override
    public Node getParentNode() {
        return isOwned() ? ownerNode_ : null;
    }

    @Override
    final NodeImpl parentNode() {
        return isOwned() ? ownerNode_ : null;
    }

    @Override
    public Node getNextSibling() {
        return nextSibling_;
    }

    @Override
    public Node getPreviousSibling() {
        return isFirstChild() ? null : previousSibling_;
    }

    @Override
    final ChildNode previousSibling() {
        return isFirstChild() ? null : previousSibling_;
    }
}
