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
package org.htmlunit.cyberneko;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.Locale;

import org.htmlunit.cyberneko.HTMLElements.Element;
import org.htmlunit.cyberneko.xerces.util.XMLAttributesImpl;
import org.htmlunit.cyberneko.xerces.xni.Augmentations;
import org.htmlunit.cyberneko.xerces.xni.NamespaceContext;
import org.htmlunit.cyberneko.xerces.xni.QName;
import org.htmlunit.cyberneko.xerces.xni.XMLAttributes;
import org.htmlunit.cyberneko.xerces.xni.XMLDocumentHandler;
import org.htmlunit.cyberneko.xerces.xni.XMLLocator;
import org.htmlunit.cyberneko.xerces.xni.XMLString;
import org.htmlunit.cyberneko.xerces.xni.XNIException;
import org.htmlunit.cyberneko.xerces.xni.parser.XMLConfigurationException;
import org.htmlunit.cyberneko.xerces.xni.parser.XMLDocumentFilter;
import org.htmlunit.cyberneko.xerces.xni.parser.XMLDocumentSource;
import org.htmlunit.cyberneko.xerces.xni.parser.XMLParserConfiguration;

/**
 * High-speed, low-allocation HTML tag balancer implementing {@link XMLDocumentFilter}.
 * <p>
 * Maintains an open-element stack with O(1) open-count tracking per element code, a parallel
 * active formatting stack, buffered pre-body text ({@link LostText}), and buffered
 * after-{@code </head>} whitespace/comments/PIs so documents are balanced consistently with
 * browser rules while minimizing per-tag allocations.
 */
public class HTMLTagBalancer implements XMLDocumentFilter, HTMLComponent {

    // ---- features ----
    protected static final String NAMESPACES = "http://xml.org/sax/features/namespaces";
    protected static final String AUGMENTATIONS = "http://cyberneko.org/html/features/augmentations";
    protected static final String REPORT_ERRORS = "http://cyberneko.org/html/features/report-errors";
    protected static final String DOCUMENT_FRAGMENT =
            "http://cyberneko.org/html/features/balance-tags/document-fragment";
    protected static final String IGNORE_OUTSIDE_CONTENT =
            "http://cyberneko.org/html/features/balance-tags/ignore-outside-content";

    // ---- properties ----
    protected static final String NAMES_ELEMS = "http://cyberneko.org/html/properties/names/elems";
    protected static final String NAMES_ATTRS = "http://cyberneko.org/html/properties/names/attrs";
    protected static final String ERROR_REPORTER = "http://cyberneko.org/html/properties/error-reporter";
    public static final String FRAGMENT_CONTEXT_STACK =
            "http://cyberneko.org/html/properties/balance-tags/fragment-context-stack";

    // ---- DoS guard defaults & property names ----
    public static final int DEFAULT_MAX_ADOPTION_DEPTH = 100;
    public static final int DEFAULT_MAX_PARENT_SEARCH_DEPTH = 100;
    public static final int DEFAULT_MAX_CLOSE_SEARCH_DEPTH = 100;
    public static final int DEFAULT_MAX_CONTEXT_SEARCH_DEPTH = 100;
    public static final int DEFAULT_MAX_ELEMENT_DEPTH = 512;

    public static final String MAX_ADOPTION_DEPTH =
            "http://cyberneko.org/html/properties/balance-tags/max-adoption-depth";
    public static final String MAX_PARENT_SEARCH_DEPTH =
            "http://cyberneko.org/html/properties/balance-tags/max-parent-search-depth";
    public static final String MAX_CLOSE_SEARCH_DEPTH =
            "http://cyberneko.org/html/properties/balance-tags/max-close-search-depth";
    public static final String MAX_CONTEXT_SEARCH_DEPTH =
            "http://cyberneko.org/html/properties/balance-tags/max-context-search-depth";
    public static final String MAX_ELEMENT_DEPTH =
            "http://cyberneko.org/html/properties/balance-tags/max-element-depth";

    private static final int MAX_RETAINED_STACK_CAPACITY = 4096;
    private static final int MAX_STACK_GROWTH = 1024;
    private static final int ELEMENT_COUNT = HTMLElements.UNKNOWN + 1;

    private static final String[] RECOGNIZED_FEATURES = {
        NAMESPACES,
        AUGMENTATIONS,
        REPORT_ERRORS,
        DOCUMENT_FRAGMENT,
        IGNORE_OUTSIDE_CONTENT,
        HTMLScanner.ALLOW_SELFCLOSING_IFRAME,
        HTMLScanner.ALLOW_SELFCLOSING_SCRIPT,
        HTMLScanner.ALLOW_SELFCLOSING_TAGS
    };

    private static final String[] RECOGNIZED_PROPERTIES = {
        NAMES_ELEMS,
        NAMES_ATTRS,
        ERROR_REPORTER,
        FRAGMENT_CONTEXT_STACK,
        MAX_ADOPTION_DEPTH,
        MAX_PARENT_SEARCH_DEPTH,
        MAX_CLOSE_SEARCH_DEPTH,
        MAX_CONTEXT_SEARCH_DEPTH,
        MAX_ELEMENT_DEPTH
    };

    private static final XMLAttributes EMPTY_ATTRS = XMLAttributesImpl.EmptyXMLAttributesImpl.INSTANCE;

    private static final short[] HEADING_CODES = {
        HTMLElements.H1, HTMLElements.H2, HTMLElements.H3,
        HTMLElements.H4, HTMLElements.H5, HTMLElements.H6
    };

    private static final short[] RAW_TEXT_CONTEXT_CODES = {
        HTMLElements.SCRIPT, HTMLElements.TITLE, HTMLElements.TEXTAREA,
        HTMLElements.XMP, HTMLElements.STYLE, HTMLElements.PLAINTEXT
    };

    // ---- protected fields matching api_spec ----
    protected boolean fNamespaces;
    protected boolean fAugmentations;
    protected boolean fReportErrors;
    protected boolean fDocumentFragment;
    protected boolean fIgnoreOutsideContent;
    protected boolean fAllowSelfclosingIframe;
    protected boolean fAllowSelfclosingScript;
    protected boolean fAllowSelfclosingTags;
    protected short fNamesElems = HTMLScanner.NAMES_NO_CHANGE;
    protected HTMLErrorReporter fErrorReporter;

    protected final InfoStackWithOpenCounters fElementStack = new InfoStackWithOpenCounters(16);
    protected final InfoStack fFormattingStack = new InfoStack(8);

    protected boolean fSeenAnything;
    protected boolean fSeenDoctype;
    protected boolean fSeenRootElement;
    protected boolean fSeenRootElementEnd;
    protected boolean fSeenRealHtmlElement;
    protected boolean fSeenHeadElement;
    protected boolean fSeenBodyElement;
    protected boolean fOpenedForm;

    protected HTMLTagBalancingListener tagBalancingListener;

    // ---- internal state ----
    private final HTMLConfiguration htmlConfiguration_;
    private XMLDocumentHandler fDocumentHandler_;
    private XMLDocumentSource fDocumentSource_;
    private HTMLElementsProvider fElementsProvider_;
    private final HTMLElements fDefaultElements_;
    private QName[] fFragmentContextStack_;
    private int fFragmentContextDepth_;
    private boolean fInRawTextContext_;

    private int fMaxAdoptionDepth_ = DEFAULT_MAX_ADOPTION_DEPTH;
    private int fMaxParentSearchDepth_ = DEFAULT_MAX_PARENT_SEARCH_DEPTH;
    private int fMaxCloseSearchDepth_ = DEFAULT_MAX_CLOSE_SEARCH_DEPTH;
    private int fMaxContextSearchDepth_ = DEFAULT_MAX_CONTEXT_SEARCH_DEPTH;
    private int fMaxElementDepth_ = DEFAULT_MAX_ELEMENT_DEPTH;

    private final QName fTempQName_ = new QName();
    private final LostText fLostText_ = new LostText();
    private List<AfterHeadEntry> fAfterHeadEntries_;
    private boolean fSeenHeadElementEnd_;
    private boolean fSeenBodyOrFrameset_;
    private boolean fInBodyStart_;
    private boolean fAfterFrameset_;
    private int fForcedDepth_;
    private boolean fForcedStartElement_;
    private boolean fForcedEndElement_;

    /** Reusable scratch list for adoption / reopening formatting elements. */
    private final List<ElementEntry> fRemovedElements_ = new ArrayList<>(8);
    private final List<Info> fReopenList_ = new ArrayList<>(8);

