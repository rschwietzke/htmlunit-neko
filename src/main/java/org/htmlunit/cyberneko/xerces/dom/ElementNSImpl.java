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

import org.w3c.dom.Attr;
import org.w3c.dom.DOMException;

/**
 * Namespace-aware DOM element node.
 */
public class ElementNSImpl extends ElementImpl {

    static final String XML_URI = "http://www.w3.org/XML/1998/namespace";

    protected String namespaceURI;
    protected String localName;

    protected ElementNSImpl(final CoreDocumentImpl ownerDocument, final String namespaceURI,
            final String qualifiedName) throws DOMException {
        super(ownerDocument, qualifiedName);
        setName(namespaceURI, qualifiedName);
    }

    protected ElementNSImpl(final CoreDocumentImpl ownerDocument, final String namespaceURI,
            final String qualifiedName, final String localName) throws DOMException {
        super(ownerDocument, qualifiedName);
        this.namespaceURI = namespaceURI != null && namespaceURI.isEmpty() ? null : namespaceURI;
        this.localName = localName;
    }

    void rename(final String namespaceURI, final String qualifiedName) {
        name_ = qualifiedName;
        setName(namespaceURI, qualifiedName);
        changed();
    }

    private void setName(final String namespaceURI, final String qname) {
        this.namespaceURI = namespaceURI != null && namespaceURI.isEmpty() ? null : namespaceURI;
        if (ownerDocument != null && ownerDocument.errorChecking) {
            if (qname == null) {
                throw new DOMException(DOMException.NAMESPACE_ERR,
                        org.htmlunit.cyberneko.xerces.util.DOMMessageFormatter.formatMessage("NAMESPACE_ERR", null));
            }
            final int colon1 = qname.indexOf(':');
            final int colon2 = qname.lastIndexOf(':');
            ownerDocument.checkNamespaceWF(qname, colon1, colon2);
            final String prefix = colon1 < 0 ? null : qname.substring(0, colon1);
            this.localName = colon1 < 0 ? qname : qname.substring(colon2 + 1);
            ownerDocument.checkQName(prefix, this.localName);
            if (prefix != null) {
                ownerDocument.checkDOMNSErr(prefix, this.namespaceURI);
                if ("xml".equals(prefix) && !XML_URI.equals(this.namespaceURI)) {
                    throw new DOMException(DOMException.NAMESPACE_ERR,
                            org.htmlunit.cyberneko.xerces.util.DOMMessageFormatter
                                    .formatMessage("NAMESPACE_ERR", null));
                }
            }
            if ("xmlns".equals(prefix) || "xmlns".equals(qname)
                    || AttrNSImpl.XMLNS_URI.equals(this.namespaceURI)) {
                throw new DOMException(DOMException.NAMESPACE_ERR,
                        org.htmlunit.cyberneko.xerces.util.DOMMessageFormatter.formatMessage("NAMESPACE_ERR", null));
            }
        }
        else if (qname != null) {
            final int colon = qname.indexOf(':');
            this.localName = colon < 0 ? qname : qname.substring(colon + 1);
        }
        else {
            this.localName = null;
        }
    }

    @Override
    public String getNamespaceURI() {
        return namespaceURI;
    }

    @Override
    public String getPrefix() {
        final int colon = name_.indexOf(':');
        return colon < 0 ? null : name_.substring(0, colon);
    }

    @Override
    public void setPrefix(final String prefix) throws DOMException {
        if (ownerDocument != null && ownerDocument.errorChecking && prefix != null && !prefix.isEmpty()) {
            if (namespaceURI == null || prefix.indexOf(':') >= 0) {
                throw new DOMException(DOMException.NAMESPACE_ERR,
                        org.htmlunit.cyberneko.xerces.util.DOMMessageFormatter.formatMessage("NAMESPACE_ERR", null));
            }
            if (!CoreDocumentImpl.isXMLName(prefix, ownerDocument.isXML11Version())) {
                throw new DOMException(DOMException.INVALID_CHARACTER_ERR,
                        org.htmlunit.cyberneko.xerces.util.DOMMessageFormatter
                                .formatMessage("INVALID_CHARACTER_ERR", null));
            }
            if ("xml".equals(prefix) && !XML_URI.equals(namespaceURI)) {
                throw new DOMException(DOMException.NAMESPACE_ERR,
                        org.htmlunit.cyberneko.xerces.util.DOMMessageFormatter.formatMessage("NAMESPACE_ERR", null));
            }
        }
        if (prefix == null || prefix.isEmpty()) {
            name_ = localName;
        }
        else {
            name_ = prefix + ':' + localName;
        }
        changed();
    }

    @Override
    public String getLocalName() {
        return localName;
    }

    @Override
    protected Attr getXMLBaseAttribute() {
        if (attributes_ == null) {
            return null;
        }
        final Attr nsAttr = (Attr) attributes_.getNamedItemNS(XML_URI, "base");
        return nsAttr != null ? nsAttr : (Attr) attributes_.getNamedItem("xml:base");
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
}
