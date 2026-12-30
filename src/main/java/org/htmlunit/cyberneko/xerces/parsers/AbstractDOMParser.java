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
import java.lang.reflect.InvocationTargetException;
import java.util.Stack;

import org.htmlunit.cyberneko.xerces.dom.AttrImpl;
import org.htmlunit.cyberneko.xerces.dom.CoreDocumentImpl;
import org.htmlunit.cyberneko.xerces.dom.DocumentImpl;
import org.htmlunit.cyberneko.xerces.dom.ElementImpl;
import org.htmlunit.cyberneko.xerces.util.DOMMessageFormatter;
import org.htmlunit.cyberneko.xerces.util.ErrorHandlerWrapper;
import org.htmlunit.cyberneko.xerces.util.SAXMessageFormatter;
import org.htmlunit.cyberneko.xerces.xni.Augmentations;
import org.htmlunit.cyberneko.xerces.xni.NamespaceContext;
import org.htmlunit.cyberneko.xerces.xni.QName;
import org.htmlunit.cyberneko.xerces.xni.XMLAttributes;
import org.htmlunit.cyberneko.xerces.xni.XMLLocator;
import org.htmlunit.cyberneko.xerces.xni.XMLString;
import org.htmlunit.cyberneko.xerces.xni.XNIException;
import org.htmlunit.cyberneko.xerces.xni.parser.XMLConfigurationException;
import org.htmlunit.cyberneko.xerces.xni.parser.XMLErrorHandler;
import org.htmlunit.cyberneko.xerces.xni.parser.XMLInputSource;
import org.htmlunit.cyberneko.xerces.xni.parser.XMLParseException;
import org.htmlunit.cyberneko.xerces.xni.parser.XMLParserConfiguration;
import org.w3c.dom.Attr;
import org.w3c.dom.CDATASection;
import org.w3c.dom.Comment;
import org.w3c.dom.Document;
import org.w3c.dom.DocumentType;
import org.w3c.dom.Element;
import org.w3c.dom.Node;
import org.w3c.dom.ProcessingInstruction;
import org.w3c.dom.Text;
import org.xml.sax.ErrorHandler;
import org.xml.sax.InputSource;
import org.xml.sax.SAXException;
import org.xml.sax.SAXNotRecognizedException;
import org.xml.sax.SAXNotSupportedException;
import org.xml.sax.SAXParseException;

/**
 * XNI-to-DOM parser bridge constructing compact Xerces-compatible DOM trees with batched text
 * buffering so adjacent character chunks collapse into a single {@link Text} node.
 */
public class AbstractDOMParser extends AbstractXMLDocumentParser {

    protected static final String NAMESPACES = Constants.SAX_FEATURE_PREFIX + Constants.NAMESPACES_FEATURE;
    protected static final String INCLUDE_COMMENTS_FEATURE =
            Constants.XERCES_FEATURE_PREFIX + Constants.INCLUDE_COMMENTS_FEATURE;
    protected static final String CREATE_CDATA_NODES_FEATURE =
            Constants.XERCES_FEATURE_PREFIX + Constants.CREATE_CDATA_NODES_FEATURE;

    protected boolean fIncludeComments = true;
    protected boolean fCreateCDATANodes = true;
    protected Document fDocument;
    protected CoreDocumentImpl fDocumentImpl;
    protected Class<? extends DocumentImpl> fDocumentClass;
    protected DocumentType fDocumentType;
    protected Node fCurrentNode;
    protected CDATASection fCurrentCDATASection;
    protected final XMLString fStringBuffer = new XMLString(128);
    protected boolean fNamespaceAware;
    protected boolean fInCDATASection;
    protected boolean fFirstChunk;
    protected final Stack<String> fBaseURIStack = new Stack<>();

    private XMLLocator locator_;
    private boolean prevErrorChecking_;
    private java.lang.reflect.Constructor<? extends DocumentImpl> fDocumentConstructor_;

    protected AbstractDOMParser(final XMLParserConfiguration config,
            final Class<? extends DocumentImpl> documentClass) {
        super(config);
        config.addRecognizedFeatures(new String[] {NAMESPACES, INCLUDE_COMMENTS_FEATURE, CREATE_CDATA_NODES_FEATURE});
        config.setFeature(INCLUDE_COMMENTS_FEATURE, true);
        config.setFeature(CREATE_CDATA_NODES_FEATURE, true);
        setDocumentClass(documentClass);
    }

    protected void setDocumentClass(final Class<? extends DocumentImpl> documentClass) {
        fDocumentClass = documentClass != null ? documentClass : DocumentImpl.class;
        if (fDocumentClass == DocumentImpl.class) {
            fDocumentConstructor_ = null;
            return;
        }
        try {
            fDocumentConstructor_ = fDocumentClass.getConstructor();
        }
        catch (final NoSuchMethodException ignored) {
            try {
                fDocumentConstructor_ = fDocumentClass.getDeclaredConstructor();
            }
            catch (final NoSuchMethodException ex) {
                fDocumentConstructor_ = null;
            }
        }
    }