    /** Package-private constructor wired by {@link HTMLConfiguration}. */
    HTMLTagBalancer(final HTMLConfiguration htmlConfiguration) {
        htmlConfiguration_ = htmlConfiguration;
        fElementsProvider_ = htmlConfiguration.getHtmlElements();
        if (fElementsProvider_ instanceof HTMLElements elements) {
            fDefaultElements_ = elements;
        }
        else {
            fDefaultElements_ = new HTMLElements();
        }
    }

    // ---- HTMLComponent ----

    @Override
    public Boolean getFeatureDefault(final String featureId) {
        return switch (featureId) {
            case NAMESPACES, REPORT_ERRORS, DOCUMENT_FRAGMENT, IGNORE_OUTSIDE_CONTENT,
                 AUGMENTATIONS, HTMLScanner.ALLOW_SELFCLOSING_IFRAME,
                 HTMLScanner.ALLOW_SELFCLOSING_SCRIPT, HTMLScanner.ALLOW_SELFCLOSING_TAGS -> Boolean.FALSE;
            default -> null;
        };
    }

    @Override
    public Object getPropertyDefault(final String propertyId) {
        return switch (propertyId) {
            case NAMES_ELEMS, NAMES_ATTRS -> "no-change";
            case MAX_ADOPTION_DEPTH -> Integer.valueOf(DEFAULT_MAX_ADOPTION_DEPTH);
            case MAX_PARENT_SEARCH_DEPTH -> Integer.valueOf(DEFAULT_MAX_PARENT_SEARCH_DEPTH);
            case MAX_CLOSE_SEARCH_DEPTH -> Integer.valueOf(DEFAULT_MAX_CLOSE_SEARCH_DEPTH);
            case MAX_CONTEXT_SEARCH_DEPTH -> Integer.valueOf(DEFAULT_MAX_CONTEXT_SEARCH_DEPTH);
            case MAX_ELEMENT_DEPTH -> Integer.valueOf(DEFAULT_MAX_ELEMENT_DEPTH);
            default -> null;
        };
    }

    @Override
    public String[] getRecognizedFeatures() {
        return RECOGNIZED_FEATURES.clone();
    }

    @Override
    public String[] getRecognizedProperties() {
        return RECOGNIZED_PROPERTIES.clone();
    }

    @Override
    public void reset(final XMLParserConfiguration manager) throws XMLConfigurationException {
        fNamespaces = manager.getFeature(NAMESPACES);
        fAugmentations = manager.getFeature(AUGMENTATIONS);
        fReportErrors = manager.getFeature(REPORT_ERRORS);
        fDocumentFragment = manager.getFeature(DOCUMENT_FRAGMENT);
        fIgnoreOutsideContent = manager.getFeature(IGNORE_OUTSIDE_CONTENT);
        fAllowSelfclosingIframe = manager.getFeature(HTMLScanner.ALLOW_SELFCLOSING_IFRAME);
        fAllowSelfclosingScript = manager.getFeature(HTMLScanner.ALLOW_SELFCLOSING_SCRIPT);
        fAllowSelfclosingTags = manager.getFeature(HTMLScanner.ALLOW_SELFCLOSING_TAGS);

        fNamesElems = getNamesValue(String.valueOf(manager.getProperty(NAMES_ELEMS)));
        fErrorReporter = (HTMLErrorReporter) manager.getProperty(ERROR_REPORTER);
        fElementsProvider_ = htmlConfiguration_.getHtmlElements();

        final Object ctx = manager.getProperty(FRAGMENT_CONTEXT_STACK);
        if (ctx instanceof QName[] qnames) {
            fFragmentContextStack_ = qnames;
        }
        else {
            fFragmentContextStack_ = null;
        }

        fMaxAdoptionDepth_ = parsePositiveInt(manager.getProperty(MAX_ADOPTION_DEPTH),
                DEFAULT_MAX_ADOPTION_DEPTH, MAX_ADOPTION_DEPTH);
        fMaxParentSearchDepth_ = parsePositiveInt(manager.getProperty(MAX_PARENT_SEARCH_DEPTH),
                DEFAULT_MAX_PARENT_SEARCH_DEPTH, MAX_PARENT_SEARCH_DEPTH);
        fMaxCloseSearchDepth_ = parsePositiveInt(manager.getProperty(MAX_CLOSE_SEARCH_DEPTH),
                DEFAULT_MAX_CLOSE_SEARCH_DEPTH, MAX_CLOSE_SEARCH_DEPTH);
        fMaxContextSearchDepth_ = parsePositiveInt(manager.getProperty(MAX_CONTEXT_SEARCH_DEPTH),
                DEFAULT_MAX_CONTEXT_SEARCH_DEPTH, MAX_CONTEXT_SEARCH_DEPTH);
        fMaxElementDepth_ = parsePositiveInt(manager.getProperty(MAX_ELEMENT_DEPTH),
                DEFAULT_MAX_ELEMENT_DEPTH, MAX_ELEMENT_DEPTH);

        fElementStack.clear();
        fFormattingStack.clear();
        fLostText_.clear();
        if (fAfterHeadEntries_ != null) {
            fAfterHeadEntries_.clear();
        }
        fRemovedElements_.clear();
        fReopenList_.clear();

        fSeenAnything = false;
        fSeenDoctype = false;
        fSeenRootElement = false;
        fSeenRootElementEnd = false;
        fSeenRealHtmlElement = false;
        fSeenHeadElement = false;
        fSeenBodyElement = false;
        fOpenedForm = false;
        fSeenHeadElementEnd_ = false;
        fSeenBodyOrFrameset_ = false;
        fInBodyStart_ = false;
        fAfterFrameset_ = false;
        fForcedDepth_ = 0;
        fForcedStartElement_ = false;
        fForcedEndElement_ = false;
        fFragmentContextDepth_ = 0;
        fInRawTextContext_ = false;
    }

    @Override
    public void setFeature(final String featureId, final boolean state) throws XMLConfigurationException {
        switch (featureId) {
            case NAMESPACES -> fNamespaces = state;
            case AUGMENTATIONS -> fAugmentations = state;
            case REPORT_ERRORS -> fReportErrors = state;
            case DOCUMENT_FRAGMENT -> fDocumentFragment = state;
            case IGNORE_OUTSIDE_CONTENT -> fIgnoreOutsideContent = state;
            case HTMLScanner.ALLOW_SELFCLOSING_IFRAME -> fAllowSelfclosingIframe = state;
            case HTMLScanner.ALLOW_SELFCLOSING_SCRIPT -> fAllowSelfclosingScript = state;
            case HTMLScanner.ALLOW_SELFCLOSING_TAGS -> fAllowSelfclosingTags = state;
            default -> {
                // ignore unknown
            }
        }
    }

    @Override
    public void setProperty(final String propertyId, final Object value) throws XMLConfigurationException {
        switch (propertyId) {
            case NAMES_ELEMS -> fNamesElems = getNamesValue(String.valueOf(value));
            case ERROR_REPORTER -> fErrorReporter = (HTMLErrorReporter) value;
            case FRAGMENT_CONTEXT_STACK -> fFragmentContextStack_ = (QName[]) value;
            case MAX_ADOPTION_DEPTH -> fMaxAdoptionDepth_ =
                    validateLimit(value, MAX_ADOPTION_DEPTH);
            case MAX_PARENT_SEARCH_DEPTH -> fMaxParentSearchDepth_ =
                    validateLimit(value, MAX_PARENT_SEARCH_DEPTH);
            case MAX_CLOSE_SEARCH_DEPTH -> fMaxCloseSearchDepth_ =
                    validateLimit(value, MAX_CLOSE_SEARCH_DEPTH);
            case MAX_CONTEXT_SEARCH_DEPTH -> fMaxContextSearchDepth_ =
                    validateLimit(value, MAX_CONTEXT_SEARCH_DEPTH);
            case MAX_ELEMENT_DEPTH -> fMaxElementDepth_ =
                    validateLimit(value, MAX_ELEMENT_DEPTH);
            default -> {
                // ignore unknown
            }
        }
    }

    private static int parsePositiveInt(final Object value, final int defaultValue, final String propertyId) {
        if (value == null) {
            return defaultValue;
        }
        return validateLimit(value, propertyId);
    }

