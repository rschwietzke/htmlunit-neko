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

import org.w3c.dom.Element;
import org.w3c.dom.Node;
import org.w3c.dom.html.HTMLAnchorElement;
import org.w3c.dom.html.HTMLAppletElement;
import org.w3c.dom.html.HTMLAreaElement;
import org.w3c.dom.html.HTMLCollection;
import org.w3c.dom.html.HTMLElement;
import org.w3c.dom.html.HTMLFormElement;
import org.w3c.dom.html.HTMLImageElement;
import org.w3c.dom.html.HTMLObjectElement;
import org.w3c.dom.html.HTMLOptionElement;
import org.w3c.dom.html.HTMLTableCellElement;
import org.w3c.dom.html.HTMLTableRowElement;
import org.w3c.dom.html.HTMLTableSectionElement;

/**
 * Mutable countdown index used when traversing live {@link HTMLCollectionImpl} trees.
 */
class CollectionIndex {
    private int index_;

    CollectionIndex(final int index) {
        index_ = index;
    }

    void decrement() {
        index_--;
    }

    boolean isZero() {
        return index_ <= 0;
    }
}

/**
 * Live {@link HTMLCollection} matching HTML elements by collection type.
 */
class HTMLCollectionImpl implements HTMLCollection {

    static final short ANCHOR = 1;
    static final short FORM = 2;
    static final short IMAGE = 3;
    static final short APPLET = 4;
    static final short LINK = 5;
    static final short OPTION = 6;
    static final short ROW = 7;
    static final short ELEMENT = 8;
    static final short AREA = -1;
    static final short TBODY = -2;
    static final short CELL = -3;

    private final short lookingFor_;
    private final Element topLevel_;

    HTMLCollectionImpl(final HTMLElement topLevel, final short lookingFor) {
        topLevel_ = topLevel;
        lookingFor_ = lookingFor;
    }

    @Override
    public final int getLength() {
        return getLength(topLevel_);
    }

    @Override
    public final Node item(final int index) {
        if (index < 0) {
            return null;
        }
        return item(topLevel_, new CollectionIndex(index));
    }

    @Override
    public final Node namedItem(final String name) {
        if (name == null) {
            return null;
        }
        return namedItem(topLevel_, name);
    }

    protected boolean recurse() {
        return lookingFor_ > 0;
    }

    protected boolean collectionMatch(final Element elem, final String name) {
        final boolean match = switch (lookingFor_) {
            case ANCHOR -> elem instanceof HTMLAnchorElement a
                    && !a.getAttribute("name").isEmpty();
            case FORM -> elem instanceof HTMLFormElement;
            case IMAGE -> elem instanceof HTMLImageElement;
            case APPLET -> elem instanceof HTMLAppletElement
                    || (elem instanceof HTMLObjectElement obj && "application/java".equals(obj.getType()));
            case LINK -> (elem instanceof HTMLAnchorElement || elem instanceof HTMLAreaElement)
                    && elem.hasAttribute("href");
            case OPTION -> elem instanceof HTMLOptionElement;
            case ROW -> elem instanceof HTMLTableRowElement;
            case ELEMENT -> elem instanceof HTMLFormControl;
            case AREA -> elem instanceof HTMLAreaElement;
            case TBODY -> elem instanceof HTMLTableSectionElement
                    && "TBODY".equalsIgnoreCase(elem.getTagName());
            case CELL -> elem instanceof HTMLTableCellElement;
            default -> false;
        };
        if (match && name != null) {
            return name.equals(elem.getAttribute("id")) || name.equals(elem.getAttribute("name"));
        }
        return match;
    }

    private int getLength(final Element topLevel) {
        int length = 0;
        for (Node node = topLevel.getFirstChild(); node != null; node = node.getNextSibling()) {
            if (node instanceof Element elem) {
                if (collectionMatch(elem, null)) {
                    length++;
                }
                else if (recurse()) {
                    length += getLength(elem);
                }
            }
        }
        return length;
    }

    private Node item(final Element topLevel, final CollectionIndex index) {
        for (Node node = topLevel.getFirstChild(); node != null; node = node.getNextSibling()) {
            if (node instanceof Element elem) {
                if (collectionMatch(elem, null)) {
                    if (index.isZero()) {
                        return elem;
                    }
                    index.decrement();
                }
                else if (recurse()) {
                    final Node result = item(elem, index);
                    if (result != null) {
                        return result;
                    }
                }
            }
        }
        return null;
    }

    private Node namedItem(final Element topLevel, final String name) {
        for (Node node = topLevel.getFirstChild(); node != null; node = node.getNextSibling()) {
            if (node instanceof Element elem) {
                if (collectionMatch(elem, null)) {
                    if (name.equals(elem.getAttribute("id")) || name.equals(elem.getAttribute("name"))) {
                        return elem;
                    }
                }
                else if (recurse()) {
                    final Node result = namedItem(elem, name);
                    if (result != null) {
                        return result;
                    }
                }
            }
        }
        return null;
    }
}
