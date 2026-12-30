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
import java.util.Arrays;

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
import org.htmlunit.cyberneko.xerces.xni.parser.XMLInputSource;
import org.htmlunit.cyberneko.xerces.xni.parser.XMLParseException;
import org.htmlunit.cyberneko.xerces.xni.parser.XMLParserConfiguration;
import org.xml.sax.ContentHandler;
import org.xml.sax.DTDHandler;
import org.xml.sax.EntityResolver;
import org.xml.sax.ErrorHandler;
import org.xml.sax.InputSource;
import org.xml.sax.SAXException;
import org.xml.sax.SAXNotRecognizedException;
import org.xml.sax.SAXNotSupportedException;
import org.xml.sax.SAXParseException;
import org.xml.sax.XMLReader;
import org.xml.sax.ext.Attributes2;
import org.xml.sax.ext.LexicalHandler;
import org.xml.sax.ext.Locator2;

/**
 * Low-allocation XNI-to-SAX2 bridge implementing {@link XMLReader}. Reuses a single
 * {@link AttributesProxy} and {@link LocatorProxy} across the entire document.
 */
public abstract class AbstractSAXParser extends AbstractXMLDocumentParser implements XMLReader {

    protected static final String NAMESPACES = Constants.SAX_FEATURE_PREFIX + Constants.NAMESPACES_FEATURE;
    protected static final String LEXICAL_HANDLER =
            Constants.SAX_PROPERTY_PREFIX + Constants.LEXICAL_HANDLER_PROPERTY;

    private static final String NAMESPACE_PREFIXES =
            Constants.SAX_FEATURE_PREFIX + Constants.NAMESPACE_PREFIXES_FEATURE;
    private static final String LEXICAL_PARAM_ENTITIES =
            Constants.SAX_FEATURE_PREFIX + Constants.LEXICAL_HANDLER_PARAMETER_ENTITIES_FEATURE;
    private static final String DOC_XML_VERSION =
            Constants.SAX_PROPERTY_PREFIX + Constants.DOCUMENT_XML_VERSION_PROPERTY;

    protected boolean fNamespaces = true;
    protected boolean fNamespacePrefixes;
    protected boolean fLexicalHandlerParameterEntities = true;
    protected boolean fStandalone;
    protected NamespaceContext fNamespaceContext;
    protected String fVersion;

    private ContentHandler contentHandler_;
    private LexicalHandler lexicalHandler_;
    private DTDHandler dtdHandler_;
    private EntityResolver entityResolver_;
    private final AttributesProxy attrsProxy_ = new AttributesProxy();
    private final LocatorProxy locatorProxy_ = new LocatorProxy();
    private String[] prefixStack_ = new String[16];
    private int prefixTop_;
    private int[] prefixCounts_ = new int[32];
    private int elementDepth_;

    protected AbstractSAXParser(final XMLParserConfiguration config) {
        super(config);
        config.addRecognizedFeatures(new String[] {NAMESPACES, NAMESPACE_PREFIXES, LEXICAL_PARAM_ENTITIES});
        config.addRecognizedProperties(new String[] {LEXICAL_HANDLER, DOC_XML_VERSION});
    }

    @Override
    public void startDocument(final XMLLocator locator, final String encoding,
            final NamespaceContext namespaceContext, final Augmentations augs) throws XNIException {
        fNamespaceContext = namespaceContext;
        locatorProxy_.locator_ = locator;
        locatorProxy_.encoding_ = encoding;
        clearPrefixMappings();
        if (contentHandler_ != null) {
            try {
                if (locator != null) {
                    contentHandler_.setDocumentLocator(locatorProxy_);
                }
                contentHandler_.startDocument();
            }
            catch (final SAXException e) {
                throw new XNIException(e);
            }
        }
    }

    @Override
    public void xmlDecl(final String version, final String encoding, final String standalone,
            final Augmentations augs) throws XNIException {
        fVersion = version;
        fStandalone = "yes".equals(standalone);
        if (encoding != null) {
            locatorProxy_.encoding_ = encoding;
        }
    }