    private static int validateLimit(final Object value, final String propertyId) {
        final int limit;
        if (value instanceof Number num) {
            limit = num.intValue();
        }
        else if (value instanceof String str) {
            try {
                limit = Integer.parseInt(str.trim());
            }
            catch (final NumberFormatException ex) {
                throw new IllegalArgumentException("Property " + propertyId + " requires an integer value", ex);
            }
        }
        else {
            throw new IllegalArgumentException("Property " + propertyId + " requires an integer value");
        }
        if (limit < 1) {
            throw new IllegalArgumentException("Property " + propertyId + " must be >= 1, got: " + limit);
        }
        return limit;
    }

    // ---- XMLDocumentFilter / XMLDocumentSource ----

    @Override
    public void setDocumentHandler(final XMLDocumentHandler handler) {
        fDocumentHandler_ = handler;
    }

    @Override
    public XMLDocumentHandler getDocumentHandler() {
        return fDocumentHandler_;
    }

    @Override
    public void setDocumentSource(final XMLDocumentSource source) {
        fDocumentSource_ = source;
    }

    @Override
    public XMLDocumentSource getDocumentSource() {
        return fDocumentSource_;
    }

    void setTagBalancingListener(final HTMLTagBalancingListener listener) {
        tagBalancingListener = listener;
    }

    // ---- XMLDocumentHandler ----

    @Override
    public void startDocument(final XMLLocator locator, final String encoding,
            final NamespaceContext namespaceContext, final Augmentations augs) throws XNIException {
        fElementStack.clear();
        fFormattingStack.clear();
        fLostText_.clear();
        if (fAfterHeadEntries_ != null) {
            fAfterHeadEntries_.clear();
        }
        fSeenAnything = false;
        fSeenDoctype = false;
        fSeenRootElement = false;
        fSeenRootElementEnd = false;
        fSeenRealHtmlElement = false;
        fSeenHeadElement = false;
        fSeenBodyElement = false;
        fOpenedForm = false;
        fSeenHeadElementEnd_ = false;
        fSeenBodyOrFrameset_ = false;
        fInBodyStart_ = false;
        fAfterFrameset_ = false;
        fFragmentContextDepth_ = 0;
        fInRawTextContext_ = false;

        if (fDocumentHandler_ != null) {
            fDocumentHandler_.startDocument(locator, encoding, namespaceContext, augs);
        }

        if (fFragmentContextStack_ != null && fFragmentContextStack_.length > 0) {
            initFragmentContextStack();
        }
    }

    private void initFragmentContextStack() {
        for (final QName qname : fFragmentContextStack_) {
            if (qname == null) {
                continue;
            }
            final Element element = getElement(qname);
            final Info info = new Info(element, qname);
            fElementStack.push(info);
            fFragmentContextDepth_++;
            if (element.code == HTMLElements.HTML) {
                fSeenRootElement = true;
                fSeenRealHtmlElement = true;
            }
            else if (element.code == HTMLElements.HEAD) {
                fSeenHeadElement = true;
            }
            else if (element.code == HTMLElements.BODY) {
                fSeenHeadElement = true;
                fSeenBodyElement = true;
                fSeenBodyOrFrameset_ = true;
            }
            else if (element.code == HTMLElements.FORM) {
                fOpenedForm = true;
            }
            else if (isRawTextContext(element.code)) {
                fInRawTextContext_ = true;
            }
        }
        if (fInRawTextContext_) {
            htmlConfiguration_.getDocumentScanner().setFragmentPlainText();
        }
        fSeenAnything = fFragmentContextDepth_ > 0;
    }

    @Override
    public void xmlDecl(final String version, final String encoding, final String standalone,
            final Augmentations augs) throws XNIException {
        if (!fSeenAnything && fDocumentHandler_ != null) {
            fDocumentHandler_.xmlDecl(version, encoding, standalone, augs);
        }
    }

    @Override
    public void doctypeDecl(final String rootElementName, final String publicId, final String systemId,
            final Augmentations augs) throws XNIException {
        fSeenAnything = true;
        if (fReportErrors) {
            if (fSeenRootElement) {
                fErrorReporter.reportError("HTML2010", null);
            }
            else if (fSeenDoctype) {
                fErrorReporter.reportError("HTML2011", null);
            }
        }
        if (!fSeenRootElement && !fSeenDoctype) {
            fSeenDoctype = true;
            if (fDocumentHandler_ != null) {
                fDocumentHandler_.doctypeDecl(rootElementName, publicId, systemId, augs);
            }
        }
    }

    @Override
    public void endDocument(final Augmentations augs) throws XNIException {
        if (fIgnoreOutsideContent && !fSeenBodyElement) {
            fLostText_.clear();
        }
        if (!fSeenRootElement && !fDocumentFragment && fFragmentContextDepth_ == 0) {
            if (fReportErrors) {
                fErrorReporter.reportWarning("HTML2000", null);
            }
            forceStartBody();
        }

        // Flush buffered after-head entries before closing open elements.
        if (fAfterHeadEntries_ != null && !fAfterHeadEntries_.isEmpty()) {
            flushAfterHeadEntries();
        }

        // Pop all remaining open elements (excluding fragment context entries).
        while (fElementStack.length > fFragmentContextDepth_) {
            final Info info = fElementStack.pop();
            if (fReportErrors && info.element.code != HTMLElements.HTML
                    && info.element.code != HTMLElements.HEAD
                    && info.element.code != HTMLElements.BODY) {
                fErrorReporter.reportWarning("HTML2001", new Object[] {info.qname.getRawname()});
            }
            if (info.element.code == HTMLElements.FORM) {
                fOpenedForm = false;
            }
            callEndElement(info.qname, synthesizedAugs());
        }

        fLostText_.clear();
        fFormattingStack.clear();

        if (fDocumentHandler_ != null) {
            fDocumentHandler_.endDocument(augs);
        }
    }

    @Override
    public void comment(final XMLString text, final Augmentations augs) throws XNIException {
        fSeenAnything = true;
        if (shouldBufferAfterHead()) {
            bufferAfterHead(text, augs, true, null);
            return;
        }
        if (fDocumentHandler_ != null) {
            fDocumentHandler_.comment(text, augs);
        }
    }

    @Override
    public void processingInstruction(final String target, final XMLString data,
            final Augmentations augs) throws XNIException {
        fSeenAnything = true;
        if (shouldBufferAfterHead()) {
            bufferAfterHead(data, augs, false, target);
            return;
        }
        if (!fSeenBodyOrFrameset_
                && fFragmentContextDepth_ == 1
                && fElementStack.length >= 1
                && fElementStack.data[0].element.code == HTMLElements.HTML) {
            if (!fSeenHeadElement) {
                forceStartElement(HTMLElements.HEAD, "head");
                forceEndElement(HTMLElements.HEAD);
            }
            if (!fSeenBodyElement) {
                fSeenBodyElement = true;
                fSeenBodyOrFrameset_ = true;
                forceStartElement(HTMLElements.BODY, "body");
            }
        }
        if (fDocumentHandler_ != null) {
            fDocumentHandler_.processingInstruction(target, data, augs);
        }
    }

    @Override
    public void startCDATA(final Augmentations augs) throws XNIException {
        fSeenAnything = true;
        if (fDocumentHandler_ != null) {
            fDocumentHandler_.startCDATA(augs);
        }
    }

    @Override
    public void endCDATA(final Augmentations augs) throws XNIException {
        if (fDocumentHandler_ != null) {
            fDocumentHandler_.endCDATA(augs);
        }
    }

