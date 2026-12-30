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
package org.htmlunit.cyberneko.parsers;

import java.io.IOException;

import org.htmlunit.cyberneko.HTMLConfiguration;
import org.htmlunit.cyberneko.HTMLElementsProvider;
import org.htmlunit.cyberneko.filters.NamespaceBinder;
import org.htmlunit.cyberneko.xerces.dom.CoreDocumentImpl;
import org.htmlunit.cyberneko.xerces.dom.ElementImpl;
import org.htmlunit.cyberneko.xerces.util.ErrorHandlerWrapper;
import org.htmlunit.cyberneko.xerces.xni.Augmentations;
import org.htmlunit.cyberneko.xerces.xni.NamespaceContext;
import org.htmlunit.cyberneko.xerces.xni.QName;
import org.htmlunit.cyberneko.xerces.xni.XMLAttributes;
import org.htmlunit.cyberneko.xerces.xni.XMLDocumentHandler;
import org.htmlunit.cyberneko.xerces.xni.XMLLocator;
import org.htmlunit.cyberneko.xerces.xni.XMLString;
import org.htmlunit.cyberneko.xerces.xni.XNIException;
import org.htmlunit.cyberneko.xerces.xni.parser.XMLConfigurationException;
import org.htmlunit.cyberneko.xerces.xni.parser.XMLDocumentSource;
import org.htmlunit.cyberneko.xerces.xni.parser.XMLErrorHandler;
import org.htmlunit.cyberneko.xerces.xni.parser.XMLInputSource;
import org.htmlunit.cyberneko.xerces.xni.parser.XMLParseException;
import org.htmlunit.cyberneko.xerces.xni.parser.XMLParserConfiguration;
import org.w3c.dom.Document;
import org.w3c.dom.DocumentFragment;
import org.w3c.dom.Element;
import org.w3c.dom.Node;
import org.xml.sax.ErrorHandler;
import org.xml.sax.InputSource;
import org.xml.sax.SAXException;
import org.xml.sax.SAXNotRecognizedException;
import org.xml.sax.SAXNotSupportedException;
import org.xml.sax.SAXParseException;

/**
 * Parser producing W3C {@link DocumentFragment} subtrees from HTML markup.
 */
public class DOMFragmentParser implements XMLDocumentHandler {

    protected static final String[] RECOGNIZED_FEATURES = {
        "http://cyberneko.org/html/features/document-fragment"
    };

    protected static final String ERROR_HANDLER =
            "http://apache.org/xml/properties/internal/error-handler";

    protected static final String[] RECOGNIZED_PROPERTIES = {
        ERROR_HANDLER
    };

    private static final String DOCUMENT_FRAGMENT_FEATURE =
            "http://cyberneko.org/html/features/balance-tags/document-fragment";

    private static final int DIRECT_TEXT_CHUNK_LIMIT = 1024;

    private final XMLParserConfiguration fParserConfiguration_;
    private final XMLString fTextBuffer_ = new XMLString(128);
    private XMLDocumentSource fDocumentSource_;
    private DocumentFragment fDocumentFragment_;
    private Document fDocument_;
    private Node fCurrentNode_;
    private boolean fInCDATASection_;
    private boolean fFirstChunk_;

    public DOMFragmentParser() {
        this(null);
    }

    public DOMFragmentParser(final HTMLElementsProvider htmlElementsProvider) {
        fParserConfiguration_ = htmlElementsProvider != null
                ? new HTMLConfiguration(htmlElementsProvider)
                : new HTMLConfiguration();
        fParserConfiguration_.addRecognizedFeatures(RECOGNIZED_FEATURES);
        fParserConfiguration_.addRecognizedProperties(RECOGNIZED_PROPERTIES);
        fParserConfiguration_.setFeature(DOCUMENT_FRAGMENT_FEATURE, true);
        fParserConfiguration_.setDocumentHandler(this);
    }

    public void parse(final String systemId, final DocumentFragment fragment)
            throws SAXException, IOException {
        parse(new InputSource(systemId), fragment);
    }

