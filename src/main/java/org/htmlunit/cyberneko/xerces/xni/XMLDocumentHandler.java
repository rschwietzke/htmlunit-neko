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
package org.htmlunit.cyberneko.xerces.xni;

import org.htmlunit.cyberneko.xerces.xni.parser.XMLDocumentSource;

/**
 * Callback interface receiving structured document events from an XNI parser pipeline.
 */
public interface XMLDocumentHandler {

    /**
     * Signals the start of a document.
     *
     * @param locator document locator
     * @param encoding detected or declared encoding
     * @param namespaceContext active namespace context
     * @param augs optional augmentations
     * @throws XNIException on handler error
     */
    void startDocument(XMLLocator locator, String encoding,
            NamespaceContext namespaceContext, Augmentations augs) throws XNIException;

    /**
     * Signals an XML declaration ({@code <?xml ... ?>}).
     *
     * @param version XML version
     * @param encoding declared encoding
     * @param standalone standalone flag
     * @param augs optional augmentations
     * @throws XNIException on handler error
     */
    void xmlDecl(String version, String encoding, String standalone, Augmentations augs) throws XNIException;

    /**
     * Signals a DOCTYPE declaration.
     *
     * @param rootElement root element name
     * @param publicId public identifier or {@code null}
     * @param systemId system identifier or {@code null}
     * @param augs optional augmentations
     * @throws XNIException on handler error
     */
    void doctypeDecl(String rootElement, String publicId, String systemId, Augmentations augs) throws XNIException;

    /**
     * Signals a comment node.
     *
     * @param text comment text
     * @param augs optional augmentations
     * @throws XNIException on handler error
     */
    void comment(XMLString text, Augmentations augs) throws XNIException;

    /**
     * Signals a processing instruction.
     *
     * @param target PI target
     * @param data PI data
     * @param augs optional augmentations
     * @throws XNIException on handler error
     */
    void processingInstruction(String target, XMLString data, Augmentations augs) throws XNIException;

    /**
     * Signals an opening element tag.
     *
     * @param element element name
     * @param attributes element attributes
     * @param augs optional augmentations
     * @throws XNIException on handler error
     */
    void startElement(QName element, XMLAttributes attributes, Augmentations augs) throws XNIException;

    /**
     * Signals a self-closing or empty element tag.
     *
     * @param element element name
     * @param attributes element attributes
     * @param augs optional augmentations
     * @throws XNIException on handler error
     */
    void emptyElement(QName element, XMLAttributes attributes, Augmentations augs) throws XNIException;

    /**
     * Signals character data.
     *
     * @param text character buffer slice
     * @param augs optional augmentations
     * @throws XNIException on handler error
     */
    void characters(XMLString text, Augmentations augs) throws XNIException;

    /**
     * Signals a closing element tag.
     *
     * @param element element name
     * @param augs optional augmentations
     * @throws XNIException on handler error
     */
    void endElement(QName element, Augmentations augs) throws XNIException;

    /**
     * Signals the beginning of a CDATA section.
     *
     * @param augs optional augmentations
     * @throws XNIException on handler error
     */
    void startCDATA(Augmentations augs) throws XNIException;

    /**
     * Signals the end of a CDATA section.
     *
     * @param augs optional augmentations
     * @throws XNIException on handler error
     */
    void endCDATA(Augmentations augs) throws XNIException;

    /**
     * Signals the end of a document.
     *
     * @param augs optional augmentations
     * @throws XNIException on handler error
     */
    void endDocument(Augmentations augs) throws XNIException;

    /**
     * Sets the upstream source producing events for this handler.
     *
     * @param source upstream document source
     */
    void setDocumentSource(XMLDocumentSource source);

    /**
     * Returns the upstream source producing events for this handler.
     *
     * @return upstream document source or {@code null}
     */
    XMLDocumentSource getDocumentSource();
}