    @Override
    public void startElement(final QName elem, final XMLAttributes attrs,
            final Augmentations augs) throws XNIException {
        fSeenAnything = true;
        final boolean isForced = fForcedStartElement_;
        fForcedStartElement_ = false;

        final Element element = getElement(elem);
        final short elemCode = element.code;

        // Inside SVG foreign content: push directly without HTML auto-closing.
        if (!isForced && isSvgOpen() && elemCode != HTMLElements.SVG) {
            if (isElementDepthExceeded()) {
                notifyIgnoredStart(elem, attrs, augs);
                return;
            }
            fElementStack.push(new Info(element, elem, attrs));
            callStartElement(elem, attrs, augs);
            return;
        }

        // Inside HTML5 raw-text fragment context (e.g., <title>, <textarea>, <script>, <style>).
        if (fInRawTextContext_ && !isForced) {
            if (fDocumentHandler_ != null) {
                fDocumentHandler_.characters(toXmlString(elem, attrs, false), augs);
            }
            return;
        }

        // Handle <html>
        if (elemCode == HTMLElements.HTML) {
            if (fDocumentFragment) {
                if (fFragmentContextDepth_ == 0 && !fSeenRealHtmlElement) {
                    fSeenRealHtmlElement = true;
                    fSeenRootElement = true;
                    pushAndEmitStart(element, elem, attrs, augs);
                }
                else {
                    notifyIgnoredStart(elem, attrs, augs);
                }
                return;
            }
            if (fSeenRealHtmlElement || fSeenRootElement) {
                fSeenRealHtmlElement = true;
                notifyIgnoredStart(elem, attrs, augs);
                return;
            }
            fSeenRealHtmlElement = true;
            fSeenRootElement = true;
            pushAndEmitStart(element, elem, attrs, augs);
            return;
        }

        // Handle <head>
        if (elemCode == HTMLElements.HEAD) {
            if (fDocumentFragment) {
                if (fSeenHeadElement) {
                    notifyIgnoredStart(elem, attrs, augs);
                    return;
                }
                fSeenHeadElement = true;
                pushAndEmitStart(element, elem, attrs, augs);
                return;
            }
            if (fSeenHeadElement) {
                notifyIgnoredStart(elem, attrs, augs);
                return;
            }
            if (!fSeenRootElement) {
                forceStartHtml();
            }
            fSeenHeadElement = true;
            pushAndEmitStart(element, elem, attrs, augs);
            return;
        }

        // Handle <body>
        if (elemCode == HTMLElements.BODY) {
            if (fDocumentFragment) {
                notifyIgnoredStart(elem, attrs, augs);
                return;
            }
            if (fSeenBodyElement) {
                notifyIgnoredStart(elem, attrs, augs);
                return;
            }
            if (!fSeenRootElement) {
                forceStartHtml();
            }
            if (!fSeenHeadElement) {
                forceStartElement(HTMLElements.HEAD, "head");
                forceEndElement(HTMLElements.HEAD);
            }
            else if (fElementStack.isOpen(HTMLElements.HEAD)) {
                closeElement(HTMLElements.HEAD);
            }
            flushAfterHeadEntries();
            fSeenBodyElement = true;
            fSeenBodyOrFrameset_ = true;
            fInBodyStart_ = true;
            pushAndEmitStart(element, elem, attrs, augs);
            fInBodyStart_ = false;
            if (!fLostText_.isEmpty()) {
                fLostText_.refeed(fDocumentHandler_);
            }
            return;
        }

        // Handle <frameset>
        if (elemCode == HTMLElements.FRAMESET) {
            if (!fDocumentFragment) {
                if (!fSeenRootElement) {
                    forceStartHtml();
                }
                if (fElementStack.isOpen(HTMLElements.HEAD)) {
                    closeElement(HTMLElements.HEAD);
                }
                flushAfterHeadEntries();
                fSeenBodyOrFrameset_ = true;
            }
            pushAndEmitStart(element, elem, attrs, augs);
            return;
        }

        // Ignore extra elements after </html> unless outside-content is disabled.
        if (fSeenRootElementEnd && !fDocumentFragment && fIgnoreOutsideContent) {
            notifyIgnoredStart(elem, attrs, augs);
            return;
        }

        // Handle <form>: ignore nested forms.
        if (elemCode == HTMLElements.FORM && fOpenedForm && !isTemplateOpen()) {
            notifyIgnoredStart(elem, attrs, augs);
            return;
        }

        // Special fragment context rules.
        if (fFragmentContextDepth_ > 0 && !isForced) {
            if (isTableSubElement(elemCode) && !isTableLikeOpen() && !isTemplateOpen()) {
                notifyIgnoredStart(elem, attrs, augs);
                return;
            }
            if (elemCode == HTMLElements.SELECT && fElementStack.isOpen(HTMLElements.SELECT)) {
                notifyIgnoredStart(elem, attrs, augs);
                return;
            }
            if (elemCode == HTMLElements.P && fElementStack.isOpen(HTMLElements.P)) {
                int pIdx = -1;
                for (int i = fElementStack.length - 1; i >= 0; i--) {
                    if (fElementStack.data[i].element.code == HTMLElements.P) {
                        pIdx = i;
                        break;
                    }
                }
                if (pIdx >= 0 && pIdx < fFragmentContextDepth_) {
                    // Close context entries down through <p> emitting null QName end tags (")null").
                    final QName nullName = new QName(null, null, null, null);
                    while (fElementStack.length > pIdx) {
                        final Info popped = fElementStack.pop();
                        if (fFragmentContextDepth_ > fElementStack.length) {
                            fFragmentContextDepth_ = fElementStack.length;
                        }
                        callEndElement(popped.qname.getRawname() != null ? popped.qname : nullName,
                                synthesizedAugs());
                    }
                }
            }
            // When fragment context is {"html"} (no body), synthesize head/body for body content.
            if (!fSeenBodyOrFrameset_ && fFragmentContextDepth_ == 1
                    && fElementStack.length >= 1
                    && fElementStack.data[0].element.code == HTMLElements.HTML) {
                if (!fSeenHeadElement) {
                    forceStartElement(HTMLElements.HEAD, "head");
                    forceEndElement(HTMLElements.HEAD);
                }
                if (!fSeenBodyElement) {
                    fSeenBodyElement = true;
                    fSeenBodyOrFrameset_ = true;
                    forceStartElement(HTMLElements.BODY, "body");
                }
            }
        }

        // Ensure proper html / head / body structure for non-fragment documents.
        if (!fDocumentFragment && fFragmentContextDepth_ == 0 && !isForced) {
            if (!fSeenRootElement) {
                forceStartHtml();
            }
            if (!fSeenBodyOrFrameset_) {
                if (isHeadOnlyElement(elemCode)) {
                    if (!fSeenHeadElement) {
                        fSeenHeadElement = true;
                        forceStartElement(HTMLElements.HEAD, "head");
                    }
                    else if (!fElementStack.isOpen(HTMLElements.HEAD)
                            && !fSeenHeadElementEnd_) {
                        // noop
                    }
                }
                else if (isHeadAllowedElement(elemCode) && !fSeenHeadElementEnd_
                        && !fElementStack.isOpen(HTMLElements.BODY)) {
                    if (!fSeenHeadElement) {
                        fSeenHeadElement = true;
                        forceStartElement(HTMLElements.HEAD, "head");
                    }
                }
                else if (elemCode != HTMLElements.NOFRAMES && elemCode != HTMLElements.META
                        && elemCode != HTMLElements.LINK && elemCode != HTMLElements.BASE
                        && elemCode != HTMLElements.BASEFONT && elemCode != HTMLElements.BGSOUND) {
                    if (fElementStack.isOpen(HTMLElements.HEAD)) {
                        closeElement(HTMLElements.HEAD);
                    }
                    if (!fSeenBodyElement) {
                        forceStartBody();
                    }
                }
            }
        }

        // Auto-close conflicting open elements based on HTMLElements rules.
        if (!isForced) {
            if (elemCode != HTMLElements.A && elemCode != HTMLElements.NOBR) {
                handleAutoCloseOnStart(element);
            }
            if (!isElementDepthExceeded()) {
                ensureProperParent(element);
            }
        }

        // Reopen active formatting elements for phrasing/inline/text-level content where appropriate.
        if (!isForced && shouldReopenFormatting(element)) {
            reopenFormattingElements(element);
        }

        if (isElementDepthExceeded()) {
            callStartElement(elem, attrs, augs);
            callEndElement(elem, synthesizedAugs());
            return;
        }

        // Check duplicate <a> or <nobr> (adoption agency style).
        if (!isForced && (elemCode == HTMLElements.A || elemCode == HTMLElements.NOBR)) {
            if (isOpenInScope(elemCode, fMaxAdoptionDepth_)) {
                adoptionAgencyEnd(element, elem, augs, true);
            }
        }

        // Special tracking for <form>.
        if (elemCode == HTMLElements.FORM) {
            fOpenedForm = true;
        }

        if (element.isEmpty()) {
            callStartElement(elem, attrs, augs);
            callEndElement(elem, synthesizedAugs());
            return;
        }

        pushAndEmitStart(element, elem, attrs, augs);
        if (element.isFormatting() && fFormattingStack.length < fMaxAdoptionDepth_) {
            fFormattingStack.push(new Info(element, elem, attrs));
        }
    }