    public void parse(final InputSource source, final DocumentFragment fragment)
            throws SAXException, IOException {
        fDocumentFragment_ = fragment;
        fDocument_ = fragment.getOwnerDocument();
        fCurrentNode_ = fragment;
        fInCDATASection_ = false;
        fFirstChunk_ = false;
        fTextBuffer_.clear();
        final CoreDocumentImpl coreDoc = fDocument_ instanceof CoreDocumentImpl c ? c : null;
        final boolean prevErrorChecking = coreDoc != null && coreDoc.getErrorChecking();
        if (coreDoc != null) {
            coreDoc.setErrorChecking(false);
        }
        try {
            final XMLInputSource inputSource = new XMLInputSource(
                    source.getPublicId(), source.getSystemId(), null,
                    source.getByteStream(), source.getEncoding());
            if (source.getCharacterStream() != null) {
                inputSource.setCharacterStream(source.getCharacterStream());
            }
            fParserConfiguration_.parse(inputSource);
        }
        catch (final XMLParseException ex) {
            throw new SAXParseException(ex.getMessage(), ex.getPublicId(), ex.getSystemId(),
                    ex.getLineNumber(), ex.getColumnNumber(), ex);
        }
        catch (final XNIException ex) {
            final Exception cause = ex.getException();
            if (cause instanceof SAXException sax) {
                throw sax;
            }
            throw new SAXException(ex.getMessage(), cause != null ? cause : ex);
        }
        finally {
            if (coreDoc != null) {
                coreDoc.setErrorChecking(prevErrorChecking);
            }
            fTextBuffer_.clear();
            fFirstChunk_ = false;
            fDocumentFragment_ = null;
            fDocument_ = null;
            fCurrentNode_ = null;
        }
    }

    public void setErrorHandler(final ErrorHandler errorHandler) {
        fParserConfiguration_.setErrorHandler(
                errorHandler != null ? new ErrorHandlerWrapper(errorHandler) : null);
    }

    public ErrorHandler getErrorHandler() {
        final XMLErrorHandler handler = fParserConfiguration_.getErrorHandler();
        if (handler instanceof ErrorHandlerWrapper wrapper) {
            return wrapper.getErrorHandler();
        }
        return null;
    }

    public void setFeature(final String featureId, final boolean state)
            throws SAXNotRecognizedException, SAXNotSupportedException {
        try {
            fParserConfiguration_.setFeature(featureId, state);
        }
        catch (final XMLConfigurationException ex) {
            if (ex.getType() == XMLConfigurationException.NOT_RECOGNIZED) {
                throw new SAXNotRecognizedException(ex.getIdentifier());
            }
            throw new SAXNotSupportedException(ex.getIdentifier());
        }
    }

    public boolean getFeature(final String featureId)
            throws SAXNotRecognizedException, SAXNotSupportedException {
        try {
            return fParserConfiguration_.getFeature(featureId);
        }
        catch (final XMLConfigurationException ex) {
            if (ex.getType() == XMLConfigurationException.NOT_RECOGNIZED) {
                throw new SAXNotRecognizedException(ex.getIdentifier());
            }
            throw new SAXNotSupportedException(ex.getIdentifier());
        }
    }

    public void setProperty(final String propertyId, final Object value)
            throws SAXNotRecognizedException, SAXNotSupportedException {
        try {
            fParserConfiguration_.setProperty(propertyId, value);
        }
        catch (final XMLConfigurationException ex) {
            if (ex.getType() == XMLConfigurationException.NOT_RECOGNIZED) {
                throw new SAXNotRecognizedException(ex.getIdentifier());
            }
            throw new SAXNotSupportedException(ex.getIdentifier());
        }
    }

    @Override
    public void startDocument(final XMLLocator locator, final String encoding,
            final NamespaceContext nscontext, final Augmentations augs) throws XNIException {
        fCurrentNode_ = fDocumentFragment_;
        fFirstChunk_ = false;
        fTextBuffer_.clear();
    }

    @Override
    public void xmlDecl(final String version, final String encoding, final String standalone,
            final Augmentations augs) throws XNIException {
        // ignored for fragments
    }

    @Override
    public void doctypeDecl(final String rootElementName, final String publicId, final String systemId,
            final Augmentations augs) throws XNIException {
        // ignored for fragments
    }

    @Override
    public void processingInstruction(final String target, final XMLString data,
            final Augmentations augs) throws XNIException {
        if (fDocument_ == null || fCurrentNode_ == null || target == null || target.isEmpty()
                || data == null || data.length() == 0
                || target.indexOf(':') >= 0 || target.indexOf('\uFFFD') >= 0
                || "base".equalsIgnoreCase(target)) {
            return;
        }
        for (int i = 0; i < data.length(); i++) {
            final char c = data.charAt(i);
            if (c == '\uFFFD' || c < ' ') {
                return;
            }
        }
        flushText();
        fCurrentNode_.appendChild(fDocument_.createProcessingInstruction(target, data.toString()));
    }

    @Override
    public void comment(final XMLString text, final Augmentations augs) throws XNIException {
        if (fDocument_ != null && fCurrentNode_ != null) {
            flushText();
            fCurrentNode_.appendChild(fDocument_.createComment(text.toString()));
        }
    }

