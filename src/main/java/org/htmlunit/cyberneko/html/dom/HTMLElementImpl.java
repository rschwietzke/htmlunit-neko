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
package org.htmlunit.cyberneko.html.dom;

import java.util.Locale;

import org.htmlunit.cyberneko.xerces.dom.DeepNodeListImpl;
import org.htmlunit.cyberneko.xerces.dom.ElementImpl;
import org.w3c.dom.Attr;
import org.w3c.dom.Node;
import org.w3c.dom.NodeList;
import org.w3c.dom.html.HTMLElement;
import org.w3c.dom.html.HTMLFormElement;

/**
 * Base class for HTML DOM elements with case-insensitive attribute and tag lookup helpers.
 */
public class HTMLElementImpl extends ElementImpl implements HTMLElement {

    public HTMLElementImpl(final HTMLDocumentImpl owner, final String tagName) {
        super(owner, tagName);
    }

    @Override
    public String getId() {
        return getAttribute("id");
    }

    @Override
    public void setId(final String id) {
        setAttribute("id", id);
    }

    @Override
    public String getTitle() {
        return getAttribute("title");
    }

    @Override
    public void setTitle(final String title) {
        setAttribute("title", title);
    }

    @Override
    public String getLang() {
        return getAttribute("lang");
    }

    @Override
    public void setLang(final String lang) {
        setAttribute("lang", lang);
    }

    @Override
    public String getDir() {
        return getAttribute("dir");
    }

    @Override
    public void setDir(final String dir) {
        setAttribute("dir", dir);
    }

    @Override
    public String getClassName() {
        return getAttribute("class");
    }

    @Override
    public void setClassName(final String className) {
        setAttribute("class", className);
    }

    int getInteger(final String attribute) {
        final String value = getAttribute(attribute);
        try {
            return Integer.parseInt(value);
        }
        catch (final NumberFormatException ignored) {
            return 0;
        }
    }

    boolean getBinary(final String attribute) {
        return getAttributeNode(attribute) != null;
    }

    void setAttribute(final String name, final boolean value) {
        if (value) {
            setAttribute(name, name);
        }
        else {
            removeAttribute(name);
        }
    }

    @Override
    public Attr getAttributeNode(final String attrName) {
        if (attrName == null || attributes_ == null) {
            return null;
        }
        boolean pureAscii = true;
        int firstUpper = -1;
        final int nameLen = attrName.length();
        for (int i = 0; i < nameLen; i++) {
            final char c = attrName.charAt(i);
            if (c >= 128) {
                pureAscii = false;
                break;
            }
            if (c >= 'A' && c <= 'Z' && firstUpper < 0) {
                firstUpper = i;
            }
        }
        final String lower;
        if (!pureAscii) {
            lower = attrName.toLowerCase(Locale.ROOT);
        }
        else if (firstUpper < 0) {
            lower = attrName;
        }
        else {
            final char[] buf = attrName.toCharArray();
            buf[firstUpper] = (char) (buf[firstUpper] + 32);
            for (int i = firstUpper + 1; i < nameLen; i++) {
                final char c = buf[i];
                if (c >= 'A' && c <= 'Z') {
                    buf[i] = (char) (c + 32);
                }
            }
            lower = new String(buf);
        }
        Attr attr = super.getAttributeNode(lower);
        if (attr != null || (pureAscii && !attributes_.hasNonLowerNames())) {
            return attr;
        }
        if (lower != attrName) {
            attr = super.getAttributeNode(attrName);
            if (attr != null) {
                return attr;
            }
        }
        final int len = attributes_.getLength();
        for (int i = 0; i < len; i++) {
            final Node item = attributes_.item(i);
            if (item.getLocalName() == null && attrName.equalsIgnoreCase(item.getNodeName())) {
                return (Attr) item;
            }
        }
        return null;
    }

    @Override
    public Attr getAttributeNodeNS(final String namespaceURI, final String localName) {
        if (namespaceURI != null && !namespaceURI.isEmpty()) {
            return super.getAttributeNodeNS(namespaceURI, localName);
        }
        if (localName == null) {
            return null;
        }
        return getAttributeNode(localName);
    }

    @Override
    public String getAttribute(final String attrName) {
        if (attrName == null) {
            return "";
        }
        final Attr attr = getAttributeNode(attrName);
        return attr != null ? attr.getValue() : "";
    }

    @Override
    public String getAttributeNS(final String namespaceURI, final String localName) {
        if (namespaceURI != null && !namespaceURI.isEmpty()) {
            return super.getAttributeNS(namespaceURI, localName);
        }
        if (localName == null) {
            return "";
        }
        return getAttribute(localName);
    }

    @Override
    public final NodeList getElementsByTagName(final String tagName) {
        return new CaseInsensitiveTagNameList(this, tagName);
    }

    @Override
    public final NodeList getElementsByTagNameNS(final String namespaceURI, final String localName) {
        if (namespaceURI != null && !namespaceURI.isEmpty()) {
            return super.getElementsByTagNameNS(namespaceURI, localName);
        }
        return new CaseInsensitiveTagNameList(this, localName);
    }

    String capitalize(final String value) {
        if (value == null || value.isEmpty()) {
            return value;
        }
        final char first = Character.toUpperCase(value.charAt(0));
        if (value.length() == 1) {
            return String.valueOf(first);
        }
        return first + value.substring(1).toLowerCase(Locale.ROOT);
    }

    String getCapitalized(final String name) {
        final String value = getAttribute(name);
        return value != null && !value.isEmpty() ? capitalize(value) : value;
    }

    public HTMLFormElement getForm() {
        for (Node parent = getParentNode(); parent != null; parent = parent.getParentNode()) {
            if (parent instanceof HTMLFormElement form) {
                return form;
            }
        }
        return null;
    }

    /**
     * Case-insensitive {@link DeepNodeListImpl} for HTML elements.
     */
    static final class CaseInsensitiveTagNameList extends DeepNodeListImpl {
        private final boolean matchAll_;

        CaseInsensitiveTagNameList(final org.htmlunit.cyberneko.xerces.dom.NodeImpl root, final String tagName) {
            super(root, tagName);
            matchAll_ = "*".equals(tagName);
        }

        @Override
        protected Node nextMatchingElementAfter(Node current) {
            if (tagName_ == null) {
                return null;
            }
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
                    if (matchAll_ || tagName_.equalsIgnoreCase(current.getNodeName())) {
                        return current;
                    }
                }
            }
            return null;
        }
    }
}