    @Override
    public void emptyElement(final QName elem, final XMLAttributes attrs,
            final Augmentations augs) throws XNIException {
        startElement(elem, attrs, augs);
        final Element element = getElement(elem);
        if (element.isEmpty()) {
            return;
        }
        if (fAllowSelfclosingTags
                || (element.code == HTMLElements.IFRAME && fAllowSelfclosingIframe)
                || (element.code == HTMLElements.SCRIPT && fAllowSelfclosingScript)
                || isSvgOpen()) {
            endElement(elem, augs);
        }
    }

    @Override
    public void endElement(final QName elem, final Augmentations augs) throws XNIException {
        final boolean isForced = fForcedEndElement_;
        fForcedEndElement_ = false;

        final Element element = getElement(elem);
        final short elemCode = element.code;

        if (fInRawTextContext_ && !isForced) {
            if (fDocumentHandler_ != null) {
                fDocumentHandler_.characters(toXmlString(elem, null, true), augs);
            }
            return;
        }

        // In fragment mode, never pop past the fragment context stack.
        if (elemCode == HTMLElements.HTML) {
            if (!fDocumentFragment) {
                fSeenRootElementEnd = true;
                if (!fSeenRootElement) {
                    notifyIgnoredEnd(elem, augs);
                }
            }
            else {
                notifyIgnoredEnd(elem, augs);
            }
            return;
        }

        if (elemCode == HTMLElements.BODY) {
            if (!fDocumentFragment) {
                fSeenBodyOrFrameset_ = true;
                if (!fSeenBodyElement) {
                    notifyIgnoredEnd(elem, augs);
                }
            }
            else {
                notifyIgnoredEnd(elem, augs);
            }
            return;
        }

        if (elemCode == HTMLElements.HEAD) {
            if (fElementStack.isOpen(HTMLElements.HEAD)) {
                closeElementUpTo(HTMLElements.HEAD, augs);
                fSeenHeadElementEnd_ = true;
            }
            else {
                notifyIgnoredEnd(elem, augs);
            }
            return;
        }

        if (elemCode == HTMLElements.FRAMESET) {
            if (fElementStack.isOpen(HTMLElements.FRAMESET)) {
                closeElementUpTo(HTMLElements.FRAMESET, augs);
                fAfterFrameset_ = true;
            }
            else {
                notifyIgnoredEnd(elem, augs);
            }
            return;
        }

        // Inside SVG: close directly up to matching element inside SVG scope.
        if (isSvgOpen() && elemCode != HTMLElements.SVG) {
            closeInsideSvg(elem, augs);
            return;
        }

        // Empty void elements: ignore stray end tags (except </br> -> <br>, </p> -> <p></p>).
        if (element.isEmpty() && !isForced) {
            if (elemCode == HTMLElements.BR) {
                startElement(elem, EMPTY_ATTRS, synthesizedAugs());
            }
            else {
                notifyIgnoredEnd(elem, augs);
            }
            return;
        }

        // Formatting elements use bounded adoption-style closing when misnested.
        if (!isForced && element.isFormatting()) {
            if (isOpenInScope(elemCode, fMaxCloseSearchDepth_)) {
                adoptionAgencyEnd(element, elem, augs, false);
            }
            else {
                notifyIgnoredEnd(elem, augs);
            }
            return;
        }

        // Implicit <p> element on stray </p>.
        if (elemCode == HTMLElements.P && !isForced && !isOpenInScope(HTMLElements.P, fMaxCloseSearchDepth_)) {
            startElement(elem, EMPTY_ATTRS, synthesizedAugs());
            endElement(elem, augs);
            return;
        }

        // Heading end tag closes any open heading h1..h6 in scope.
        if (isHeading(elemCode) && !isForced) {
            final int matchIndex = findHeadingInScope();
            if (matchIndex < fFragmentContextDepth_) {
                notifyIgnoredEnd(elem, augs);
                return;
            }
            popDownTo(matchIndex, augs);
            return;
        }

        // General end-tag search bounded by fMaxContextSearchDepth_.
        final int matchIndex = findOpenElement(elemCode, elem.getRawname(), fMaxContextSearchDepth_);
        if (matchIndex < fFragmentContextDepth_) {
            notifyIgnoredEnd(elem, augs);
            return;
        }

        popDownTo(matchIndex, augs);
    }

    @Override
    public void characters(final XMLString text, final Augmentations augs) throws XNIException {
        fSeenAnything = true;
        if (text == null || text.length() == 0) {
            return;
        }

        if (fInRawTextContext_) {
            if (fDocumentHandler_ != null) {
                fDocumentHandler_.characters(text, augs);
            }
            return;
        }

        final boolean whitespaceOnly = HTMLScanner.isHtmlWhitespace(text);

        if (shouldBufferAfterHead() && whitespaceOnly) {
            bufferAfterHead(text, augs, false, null);
            return;
        }

        // Before <body> opens in a full document or html-only fragment context.
        if (!whitespaceOnly && !fSeenBodyOrFrameset_
                && fFragmentContextDepth_ == 1
                && fElementStack.length >= 1
                && fElementStack.data[0].element.code == HTMLElements.HTML) {
            if (!fSeenHeadElement) {
                forceStartElement(HTMLElements.HEAD, "head");
                forceEndElement(HTMLElements.HEAD);
            }
            if (!fSeenBodyElement) {
                fSeenBodyElement = true;
                fSeenBodyOrFrameset_ = true;
                forceStartElement(HTMLElements.BODY, "body");
            }
        }
        if (!fDocumentFragment && !fSeenBodyElement && !fAfterFrameset_) {
            if (fElementStack.isOpen(HTMLElements.HEAD)) {
                final short top = fElementStack.peek().element.code;
                if (top == HTMLElements.TITLE || top == HTMLElements.STYLE
                        || top == HTMLElements.SCRIPT || top == HTMLElements.NOSCRIPT
                        || top == HTMLElements.NOFRAMES || top == HTMLElements.NOEMBED) {
                    if (fDocumentHandler_ != null) {
                        fDocumentHandler_.characters(text, augs);
                    }
                    return;
                }
                if (whitespaceOnly) {
                    if (fDocumentHandler_ != null) {
                        fDocumentHandler_.characters(text, augs);
                    }
                    return;
                }
                closeElement(HTMLElements.HEAD);
                forceStartBody();
            }
            else if (fSeenBodyOrFrameset_) {
                if (fDocumentHandler_ != null) {
                    fDocumentHandler_.characters(text, augs);
                }
                return;
            }
            else if (!whitespaceOnly) {
                flushAfterHeadEntries();
                forceStartBody();
            }
            else {
                if (fSeenHeadElement) {
                    bufferAfterHead(text, augs, false, null);
                }
                else {
                    fLostText_.add(text, augs);
                }
                return;
            }
        }

        if (!whitespaceOnly && !fDocumentFragment) {
            if (fReportErrors && fElementStack.length > 0) {
                final Info top = fElementStack.peek();
                if (top.element.code == HTMLElements.TABLE) {
                    fErrorReporter.reportWarning("HTML2009", new Object[] {top.qname.getRawname(), "tbody"});
                }
            }
            reopenFormattingElements(null);
        }

        if (fDocumentHandler_ != null) {
            fDocumentHandler_.characters(text, augs);
        }
    }

    // ---- protected helper methods per api_spec ----

    boolean isSvgOpen() {
        return fElementStack.isOpen(HTMLElements.SVG);
    }

    protected boolean reopenFormattingElements(final Element newElement) {
        if (fFormattingStack.length == 0) {
            return false;
        }
        if (newElement != null && (newElement.isBlock() || newElement.code == HTMLElements.TR
                || newElement.code == HTMLElements.TD || newElement.code == HTMLElements.TH
                || newElement.code == HTMLElements.TBODY || newElement.code == HTMLElements.THEAD
                || newElement.code == HTMLElements.TFOOT || newElement.code == HTMLElements.CAPTION)) {
            return false;
        }
        fReopenList_.clear();
        for (int i = fFormattingStack.length - 1; i >= 0; i--) {
            final Info info = fFormattingStack.data[i];
            if (info == null) {
                break;
            }
            if (fElementStack.isOpen(info.element.code)) {
                break;
            }
            fReopenList_.add(info);
        }
        if (fReopenList_.isEmpty()) {
            return false;
        }
        for (int i = fReopenList_.size() - 1; i >= 0; i--) {
            final Info info = fReopenList_.get(i);
            final XMLAttributes attrs = info.attributes != null ? info.attributes : EMPTY_ATTRS;
            pushAndEmitStart(info.element, info.qname, attrs, synthesizedAugs());
        }
        fReopenList_.clear();
        return true;
    }

