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
import org.w3c.dom.Attr;
import org.w3c.dom.DOMException;
import org.w3c.dom.DOMImplementation;
import org.w3c.dom.DocumentType;
import org.w3c.dom.Element;
import org.w3c.dom.Node;
import org.w3c.dom.events.DocumentEvent;
import org.w3c.dom.events.Event;

/**
 * Standard {@link CoreDocumentImpl} subclass implementing {@link DocumentEvent}.
 */
public class DocumentImpl extends CoreDocumentImpl implements DocumentEvent {

    public DocumentImpl() {
        super();
    }

    public DocumentImpl(final DocumentType doctype) {
        super(doctype);
    }

    @Override
    public Node cloneNode(final boolean deep) {
        final DocumentImpl copy = new DocumentImpl();
        cloneNode(copy, deep);
        return copy;
    }

    @Override
    public DOMImplementation getImplementation() {
        return DOMImplementationImpl.getDOMImplementation();
    }

    @Override
    public Event createEvent(final String type) throws DOMException {
        throw new DOMException(DOMException.NOT_SUPPORTED_ERR,
                DOMMessageFormatter.formatMessage("NOT_SUPPORTED_ERR", null));
    }

    @Override
    void replacedText(final CharacterDataImpl node) {
        super.replacedText(node);
    }

    @Override
    void deletedText(final CharacterDataImpl node, final int offset, final int count) {
        super.deletedText(node, offset, count);
    }

    @Override
    void insertedText(final CharacterDataImpl node, final int offset, final int count) {
        super.insertedText(node, offset, count);
    }

    @Override
    void modifyingCharacterData(final NodeImpl node, final boolean replace) {
        super.modifyingCharacterData(node, replace);
    }

    @Override
    void modifiedCharacterData(final NodeImpl node, final String oldvalue, final String value, final boolean replace) {
        super.modifiedCharacterData(node, oldvalue, value, replace);
    }

    @Override
    void replacedCharacterData(final NodeImpl node, final String oldvalue, final String value) {
        super.replacedCharacterData(node, oldvalue, value);
    }

    @Override
    void insertingNode(final NodeImpl node, final boolean replace) {
        super.insertingNode(node, replace);
    }

    @Override
    void insertedNode(final NodeImpl node, final NodeImpl newInternal, final boolean replace) {
        super.insertedNode(node, newInternal, replace);
    }

    @Override
    void removingNode(final NodeImpl node, final NodeImpl oldChild, final boolean replace) {
        super.removingNode(node, oldChild, replace);
    }

    @Override
    void removedNode(final NodeImpl node, final boolean replace) {
        super.removedNode(node, replace);
    }

    @Override
    void replacingNode(final NodeImpl node) {
        super.replacingNode(node);
    }

    @Override
    void replacingData(final NodeImpl node) {
        super.replacingData(node);
    }

    @Override
    void replacedNode(final NodeImpl node) {
        super.replacedNode(node);
    }

    @Override
    void modifiedAttrValue(final AttrImpl attr, final String oldvalue) {
        super.modifiedAttrValue(attr, oldvalue);
    }

    @Override
    void setAttrNode(final AttrImpl attr, final AttrImpl previous) {
        super.setAttrNode(attr, previous);
    }

    @Override
    void removedAttrNode(final AttrImpl attr, final NodeImpl oldOwner, final String name) {
        super.removedAttrNode(attr, oldOwner, name);
    }

    @Override
    void renamedAttrNode(final Attr oldAt, final Attr newAt) {
        super.renamedAttrNode(oldAt, newAt);
    }

    @Override
    void renamedElement(final Element oldEl, final Element newEl) {
        super.renamedElement(oldEl, newEl);
    }
}
