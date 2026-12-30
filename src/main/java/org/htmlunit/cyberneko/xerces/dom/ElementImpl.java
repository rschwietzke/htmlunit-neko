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

import java.net.URI;
import java.net.URISyntaxException;

import org.htmlunit.cyberneko.util.SystemIdResolver;
import org.htmlunit.cyberneko.xerces.util.DOMMessageFormatter;
import org.w3c.dom.Attr;
import org.w3c.dom.DOMException;
import org.w3c.dom.Element;
import org.w3c.dom.NamedNodeMap;
import org.w3c.dom.Node;
import org.w3c.dom.NodeList;
import org.w3c.dom.TypeInfo;

/**
 * DOM {@link Element} implementation with lazily allocated {@link AttributeMap}.
 */
public class ElementImpl extends ParentNode implements Element, TypeInfo {

    /** Element tag name. */
    protected String name_;

    /** Lazily allocated attribute map ({@code null} for attribute-less elements). */
    protected AttributeMap attributes_;

    public ElementImpl(final CoreDocumentImpl ownerDocument, final String name) {
        super(ownerDocument);
        name_ = name;
    }

    void rename(final String name) {
        name_ = name;
        changed();
    }

    @Override
    public short getNodeType() {
        return ELEMENT_NODE;
    }

    @Override
    public String getNodeName() {
        return name_;
    }

    @Override
    public NamedNodeMap getAttributes() {
        if (attributes_ == null) {
            attributes_ = new AttributeMap(this);
        }
        return attributes_;
    }

    public final void ensureAttributeCapacity(final int attrCount) {
        if (attrCount > 0) {
            if (attributes_ == null) {
                attributes_ = new AttributeMap(this);
            }
            attributes_.ensureCapacity(attrCount);
        }
    }

    @Override
    public Node cloneNode(final boolean deep) {
        final ElementImpl clone = (ElementImpl) super.cloneNode(deep);
        if (attributes_ != null) {
            clone.attributes_ = (AttributeMap) attributes_.cloneMap(clone);
        }
        return clone;
    }

    @Override
    public String getBaseURI() {
        final String parentBase = getParentNode() != null ? getParentNode().getBaseURI() : null;
        final Attr xmlBase = getXMLBaseAttribute();
        if (xmlBase != null) {
            final String value = xmlBase.getNodeValue();
            if (value != null && !value.isEmpty()) {
                try {
                    final URI uri = new URI(value);
                    if (uri.isAbsolute()) {
                        return value;
                    }
                    if (parentBase != null) {
                        return SystemIdResolver.resolve(parentBase, value);
                    }
                    return null;
                }
                catch (final URISyntaxException ignored) {
                    return null;
                }
            }
        }
        return parentBase;
    }

    protected Attr getXMLBaseAttribute() {
        return attributes_ != null ? (Attr) attributes_.getNamedItem("xml:base") : null;
    }

    @Override
    protected void setOwnerDocument(final CoreDocumentImpl doc) {
        if (attributes_ != null) {
            attributes_.setOwnerDocument(doc);
        }
        super.setOwnerDocument(doc);
    }

    @Override
    public String getAttribute(final String name) {
        if (attributes_ == null) {
            return "";
        }
        final Attr attr = (Attr) attributes_.getNamedItem(name);
        return attr != null ? attr.getValue() : "";
    }

    @Override
    public Attr getAttributeNode(final String name) {
        return attributes_ != null ? (Attr) attributes_.getNamedItem(name) : null;
    }

    @Override
    public NodeList getElementsByTagName(final String tagname) {
        return new DeepNodeListImpl(this, tagname);
    }

    @Override
    public String getTagName() {
        return name_;
    }

    @Override
    public void removeAttribute(final String name) {
        if (attributes_ != null) {
            if (attributes_.internalRemoveNamedItem(name, false) == null) {
                final Attr attr = getAttributeNode(name);
                if (attr != null) {
                    attributes_.removeItem(attr);
                }
            }
        }
    }

    @Override
    public Attr removeAttributeNode(final Attr oldAttr) throws DOMException {
        if (attributes_ == null) {
            throw new DOMException(DOMException.NOT_FOUND_ERR,
                    DOMMessageFormatter.formatMessage("NOT_FOUND_ERR", null));
        }
        return (Attr) attributes_.removeItem(oldAttr);
    }

    @Override
    public void setAttribute(final String name, final String value) {
        AttrImpl attr = getAttributeNode(name) instanceof AttrImpl existing ? existing : null;
        if (attr == null) {
            attr = (AttrImpl) ownerDocument.createAttribute(name);
            attr.setValue(value);
            if (attributes_ == null) {
                attributes_ = new AttributeMap(this);
            }
            attributes_.setNamedItem(attr);
        }
        else {
            attr.setValue(value);
        }
    }

    @Override
    public Attr setAttributeNode(final Attr newAttr) throws DOMException {
        if (attributes_ == null) {
            attributes_ = new AttributeMap(this);
        }
        return (Attr) attributes_.setNamedItem(newAttr);
    }

    @Override
    public String getAttributeNS(final String namespaceURI, final String localName) {
        if (attributes_ == null) {
            return "";
        }
        final Attr attr = getAttributeNodeNS(namespaceURI, localName);
        return attr != null ? attr.getValue() : "";
    }