    protected Element getElement(final QName elementName) {
        String name = elementName.getRawname();
        if ((name == null || name.isEmpty() || fNamespaces)
                && elementName.getLocalpart() != null && !elementName.getLocalpart().isEmpty()) {
            name = elementName.getLocalpart();
        }
        final Element element = fElementsProvider_.getElement(name);
        if (element != null) {
            return element;
        }
        return fDefaultElements_.NO_SUCH_ELEMENT;
    }

    protected final void callStartElement(final QName element, final XMLAttributes attrs,
            final Augmentations augs) throws XNIException {
        if (fDocumentHandler_ != null) {
            fDocumentHandler_.startElement(element, attrs, augs);
        }
    }

    protected final void callEndElement(final QName element,
            final Augmentations augs) throws XNIException {
        if (fDocumentHandler_ != null) {
            fDocumentHandler_.endElement(element, augs);
        }
    }

    protected final int getElementDepth(final Element element) {
        final int minDepth = fFragmentContextDepth_;
        final int maxScan = Math.max(minDepth, fElementStack.length - fMaxContextSearchDepth_);
        for (int i = fElementStack.length - 1; i >= maxScan; i--) {
            final Info info = fElementStack.data[i];
            if (info.element.code == element.code) {
                return fElementStack.length - i;
            }
        }
        return -1;
    }

    protected boolean hasOpenParent(final Element element) {
        if (element.parent == null || element.parent.length == 0) {
            return true;
        }
        final int limit = Math.max(fFragmentContextDepth_, fElementStack.length - fMaxParentSearchDepth_);
        for (int i = fElementStack.length - 1; i >= limit; i--) {
            final Info info = fElementStack.data[i];
            if (element.isParent(info.element)) {
                return true;
            }
            if (info.element.code == HTMLElements.TEMPLATE) {
                return false;
            }
        }
        return false;
    }

    protected final Augmentations synthesizedAugs() {
        return fAugmentations ? SynthesizedItem.INSTANCE : null;
    }

    protected static short getNamesValue(final String value) {
        if ("lower".equals(value)) {
            return HTMLScanner.NAMES_LOWERCASE;
        }
        if ("upper".equals(value)) {
            return HTMLScanner.NAMES_UPPERCASE;
        }
        return HTMLScanner.NAMES_NO_CHANGE;
    }

    // ---- internal balancing helpers ----

    private void pushAndEmitStart(final Element element, final QName elem,
            final XMLAttributes attrs, final Augmentations augs) {
        fElementStack.push(new Info(element, elem, attrs));
        callStartElement(elem, attrs, augs);
    }

    private void forceStartHtml() {
        if (!fSeenRootElement) {
            fSeenRootElement = true;
            forceStartElement(HTMLElements.HTML, "html");
        }
    }

    private void forceStartBody() {
        if (!fSeenRootElement) {
            forceStartHtml();
        }
        if (!fSeenHeadElement) {
            forceStartElement(HTMLElements.HEAD, "head");
            forceEndElement(HTMLElements.HEAD);
        }
        else if (fElementStack.isOpen(HTMLElements.HEAD)) {
            closeElement(HTMLElements.HEAD);
        }
        flushAfterHeadEntries();
        if (!fSeenBodyElement) {
            fSeenBodyElement = true;
            fSeenBodyOrFrameset_ = true;
            fInBodyStart_ = true;
            forceStartElement(HTMLElements.BODY, "body");
            fInBodyStart_ = false;
            if (!fLostText_.isEmpty()) {
                fLostText_.refeed(fDocumentHandler_);
            }
        }
    }

    private void forceStartElement(final short code, final String rawLower) {
        final String name = modifyName(rawLower);
        fTempQName_.setValues(null, name, name, null);
        final Element element = fElementsProvider_.getElement(rawLower);
        fForcedStartElement_ = true;
        fForcedDepth_++;
        try {
            pushAndEmitStart(element, fTempQName_, EMPTY_ATTRS, synthesizedAugs());
        }
        finally {
            fForcedDepth_--;
            fForcedStartElement_ = false;
        }
    }

    private void forceEndElement(final short code) {
        if (fElementStack.isOpen(code)) {
            closeElement(code);
        }
    }

    private void closeElement(final short code) {
        closeElementUpTo(code, synthesizedAugs());
    }

    private void closeElementUpTo(final short code, final Augmentations augs) {
        for (int i = fElementStack.length - 1; i >= fFragmentContextDepth_; i--) {
            if (fElementStack.data[i].element.code == code) {
                popDownTo(i, augs);
                return;
            }
        }
    }

    private void popDownTo(final int targetIndex, final Augmentations augs) {
        final int popCount = fElementStack.length - targetIndex;
        for (int i = 0; i < popCount; i++) {
            final Info info = fElementStack.pop();
            final boolean isTarget = i == popCount - 1;
            if (fReportErrors && !isTarget) {
                fErrorReporter.reportWarning("HTML2007",
                        new Object[] {fElementStack.length > 0 ? fElementStack.peek().qname.getRawname() : "",
                                info.qname.getRawname()});
            }
            if (info.element.code == HTMLElements.FORM) {
                fOpenedForm = false;
            }
            removeFromFormattingStack(info.element.code);
            callEndElement(info.qname, isTarget ? augs : synthesizedAugs());
        }
    }

    private void closeInsideSvg(final QName elem, final Augmentations augs) {
        for (int i = fElementStack.length - 1; i >= fFragmentContextDepth_; i--) {
            final Info info = fElementStack.data[i];
            if (info.qname.getRawname().equalsIgnoreCase(elem.getRawname())) {
                popDownTo(i, augs);
                return;
            }
            if (info.element.code == HTMLElements.SVG) {
                break;
            }
        }
        notifyIgnoredEnd(elem, augs);
    }

    private void handleAutoCloseOnStart(final Element element) {
        final short elemCode = element.code;
        if (fElementStack.length <= fFragmentContextDepth_) {
            return;
        }
        final int minIndex = Math.max(fFragmentContextDepth_, fElementStack.length - fMaxCloseSearchDepth_);

        // Close <option> before <option>/<optgroup>
        if (elemCode == HTMLElements.OPTION || elemCode == HTMLElements.OPTGROUP) {
            if (fElementStack.length > fFragmentContextDepth_
                    && fElementStack.peek().element.code == HTMLElements.OPTION) {
                popOne(synthesizedAugs());
            }
            if (elemCode == HTMLElements.OPTGROUP && fElementStack.length > fFragmentContextDepth_
                    && fElementStack.peek().element.code == HTMLElements.OPTGROUP) {
                popOne(synthesizedAugs());
            }
            return;
        }

        // Direct top-of-stack / bounded-scope closing driven by Element.closes(short).
        if (element.closes != null && element.closes.length > 0) {
            for (int i = fElementStack.length - 1; i >= minIndex; i--) {
                final Info open = fElementStack.data[i];
                final short openCode = open.element.code;
                if (openCode == HTMLElements.HTML || openCode == HTMLElements.BODY
                        || openCode == HTMLElements.HEAD || openCode == HTMLElements.TEMPLATE) {
                    break;
                }
                if (element.closes(openCode)) {
                    if (fReportErrors) {
                        fErrorReporter.reportWarning("HTML2005",
                                new Object[] {element.name, open.qname.getRawname()});
                    }
                    popDownTo(i, synthesizedAugs());
                    continue;
                }
                // Respect scoping bounds so e.g. <table> isolates inner <p>/<li>.
                if (openCode == HTMLElements.TABLE || openCode == HTMLElements.TD
                        || openCode == HTMLElements.TH || openCode == HTMLElements.CAPTION
                        || openCode == HTMLElements.OBJECT || openCode == HTMLElements.APPLET
                        || openCode == HTMLElements.MARQUEE || openCode == HTMLElements.BUTTON) {
                    break;
                }
            }
        }
    }