    public Document getDocument() {
        return fDocument;
    }

    @Override
    public void reset() throws XNIException {
        super.reset();
        fDocument = null;
        fDocumentImpl = null;
        fDocumentType = null;
        fCurrentNode = null;
        fCurrentCDATASection = null;
        fStringBuffer.clear();
        fInCDATASection = false;
        fFirstChunk = false;
        fBaseURIStack.clear();
        locator_ = null;
        fIncludeComments = parserConfiguration_.getFeature(INCLUDE_COMMENTS_FEATURE);
        fCreateCDATANodes = parserConfiguration_.getFeature(CREATE_CDATA_NODES_FEATURE);
        fNamespaceAware = parserConfiguration_.getFeature(NAMESPACES);
    }

    @Override
    public void startDocument(final XMLLocator locator, final String encoding,
            final NamespaceContext namespaceContext, final Augmentations augs) throws XNIException {
        locator_ = locator;
        if (fDocumentClass == DocumentImpl.class) {
            fDocumentImpl = new DocumentImpl();
        }
        else {
            try {
                if (fDocumentConstructor_ == null
                        || fDocumentConstructor_.getDeclaringClass() != fDocumentClass) {
                    try {
                        fDocumentConstructor_ = fDocumentClass.getConstructor();
                    }
                    catch (final NoSuchMethodException ignored) {
                        fDocumentConstructor_ = fDocumentClass.getDeclaredConstructor();
                    }
                }
                fDocumentImpl = fDocumentConstructor_.newInstance();
            }
            catch (final InstantiationException | IllegalAccessException
                    | InvocationTargetException | NoSuchMethodException e) {
                throw new IllegalStateException(
                        DOMMessageFormatter.formatMessage("CannotCreateDocumentClass",
                                new Object[] {fDocumentClass.getName()}), e);
            }
        }
        fDocument = fDocumentImpl;
        fCurrentNode = fDocument;
        prevErrorChecking_ = fDocumentImpl.getErrorChecking();
        fDocumentImpl.setErrorChecking(false);
        fDocumentImpl.setInputEncoding(encoding);
        if (locator != null) {
            fDocumentImpl.setDocumentURI(locator.getSystemId());
            fBaseURIStack.push(locator.getSystemId());
        }
    }

    @Override
    public void xmlDecl(final String version, final String encoding, final String standalone,
            final Augmentations augs) throws XNIException {
        if (fDocumentImpl != null) {
            if (version != null) {
                fDocumentImpl.setXmlVersion(version);
            }
            if (encoding != null) {
                fDocumentImpl.setXmlEncoding(encoding);
            }
            fDocumentImpl.setXmlStandalone("yes".equals(standalone));
        }
    }

    @Override
    public void doctypeDecl(final String rootElement, final String publicId, final String systemId,
            final Augmentations augs) throws XNIException {
        if (fDocumentImpl != null) {
            fDocumentType = fDocumentImpl.createDocumentType(rootElement, publicId, systemId);
            fDocumentImpl.appendChild(fDocumentType);
        }
    }

    @Override
    public void comment(final XMLString text, final Augmentations augs) throws XNIException {
        if (!fIncludeComments) {
            return;
        }
        setCharacterData(false);
        final Comment comment = fDocumentImpl.createComment(text.toString());
        fCurrentNode.appendChild(comment);
    }

    @Override
    public void processingInstruction(final String target, final XMLString data,
            final Augmentations augs) throws XNIException {
        setCharacterData(false);
        final ProcessingInstruction pi = fDocumentImpl.createProcessingInstruction(
                target, data != null ? data.toString() : "");
        fCurrentNode.appendChild(pi);
    }

    @Override
    public void startElement(final QName element, final XMLAttributes attributes,
            final Augmentations augs) throws XNIException {
        setCharacterData(false);
        final Element el = createElementNode(element);
        final int attrCount = attributes != null ? attributes.getLength() : 0;
        if (attrCount > 0) {
            if (el instanceof ElementImpl elemImpl) {
                elemImpl.ensureAttributeCapacity(attrCount);
            }
            for (int i = 0; i < attrCount; i++) {
                final QName attrName = attributes.getName(i);
                final Attr attr = createAttrNode(attrName);
                attr.setValue(attributes.getValue(i));
                if (attr instanceof AttrImpl attrImpl) {
                    attrImpl.setSpecified(attributes.isSpecified(i));
                }
                if (fNamespaceAware && attrName.getUri() != null) {
                    el.setAttributeNodeNS(attr);
                }
                else {
                    el.setAttributeNode(attr);
                }
            }
        }
        fCurrentNode.appendChild(el);
        fCurrentNode = el;
    }