    @Override
    public void setAttributeNS(final String namespaceURI, final String qualifiedName, final String value) {
        if (qualifiedName == null) {
            throw new DOMException(DOMException.NAMESPACE_ERR,
                    DOMMessageFormatter.formatMessage("NAMESPACE_ERR", null));
        }
        final String local = extractLocalName(qualifiedName);
        AttrImpl attr = attributes_ != null
                ? (AttrImpl) getAttributeNodeNS(namespaceURI, local) : null;
        if (attr == null) {
            attr = (AttrImpl) ownerDocument.createAttributeNS(namespaceURI, qualifiedName);
            attr.setValue(value);
            if (attributes_ == null) {
                attributes_ = new AttributeMap(this);
            }
            attributes_.setNamedItemNS(attr);
        }
        else {
            if (attr instanceof AttrNSImpl attrNS && !qualifiedName.equals(attr.getNodeName())) {
                final int colon = qualifiedName.indexOf(':');
                attrNS.setPrefix(colon < 0 ? null : qualifiedName.substring(0, colon));
                if (attributes_ != null) {
                    attributes_.markNameCase(qualifiedName);
                }
            }
            attr.setValue(value);
        }
    }

    @Override
    public void removeAttributeNS(final String namespaceURI, final String localName) {
        if (attributes_ != null) {
            if (attributes_.internalRemoveNamedItemNS(namespaceURI, localName, false) == null) {
                final Attr attr = getAttributeNodeNS(namespaceURI, localName);
                if (attr != null) {
                    attributes_.removeItem(attr);
                }
            }
        }
    }

    @Override
    public Attr getAttributeNodeNS(final String namespaceURI, final String localName) {
        return attributes_ != null ? (Attr) attributes_.getNamedItemNS(namespaceURI, localName) : null;
    }

    @Override
    public Attr setAttributeNodeNS(final Attr newAttr) throws DOMException {
        if (attributes_ == null) {
            attributes_ = new AttributeMap(this);
        }
        return (Attr) attributes_.setNamedItemNS(newAttr);
    }

    @Override
    public boolean hasAttributes() {
        return attributes_ != null && attributes_.getLength() > 0;
    }

    @Override
    public boolean hasAttribute(final String name) {
        return getAttributeNode(name) != null;
    }

    @Override
    public boolean hasAttributeNS(final String namespaceURI, final String localName) {
        return getAttributeNodeNS(namespaceURI, localName) != null;
    }

    @Override
    public NodeList getElementsByTagNameNS(final String namespaceURI, final String localName) {
        return new DeepNodeListImpl(this, namespaceURI, localName);
    }

    @Override
    public boolean isEqualNode(final Node arg) {
        if (!super.isEqualNode(arg)) {
            return false;
        }
        final boolean hasAttrs = hasAttributes();
        if (hasAttrs != arg.hasAttributes()) {
            return false;
        }
        if (hasAttrs) {
            final NamedNodeMap otherAttrs = arg.getAttributes();
            final int len = attributes_.getLength();
            if (len != otherAttrs.getLength()) {
                return false;
            }
            for (int i = 0; i < len; i++) {
                final Node a1 = attributes_.item(i);
                final Node a2 = a1.getLocalName() != null
                        ? otherAttrs.getNamedItemNS(a1.getNamespaceURI(), a1.getLocalName())
                        : otherAttrs.getNamedItem(a1.getNodeName());
                if (a2 == null || !a1.isEqualNode(a2)) {
                    return false;
                }
            }
        }
        return true;
    }

    @Override
    public void setIdAttributeNode(final Attr idAttr, final boolean isId) {
        final AttrImpl attr = (AttrImpl) idAttr;
        if (attr.getOwnerElement() != this) {
            throw new DOMException(DOMException.NOT_FOUND_ERR,
                    DOMMessageFormatter.formatMessage("NOT_FOUND_ERR", null));
        }
        if (isId != attr.isIdAttribute()) {
            attr.isIdAttribute(isId);
            if (isId) {
                ownerDocument.putIdentifier(attr.getValue(), this);
            }
            else {
                ownerDocument.removeIdentifier(attr.getValue());
            }
        }
    }

    @Override
    public void setIdAttribute(final String name, final boolean isId) {
        final Attr attr = getAttributeNode(name);
        if (attr == null) {
            throw new DOMException(DOMException.NOT_FOUND_ERR,
                    DOMMessageFormatter.formatMessage("NOT_FOUND_ERR", null));
        }
        setIdAttributeNode(attr, isId);
    }

    @Override
    public void setIdAttributeNS(final String namespaceURI, final String localName, final boolean isId) {
        final Attr attr = getAttributeNodeNS(namespaceURI, localName);
        if (attr == null) {
            throw new DOMException(DOMException.NOT_FOUND_ERR,
                    DOMMessageFormatter.formatMessage("NOT_FOUND_ERR", null));
        }
        setIdAttributeNode(attr, isId);
    }

    @Override
    public String getTypeName() {
        return null;
    }

    @Override
    public String getTypeNamespace() {
        return null;
    }

    @Override
    public boolean isDerivedFrom(final String typeNamespaceArg, final String typeNameArg, final int derivationMethod) {
        return false;
    }

    @Override
    public TypeInfo getSchemaTypeInfo() {
        return this;
    }

    @Override
    void normalizeNode() {
        super.normalizeNode();
        if (attributes_ != null) {
            final int len = attributes_.getLength();
            for (int i = 0; i < len; i++) {
                attributes_.item(i).normalize();
            }
        }
    }

    void moveSpecifiedAttributes(final ElementImpl el) {
        if (el.attributes_ != null) {
            if (attributes_ == null) {
                attributes_ = new AttributeMap(this);
            }
            attributes_.moveSpecifiedAttributes(el.attributes_);
        }
    }

    private static String extractLocalName(final String qualifiedName) {
        final int colon = qualifiedName.indexOf(':');
        return colon < 0 ? qualifiedName : qualifiedName.substring(colon + 1);
    }
}