    private void ensureProperParent(final Element element) {
        final short code = element.code;
        if (code == HTMLElements.TR) {
            if (!isOpenInScope(HTMLElements.TBODY, 3) && !isOpenInScope(HTMLElements.THEAD, 3)
                    && !isOpenInScope(HTMLElements.TFOOT, 3)) {
                if (fElementStack.length >= fFragmentContextDepth_
                        && fElementStack.length > 0
                        && fElementStack.peek().element.code == HTMLElements.TABLE) {
                    forceStartElement(HTMLElements.TBODY, "tbody");
                }
                else if (isOpenInScope(HTMLElements.TABLE, fMaxParentSearchDepth_)) {
                    closeElement(HTMLElements.CAPTION);
                    closeElement(HTMLElements.COLGROUP);
                    forceStartElement(HTMLElements.TBODY, "tbody");
                }
            }
        }
        else if (code == HTMLElements.TD || code == HTMLElements.TH) {
            if (fElementStack.length >= fFragmentContextDepth_ && fElementStack.length > 0) {
                final int limit = Math.max(fFragmentContextDepth_, fElementStack.length - fMaxParentSearchDepth_);
                boolean foundTr = false;
                boolean foundRowGroup = false;
                for (int i = fElementStack.length - 1; i >= limit; i--) {
                    final short c = fElementStack.data[i].element.code;
                    if (c == HTMLElements.TR) {
                        foundTr = true;
                        break;
                    }
                    if (c == HTMLElements.TBODY || c == HTMLElements.THEAD || c == HTMLElements.TFOOT) {
                        foundRowGroup = true;
                        break;
                    }
                    if (c == HTMLElements.TABLE || c == HTMLElements.TEMPLATE) {
                        break;
                    }
                }
                if (!foundTr) {
                    if (!foundRowGroup) {
                        forceStartElement(HTMLElements.TBODY, "tbody");
                    }
                    forceStartElement(HTMLElements.TR, "tr");
                }
            }
        }
        else if (code == HTMLElements.COL) {
            if (fElementStack.length > fFragmentContextDepth_
                    && fElementStack.peek().element.code == HTMLElements.TABLE) {
                forceStartElement(HTMLElements.COLGROUP, "colgroup");
            }
        }
    }

    private void adoptionAgencyEnd(final Element element, final QName elem,
            final Augmentations augs, final boolean isStart) {
        final int minIdx = Math.max(fFragmentContextDepth_, fElementStack.length - fMaxAdoptionDepth_);
        int matchIdx = -1;
        for (int i = fElementStack.length - 1; i >= minIdx; i--) {
            final Info info = fElementStack.data[i];
            if (info.element.code == element.code) {
                matchIdx = i;
                break;
            }
            if (isAdoptionBarrier(info.element.code)) {
                break;
            }
        }
        if (matchIdx < 0) {
            if (!isStart) {
                notifyIgnoredEnd(elem, augs);
            }
            return;
        }

        // Fast path: element is directly on top of stack.
        if (matchIdx == fElementStack.length - 1) {
            popOne(augs);
            return;
        }

        // Save intervening elements (for a/nobr un-nesting, include blocks like <div>).
        fReopenList_.clear();
        for (int i = fElementStack.length - 1; i > matchIdx; i--) {
            final Info top = fElementStack.pop();
            if (top.element.code == HTMLElements.FORM) {
                fOpenedForm = false;
            }
            if (isStart || top.element.isInline() || top.element.isFormatting()) {
                fReopenList_.add(top);
            }
            callEndElement(top.qname, synthesizedAugs());
        }

        // Pop the matching formatting element itself.
        final Info target = fElementStack.pop();
        removeFromFormattingStack(target.element.code);
        callEndElement(target.qname, isStart ? synthesizedAugs() : augs);

        // Reopen intervening elements in original order (capped by max adoption depth).
        final int reopenCount = Math.min(fReopenList_.size(), fMaxAdoptionDepth_);
        for (int i = reopenCount - 1; i >= 0; i--) {
            final Info saved = fReopenList_.get(i);
            if (!isElementDepthExceeded()) {
                final XMLAttributes attrs = saved.attributes != null ? saved.attributes : EMPTY_ATTRS;
                pushAndEmitStart(saved.element, saved.qname, attrs, synthesizedAugs());
            }
        }
        if (isStart && !fReopenList_.isEmpty()) {
            // Re-open clone of original <a>/<nobr> inside the innermost reopened element.
            final XMLAttributes cloneAttrs = target.attributes != null ? target.attributes : EMPTY_ATTRS;
            if (isElementDepthExceeded()) {
                callStartElement(target.qname, cloneAttrs, synthesizedAugs());
                callEndElement(target.qname, synthesizedAugs());
            }
            else {
                callStartElement(target.qname, cloneAttrs, synthesizedAugs());
                callEndElement(target.qname, synthesizedAugs());
            }
        }
        fReopenList_.clear();
    }

    private void popOne(final Augmentations augs) {
        final Info info = fElementStack.pop();
        if (info.element.code == HTMLElements.FORM) {
            fOpenedForm = false;
        }
        removeFromFormattingStack(info.element.code);
        callEndElement(info.qname, augs);
    }

    private void removeFromFormattingStack(final short code) {
        for (int i = fFormattingStack.length - 1; i >= 0; i--) {
            if (fFormattingStack.data[i] != null && fFormattingStack.data[i].element.code == code) {
                // Shift down remaining entries cleanly.
                final int move = fFormattingStack.length - i - 1;
                if (move > 0) {
                    System.arraycopy(fFormattingStack.data, i + 1, fFormattingStack.data, i, move);
                }
                fFormattingStack.data[--fFormattingStack.length] = null;
                return;
            }
        }
    }

    private int findOpenElement(final short code, final String rawname, final int maxDepth) {
        final int minIdx = Math.max(fFragmentContextDepth_, fElementStack.length - maxDepth);
        if (code != HTMLElements.UNKNOWN) {
            if (!fElementStack.isOpen(code)) {
                return -1;
            }
            for (int i = fElementStack.length - 1; i >= minIdx; i--) {
                if (fElementStack.data[i].element.code == code) {
                    return i;
                }
            }
            return -1;
        }
        for (int i = fElementStack.length - 1; i >= minIdx; i--) {
            if (fElementStack.data[i].qname.getRawname().equalsIgnoreCase(rawname)) {
                return i;
            }
        }
        return -1;
    }

    private int findHeadingInScope() {
        final int minIdx = Math.max(fFragmentContextDepth_, fElementStack.length - fMaxCloseSearchDepth_);
        for (int i = fElementStack.length - 1; i >= minIdx; i--) {
            final short c = fElementStack.data[i].element.code;
            if (isHeading(c)) {
                return i;
            }
            if (isAdoptionBarrier(c)) {
                break;
            }
        }
        return -1;
    }

    private boolean isOpenInScope(final short code, final int maxDepth) {
        if (!fElementStack.isOpen(code)) {
            return false;
        }
        final int minIdx = Math.max(fFragmentContextDepth_, fElementStack.length - maxDepth);
        for (int i = fElementStack.length - 1; i >= minIdx; i--) {
            if (fElementStack.data[i].element.code == code) {
                return true;
            }
        }
        return false;
    }

    private boolean isElementDepthExceeded() {
        return fElementStack.length >= fMaxElementDepth_;
    }

    private boolean isTemplateOpen() {
        return fElementStack.isOpen(HTMLElements.TEMPLATE);
    }

    private boolean isTableLikeOpen() {
        return fElementStack.isOpen(HTMLElements.TABLE)
                || fElementStack.isOpen(HTMLElements.TBODY)
                || fElementStack.isOpen(HTMLElements.THEAD)
                || fElementStack.isOpen(HTMLElements.TFOOT)
                || fElementStack.isOpen(HTMLElements.TR)
                || fElementStack.isOpen(HTMLElements.COLGROUP);
    }

    private boolean shouldBufferAfterHead() {
        return !fDocumentFragment
                && fSeenHeadElement
                && !fSeenBodyOrFrameset_
                && !fInBodyStart_
                && !fElementStack.isOpen(HTMLElements.HEAD)
                && fElementStack.isOpen(HTMLElements.HTML);
    }

    private void bufferAfterHead(final XMLString text, final Augmentations augs,
            final boolean isComment, final String target) {
        if (fAfterHeadEntries_ == null) {
            fAfterHeadEntries_ = new ArrayList<>(4);
        }
        fAfterHeadEntries_.add(new AfterHeadEntry(text.clone(),
                augs != null ? augs.clone() : null, isComment, target));
    }