    @Override
    public void emptyElement(final QName element, final XMLAttributes attributes,
            final Augmentations augs) throws XNIException {
        startElement(element, attributes, augs);
        endElement(element, augs);
    }

    @Override
    public void characters(final XMLString text, final Augmentations augs) throws XNIException {
        final int len = text.length();
        if (len == 0) {
            return;
        }
        if (fInCDATASection && fCreateCDATANodes) {
            fStringBuffer.append(text);
            return;
        }
        if (!fFirstChunk && fStringBuffer.length() > 0) {
            fStringBuffer.append(text);
            return;
        }
        final Node lastChild = fCurrentNode != null ? fCurrentNode.getLastChild() : null;
        if (fFirstChunk && lastChild instanceof Text textNode) {
            fStringBuffer.clear();
            fStringBuffer.append(textNode.getNodeValue());
            fStringBuffer.append(text);
            textNode.setNodeValue("");
            fFirstChunk = false;
        }
        else if (fCurrentNode != null) {
            // Buffer full-sized scanner chunks directly so multi-chunk <script>/<style>/prose runs
            // avoid allocating and immediately discarding an initial 2 KB String.
            if (len >= 1024 && fCurrentNode != fDocument) {
                fStringBuffer.append(text);
                fFirstChunk = false;
            }
            else {
                fCurrentNode.appendChild(fDocumentImpl.createTextNode(text.toString()));
                fFirstChunk = true;
            }
        }
    }

    @Override
    public void endElement(final QName element, final Augmentations augs) throws XNIException {
        setCharacterData(false);
        if (fCurrentNode != null && fCurrentNode != fDocument) {
            fCurrentNode = fCurrentNode.getParentNode();
        }
    }

    @Override
    public void startCDATA(final Augmentations augs) throws XNIException {
        if (fCreateCDATANodes) {
            setCharacterData(false);
        }
        fInCDATASection = true;
        fCurrentCDATASection = null;
    }

    @Override
    public void endCDATA(final Augmentations augs) throws XNIException {
        if (fCreateCDATANodes) {
            if (fCurrentCDATASection == null) {
                final CDATASection cdata = fDocumentImpl.createCDATASection(fStringBuffer.toString());
                fStringBuffer.clear();
                fCurrentNode.appendChild(cdata);
            }
            else {
                setCharacterData(false);
            }
        }
        fInCDATASection = false;
        fCurrentCDATASection = null;
    }

    @Override
    public void endDocument(final Augmentations augs) throws XNIException {
        if (fCurrentNode != null && fCurrentNode != fDocument) {
            setCharacterData(false);
        }
        fStringBuffer.clear();
        fFirstChunk = false;
        fInCDATASection = false;
        fCurrentCDATASection = null;
        if (fDocumentImpl != null) {
            fDocumentImpl.setErrorChecking(prevErrorChecking_);
        }
        fCurrentNode = null;
        fBaseURIStack.clear();
        locator_ = null;
    }

    @Override
    void postParseCleanup() {
        fStringBuffer.clear();
        fFirstChunk = false;
        fInCDATASection = false;
        fCurrentCDATASection = null;
        if (fDocumentImpl != null && fCurrentNode != null) {
            fDocumentImpl.setErrorChecking(prevErrorChecking_);
        }
        fCurrentNode = null;
        fBaseURIStack.clear();
        locator_ = null;
    }

    protected final void handleBaseURI(final Node node) {
        if (locator_ != null && node.getNodeType() == Node.ELEMENT_NODE) {
            final String base = locator_.getBaseSystemId();
            if (base != null && !base.isEmpty()) {
                fBaseURIStack.push(base);
            }
        }
    }

    protected Element createElementNode(final QName element) {
        if (fNamespaceAware && element.getUri() != null) {
            return fDocumentImpl.createElementNS(element.getUri(), element.getRawname(), element.getLocalpart());
        }
        return fDocumentImpl.createElement(element.getRawname());
    }

    protected Attr createAttrNode(final QName attrQName) {
        if (fNamespaceAware && attrQName.getUri() != null) {
            return fDocumentImpl.createAttributeNS(
                    attrQName.getUri(), attrQName.getRawname(), attrQName.getLocalpart());
        }
        return fDocumentImpl.createAttribute(attrQName.getRawname());
    }