    @Override
    public void doctypeDecl(final String rootElement, final String publicId, final String systemId,
            final Augmentations augs) throws XNIException {
        if (lexicalHandler_ != null) {
            try {
                lexicalHandler_.startDTD(rootElement, publicId, systemId);
            }
            catch (final SAXException e) {
                throw new XNIException(e);
            }
        }
    }

    @Override
    public void startElement(final QName element, final XMLAttributes attributes,
            final Augmentations augs) throws XNIException {
        if (contentHandler_ != null) {
            try {
                attrsProxy_.attributes_ = attributes;
                attrsProxy_.namespaces_ = fNamespaces;
                final String uri;
                final String local;
                if (fNamespaces) {
                    startNamespaceMapping();
                    final String u = element.getUri();
                    final String l = element.getLocalpart();
                    uri = u != null ? u : "";
                    local = l != null ? l : "";
                }
                else {
                    uri = "";
                    local = "";
                }
                final String r = element.getRawname();
                contentHandler_.startElement(uri, local, r != null ? r : "", attrsProxy_);
            }
            catch (final SAXException e) {
                throw new XNIException(e);
            }
        }
    }

    @Override
    public void characters(final XMLString text, final Augmentations augs) throws XNIException {
        if (contentHandler_ != null && text.length() > 0) {
            try {
                text.characters(contentHandler_);
            }
            catch (final SAXException e) {
                throw new XNIException(e);
            }
        }
    }

    @Override
    public void endElement(final QName element, final Augmentations augs) throws XNIException {
        if (contentHandler_ != null) {
            try {
                final String uri;
                final String local;
                if (fNamespaces) {
                    final String u = element.getUri();
                    final String l = element.getLocalpart();
                    uri = u != null ? u : "";
                    local = l != null ? l : "";
                }
                else {
                    uri = "";
                    local = "";
                }
                final String r = element.getRawname();
                contentHandler_.endElement(uri, local, r != null ? r : "");
                if (fNamespaces) {
                    endNamespaceMapping();
                }
            }
            catch (final SAXException e) {
                throw new XNIException(e);
            }
        }
    }

    @Override
    public void startCDATA(final Augmentations augs) throws XNIException {
        if (lexicalHandler_ != null) {
            try {
                lexicalHandler_.startCDATA();
            }
            catch (final SAXException e) {
                throw new XNIException(e);
            }
        }
    }

    @Override
    public void endCDATA(final Augmentations augs) throws XNIException {
        if (lexicalHandler_ != null) {
            try {
                lexicalHandler_.endCDATA();
            }
            catch (final SAXException e) {
                throw new XNIException(e);
            }
        }
    }

    @Override
    public void comment(final XMLString text, final Augmentations augs) throws XNIException {
        if (lexicalHandler_ != null) {
            try {
                text.comment(lexicalHandler_);
            }
            catch (final SAXException e) {
                throw new XNIException(e);
            }
        }
    }

    @Override
    public void processingInstruction(final String target, final XMLString data,
            final Augmentations augs) throws XNIException {
        if (contentHandler_ != null) {
            try {
                contentHandler_.processingInstruction(target, data != null ? data.toString() : "");
            }
            catch (final SAXException e) {
                throw new XNIException(e);
            }
        }
    }

    @Override
    public void endDocument(final Augmentations augs) throws XNIException {
        if (contentHandler_ != null) {
            try {
                if (prefixTop_ > 0) {
                    Arrays.fill(prefixCounts_, 0, Math.min(elementDepth_ + 1, prefixCounts_.length), 0);
                    while (prefixTop_ > 0) {
                        final String prefix = prefixStack_[--prefixTop_];
                        prefixStack_[prefixTop_] = null;
                        contentHandler_.endPrefixMapping(prefix);
                    }
                }
                elementDepth_ = 0;
                contentHandler_.endDocument();
            }
            catch (final SAXException e) {
                throw new XNIException(e);
            }
        }
    }