    @Override
    public void startElement(final QName element, final XMLAttributes attrs,
            final Augmentations augs) throws XNIException {
        if (fDocument_ == null || fCurrentNode_ == null) {
            return;
        }
        flushText();
        final String elemUri = element.getUri();
        final Element el = elemUri != null && !elemUri.isEmpty()
                ? fDocument_.createElementNS(elemUri, element.getRawname())
                : fDocument_.createElement(element.getRawname());
        if (attrs != null) {
            final int count = attrs.getLength();
            if (count > 0) {
                if (el instanceof ElementImpl elemImpl) {
                    elemImpl.ensureAttributeCapacity(count);
                }
                for (int i = 0; i < count; i++) {
                    final String uri = attrs.getURI(i);
                    final String qname = attrs.getQName(i);
                    final String val = attrs.getValue(i);
                    if (uri != null && !uri.isEmpty()
                            && !NamespaceBinder.XMLNS_URI.equals(uri)
                            && !NamespaceBinder.XML_URI.equals(uri)) {
                        el.setAttributeNS(uri, qname, val);
                    }
                    else {
                        el.setAttribute(qname, val);
                    }
                }
            }
        }
        fCurrentNode_.appendChild(el);
        fCurrentNode_ = el;
    }

    @Override
    public void emptyElement(final QName element, final XMLAttributes attrs,
            final Augmentations augs) throws XNIException {
        startElement(element, attrs, augs);
        endElement(element, augs);
    }

    @Override
    public void characters(final XMLString text, final Augmentations augs) throws XNIException {
        if (fDocument_ == null || fCurrentNode_ == null || text == null || text.length() == 0) {
            return;
        }
        if (fInCDATASection_) {
            fTextBuffer_.append(text);
            return;
        }
        if (fTextBuffer_.length() > 0) {
            fTextBuffer_.append(text);
            return;
        }
        final Node last = fCurrentNode_.getLastChild();
        if (last != null && last.getNodeType() == Node.TEXT_NODE) {
            final String prev = last.getNodeValue();
            if (prev != null && !prev.isEmpty()) {
                fTextBuffer_.append(prev);
                last.setNodeValue("");
            }
            fTextBuffer_.append(text);
            fFirstChunk_ = false;
        }
        else if (text.length() < DIRECT_TEXT_CHUNK_LIMIT) {
            fCurrentNode_.appendChild(fDocument_.createTextNode(text.toString()));
            fFirstChunk_ = true;
        }
        else {
            fTextBuffer_.append(text);
            fFirstChunk_ = false;
        }
    }

    @Override
    public void startCDATA(final Augmentations augs) throws XNIException {
        flushText();
        fInCDATASection_ = true;
    }

    @Override
    public void endCDATA(final Augmentations augs) throws XNIException {
        flushText();
        fInCDATASection_ = false;
    }

    @Override
    public void endElement(final QName element, final Augmentations augs) throws XNIException {
        flushText();
        if (fCurrentNode_ != null && fCurrentNode_ != fDocumentFragment_) {
            final Node parent = fCurrentNode_.getParentNode();
            if (parent != null) {
                fCurrentNode_ = parent;
            }
        }
    }

    @Override
    public void endDocument(final Augmentations augs) throws XNIException {
        flushText();
    }

    private void flushText() {
        fFirstChunk_ = false;
        if (fTextBuffer_.length() > 0 && fDocument_ != null && fCurrentNode_ != null) {
            final String value = fTextBuffer_.toString();
            fTextBuffer_.clear();
            final Node last = fCurrentNode_.getLastChild();
            if (fInCDATASection_) {
                if (last != null && last.getNodeType() == Node.CDATA_SECTION_NODE) {
                    final String prev = last.getNodeValue();
                    last.setNodeValue(prev == null || prev.isEmpty() ? value : prev + value);
                }
                else {
                    fCurrentNode_.appendChild(fDocument_.createCDATASection(value));
                }
            }
            else if (last != null && last.getNodeType() == Node.TEXT_NODE) {
                final String prev = last.getNodeValue();
                last.setNodeValue(prev == null || prev.isEmpty() ? value : prev + value);
            }
            else {
                fCurrentNode_.appendChild(fDocument_.createTextNode(value));
            }
        }
    }

    public XMLParserConfiguration getXMLParserConfiguration() {
        return fParserConfiguration_;
    }

    @Override
    public void setDocumentSource(final XMLDocumentSource source) {
        fDocumentSource_ = source;
    }

    @Override
    public XMLDocumentSource getDocumentSource() {
        return fDocumentSource_;
    }
}