    protected void setCharacterData(final boolean sawChars) {
        fFirstChunk = false;
        if (!sawChars && fStringBuffer.length() > 0 && fCurrentNode != null) {
            final String value = fStringBuffer.toString();
            fStringBuffer.clear();
            if (fInCDATASection && fCreateCDATANodes) {
                if (fCurrentCDATASection == null) {
                    fCurrentCDATASection = fDocumentImpl.createCDATASection(value);
                    fCurrentNode.appendChild(fCurrentCDATASection);
                }
                else {
                    final String prev = fCurrentCDATASection.getNodeValue();
                    fCurrentCDATASection.setNodeValue(prev == null || prev.isEmpty() ? value : prev + value);
                }
            }
            else {
                final Node lastChild = fCurrentNode.getLastChild();
                if (lastChild instanceof Text textNode) {
                    final String prev = textNode.getNodeValue();
                    textNode.setNodeValue(prev == null || prev.isEmpty() ? value : prev + value);
                }
                else {
                    fCurrentNode.appendChild(fDocumentImpl.createTextNode(value));
                }
            }
        }
    }

    public void parse(final String systemId) throws SAXException, IOException {
        parse(new InputSource(systemId));
    }

    public void parse(final InputSource inputSource) throws SAXException, IOException {
        try {
            final XMLInputSource xniSource;
            if (inputSource.getCharacterStream() != null) {
                xniSource = new XMLInputSource(inputSource.getPublicId(), inputSource.getSystemId(), null,
                        inputSource.getCharacterStream(), inputSource.getEncoding());
            }
            else if (inputSource.getByteStream() != null) {
                xniSource = new XMLInputSource(inputSource.getPublicId(), inputSource.getSystemId(), null,
                        inputSource.getByteStream(), inputSource.getEncoding());
            }
            else {
                xniSource = new XMLInputSource(inputSource.getPublicId(), inputSource.getSystemId(), null);
                if (inputSource.getEncoding() != null) {
                    xniSource.setEncoding(inputSource.getEncoding());
                }
            }
            parse(xniSource);
        }
        catch (final XMLParseException e) {
            throw new SAXParseException(e.getMessage(), e.getPublicId(), e.getSystemId(),
                    e.getLineNumber(), e.getColumnNumber(), e.getException());
        }
        catch (final XNIException e) {
            final Exception inner = e.getException();
            if (inner instanceof SAXException sax) {
                throw sax;
            }
            throw new SAXException(e.getMessage(), inner);
        }
    }

    public void setErrorHandler(final ErrorHandler errorHandler) {
        parserConfiguration_.setErrorHandler(errorHandler != null ? new ErrorHandlerWrapper(errorHandler) : null);
    }

    public ErrorHandler getErrorHandler() {
        final XMLErrorHandler handler = parserConfiguration_.getErrorHandler();
        return handler instanceof ErrorHandlerWrapper wrapper ? wrapper.getErrorHandler() : null;
    }

    public void setFeature(final String featureId, final boolean state)
            throws SAXNotRecognizedException, SAXNotSupportedException {
        try {
            parserConfiguration_.setFeature(featureId, state);
        }
        catch (final XMLConfigurationException e) {
            final String id = e.getIdentifier();
            if (e.getType() == XMLConfigurationException.NOT_RECOGNIZED) {
                throw new SAXNotRecognizedException(
                        SAXMessageFormatter.formatMessage("feature-not-recognized", new Object[] {id}));
            }
            throw new SAXNotSupportedException(
                    SAXMessageFormatter.formatMessage("feature-not-supported", new Object[] {id}));
        }
    }

    public boolean getFeature(final String featureId) throws SAXNotRecognizedException, SAXNotSupportedException {
        try {
            return parserConfiguration_.getFeature(featureId);
        }
        catch (final XMLConfigurationException e) {
            final String id = e.getIdentifier();
            if (e.getType() == XMLConfigurationException.NOT_RECOGNIZED) {
                throw new SAXNotRecognizedException(
                        SAXMessageFormatter.formatMessage("feature-not-recognized", new Object[] {id}));
            }
            throw new SAXNotSupportedException(
                    SAXMessageFormatter.formatMessage("feature-not-supported", new Object[] {id}));
        }
    }

    public void setProperty(final String propertyId, final Object value)
            throws SAXNotRecognizedException, SAXNotSupportedException {
        try {
            parserConfiguration_.setProperty(propertyId, value);
        }
        catch (final XMLConfigurationException e) {
            final String id = e.getIdentifier();
            if (e.getType() == XMLConfigurationException.NOT_RECOGNIZED) {
                throw new SAXNotRecognizedException(
                        SAXMessageFormatter.formatMessage("property-not-recognized", new Object[] {id}));
            }
            throw new SAXNotSupportedException(
                    SAXMessageFormatter.formatMessage("property-not-supported", new Object[] {id}));
        }
    }

    public XMLParserConfiguration getXMLParserConfiguration() {
        return parserConfiguration_;
    }
}
