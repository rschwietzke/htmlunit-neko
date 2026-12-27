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

import java.util.HashMap;
import java.util.Map;
import java.util.Objects;

import org.w3c.dom.DOMException;
import org.w3c.dom.DocumentType;
import org.w3c.dom.NamedNodeMap;
import org.w3c.dom.Node;
import org.w3c.dom.UserDataHandler;

/**
 * DOM {@link DocumentType} implementation.
 */
public class DocumentTypeImpl extends ParentNode implements DocumentType {

    private final String name_;
    private final String publicID_;
    private final String systemID_;
    private String internalSubset_;
    private NamedNodeMapImpl entities_;
    private NamedNodeMapImpl notations_;
    private NamedNodeMapImpl elements_;
    private int nodeNumber_;
    private Map<String, Object> userData_;

    public DocumentTypeImpl(final CoreDocumentImpl ownerDocument, final String name) {
        this(ownerDocument, name, null, null);
    }

    public DocumentTypeImpl(final CoreDocumentImpl ownerDocument, final String name,
            final String publicID, final String systemID) {
        super(ownerDocument);
        name_ = name;
        publicID_ = publicID;
        systemID_ = systemID;
        entities_ = new NamedNodeMapImpl(this);
        notations_ = new NamedNodeMapImpl(this);
        elements_ = new NamedNodeMapImpl(this);
    }

    @Override
    public String getPublicId() {
        return publicID_;
    }

    @Override
    public String getSystemId() {
        return systemID_;
    }

    public void setInternalSubset(final String internalSubset) {
        internalSubset_ = internalSubset;
    }

    @Override
    public String getInternalSubset() {
        return internalSubset_;
    }

    @Override
    public short getNodeType() {
        return DOCUMENT_TYPE_NODE;
    }

    @Override
    public String getNodeName() {
        return name_;
    }

    @Override
    public Node cloneNode(final boolean deep) {
        final DocumentTypeImpl clone = (DocumentTypeImpl) super.cloneNode(deep);
        clone.entities_ = entities_.cloneMap(clone);
        clone.notations_ = notations_.cloneMap(clone);
        clone.elements_ = elements_.cloneMap(clone);
        clone.userData_ = null;
        return clone;
    }

    @Override
    public String getTextContent() throws DOMException {
        return null;
    }

    @Override
    public void setTextContent(final String textContent) throws DOMException {
        // no-op per DOM spec
    }

    @Override
    public boolean isEqualNode(final Node arg) {
        if (!super.isEqualNode(arg)) {
            return false;
        }
        final DocumentTypeImpl other = (DocumentTypeImpl) arg;
        return Objects.equals(publicID_, other.publicID_)
                && Objects.equals(systemID_, other.systemID_)
                && Objects.equals(internalSubset_, other.internalSubset_);
    }

    @Override
    protected void setOwnerDocument(final CoreDocumentImpl doc) {
        super.setOwnerDocument(doc);
        entities_.setOwnerDocument(doc);
        notations_.setOwnerDocument(doc);
        elements_.setOwnerDocument(doc);
    }

    @Override
    protected int getNodeNumber() {
        if (ownerDocument != null) {
            return super.getNodeNumber();
        }
        if (nodeNumber_ == 0) {
            final DOMImplementationImpl impl = (DOMImplementationImpl) DOMImplementationImpl.getDOMImplementation();
            nodeNumber_ = impl.assignDocTypeNumber();
        }
        return nodeNumber_;
    }

    @Override
    public String getName() {
        return name_;
    }

    @Override
    public NamedNodeMap getEntities() {
        return entities_;
    }

    @Override
    public NamedNodeMap getNotations() {
        return notations_;
    }

    public NamedNodeMap getElements() {
        return elements_;
    }

    @Override
    public Object setUserData(final String key, final Object data, final UserDataHandler handler) {
        if (data == null) {
            return userData_ != null ? userData_.remove(key) : null;
        }
        if (userData_ == null) {
            userData_ = new HashMap<>(4);
        }
        return userData_.put(key, data);
    }

    @Override
    public Object getUserData(final String key) {
        return userData_ != null ? userData_.get(key) : null;
    }
}