    @Override
    void postParseCleanup() {
        clearTransientState();
    }

    @Override
    public void parse(final String systemId) throws SAXException, IOException {
        parse(new InputSource(systemId));
    }

    @Override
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
        finally {
            clearTransientState();
        }
    }

    @Override
    public void setEntityResolver(final EntityResolver resolver) {
        entityResolver_ = resolver;
    }

    @Override
    public EntityResolver getEntityResolver() {
        return entityResolver_;
    }

    private static final String ERROR_HANDLER_PROP = "http://apache.org/xml/properties/internal/error-handler";

    @Override
    public void setErrorHandler(final ErrorHandler errorHandler) {
        parserConfiguration_.setProperty(ERROR_HANDLER_PROP,
                errorHandler != null ? new ErrorHandlerWrapper(errorHandler) : null);
    }

    @Override
    public ErrorHandler getErrorHandler() {
        final Object handler = parserConfiguration_.getProperty(ERROR_HANDLER_PROP);
        return handler instanceof ErrorHandlerWrapper wrapper ? wrapper.getErrorHandler() : null;
    }

    @Override
    public void setDTDHandler(final DTDHandler handler) {
        dtdHandler_ = handler;
    }

    @Override
    public void setContentHandler(final ContentHandler handler) {
        contentHandler_ = handler;
    }

    @Override
    public ContentHandler getContentHandler() {
        return contentHandler_;
    }

    @Override
    public DTDHandler getDTDHandler() {
        return dtdHandler_;
    }

    @Override
    public void setFeature(final String featureId, final boolean state)
            throws SAXNotRecognizedException, SAXNotSupportedException {
        try {
            if (NAMESPACES.equals(featureId)) {
                fNamespaces = state;
            }
            else if (NAMESPACE_PREFIXES.equals(featureId)) {
                fNamespacePrefixes = state;
            }
            else if (LEXICAL_PARAM_ENTITIES.equals(featureId)) {
                fLexicalHandlerParameterEntities = state;
            }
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

    @Override
    public boolean getFeature(final String featureId) throws SAXNotRecognizedException, SAXNotSupportedException {
        try {
            if (NAMESPACES.equals(featureId)) {
                return fNamespaces;
            }
            if (NAMESPACE_PREFIXES.equals(featureId)) {
                return fNamespacePrefixes;
            }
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

    @Override
    public void setProperty(final String propertyId, final Object value)
            throws SAXNotRecognizedException, SAXNotSupportedException {
        try {
            if (LEXICAL_HANDLER.equals(propertyId)) {
                if (value == null || value instanceof LexicalHandler) {
                    setLexicalHandler((LexicalHandler) value);
                    return;
                }
                throw new SAXNotSupportedException(
                        SAXMessageFormatter.formatMessage("incompatible-class",
                                new Object[] {propertyId, LexicalHandler.class.getName()}));
            }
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

    @Override
    public Object getProperty(final String propertyId) throws SAXNotRecognizedException, SAXNotSupportedException {
        try {
            if (LEXICAL_HANDLER.equals(propertyId)) {
                return getLexicalHandler();
            }
            if (DOC_XML_VERSION.equals(propertyId)) {
                return fVersion;
            }
            return parserConfiguration_.getProperty(propertyId);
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

    protected void setLexicalHandler(final LexicalHandler handler) throws SAXNotSupportedException {
        lexicalHandler_ = handler;
    }

    protected LexicalHandler getLexicalHandler() {
        return lexicalHandler_;
    }

    protected final void startNamespaceMapping() throws SAXException {
        int declared = 0;
        final XMLAttributes attributes = attrsProxy_.attributes_;
        if (attributes != null) {
            final int attrLen = attributes.getLength();
            for (int i = 0; i < attrLen; i++) {
                final String qname = attributes.getQName(i);
                if (qname == null) {
                    continue;
                }
                final int qlen = qname.length();
                if (qlen < 5) {
                    continue;
                }
                final char c0 = qname.charAt(0);
                if (c0 != 'x' && c0 != 'X') {
                    continue;
                }
                final boolean isXmlns = (qlen == 5 && "xmlns".equalsIgnoreCase(qname))
                        || (qlen > 6 && qname.charAt(5) == ':'
                                && qname.regionMatches(true, 0, "xmlns", 0, 5))
                        || NamespaceContext.XMLNS_URI.equals(attributes.getURI(i));
                if (isXmlns) {
                    if (qlen == 6) {
                        continue;
                    }
                    final String prefix = qlen == 5 ? "" : qname.substring(6);
                    final String val = attributes.getValue(i);
                    if ("xmlns".equalsIgnoreCase(prefix)
                            || ("xml".equalsIgnoreCase(prefix) && !NamespaceContext.XML_URI.equals(val))) {
                        continue;
                    }
                    pushPrefixMapping(prefix);
                    declared++;
                    contentHandler_.startPrefixMapping(prefix, val != null ? val : "");
                }
            }
        }
        if (elementDepth_ == 0 && declared == 0 && fNamespaceContext != null) {
            final String rootDefaultUri = fNamespaceContext.getURI("");
            if (rootDefaultUri != null) {
                pushPrefixMapping("");
                declared++;
                contentHandler_.startPrefixMapping("", rootDefaultUri);
            }
        }
        if (prefixTop_ > 0 || declared > 0) {
            if (elementDepth_ >= prefixCounts_.length) {
                prefixCounts_ = Arrays.copyOf(prefixCounts_,
                        Math.max(elementDepth_ + 1, prefixCounts_.length << 1));
            }
            prefixCounts_[elementDepth_] = declared;
        }
        elementDepth_++;
    }

    private void pushPrefixMapping(final String prefix) {
        if (prefixTop_ == prefixStack_.length) {
            prefixStack_ = Arrays.copyOf(prefixStack_, prefixStack_.length << 1);
        }
        prefixStack_[prefixTop_++] = prefix;
    }

    protected final void endNamespaceMapping() throws SAXException {
        if (elementDepth_ <= 0) {
            return;
        }
        elementDepth_--;
        if (prefixTop_ == 0) {
            return;
        }
        if (elementDepth_ < prefixCounts_.length) {
            final int declared = prefixCounts_[elementDepth_];
            if (declared > 0) {
                prefixCounts_[elementDepth_] = 0;
                for (int i = 0; i < declared; i++) {
                    final String prefix = prefixStack_[--prefixTop_];
                    prefixStack_[prefixTop_] = null;
                    contentHandler_.endPrefixMapping(prefix);
                }
            }
        }
    }

    @Override
    public void reset() throws XNIException {
        super.reset();
        try {
            fNamespaces = parserConfiguration_.getFeature(NAMESPACES);
        }
        catch (final XMLConfigurationException ignored) {
            // keep current fNamespaces flag
        }
        fVersion = null;
        fStandalone = false;
        locatorProxy_.encoding_ = null;
        clearTransientState();
    }

    private void clearPrefixMappings() {
        if (prefixTop_ > 0) {
            Arrays.fill(prefixStack_, 0, prefixTop_, null);
            Arrays.fill(prefixCounts_, 0, Math.min(elementDepth_ + 1, prefixCounts_.length), 0);
            prefixTop_ = 0;
        }
        elementDepth_ = 0;
    }

    private void clearTransientState() {
        fNamespaceContext = null;
        attrsProxy_.attributes_ = null;
        if (locatorProxy_.locator_ != null) {
            final String enc = locatorProxy_.locator_.getEncoding();
            if (enc != null) {
                locatorProxy_.encoding_ = enc;
            }
            locatorProxy_.locator_ = null;
        }
        clearPrefixMappings();
    }

    private static final class AttributesProxy implements Attributes2 {
        XMLAttributes attributes_;
        boolean namespaces_ = true;

        @Override
        public int getLength() {
            return attributes_ != null ? attributes_.getLength() : 0;
        }

        @Override
        public String getURI(final int index) {
            if (!namespaces_ || attributes_ == null) {
                return "";
            }
            final String uri = attributes_.getURI(index);
            return uri != null ? uri : "";
        }

        @Override
        public String getLocalName(final int index) {
            if (!namespaces_ || attributes_ == null) {
                return "";
            }
            final String local = attributes_.getLocalName(index);
            return local != null ? local : "";
        }

        @Override
        public String getQName(final int index) {
            if (attributes_ == null) {
                return "";
            }
            final String q = attributes_.getQName(index);
            return q != null ? q : "";
        }

        @Override
        public String getType(final int index) {
            return attributes_ != null ? attributes_.getType(index) : null;
        }

        @Override
        public String getValue(final int index) {
            return attributes_ != null ? attributes_.getValue(index) : null;
        }

        @Override
        public int getIndex(final String uri, final String localName) {
            if (attributes_ == null) {
                return -1;
            }
            return attributes_.getIndex(uri != null && uri.isEmpty() ? null : uri, localName);
        }

        @Override
        public int getIndex(final String qName) {
            return attributes_ != null ? attributes_.getIndex(qName) : -1;
        }

        @Override
        public String getType(final String uri, final String localName) {
            if (attributes_ == null) {
                return null;
            }
            return attributes_.getType(uri != null && uri.isEmpty() ? null : uri, localName);
        }

        @Override
        public String getType(final String qName) {
            return attributes_ != null ? attributes_.getType(qName) : null;
        }

        @Override
        public String getValue(final String uri, final String localName) {
            if (attributes_ == null) {
                return null;
            }
            return attributes_.getValue(uri != null && uri.isEmpty() ? null : uri, localName);
        }

        @Override
        public String getValue(final String qName) {
            return attributes_ != null ? attributes_.getValue(qName) : null;
        }

        @Override
        public boolean isDeclared(final int index) {
            if (attributes_ == null) {
                throw new ArrayIndexOutOfBoundsException(index);
            }
            return attributes_.isDeclared(index);
        }

        @Override
        public boolean isDeclared(final String qName) {
            if (attributes_ == null) {
                throw new IllegalArgumentException(qName);
            }
            return attributes_.isDeclared(qName);
        }

        @Override
        public boolean isDeclared(final String uri, final String localName) {
            if (attributes_ == null) {
                throw new IllegalArgumentException(localName);
            }
            return attributes_.isDeclared(uri != null && uri.isEmpty() ? null : uri, localName);
        }

        @Override
        public boolean isSpecified(final int index) {
            if (attributes_ == null) {
                throw new ArrayIndexOutOfBoundsException(index);
            }
            return attributes_.isSpecified(index);
        }

        @Override
        public boolean isSpecified(final String uri, final String localName) {
            if (attributes_ == null) {
                throw new IllegalArgumentException(localName);
            }
            return attributes_.isSpecified(uri != null && uri.isEmpty() ? null : uri, localName);
        }

        @Override
        public boolean isSpecified(final String qName) {
            if (attributes_ == null) {
                throw new IllegalArgumentException(qName);
            }
            return attributes_.isSpecified(qName);
        }
    }

    private final class LocatorProxy implements Locator2 {
        XMLLocator locator_;
        String encoding_;

        @Override
        public String getPublicId() {
            return locator_ != null ? locator_.getPublicId() : null;
        }

        @Override
        public String getSystemId() {
            return locator_ != null ? locator_.getSystemId() : null;
        }

        @Override
        public int getLineNumber() {
            return locator_ != null ? locator_.getLineNumber() : -1;
        }

        @Override
        public int getColumnNumber() {
            return locator_ != null ? locator_.getColumnNumber() : -1;
        }

        @Override
        public String getXMLVersion() {
            return fVersion != null ? fVersion : (locator_ != null ? locator_.getXMLVersion() : null);
        }

        @Override
        public String getEncoding() {
            if (locator_ != null) {
                return locator_.getEncoding();
            }
            return encoding_;
        }
    }
}
