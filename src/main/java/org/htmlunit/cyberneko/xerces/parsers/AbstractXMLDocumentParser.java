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
package org.htmlunit.cyberneko.xerces.parsers;

import java.io.IOException;

import org.htmlunit.cyberneko.xerces.xni.Augmentations;
import org.htmlunit.cyberneko.xerces.xni.NamespaceContext;
import org.htmlunit.cyberneko.xerces.xni.QName;
import org.htmlunit.cyberneko.xerces.xni.XMLAttributes;
import org.htmlunit.cyberneko.xerces.xni.XMLDocumentHandler;
import org.htmlunit.cyberneko.xerces.xni.XMLLocator;
import org.htmlunit.cyberneko.xerces.xni.XMLString;
import org.htmlunit.cyberneko.xerces.xni.XNIException;
import org.htmlunit.cyberneko.xerces.xni.parser.XMLDocumentSource;
import org.htmlunit.cyberneko.xerces.xni.parser.XMLInputSource;
import org.htmlunit.cyberneko.xerces.xni.parser.XMLParserConfiguration;

/**
 * Base class wiring an {@link XMLParserConfiguration} to a subclass {@link XMLDocumentHandler}.
 */
public abstract class AbstractXMLDocumentParser implements XMLDocumentHandler {

    protected static final String ERROR_HANDLER =
            Constants.XERCES_PROPERTY_PREFIX + Constants.ERROR_HANDLER_PROPERTY;

    protected final XMLParserConfiguration parserConfiguration_;

    private XMLDocumentSource documentSource_;

    protected AbstractXMLDocumentParser(final XMLParserConfiguration config) {
        parserConfiguration_ = config;
        parserConfiguration_.addRecognizedProperties(new String[] {ERROR_HANDLER});
        parserConfiguration_.setDocumentHandler(this);
    }

    public void parse(final XMLInputSource inputSource) throws XNIException, IOException {
        reset();
        try {
            parserConfiguration_.parse(inputSource);
        }
        finally {
            postParseCleanup();
        }
    }

    protected void reset() throws XNIException {
        // subclass hook
    }

    void postParseCleanup() {
        // package-private cleanup hook invoked after parse completes or throws
    }

    @Override
    public void startDocument(final XMLLocator locator, final String encoding,
            final NamespaceContext namespaceContext, final Augmentations augs) throws XNIException {
        // default no-op
    }

    @Override
    public void xmlDecl(final String version, final String encoding, final String standalone,
            final Augmentations augs) throws XNIException {
        // default no-op
    }

    @Override
    public void doctypeDecl(final String rootElement, final String publicId, final String systemId,
            final Augmentations augs) throws XNIException {
        // default no-op
    }

    @Override
    public void startElement(final QName element, final XMLAttributes attributes,
            final Augmentations augs) throws XNIException {
        // default no-op
    }

    @Override
    public void emptyElement(final QName element, final XMLAttributes attributes,
            final Augmentations augs) throws XNIException {
        startElement(element, attributes, augs);
        endElement(element, augs);
    }

    @Override
    public void characters(final XMLString text, final Augmentations augs) throws XNIException {
        // default no-op
    }

    @Override
    public void endElement(final QName element, final Augmentations augs) throws XNIException {
        // default no-op
    }

    @Override
    public void startCDATA(final Augmentations augs) throws XNIException {
        // default no-op
    }

    @Override
    public void endCDATA(final Augmentations augs) throws XNIException {
        // default no-op
    }

    @Override
    public void endDocument(final Augmentations augs) throws XNIException {
        // default no-op
    }

    @Override
    public void comment(final XMLString text, final Augmentations augs) throws XNIException {
        // default no-op
    }

    @Override
    public void processingInstruction(final String target, final XMLString data,
            final Augmentations augs) throws XNIException {
        // default no-op
    }

    @Override
    public void setDocumentSource(final XMLDocumentSource source) {
        documentSource_ = source;
    }

    @Override
    public XMLDocumentSource getDocumentSource() {
        return documentSource_;
    }
}
