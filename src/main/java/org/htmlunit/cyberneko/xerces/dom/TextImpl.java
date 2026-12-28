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
import org.w3c.dom.Node;
import org.w3c.dom.Text;

/**
 * DOM {@link Text} node implementation supporting {@link #splitText(int)} and whole-text operations.
 */
public class TextImpl extends CharacterDataImpl implements Text {

    public TextImpl(final CoreDocumentImpl ownerDocument, final String data) {
        super(ownerDocument, data);
    }

    @Override
    public short getNodeType() {
        return TEXT_NODE;
    }

    @Override
    public String getNodeName() {
        return "#text";
    }

    @Override
    public boolean isElementContentWhitespace() {
        for (int i = 0; i < data_.length(); i++) {
            if (!Character.isWhitespace(data_.charAt(i))) {
                return false;
            }
        }
        return true;
    }

    @Override
    public String getWholeText() {
        final Node parent = getParentNode();
        if (parent == null) {
            return data_;
        }
        final StringBuilder sb = new StringBuilder();
        Node first = this;
        for (Node prev = first.getPreviousSibling(); isTextLike(prev); prev = prev.getPreviousSibling()) {
            first = prev;
        }
        for (Node curr = first; isTextLike(curr); curr = curr.getNextSibling()) {
            ((TextImpl) curr).insertTextContent(sb);
        }
        return sb.toString();
    }

    protected void insertTextContent(final StringBuilder buf) throws DOMException {
        buf.append(data_);
    }

    @Override
    public Text replaceWholeText(final String content) throws DOMException {
        final Node parent = getParentNode();
        final String replacement = content != null ? content : "";
        if (parent == null) {
            setData(replacement);
            return replacement.isEmpty() ? null : this;
        }
        // Remove adjacent text/CDATA siblings before updating this node.
        Node prev = getPreviousSibling();
        while (isTextLike(prev)) {
            final Node toRemove = prev;
            prev = prev.getPreviousSibling();
            parent.removeChild(toRemove);
        }
        Node next = getNextSibling();
        while (isTextLike(next)) {
            final Node toRemove = next;
            next = next.getNextSibling();
            parent.removeChild(toRemove);
        }
        if (replacement.isEmpty()) {
            parent.removeChild(this);
            return null;
        }
        setData(replacement);
        return this;
    }

    @Override
    public Text splitText(final int offset) throws DOMException {
        if (offset < 0 || offset > data_.length()) {
            throw new DOMException(DOMException.INDEX_SIZE_ERR,
                    DOMMessageFormatter.formatMessage("INDEX_SIZE_ERR", null));
        }
        final String tailData = data_.substring(offset);
        final TextImpl tail = getNodeType() == CDATA_SECTION_NODE
                ? (TextImpl) ownerDocument().createCDATASection(tailData)
                : (TextImpl) ownerDocument().createTextNode(tailData);
        setData(data_.substring(0, offset));
        final Node parent = getParentNode();
        if (parent != null) {
            parent.insertBefore(tail, getNextSibling());
        }
        return tail;
    }

    /**
     * Replaces the entire text payload directly.
     *
     * @param data new text content
     */
    public void replaceData(final String data) {
        data_ = data != null ? data : "";
        changed();
    }

    /**
     * Clears the text payload and returns the previous content.
     *
     * @return previous text content
     */
    public String removeData() {
        final String old = data_;
        data_ = "";
        changed();
        return old;
    }

    private static boolean isTextLike(final Node node) {
        if (node == null) {
            return false;
        }
        final short type = node.getNodeType();
        return type == TEXT_NODE || type == CDATA_SECTION_NODE;
    }
}