    private void flushAfterHeadEntries() {
        if (fAfterHeadEntries_ == null || fAfterHeadEntries_.isEmpty() || fDocumentHandler_ == null) {
            return;
        }
        final int size = fAfterHeadEntries_.size();
        for (int i = 0; i < size; i++) {
            final AfterHeadEntry entry = fAfterHeadEntries_.get(i);
            if (entry.comment_) {
                fDocumentHandler_.comment(entry.text_, entry.augs_);
            }
            else if (entry.target_ != null) {
                fDocumentHandler_.processingInstruction(entry.target_, entry.text_, entry.augs_);
            }
            else {
                fDocumentHandler_.characters(entry.text_, entry.augs_);
            }
        }
        fAfterHeadEntries_.clear();
    }

    private void notifyIgnoredStart(final QName elem, final XMLAttributes attrs, final Augmentations augs) {
        if (tagBalancingListener != null) {
            tagBalancingListener.ignoredStartElement(elem, attrs, augs);
        }
    }

    private void notifyIgnoredEnd(final QName elem, final Augmentations augs) {
        if (tagBalancingListener != null) {
            tagBalancingListener.ignoredEndElement(elem, augs);
        }
    }

    private String modifyName(final String name) {
        return switch (fNamesElems) {
            case HTMLScanner.NAMES_UPPERCASE -> name.toUpperCase(Locale.ROOT);
            case HTMLScanner.NAMES_LOWERCASE -> name.toLowerCase(Locale.ROOT);
            default -> name;
        };
    }

    private static XMLString toXmlString(final QName elem, final XMLAttributes attrs, final boolean isEnd) {
        final StringBuilder sb = new StringBuilder();
        sb.append('<');
        if (isEnd) {
            sb.append('/');
        }
        sb.append(elem.getRawname());
        if (!isEnd && attrs != null) {
            final int count = attrs.getLength();
            for (int i = 0; i < count; i++) {
                sb.append(' ').append(attrs.getQName(i)).append("=\"").append(attrs.getValue(i)).append('"');
            }
        }
        sb.append('>');
        final char[] chars = sb.toString().toCharArray();
        return new XMLString(chars, 0, chars.length);
    }

    private static boolean shouldReopenFormatting(final Element element) {
        return element.isInline() && !element.isFormatting() && !element.isSpecial();
    }

    private static boolean isHeading(final short code) {
        for (final short h : HEADING_CODES) {
            if (code == h) {
                return true;
            }
        }
        return false;
    }

    private static boolean isRawTextContext(final short code) {
        for (final short c : RAW_TEXT_CONTEXT_CODES) {
            if (code == c) {
                return true;
            }
        }
        return false;
    }

    private static boolean isHeadOnlyElement(final short code) {
        return code == HTMLElements.TITLE || code == HTMLElements.BASE
                || code == HTMLElements.BASEFONT || code == HTMLElements.BGSOUND;
    }

    private static boolean isHeadAllowedElement(final short code) {
        return code == HTMLElements.META || code == HTMLElements.LINK
                || code == HTMLElements.STYLE || code == HTMLElements.SCRIPT
                || code == HTMLElements.NOSCRIPT || code == HTMLElements.NOFRAMES
                || code == HTMLElements.TEMPLATE;
    }

    private static boolean isTableSubElement(final short code) {
        return code == HTMLElements.CAPTION || code == HTMLElements.COLGROUP
                || code == HTMLElements.COL || code == HTMLElements.THEAD
                || code == HTMLElements.TBODY || code == HTMLElements.TFOOT
                || code == HTMLElements.TR || code == HTMLElements.TD
                || code == HTMLElements.TH;
    }

    private static boolean isAdoptionBarrier(final short code) {
        return code == HTMLElements.HTML || code == HTMLElements.BODY
                || code == HTMLElements.TABLE || code == HTMLElements.TD
                || code == HTMLElements.TH || code == HTMLElements.CAPTION
                || code == HTMLElements.TEMPLATE || code == HTMLElements.OBJECT
                || code == HTMLElements.APPLET || code == HTMLElements.MARQUEE;
    }

    // ---- nested types matching api_spec ----

    /** Buffered comment, PI, or whitespace node seen between {@code </head>} and {@code <body>}. */
    static final class AfterHeadEntry {
        final XMLString text_;
        final Augmentations augs_;
        final boolean comment_;
        final String target_;

        AfterHeadEntry(final XMLString text, final Augmentations augs,
                final boolean comment, final String target) {
            text_ = text;
            augs_ = augs;
            comment_ = comment;
            target_ = target;
        }
    }

    /** Saved start-element entry with deep-copied {@link QName} and cloned {@link Augmentations}. */
    static class ElementEntry {
        final QName name_;
        final Augmentations augs_;

        ElementEntry(final QName name, final Augmentations augs) {
            name_ = new QName(name);
            augs_ = augs != null ? augs.clone() : null;
        }
    }

    /** Open-element descriptor storing metadata, deep-copied {@link QName}, and optional attributes. */
    public static class Info {
        public final Element element;
        public final QName qname;
        public XMLAttributes attributes;

        public Info(final Element element, final QName qname) {
            this(element, qname, null);
        }

        public Info(final Element element, final QName qname, final XMLAttributes attributes) {
            this.element = element;
            this.qname = new QName(qname);
            if (attributes != null && attributes.getLength() > 0) {
                final int len = attributes.getLength();
                final XMLAttributesImpl copy = new XMLAttributesImpl();
                final QName attrName = new QName();
                for (int i = 0; i < len; i++) {
                    attributes.getName(i, attrName);
                    copy.addAttribute(attrName, attributes.getType(i), attributes.getValue(i));
                }
                this.attributes = copy;
            }
        }

        @Override
        public String toString() {
            return super.toString() + qname;
        }
    }

    /** Simple array-backed stack of {@link Info} records with bounded growth. */
    public static class InfoStack {
        public int length;
        public Info[] data;

        public InfoStack(final int initialCapacity) {
            data = new Info[Math.max(1, initialCapacity)];
        }

        public void push(final Info info) {
            if (length == data.length) {
                final int grow = Math.min(data.length, MAX_STACK_GROWTH);
                data = Arrays.copyOf(data, data.length + Math.max(1, grow));
            }
            data[length++] = info;
        }

        public Info pop() {
            final Info info = data[--length];
            data[length] = null;
            return info;
        }

        void clear() {
            Arrays.fill(data, 0, length, null);
            length = 0;
            if (data.length > MAX_RETAINED_STACK_CAPACITY) {
                data = new Info[16];
            }
        }

        @Override
        public String toString() {
            final StringBuilder sb = new StringBuilder("InfoStack(");
            for (int i = length - 1; i >= 0; i--) {
                sb.append(data[i]);
                if (i > 0) {
                    sb.append(", ");
                }
            }
            return sb.append(')').toString();
        }
    }

    /**
     * Array-backed {@link Info} stack maintaining O(1) open counts per {@link HTMLElements} code.
     */
    public static class InfoStackWithOpenCounters {
        public int length;
        public Info[] data;
        private final int[] openCounts_ = new int[ELEMENT_COUNT];

        public InfoStackWithOpenCounters(final int initialCapacity) {
            data = new Info[Math.max(1, initialCapacity)];
        }

        public void push(final Info info) {
            if (length == data.length) {
                final int grow = Math.min(data.length, MAX_STACK_GROWTH);
                data = Arrays.copyOf(data, data.length + Math.max(1, grow));
            }
            data[length++] = info;
            final short code = info.element.code;
            if (code >= 0 && code < ELEMENT_COUNT) {
                openCounts_[code]++;
            }
        }

        public Info peek() {
            return data[length - 1];
        }

        public Info pop() {
            final Info info = data[--length];
            data[length] = null;
            final short code = info.element.code;
            if (code >= 0 && code < ELEMENT_COUNT && openCounts_[code] > 0) {
                openCounts_[code]--;
            }
            return info;
        }

        public boolean isOpen(final short code) {
            return code >= 0 && code < ELEMENT_COUNT && openCounts_[code] > 0;
        }

        public void clear() {
            Arrays.fill(data, 0, length, null);
            length = 0;
            Arrays.fill(openCounts_, 0);
            if (data.length > MAX_RETAINED_STACK_CAPACITY) {
                data = new Info[16];
            }
        }

        @Override
        public String toString() {
            final StringBuilder sb = new StringBuilder("InfoStackWithOpenCounters(");
            for (int i = length - 1; i >= 0; i--) {
                sb.append(data[i]);
                if (i > 0) {
                    sb.append(", ");
                }
            }
            return sb.append(')').toString();
        }
    }
}
