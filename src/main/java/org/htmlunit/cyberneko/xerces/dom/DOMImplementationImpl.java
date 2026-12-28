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
import org.w3c.dom.DOMImplementation;
import org.w3c.dom.Document;
import org.w3c.dom.DocumentType;
import org.w3c.dom.Element;

/**
 * Singleton {@link DOMImplementation} factory for core DOM documents and document types.
 */
public class DOMImplementationImpl implements DOMImplementation {

    private static final DOMImplementationImpl SINGLETON = new DOMImplementationImpl();

    private int docAndDoctypeCounter_;

    public DOMImplementationImpl() {
        // default constructor
    }

    public static DOMImplementation getDOMImplementation() {
        return SINGLETON;
    }

    @Override
    public boolean hasFeature(final String feature, final String version) {
        if (feature == null) {
            return false;
        }
        final String name = feature.startsWith("+") ? feature.substring(1) : feature;
        final boolean anyVersion = version == null || version.isEmpty();
        return "Core".equalsIgnoreCase(name) && (anyVersion || "1.0".equals(version)
                || "2.0".equals(version) || "3.0".equals(version))
                || "XML".equalsIgnoreCase(name) && (anyVersion || "1.0".equals(version)
                        || "2.0".equals(version) || "3.0".equals(version));
    }

    protected CoreDocumentImpl createDocument(final DocumentType doctype) {
        return new DocumentImpl(doctype);
    }

    @Override
    public DocumentType createDocumentType(final String qualifiedName, final String publicID, final String systemID) {
        checkQName(qualifiedName);
        return new DocumentTypeImpl(null, qualifiedName, publicID, systemID);
    }

    final void checkQName(final String qname) {
        if (qname == null || qname.isEmpty()) {
            throw new DOMException(DOMException.INVALID_CHARACTER_ERR,
                    DOMMessageFormatter.formatMessage("INVALID_CHARACTER_ERR", null));
        }
        final int colon = qname.indexOf(':');
        if (colon == 0 || colon == qname.length() - 1 || (colon > 0 && qname.indexOf(':', colon + 1) >= 0)) {
            throw new DOMException(DOMException.NAMESPACE_ERR,
                    DOMMessageFormatter.formatMessage("NAMESPACE_ERR", null));
        }
        if (!CoreDocumentImpl.isXMLName(qname, false)) {
            throw new DOMException(DOMException.INVALID_CHARACTER_ERR,
                    DOMMessageFormatter.formatMessage("INVALID_CHARACTER_ERR", null));
        }
    }

    @Override
    public Document createDocument(final String namespaceURI, final String qualifiedName, final DocumentType doctype)
            throws DOMException {
        if (namespaceURI != null && qualifiedName == null) {
            throw new DOMException(DOMException.NAMESPACE_ERR,
                    DOMMessageFormatter.formatMessage("NAMESPACE_ERR", null));
        }
        if (doctype != null && doctype.getOwnerDocument() != null) {
            throw new DOMException(DOMException.WRONG_DOCUMENT_ERR,
                    DOMMessageFormatter.formatMessage("WRONG_DOCUMENT_ERR", null));
        }
        final CoreDocumentImpl doc = createDocument(doctype);
        if (qualifiedName != null) {
            final Element root = doc.createElementNS(namespaceURI, qualifiedName);
            doc.appendChild(root);
        }
        return doc;
    }

    @Override
    public Object getFeature(final String feature, final String version) {
        return hasFeature(feature, version) ? this : null;
    }

    protected synchronized int assignDocumentNumber() {
        return ++docAndDoctypeCounter_;
    }

    protected synchronized int assignDocTypeNumber() {
        return ++docAndDoctypeCounter_;
    }
}
