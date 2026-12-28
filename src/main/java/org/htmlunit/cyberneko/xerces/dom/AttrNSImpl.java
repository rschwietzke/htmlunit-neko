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

import org.w3c.dom.DOMException;

/**
 * Namespace-aware DOM attribute node.
 */
public class AttrNSImpl extends AttrImpl {

    static final String XMLNS_URI = "http://www.w3.org/2000/xmlns/";
    static final String XML_URI = "http://www.w3.org/XML/1998/namespace";

    private String namespaceURI_;
    private String localName_;

    protected AttrNSImpl(final CoreDocumentImpl ownerDocument, final String namespaceURI, final String qualifiedName) {
        super(ownerDocument, qualifiedName);
        setName(namespaceURI, qualifiedName);
    }

    public AttrNSImpl(final CoreDocumentImpl ownerDocument, final String namespaceURI,
            final String qualifiedName, final String localName) {
        super(ownerDocument, qualifiedName);
        namespaceURI_ = namespaceURI != null && namespaceURI.isEmpty() ? null : namespaceURI;
        localName_ = localName;
    }

    void rename(final String namespaceURI, final String qualifiedName) {
        name = qualifiedName;
        setName(namespaceURI, qualifiedName);
        changed();
    }

    private void setName(final String namespaceURI, final String qname) {
        final CoreDocumentImpl doc = ownerDocument();
        namespaceURI_ = namespaceURI != null && namespaceURI.isEmpty() ? null : namespaceURI;
        if (doc != null && doc.errorChecking) {
            if (qname == null) {
                throw new DOMException(DOMException.NAMESPACE_ERR,
                        org.htmlunit.cyberneko.xerces.util.DOMMessageFormatter.formatMessage("NAMESPACE_ERR", null));
            }
            final int colon1 = qname.indexOf(':');
            final int colon2 = qname.lastIndexOf(':');
            doc.checkNamespaceWF(qname, colon1, colon2);
            final String prefix = colon1 < 0 ? null : qname.substring(0, colon1);
            localName_ = colon1 < 0 ? qname : qname.substring(colon2 + 1);
            doc.checkQName(prefix, localName_);
            if (prefix != null) {
                doc.checkDOMNSErr(prefix, namespaceURI_);
                if ("xml".equals(prefix) && !XML_URI.equals(namespaceURI_)) {
                    throw new DOMException(DOMException.NAMESPACE_ERR,
                            org.htmlunit.cyberneko.xerces.util.DOMMessageFormatter
                                    .formatMessage("NAMESPACE_ERR", null));
                }
                if ("xmlns".equals(prefix) && !XMLNS_URI.equals(namespaceURI_)) {
                    throw new DOMException(DOMException.NAMESPACE_ERR,
                            org.htmlunit.cyberneko.xerces.util.DOMMessageFormatter
                                    .formatMessage("NAMESPACE_ERR", null));
                }
            }
            else if ("xmlns".equals(qname) && !XMLNS_URI.equals(namespaceURI_)) {
                throw new DOMException(DOMException.NAMESPACE_ERR,
                        org.htmlunit.cyberneko.xerces.util.DOMMessageFormatter.formatMessage("NAMESPACE_ERR", null));
            }
            if (XMLNS_URI.equals(namespaceURI_) && !"xmlns".equals(prefix) && !"xmlns".equals(qname)) {
                throw new DOMException(DOMException.NAMESPACE_ERR,
                        org.htmlunit.cyberneko.xerces.util.DOMMessageFormatter.formatMessage("NAMESPACE_ERR", null));
            }
        }
        else if (qname != null) {
            final int colon = qname.indexOf(':');
            localName_ = colon < 0 ? qname : qname.substring(colon + 1);
        }
        else {
            localName_ = null;
        }
    }

    @Override
    public String getNamespaceURI() {
        return namespaceURI_;
    }

    @Override
    public String getPrefix() {
        final int colon = name.indexOf(':');
        return colon < 0 ? null : name.substring(0, colon);
    }

    @Override
    public void setPrefix(final String prefix) throws DOMException {
        final CoreDocumentImpl doc = ownerDocument();
        if (doc != null && doc.errorChecking) {
            if (prefix != null && !prefix.isEmpty()) {
                if (namespaceURI_ == null || prefix.indexOf(':') >= 0) {
                    throw new DOMException(DOMException.NAMESPACE_ERR,
                            org.htmlunit.cyberneko.xerces.util.DOMMessageFormatter
                                    .formatMessage("NAMESPACE_ERR", null));
                }
                if (!CoreDocumentImpl.isXMLName(prefix, doc.isXML11Version())) {
                    throw new DOMException(DOMException.INVALID_CHARACTER_ERR,
                            org.htmlunit.cyberneko.xerces.util.DOMMessageFormatter
                                    .formatMessage("INVALID_CHARACTER_ERR", null));
                }
                if (("xml".equals(prefix) && !XML_URI.equals(namespaceURI_))
                        || ("xmlns".equals(prefix) && !XMLNS_URI.equals(namespaceURI_))
                        || "xmlns".equals(name)) {
                    throw new DOMException(DOMException.NAMESPACE_ERR,
                            org.htmlunit.cyberneko.xerces.util.DOMMessageFormatter
                                    .formatMessage("NAMESPACE_ERR", null));
                }
            }
            else if ("xmlns".equals(name)) {
                throw new DOMException(DOMException.NAMESPACE_ERR,
                        org.htmlunit.cyberneko.xerces.util.DOMMessageFormatter.formatMessage("NAMESPACE_ERR", null));
            }
        }
        final ElementImpl owner = getOwnerElement() instanceof ElementImpl el ? el : null;
        if (owner != null && owner.attributes_ != null) {
            owner.attributes_.removeItem(this);
        }
        if (prefix == null || prefix.isEmpty()) {
            name = localName_;
        }
        else {
            name = prefix + ':' + localName_;
        }
        if (owner != null && owner.attributes_ != null) {
            owner.attributes_.setNamedItemNS(this);
        }
        changed();
    }

    @Override
    public String getLocalName() {
        return localName_;
    }

    @Override
    public boolean isDerivedFrom(final String typeNamespaceArg, final String typeNameArg, final int derivationMethod) {
        return false;
    }
}
