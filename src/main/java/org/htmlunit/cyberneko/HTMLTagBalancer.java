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
import org.htmlunit.cyberneko.filters.NamespaceBinder;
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
 * <p>Maintains an open-element stack with O(1) open-count tracking per element code, a parallel
 * active formatting stack, buffered pre-body text ({@link LostText}), and buffered
 * after-{@code </head>} whitespace/comments/PIs so documents are balanced consistently with
 * browser rules while minimizing per-tag allocations.</p>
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

    private static final int MAX_BUFFERED_PRE_BODY_ENTRIES = 1024;
    private static final int MAX_BUFFERED_PRE_BODY_CHARS = 65_536;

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
    protected final InfoStack fFormattingStack = new InfoStack(4);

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

    private static final Info[] CACHED_LOWER_XHTML = new Info[HTMLElements.UNKNOWN];
    private static final Info[] CACHED_LOWER_NULL = new Info[HTMLElements.UNKNOWN];
    private static final Info[] CACHED_UPPER_XHTML = new Info[HTMLElements.UNKNOWN];
    private static final Info[] CACHED_UPPER_NULL = new Info[HTMLElements.UNKNOWN];

    static {
        for (short code = 0; code < HTMLElements.UNKNOWN; code++) {
            final Element el = HTMLElements.defaultElementByCode(code);
            if (el != null && el.code == code) {
                CACHED_LOWER_XHTML[code] = new Info(el,
                        new ImmutableQName(null, el.lowercaseName, el.lowercaseName, NamespaceBinder.XHTML_1_0_URI));
                CACHED_LOWER_NULL[code] = new Info(el,
                        new ImmutableQName(null, el.lowercaseName, el.lowercaseName, null));
                CACHED_UPPER_XHTML[code] = new Info(el,
                        new ImmutableQName(null, el.name, el.name, NamespaceBinder.XHTML_1_0_URI));
                CACHED_UPPER_NULL[code] = new Info(el,
                        new ImmutableQName(null, el.name, el.name, null));
            }
        }
    }

    private final QName fTempQName_ = new QName();
    private final QName fEmitQName_ = new QName();
    private final LostText fLostText_ = new LostText();
    private List<AfterHeadEntry> fAfterHeadEntries_;
    private boolean fSeenHeadElementEnd_;
    private boolean fSeenBodyOrFrameset_;
    private boolean fInBodyStart_;
    private boolean fAfterFrameset_;
    private boolean fHeadEndDeferred_;
    private boolean fSeenBodyEnd_;
    private boolean fSeenHtmlEnd_;
    private boolean fBodySynthesized_;
    private int fIgnoredBodyCount_;
    private boolean fIgnoredExplicitHtml_;
    private boolean fSkipNewlineAfterIgnoredHeadEnd_;
    private boolean fSawIgnoredHeadEnd_;
    private boolean fHeadClosedByHtmlEnd_;
    private QName fDeferredIgnoredHeadEndQName_;
    private Augmentations fDeferredIgnoredHeadEndAugs_;
    private Augmentations fHeadEndAugs_;
    private Augmentations fBodyEndAugs_;
    private String fBodyEndRawName_;
    private Augmentations fHtmlEndAugs_;
    private boolean fSeenRealElement_;
    private int fForcedDepth_;
    private boolean fForcedStartElement_;
    private boolean fForcedEndElement_;

    /** Lazily allocated scratch lists for adoption / reopening formatting elements. */
    private List<Info> fReopenList_;
    private List<Info> fPendingReopen_;
    /** Lazily allocated single-slot per-element-code pool for non-adopted attributed Info records. */
    private Info[] fPooledAttrInfoByCode_;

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

    static String[] recognizedFeaturesInternal() {
        return RECOGNIZED_FEATURES;
    }

    @Override
    public String[] getRecognizedProperties() {
        return RECOGNIZED_PROPERTIES.clone();
    }

    static String[] recognizedPropertiesInternal() {
        return RECOGNIZED_PROPERTIES;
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

        cleanup();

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
        fHeadEndDeferred_ = false;
        fSeenBodyEnd_ = false;
        fSeenHtmlEnd_ = false;
        fBodySynthesized_ = false;
        fIgnoredBodyCount_ = 0;
        fIgnoredExplicitHtml_ = false;
        fSkipNewlineAfterIgnoredHeadEnd_ = false;
        fSawIgnoredHeadEnd_ = false;
        fHeadClosedByHtmlEnd_ = false;
        fSeenRealElement_ = false;
        fForcedDepth_ = 0;
        fForcedStartElement_ = false;
        fForcedEndElement_ = false;
        fFragmentContextDepth_ = 0;
        fInRawTextContext_ = false;
    }

    void cleanup() {
        fElementStack.clear();
        fFormattingStack.clear();
        fLostText_.clear();
        if (fAfterHeadEntries_ != null) {
            fAfterHeadEntries_.clear();
        }
        if (fReopenList_ != null) {
            fReopenList_.clear();
        }
        if (fPendingReopen_ != null) {
            fPendingReopen_.clear();
        }
        fDeferredIgnoredHeadEndQName_ = null;
        fDeferredIgnoredHeadEndAugs_ = null;
        fHeadEndAugs_ = null;
        fBodyEndAugs_ = null;
        fBodyEndRawName_ = null;
        fHtmlEndAugs_ = null;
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
        cleanup();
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
        fHeadEndDeferred_ = false;
        fSeenBodyEnd_ = false;
        fBodyEndRawName_ = null;
        fSeenHtmlEnd_ = false;
        fBodySynthesized_ = false;
        fIgnoredBodyCount_ = 0;
        fIgnoredExplicitHtml_ = false;
        fSkipNewlineAfterIgnoredHeadEnd_ = false;
        fSawIgnoredHeadEnd_ = false;
        fHeadClosedByHtmlEnd_ = false;
        fSeenRealElement_ = false;
        fForcedDepth_ = 0;
        fForcedStartElement_ = false;
        fForcedEndElement_ = false;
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
            else if (isRawTextContext(element.code)
                    && !(isSvgOpen() && (element.code == HTMLElements.TITLE
                            || element.code == HTMLElements.STYLE))) {
                fInRawTextContext_ = true;
            }
        }
        int svgDepth = 0;
        for (int i = 0; i < fElementStack.length; i++) {
            final short c = fElementStack.data[i].element.code;
            if (c == HTMLElements.SVG) {
                svgDepth++;
            }
            else if ("foreignobject".equalsIgnoreCase(fElementStack.data[i].qname.getRawname()) && svgDepth > 0) {
                svgDepth = 0;
            }
        }
        if (svgDepth > 0) {
            htmlConfiguration_.getDocumentScanner().setSvgDepth(svgDepth);
        }
        if (fInRawTextContext_) {
            final short topCode = fElementStack.length > 0 ? fElementStack.peek().element.code : HTMLElements.UNKNOWN;
            if (topCode == HTMLElements.TITLE || topCode == HTMLElements.TEXTAREA) {
                htmlConfiguration_.getDocumentScanner().setFragmentRcData();
            }
            else {
                htmlConfiguration_.getDocumentScanner().setFragmentPlainText();
            }
        }
        fSeenAnything = fFragmentContextDepth_ > 0;
    }

    @Override
    public void xmlDecl(final String version, final String encoding, final String standalone,
            final Augmentations augs) throws XNIException {
        if (!fSeenRootElement && fDocumentHandler_ != null) {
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
        if (!fDocumentFragment && fFragmentContextDepth_ == 0) {
            if (!fSeenRootElement) {
                if (fReportErrors) {
                    fErrorReporter.reportError("HTML2000", null);
                    fErrorReporter.reportWarning("HTML2006", new Object[] {modifyName("body")});
                    if (!fSeenHeadElement) {
                        fErrorReporter.reportWarning("HTML2002", new Object[] {modifyName("head"), modifyName("html")});
                    }
                }
                forceStartBody();
            }
            else if (!fSeenBodyOrFrameset_) {
                fLostText_.clear();
                if (fHeadEndDeferred_ && (fSeenHtmlEnd_ || fDeferredIgnoredHeadEndQName_ != null)
                        && fAfterHeadEntries_ != null && !fAfterHeadEntries_.isEmpty()) {
                    flushAfterHeadEntries();
                }
                forceStartBody();
            }
        }

        // Flush buffered after-head entries before closing open elements.
        if (fAfterHeadEntries_ != null && !fAfterHeadEntries_.isEmpty()) {
            flushAfterHeadEntries();
        }

        // Pop all remaining open elements (excluding fragment context entries).
        while (fElementStack.length > fFragmentContextDepth_) {
            final Info info = fElementStack.pop();
            if (fReportErrors && info.element.code != HTMLElements.HEAD
                    && !(info.element.code == HTMLElements.BODY && fSeenBodyEnd_)
                    && !(info.element.code == HTMLElements.HTML && fSeenHtmlEnd_)
                    && (fSeenRealElement_ || (info.element.code != HTMLElements.BODY
                            && info.element.code != HTMLElements.HTML))) {
                if (fSeenBodyEnd_ && info.element.code != HTMLElements.BODY
                        && info.element.code != HTMLElements.HTML) {
                    fErrorReporter.reportWarning("HTML2007", new Object[] {
                        fBodyEndRawName_ != null ? fBodyEndRawName_ : modifyName("body"),
                        info.qname.getRawname()
                    });
                }
                else {
                    fErrorReporter.reportWarning("HTML2001", new Object[] {info.qname.getRawname()});
                }
            }
            Augmentations endAugs = synthesizedAugs();
            boolean wasDeferredHead = false;
            if (info.element.code == HTMLElements.HEAD && fHeadEndDeferred_) {
                endAugs = fHeadEndAugs_;
                fHeadEndAugs_ = null;
                fHeadEndDeferred_ = false;
                wasDeferredHead = true;
            }
            else if (info.element.code == HTMLElements.BODY && fBodyEndAugs_ != null) {
                endAugs = fBodyEndAugs_;
            }
            else if (info.element.code == HTMLElements.HTML && fHtmlEndAugs_ != null) {
                endAugs = fHtmlEndAugs_;
            }
            if (!fSeenRealElement_ && info.qname.getUri() != null
                    && (info.element.code == HTMLElements.BODY || info.element.code == HTMLElements.HTML)) {
                fTempQName_.setValues(info.qname.getPrefix(), info.qname.getLocalpart(),
                        info.qname.getRawname(), null);
                callEndElement(fTempQName_, endAugs);
            }
            else {
                callEndElement(info.qname, endAugs);
            }
            if (wasDeferredHead) {
                flushDeferredIgnoredHeadEnd();
            }
        }

        fLostText_.clear();
        fFormattingStack.clear();
        if (fPendingReopen_ != null) {
            fPendingReopen_.clear();
        }

        if (fDocumentHandler_ != null) {
            fDocumentHandler_.endDocument(augs);
        }
    }

    @Override
    public void comment(final XMLString text, final Augmentations augs) throws XNIException {
        if ((fSeenRootElementEnd || fSeenBodyEnd_) && fIgnoreOutsideContent
                && (!fDocumentFragment || fFragmentContextDepth_ == 0)) {
            return;
        }
        fSeenAnything = true;
        if (shouldBufferAfterHead()) {
            bufferAfterHead(text, augs, true, null);
            return;
        }
        if (!fDocumentFragment && fFragmentContextDepth_ == 0 && !fSeenBodyOrFrameset_
                && !fElementStack.isOpen(HTMLElements.HEAD) && !fLostText_.isEmpty()) {
            fSeenRealElement_ = true;
            forceStartBody();
        }
        if (fDocumentHandler_ != null) {
            fDocumentHandler_.comment(text, augs);
        }
    }

    @Override
    public void processingInstruction(final String target, final XMLString data,
            final Augmentations augs) throws XNIException {
        if ((fSeenRootElementEnd || fSeenBodyEnd_) && fIgnoreOutsideContent
                && (!fDocumentFragment || fFragmentContextDepth_ == 0)) {
            return;
        }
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
        if (!fDocumentFragment && fFragmentContextDepth_ == 0 && !fSeenBodyOrFrameset_
                && !fElementStack.isOpen(HTMLElements.HEAD) && !fLostText_.isEmpty()) {
            fSeenRealElement_ = true;
            forceStartBody();
        }
        if (fDocumentHandler_ != null) {
            fDocumentHandler_.processingInstruction(target, data, augs);
        }
    }

    @Override
    public void startCDATA(final Augmentations augs) throws XNIException {
        fSeenAnything = true;
        if (!fDocumentFragment && fFragmentContextDepth_ == 0 && !fSeenBodyOrFrameset_) {
            forceStartBody();
        }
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

        // Ignore orphan table sub-elements outside any table before marking real element seen.
        if (!isForced && !isSvgOpen() && isTableSubElement(elemCode)
                && !isTableLikeOpen() && !isTemplateOpen()) {
            notifyIgnoredStart(elem, attrs, augs);
            return;
        }

        final boolean hadPriorElement = fSeenRealElement_;
        if (!isForced) {
            fSeenRealElement_ = true;
        }

        // Inside SVG foreign content: breakout HTML tags close <svg> (except inside <title>); void emit empty.
        if (!isForced && isSvgOpen() && elemCode != HTMLElements.SVG) {
            if (closesSvg(elemCode) && !isSvgTitleOpen()) {
                closeElement(HTMLElements.SVG);
            }
            else {
                if (elemCode == HTMLElements.TABLE && fElementStack.isOpen(HTMLElements.TR)
                        && !fElementStack.isOpen(HTMLElements.TABLE)) {
                    notifyIgnoredEnd(elem, synthesizedAugs());
                }
                if (elemCode != HTMLElements.A && elemCode != HTMLElements.NOBR) {
                    handleAutoCloseOnStart(element);
                }
                else if (isOpenInScope(elemCode, fMaxAdoptionDepth_)) {
                    adoptionAgencyEnd(element, elem, augs, true);
                }
                if (element.isEmpty()) {
                    if (fDocumentHandler_ != null) {
                        fDocumentHandler_.emptyElement(elem, attrs, augs);
                    }
                    return;
                }
                if (isElementDepthExceeded()) {
                    notifyIgnoredStart(elem, attrs, augs);
                    return;
                }
                final Info pushedInfo = createInfo(element, elem, attrs);
                fElementStack.push(pushedInfo);
                callStartElement(elem, attrs, augs);
                if (element.isFormatting()) {
                    pushFormattingElement(pushedInfo);
                }
                return;
            }
        }

        // In fragment mode without an explicit <html>, unknown elements directly inside <head> close immediately.
        if (!isForced && fDocumentFragment && !fSeenRealHtmlElement
                && elemCode == HTMLElements.UNKNOWN
                && fElementStack.length > 0
                && fElementStack.peek().element.code == HTMLElements.HEAD) {
            callStartElement(elem, attrs, augs);
            callEndElement(elem, synthesizedAugs());
            return;
        }

        fSkipNewlineAfterIgnoredHeadEnd_ = false;

        // Inside HTML5 raw-text fragment context (e.g., <title>, <textarea>, <script>, <style>).
        if (fInRawTextContext_ && !isForced) {
            if (fDocumentHandler_ != null) {
                fDocumentHandler_.characters(toXmlString(elem, attrs, false), augs);
            }
            return;
        }

        // Inside SVG (outside <foreignObject> and <svg><title>), HTML breakout start tags close <svg>.
        if (!isForced && isSvgOpen() && elemCode != HTMLElements.SVG
                && elemCode != HTMLElements.STYLE && elemCode != HTMLElements.TITLE
                && closesSvg(elemCode) && !isSvgTitleOpen()) {
            closeElement(HTMLElements.SVG);
        }

        // When parsing a fragment inside <head> context and encountering a non-head element (e.g. <b>),
        // close <head> and open <body> (matching html5 fragment balancing).
        if (!isForced && fDocumentFragment && fFragmentContextDepth_ > 0
                && fElementStack.length == fFragmentContextDepth_
                && fElementStack.peek().element.code == HTMLElements.HEAD
                && elemCode != HTMLElements.HEAD && elemCode != HTMLElements.HTML
                && !isHeadOnlyElement(elemCode) && !isHeadAllowedElement(elemCode)) {
            final QName headQ = new QName(null, modifyName("head"), modifyName("head"),
                    fNamespaces ? org.htmlunit.cyberneko.filters.NamespaceBinder.XHTML_1_0_URI : null);
            callStartElement(headQ, EMPTY_ATTRS, synthesizedAugs());
            callEndElement(headQ, synthesizedAugs());
            closeElementUpTo(HTMLElements.HEAD, synthesizedAugs());
            fSeenBodyElement = true;
            fSeenBodyOrFrameset_ = true;
            forceStartElement(HTMLElements.BODY, "body");
        }

        // Handle <html>
        if (elemCode == HTMLElements.HTML) {
            if (fDocumentFragment) {
                if (isTemplateOpen() || (fFragmentContextDepth_ == 0 && hadPriorElement && !fSeenRootElement)) {
                    notifyIgnoredStart(elem, attrs, augs);
                    return;
                }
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
                if (!isForced) {
                    fIgnoredExplicitHtml_ = true;
                }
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
            if (!isForced && fSeenBodyOrFrameset_) {
                notifyIgnoredStart(elem, attrs, augs);
                return;
            }
            if (fDocumentFragment) {
                if (fFragmentContextDepth_ > 0 || fSeenHeadElement || (hadPriorElement && !fSeenRootElement)) {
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

        // Handle <body> (including prefixed XHTML body like <h:body xmlns:h='http://www.w3.org/1999/xhtml'>)
        if (elemCode == HTMLElements.BODY || (elemCode == HTMLElements.UNKNOWN
                && isPrefixedXhtmlBody(elem, attrs))) {
            if ((fDocumentFragment && (fFragmentContextDepth_ > 0 || (hadPriorElement && !fSeenRootElement)))
                    || isTemplateOpen() || fSeenBodyOrFrameset_) {
                if (!fDocumentFragment && !isForced && !isTemplateOpen() && fSeenBodyElement) {
                    fIgnoredBodyCount_++;
                }
                notifyIgnoredStart(elem, attrs, augs);
                return;
            }
            if (fDocumentFragment && !fSeenRootElement) {
                forceStartHtml();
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

        // Ignore <frame> outside <frameset> (allowed inside <template> in fragment mode).
        if (!isForced && elemCode == HTMLElements.FRAME
                && !fElementStack.isOpen(HTMLElements.FRAMESET)
                && !(fDocumentFragment && isTemplateOpen())) {
            notifyIgnoredStart(elem, attrs, augs);
            return;
        }

        // Inside or after <frameset>, ignore elements other than frameset/frame/noframes.
        if (!isForced && (fElementStack.isOpen(HTMLElements.FRAMESET) || fAfterFrameset_)
                && elemCode != HTMLElements.FRAMESET && elemCode != HTMLElements.FRAME
                && elemCode != HTMLElements.NOFRAMES && elemCode != HTMLElements.HTML) {
            notifyIgnoredStart(elem, attrs, augs);
            return;
        }

        // Handle <frameset>
        if (elemCode == HTMLElements.FRAMESET) {
            if (!fDocumentFragment || fFragmentContextDepth_ == 0) {
                if (fSeenBodyElement || !fLostText_.isEmpty()) {
                    if (!fSeenBodyElement && !fLostText_.isEmpty()) {
                        forceStartBody();
                    }
                    notifyIgnoredStart(elem, attrs, augs);
                    return;
                }
                if (!fSeenRootElement) {
                    forceStartHtml();
                }
                if (!fSeenHeadElement) {
                    fSeenHeadElement = true;
                    forceStartElement(HTMLElements.HEAD, "head");
                    forceEndElement(HTMLElements.HEAD);
                }
                else if (fElementStack.isOpen(HTMLElements.HEAD)) {
                    closeElement(HTMLElements.HEAD);
                }
                flushAfterHeadEntries();
                fSeenBodyOrFrameset_ = true;
            }
            pushAndEmitStart(element, elem, attrs, augs);
            return;
        }

        // Ignore extra elements after </body> or </html> when ignore-outside-content is enabled.
        if ((fSeenRootElementEnd || fSeenBodyEnd_) && fIgnoreOutsideContent
                && (!fDocumentFragment || fFragmentContextDepth_ == 0)) {
            if (!fDocumentFragment && fSeenBodyEnd_ && elemCode != HTMLElements.HTML
                    && elemCode != HTMLElements.HEAD && elemCode != HTMLElements.BODY) {
                final String bodyName = modifyName("body");
                fTempQName_.setValues(null, bodyName, bodyName, null);
                notifyIgnoredStart(fTempQName_, EMPTY_ATTRS, synthesizedAugs());
            }
            notifyIgnoredStart(elem, attrs, augs);
            return;
        }

        // Nested <table> directly inside table structure (not inside TD/TH/CAPTION) closes the open <table>.
        if (!isForced && elemCode == HTMLElements.TABLE && fElementStack.length > fFragmentContextDepth_
                && !isTemplateOpen()) {
            final short top = fElementStack.peek().element.code;
            if (top == HTMLElements.TABLE || top == HTMLElements.COLGROUP
                    || top == HTMLElements.TBODY || top == HTMLElements.THEAD
                    || top == HTMLElements.TFOOT || top == HTMLElements.TR) {
                closeElement(HTMLElements.TABLE);
            }
        }

        // Handle <form>: ignore nested forms; immediately close forms inside table structure.
        if (elemCode == HTMLElements.FORM) {
            if (fOpenedForm && !isTemplateOpen()) {
                notifyIgnoredStart(elem, attrs, augs);
                return;
            }
            if (!isForced && fElementStack.length > 0 && !isTemplateOpen() && isInTableStructureOutsideCell()) {
                callStartElement(elem, attrs, augs);
                final String uri = fNamespaces
                        ? org.htmlunit.cyberneko.filters.NamespaceBinder.XHTML_1_0_URI : null;
                fTempQName_.setValues(elem.getPrefix(), elem.getLocalpart(), elem.getRawname(), uri);
                callEndElement(fTempQName_, synthesizedAugs());
                fOpenedForm = false;
                return;
            }
        }

        // Handle <select> nesting and form controls that implicitly close an open <select>.
        if (!isForced && !isTemplateOpen()) {
            if (elemCode == HTMLElements.SELECT && fElementStack.isOpen(HTMLElements.SELECT)) {
                if (fFragmentContextDepth_ == 0) {
                    closeElement(HTMLElements.SELECT);
                }
                notifyIgnoredStart(elem, attrs, augs);
                return;
            }
            if ((elemCode == HTMLElements.INPUT || elemCode == HTMLElements.KEYGEN
                    || elemCode == HTMLElements.TEXTAREA) && fElementStack.isOpen(HTMLElements.SELECT)) {
                closeElement(HTMLElements.SELECT);
            }
        }

        // Special fragment context rules.
        if (fFragmentContextDepth_ > 0 && !isForced) {
            if (elemCode == HTMLElements.P && fElementStack.isOpen(HTMLElements.P)) {
                int pIdx = -1;
                for (int i = fElementStack.length - 1; i >= 0; i--) {
                    if (fElementStack.data[i].element.code == HTMLElements.P) {
                        pIdx = i;
                        break;
                    }
                }
                if (pIdx >= 0 && pIdx < fFragmentContextDepth_) {
                    // Close context entries down through <p>, preserving localpart while rawname remains null.
                    while (fElementStack.length > pIdx) {
                        final Info popped = fElementStack.pop();
                        if (fFragmentContextDepth_ > fElementStack.length) {
                            fFragmentContextDepth_ = fElementStack.length;
                        }
                        callEndElement(popped.qname, synthesizedAugs());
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

        // Ensure proper html / head / body structure for non-fragment documents (and explicit <html> in fragments).
        if ((!fDocumentFragment || fSeenRealHtmlElement) && fFragmentContextDepth_ == 0
                && !isForced && !isTemplateOpen()) {
            if (!fSeenBodyOrFrameset_) {
                if (isHeadOnlyElement(elemCode)) {
                    if (!fSeenRootElement) {
                        forceStartHtml();
                    }
                    if (!fDocumentFragment && !fSeenHeadElement) {
                        fSeenHeadElement = true;
                        forceStartElement(HTMLElements.HEAD, "head");
                    }
                }
                else if (isHeadAllowedElement(elemCode)
                        && (!fSeenHeadElementEnd_ || fHeadEndDeferred_)
                        && !fElementStack.isOpen(HTMLElements.BODY)) {
                    if (!fSeenRootElement) {
                        forceStartHtml();
                    }
                    if (!fDocumentFragment && !fSeenHeadElement) {
                        fSeenHeadElement = true;
                        forceStartElement(HTMLElements.HEAD, "head");
                    }
                }
                else if (elemCode != HTMLElements.NOFRAMES && elemCode != HTMLElements.META
                        && elemCode != HTMLElements.LINK && elemCode != HTMLElements.BASE
                        && elemCode != HTMLElements.BASEFONT && elemCode != HTMLElements.BGSOUND) {
                    if (fElementStack.isOpen(HTMLElements.HEAD)) {
                        final Augmentations hAugs = fHeadEndDeferred_ ? fHeadEndAugs_ : synthesizedAugs();
                        fHeadEndAugs_ = null;
                        fHeadEndDeferred_ = false;
                        closeElementUpTo(HTMLElements.HEAD, hAugs);
                        flushDeferredIgnoredHeadEnd();
                        flushAfterHeadEntries();
                    }
                    if (!fSeenBodyElement) {
                        if (fReportErrors) {
                            fErrorReporter.reportWarning("HTML2002", new Object[] {elem.getRawname(), "body"});
                            if (!fSeenHeadElement) {
                                fErrorReporter.reportWarning("HTML2002",
                                        new Object[] {modifyName("head"), modifyName("html")});
                            }
                        }
                        if (!fSeenRootElement) {
                            forceStartHtml();
                        }
                        forceStartBody();
                    }
                }
                else if (!fSeenRootElement) {
                    forceStartHtml();
                }
            }
            else if (!fSeenRootElement) {
                forceStartHtml();
            }
        }

        // Flush any lazily deferred formatting elements before opening a new element.
        if (!isForced && fPendingReopen_ != null && !fPendingReopen_.isEmpty()) {
            flushPendingReopen();
        }

        // For <td>/<th>, inspect row/rowgroup scope BEFORE auto-closing an open cell (bounded 100-entry search).
        boolean tdNeedsRowGroup = false;
        boolean tdNeedsTr = false;
        boolean tdPreChecked = false;
        if (!isForced && (elemCode == HTMLElements.TD || elemCode == HTMLElements.TH)
                && !isElementDepthExceeded()
                && !(fElementStack.length > 0 && fElementStack.peek().element.code == HTMLElements.TEMPLATE)
                && fElementStack.length >= fFragmentContextDepth_ && fElementStack.length > 0) {
            final int limit = Math.max(0,
                    fElementStack.length - Math.max(fMaxParentSearchDepth_, 100));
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
            tdPreChecked = true;
            if (!foundTr) {
                tdNeedsTr = true;
                tdNeedsRowGroup = !foundRowGroup;
            }
        }

        // Auto-close conflicting open elements based on HTMLElements rules.
        if (!isForced) {
            if (elemCode == HTMLElements.META && !isSvgOpen()
                    && fElementStack.isOpen(HTMLElements.HEAD)
                    && fElementStack.isOpen(HTMLElements.NOSCRIPT)) {
                closeElement(HTMLElements.NOSCRIPT);
            }
            if (elemCode != HTMLElements.A && elemCode != HTMLElements.NOBR) {
                handleAutoCloseOnStart(element);
            }
            if (!isElementDepthExceeded()) {
                if (tdPreChecked) {
                    if (tdNeedsRowGroup) {
                        forceStartElement(HTMLElements.TBODY, "tbody");
                    }
                    if (tdNeedsTr) {
                        forceStartElement(HTMLElements.TR, "tr");
                    }
                }
                else {
                    ensureProperParent(element);
                }
            }
        }

        // Reopen active formatting elements for phrasing/inline/text-level content where appropriate.
        if (!isForced && shouldReopenFormatting(element)) {
            reopenFormattingElements(element);
        }

        if (isElementDepthExceeded()) {
            if (fDocumentHandler_ != null) {
                fDocumentHandler_.emptyElement(elem, attrs, augs);
            }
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
            if (fDocumentHandler_ != null) {
                fDocumentHandler_.emptyElement(elem, attrs, augs);
            }
            return;
        }

        final Info pushedInfo = pushAndEmitStart(element, elem, attrs, augs);
        if (element.isFormatting()) {
            pushFormattingElement(pushedInfo);
        }
    }

    @Override
    public void emptyElement(final QName elem, final XMLAttributes attrs,
            final Augmentations augs) throws XNIException {
        final Element element = getElement(elem);
        final boolean unknownInHeadFrag = fDocumentFragment && !fSeenRealHtmlElement
                && element.code == HTMLElements.UNKNOWN
                && fElementStack.length > 0
                && fElementStack.peek().element.code == HTMLElements.HEAD;
        startElement(elem, attrs, augs);
        if (element.isEmpty() || unknownInHeadFrag) {
            return;
        }
        if (fAllowSelfclosingTags
                || element.code == HTMLElements.UNKNOWN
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

        if ((fSeenRootElementEnd || fSeenBodyEnd_) && fIgnoreOutsideContent
                && (!fDocumentFragment || fFragmentContextDepth_ == 0)
                && !isForced && elemCode != HTMLElements.HTML && elemCode != HTMLElements.BODY) {
            notifyIgnoredEnd(elem, augs);
            return;
        }

        // In fragment mode, never pop past the fragment context stack.
        if (elemCode == HTMLElements.HTML) {
            if (fSkipNewlineAfterIgnoredHeadEnd_) {
                fSkipNewlineAfterIgnoredHeadEnd_ = false;
                fSawIgnoredHeadEnd_ = true;
            }
            if (!fDocumentFragment) {
                if (!fSeenRootElement) {
                    if (fIgnoreOutsideContent) {
                        fSeenRootElementEnd = true;
                    }
                    notifyIgnoredEnd(elem, augs);
                    return;
                }
                fSeenRootElementEnd = true;
                if (fIgnoredExplicitHtml_) {
                    return;
                }
                if (!fAfterFrameset_ && (!fElementStack.isOpen(HTMLElements.FRAMESET) || isSvgOpen())) {
                    fSeenHtmlEnd_ = true;
                    fHtmlEndAugs_ = augs != null ? augs.clone() : null;
                }
                else if (fAfterFrameset_) {
                    notifyIgnoredEnd(elem, augs);
                }
                if (fElementStack.isOpen(HTMLElements.HEAD) && !fHeadEndDeferred_) {
                    closeElement(HTMLElements.HEAD);
                    fSeenHeadElementEnd_ = true;
                    fHeadClosedByHtmlEnd_ = true;
                }
            }
            else {
                if (!fSeenRootElement && fIgnoreOutsideContent) {
                    fSeenRootElementEnd = true;
                }
                notifyIgnoredEnd(elem, augs);
            }
            return;
        }

        if (elemCode == HTMLElements.BODY) {
            if (!fDocumentFragment) {
                if (fIgnoredBodyCount_ > 0 && !fIgnoreOutsideContent) {
                    fIgnoredBodyCount_--;
                    return;
                }
                if (!fSeenBodyElement) {
                    notifyIgnoredEnd(elem, augs);
                    return;
                }
                fSeenBodyOrFrameset_ = true;
                if (fIgnoreOutsideContent && !fSeenBodyEnd_) {
                    fSeenBodyEnd_ = true;
                    fBodyEndAugs_ = augs != null ? augs.clone() : null;
                    closeElementUpTo(HTMLElements.BODY, augs);
                    return;
                }
                if (!fSeenBodyEnd_) {
                    fSeenBodyEnd_ = true;
                    fBodyEndRawName_ = elem.getRawname();
                    fBodyEndAugs_ = augs != null ? augs.clone() : null;
                }
            }
            else {
                if (fIgnoreOutsideContent && fFragmentContextDepth_ == 0 && fSeenBodyElement && !fSeenBodyEnd_) {
                    fSeenBodyEnd_ = true;
                    fBodyEndAugs_ = augs != null ? augs.clone() : null;
                    return;
                }
                notifyIgnoredEnd(elem, augs);
            }
            return;
        }

        if (elemCode == HTMLElements.HEAD) {
            if (isTemplateOpen() && !isForced) {
                notifyIgnoredEnd(elem, augs);
                return;
            }
            if (fElementStack.isOpen(HTMLElements.HEAD) && !fSeenHeadElementEnd_) {
                if (isForced || (fDocumentFragment && fFragmentContextDepth_ == 0 && fIgnoreOutsideContent)) {
                    closeElementUpTo(HTMLElements.HEAD, augs);
                }
                else {
                    fHeadEndDeferred_ = true;
                    fHeadEndAugs_ = augs != null ? augs.clone() : null;
                }
                fSeenHeadElementEnd_ = true;
            }
            else {
                if (!isForced && fHeadEndDeferred_) {
                    fDeferredIgnoredHeadEndQName_ = new QName(elem);
                    fDeferredIgnoredHeadEndAugs_ = augs != null ? augs.clone() : null;
                    return;
                }
                if (!isForced && fHeadClosedByHtmlEnd_) {
                    fHeadClosedByHtmlEnd_ = false;
                    return;
                }
                if (!isForced && !fSeenHeadElementEnd_ && !fDocumentFragment) {
                    fSkipNewlineAfterIgnoredHeadEnd_ = true;
                }
                notifyIgnoredEnd(elem, augs);
            }
            return;
        }

        if (elemCode == HTMLElements.NOFRAMES && !isForced
                && fElementStack.isOpen(HTMLElements.FRAMESET)) {
            notifyIgnoredEnd(elem, augs);
            return;
        }

        if (elemCode == HTMLElements.FRAMESET) {
            if (isSvgOpen()) {
                notifyIgnoredEnd(elem, augs);
                return;
            }
            if (fElementStack.isOpen(HTMLElements.FRAMESET)) {
                closeElementUpTo(HTMLElements.FRAMESET, augs);
                fAfterFrameset_ = true;
            }
            else {
                notifyIgnoredEnd(elem, augs);
            }
            return;
        }

        // Inside SVG: close directly up to matching element inside SVG scope, or break out on HTML block end tags.
        if (isSvgOpen() && elemCode != HTMLElements.SVG) {
            if (!closeInsideSvgAndCheck(elem, augs)) {
                final boolean hasOuter = isHeading(elemCode)
                        ? findHeadingInScope() >= fFragmentContextDepth_
                        : findOpenElement(elemCode, elem.getRawname(), fMaxCloseSearchDepth_) >= fFragmentContextDepth_;
                if (elemCode == HTMLElements.BR) {
                    startElement(elem, EMPTY_ATTRS, synthesizedAugs());
                }
                else if (elemCode == HTMLElements.P && !hasOuter && !isSvgTitleOpen()) {
                    closeElement(HTMLElements.SVG);
                    callStartElement(elem, EMPTY_ATTRS, synthesizedAugs());
                    callEndElement(elem, augs);
                }
                else if (closesSvg(elemCode) && hasOuter) {
                    closeElement(HTMLElements.SVG);
                    endElement(elem, augs);
                }
                else {
                    notifyIgnoredEnd(elem, augs);
                }
            }
            return;
        }

        // Empty void elements: ignore stray end tags (except </br> -> <br>, </p> -> <p></p>).
        if (element.isEmpty() && !isForced) {
            if (elemCode == HTMLElements.BR) {
                startElement(elem, EMPTY_ATTRS, synthesizedAugs());
            }
            return;
        }

        // Formatting elements use bounded adoption-style closing when misnested.
        if (!isForced && element.isFormatting()) {
            if (consumePendingReopen(elemCode)) {
                return;
            }
            if (isOpenInScope(elemCode, fMaxCloseSearchDepth_)) {
                adoptionAgencyEnd(element, elem, augs, false);
            }
            else {
                notifyIgnoredEnd(elem, augs);
            }
            return;
        }

        // Implicit <p> element on stray </p> (outside frameset/svg, non-recursive).
        if (elemCode == HTMLElements.P && !isForced && !isOpenInScope(HTMLElements.P, fMaxCloseSearchDepth_)) {
            if (fElementStack.isOpen(HTMLElements.FRAMESET) || fAfterFrameset_ || isSvgOpen()) {
                notifyIgnoredEnd(elem, augs);
                return;
            }
            if (!fDocumentFragment && fFragmentContextDepth_ == 0 && !fSeenBodyOrFrameset_) {
                forceStartBody();
            }
            callStartElement(elem, EMPTY_ATTRS, synthesizedAugs());
            callEndElement(elem, augs);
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

        // Explicit </form> always clears the form element pointer (even when augmentations are disabled).
        if (!isForced && elemCode == HTMLElements.FORM) {
            fOpenedForm = false;
        }

        // Table sub-element end tags cannot cross an inner <table> or <template> boundary.
        if (isTableSubElement(elemCode)) {
            if (!isForced && elemCode == HTMLElements.THEAD
                    && fElementStack.length > fFragmentContextDepth_
                    && fElementStack.peek().element.code == HTMLElements.TR) {
                notifyIgnoredEnd(elem, augs);
                return;
            }
            final int minIdx = Math.max(fFragmentContextDepth_, fElementStack.length - fMaxContextSearchDepth_);
            int matchIdx = -1;
            for (int i = fElementStack.length - 1; i >= minIdx; i--) {
                final short c = fElementStack.data[i].element.code;
                if (c == elemCode) {
                    matchIdx = i;
                    break;
                }
                if (c == HTMLElements.TABLE || c == HTMLElements.TEMPLATE) {
                    break;
                }
            }
            if (matchIdx < fFragmentContextDepth_) {
                notifyIgnoredEnd(elem, augs);
                return;
            }
            popDownTo(matchIdx, augs);
            return;
        }

        // General end-tag search bounded by fMaxContextSearchDepth_.
        if (elemCode == HTMLElements.LI) {
            final int minIdx = Math.max(fFragmentContextDepth_, fElementStack.length - fMaxContextSearchDepth_);
            int liIdx = -1;
            for (int i = fElementStack.length - 1; i >= minIdx; i--) {
                final short c = fElementStack.data[i].element.code;
                if (c == HTMLElements.LI) {
                    liIdx = i;
                    break;
                }
                if (c == HTMLElements.UL || c == HTMLElements.OL
                        || c == HTMLElements.MENU || c == HTMLElements.DIR
                        || c == HTMLElements.TABLE || c == HTMLElements.TEMPLATE) {
                    break;
                }
            }
            if (liIdx < fFragmentContextDepth_) {
                notifyIgnoredEnd(elem, augs);
                return;
            }
            popDownTo(liIdx, augs);
            return;
        }
        final int matchIndex = findOpenElement(elemCode, elem.getRawname(), fMaxContextSearchDepth_);
        if (matchIndex < fFragmentContextDepth_) {
            notifyIgnoredEnd(elem, augs);
            return;
        }

        popDownTo(matchIndex, augs);
    }

    @Override
    public void characters(final XMLString text, final Augmentations augs) throws XNIException {
        if (text == null || text.length() == 0) {
            return;
        }

        if ((fSeenRootElementEnd || fSeenBodyEnd_) && fIgnoreOutsideContent
                && (!fDocumentFragment || fFragmentContextDepth_ == 0)) {
            return;
        }

        if (fSkipNewlineAfterIgnoredHeadEnd_) {
            fSkipNewlineAfterIgnoredHeadEnd_ = false;
            if (text.charAt(0) == '\n') {
                if (text.length() == 1) {
                    return;
                }
                final char[] chars = text.getChars();
                characters(new XMLString().append(chars, 1, chars.length - 1), augs);
                return;
            }
        }

        if (fInRawTextContext_) {
            if (fDocumentHandler_ != null) {
                fDocumentHandler_.characters(text, augs);
            }
            return;
        }

        final boolean whitespaceOnly = HTMLScanner.isHtmlWhitespace(text);

        if (!fDocumentFragment && whitespaceOnly
                && ((fSeenBodyEnd_ && !fSeenHtmlEnd_)
                        || fAfterFrameset_
                        || (fSeenHtmlEnd_ && !fSeenBodyEnd_ && !fHeadEndDeferred_
                                && !fIgnoredExplicitHtml_ && !fSawIgnoredHeadEnd_))) {
            return;
        }

        if (!whitespaceOnly && !fDocumentFragment && isSvgOpen()
                && fElementStack.length > 0
                && fElementStack.peek().element.code == HTMLElements.HTML
                && fSeenBodyElement) {
            final String bodyName = modifyName("body");
            fTempQName_.setValues(null, bodyName, bodyName, null);
            notifyIgnoredStart(fTempQName_, EMPTY_ATTRS, synthesizedAugs());
        }

        if (shouldBufferAfterHead() && whitespaceOnly) {
            if (!fIgnoreOutsideContent) {
                bufferAfterHead(text, augs, false, null);
            }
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
        if (!fDocumentFragment && !fSeenBodyElement && !fAfterFrameset_ && !isTemplateOpen()) {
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
                    if (fHeadEndDeferred_ && !fSeenRootElementEnd) {
                        bufferAfterHead(text, augs, false, null);
                    }
                    else if (fDocumentHandler_ != null) {
                        fDocumentHandler_.characters(text, augs);
                    }
                    return;
                }
                final Augmentations hAugs = fHeadEndDeferred_ ? fHeadEndAugs_ : synthesizedAugs();
                fHeadEndAugs_ = null;
                fHeadEndDeferred_ = false;
                closeElementUpTo(HTMLElements.HEAD, hAugs);
                flushDeferredIgnoredHeadEnd();
                final int wsEnd = countLeadingHtmlWhitespace(text);
                flushAfterHeadEntries();
                if (wsEnd > 0 && fDocumentHandler_ != null) {
                    final char[] chars = text.getChars();
                    fDocumentHandler_.characters(new XMLString().append(chars, 0, wsEnd), augs);
                    forceStartBody();
                    fDocumentHandler_.characters(new XMLString().append(chars, wsEnd, chars.length - wsEnd), augs);
                    return;
                }
                forceStartBody();
            }
            else if (fSeenBodyOrFrameset_) {
                if (fDocumentHandler_ != null) {
                    fDocumentHandler_.characters(text, augs);
                }
                return;
            }
            else if (!whitespaceOnly) {
                if (!fSeenRootElement) {
                    if (!fIgnoreOutsideContent
                            && (fLostText_.size() >= MAX_BUFFERED_PRE_BODY_ENTRIES
                                    || fLostText_.totalChars() >= MAX_BUFFERED_PRE_BODY_CHARS)) {
                        forceStartBody();
                    }
                    else {
                        if (!fIgnoreOutsideContent || fLostText_.totalChars() < MAX_BUFFERED_PRE_BODY_CHARS) {
                            fLostText_.add(text, augs);
                        }
                        return;
                    }
                }
                else {
                    fSeenAnything = true;
                    if (fSeenHeadElement) {
                        final int wsEnd = countLeadingHtmlWhitespace(text);
                        flushAfterHeadEntries();
                        if (wsEnd > 0 && fDocumentHandler_ != null) {
                            final char[] chars = text.getChars();
                            final XMLString ws = new XMLString().append(chars, 0, wsEnd);
                            fDocumentHandler_.characters(ws, augs);
                            forceStartBody();
                            final XMLString rest = new XMLString().append(chars, wsEnd, chars.length - wsEnd);
                            fDocumentHandler_.characters(rest, augs);
                            return;
                        }
                    }
                    else {
                        flushAfterHeadEntries();
                    }
                    forceStartBody();
                }
            }
            else {
                if (fSeenHeadElement) {
                    bufferAfterHead(text, augs, false, null);
                }
                else if (!fSeenRootElement && fLostText_.totalChars() < MAX_BUFFERED_PRE_BODY_CHARS) {
                    fLostText_.add(text, augs);
                }
                return;
            }
        }
        fSeenAnything = true;

        if (fPendingReopen_ != null && !fPendingReopen_.isEmpty()) {
            flushPendingReopen();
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
        if (!fElementStack.isOpen(HTMLElements.SVG)) {
            return false;
        }
        for (int i = fElementStack.length - 1; i >= 0; i--) {
            final short c = fElementStack.data[i].element.code;
            if (c == HTMLElements.SVG) {
                return true;
            }
            final String raw = fElementStack.data[i].qname.getRawname();
            if ("foreignobject".equalsIgnoreCase(raw) || "desc".equalsIgnoreCase(raw)) {
                return false;
            }
        }
        return false;
    }

    private boolean isInTableStructureOutsideCell() {
        if (!(fElementStack.isOpen(HTMLElements.TR)
                || fElementStack.isOpen(HTMLElements.THEAD)
                || fElementStack.isOpen(HTMLElements.TBODY)
                || fElementStack.isOpen(HTMLElements.TFOOT)
                || fElementStack.isOpen(HTMLElements.TABLE))) {
            return false;
        }
        final int top = fElementStack.length - 1;
        final int stop = Math.max(0, top - fMaxContextSearchDepth_ + 1);
        for (int i = top; i >= stop; i--) {
            final short code = fElementStack.data[i].element.code;
            if (code == HTMLElements.TD || code == HTMLElements.TH
                    || code == HTMLElements.CAPTION || code == HTMLElements.TEMPLATE) {
                return false;
            }
            if (code == HTMLElements.TR || code == HTMLElements.THEAD
                    || code == HTMLElements.TBODY || code == HTMLElements.TFOOT
                    || code == HTMLElements.TABLE) {
                return true;
            }
        }
        return false;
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
        if (fReopenList_ != null) {
            fReopenList_.clear();
        }
        for (int i = fFormattingStack.length - 1; i >= 0; i--) {
            final Info info = fFormattingStack.data[i];
            if (info == null) {
                break;
            }
            if (fElementStack.isOpen(info.element.code)) {
                break;
            }
            if (fReopenList_ == null) {
                fReopenList_ = new ArrayList<>(8);
            }
            fReopenList_.add(info);
        }
        if (fReopenList_ == null || fReopenList_.isEmpty()) {
            return false;
        }
        boolean reopened = false;
        for (int i = fReopenList_.size() - 1; i >= 0; i--) {
            if (!isElementDepthExceeded()) {
                final Info info = fReopenList_.get(i);
                final XMLAttributes attrs = info.attributes != null ? info.attributes : EMPTY_ATTRS;
                pushAndEmitStart(info.element, info.qname, attrs, synthesizedAugs());
                reopened = true;
            }
        }
        fReopenList_.clear();
        return reopened;
    }

    protected Element getElement(final QName elementName) {
        String name = elementName.getRawname();
        final String uri = elementName.getUri();
        if ((name == null || name.isEmpty() || (fNamespaces
                && (uri == null || org.htmlunit.cyberneko.filters.NamespaceBinder.XHTML_1_0_URI.equals(uri))))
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
            fEmitQName_.setValues(element);
            fDocumentHandler_.startElement(fEmitQName_, attrs, augs);
        }
    }

    protected final void callEndElement(final QName element,
            final Augmentations augs) throws XNIException {
        if (fDocumentHandler_ != null) {
            fEmitQName_.setValues(element);
            fDocumentHandler_.endElement(fEmitQName_, augs);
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

    private void flushPendingReopen() {
        if (fPendingReopen_ == null || fPendingReopen_.isEmpty()) {
            return;
        }
        final int count = fPendingReopen_.size();
        for (int i = 0; i < count; i++) {
            final Info saved = fPendingReopen_.get(i);
            if (!isElementDepthExceeded()) {
                final XMLAttributes attrs = saved.attributes != null ? saved.attributes : EMPTY_ATTRS;
                pushAndEmitStart(saved.element, saved.qname, attrs, synthesizedAugs());
            }
        }
        fPendingReopen_.clear();
    }

    private boolean consumePendingReopen(final short elemCode) {
        if (fPendingReopen_ == null || fPendingReopen_.isEmpty()) {
            return false;
        }
        for (int i = fPendingReopen_.size() - 1; i >= 0; i--) {
            if (fPendingReopen_.get(i).element.code == elemCode) {
                fPendingReopen_.remove(i);
                removeFromFormattingStack(elemCode);
                return true;
            }
        }
        return false;
    }

    private void pushFormattingElement(final Info info) {
        final Element element = info.element;
        final String rawname = info.qname.getRawname();
        final XMLAttributes attrs = info.attributes;
        // HTML5 Noah's Ark rule: keep at most 3 active formatting elements with identical name and attributes.
        int sameCount = 0;
        int oldestMatchIdx = -1;
        for (int i = fFormattingStack.length - 1; i >= 0; i--) {
            final Info existing = fFormattingStack.data[i];
            if (existing == null) {
                break;
            }
            if (existing.element.code == element.code
                    && existing.qname.getRawname().equals(rawname)
                    && hasSameAttributes(existing.attributes, attrs)) {
                sameCount++;
                oldestMatchIdx = i;
                if (sameCount >= 3) {
                    break;
                }
            }
        }
        if (sameCount >= 3 && oldestMatchIdx >= 0) {
            final int move = fFormattingStack.length - oldestMatchIdx - 1;
            if (move > 0) {
                System.arraycopy(fFormattingStack.data, oldestMatchIdx + 1,
                        fFormattingStack.data, oldestMatchIdx, move);
            }
            fFormattingStack.data[--fFormattingStack.length] = null;
        }
        if (fFormattingStack.length < fMaxAdoptionDepth_) {
            // If createInfo returned a cached static Info without attributes, reuse it directly!
            fFormattingStack.push(info);
        }
    }

    private static boolean hasSameAttributes(final XMLAttributes a, final XMLAttributes b) {
        final int lenA = a != null ? a.getLength() : 0;
        final int lenB = b != null ? b.getLength() : 0;
        if (lenA != lenB) {
            return false;
        }
        for (int i = 0; i < lenA; i++) {
            final String qn = a.getQName(i);
            final int idxB = b.getIndex(qn);
            if (idxB < 0) {
                return false;
            }
            final String valA = a.getValue(i);
            final String valB = b.getValue(idxB);
            if (valA == null ? valB != null : !valA.equals(valB)) {
                return false;
            }
        }
        return true;
    }

    private static int countLeadingHtmlWhitespace(final XMLString text) {
        final int len = text.length();
        int i = 0;
        while (i < len && HTMLScanner.isHtmlWhitespace(text.charAt(i))) {
            i++;
        }
        return i;
    }

    private Info pushAndEmitStart(final Element element, final QName elem,
            final XMLAttributes attrs, final Augmentations augs) {
        final Info info = createInfo(element, elem, attrs);
        fElementStack.push(info);
        callStartElement(elem, attrs, augs);
        return info;
    }

    private Info createInfo(final Element element, final QName elem, final XMLAttributes attrs) {
        final boolean needAttrs = attrs != null && attrs.getLength() > 0
                && (element.isFormatting()
                        || element.code == HTMLElements.A
                        || element.code == HTMLElements.NOBR
                        || fElementStack.isOpen(HTMLElements.A)
                        || fElementStack.isOpen(HTMLElements.NOBR));
        if (!needAttrs && element.code >= 0 && element.code < HTMLElements.UNKNOWN
                && elem.getPrefix() == null
                && element == HTMLElements.defaultElementByCode(element.code)) {
            final String uri = elem.getUri();
            final String raw = elem.getRawname();
            final String local = elem.getLocalpart();
            final Info[] cache;
            if (uri == null) {
                cache = raw.equals(element.lowercaseName) && element.lowercaseName.equals(local)
                        ? CACHED_LOWER_NULL
                        : (raw.equals(element.name) && element.name.equals(local) ? CACHED_UPPER_NULL : null);
            }
            else if (NamespaceBinder.XHTML_1_0_URI.equals(uri)) {
                cache = raw.equals(element.lowercaseName) && element.lowercaseName.equals(local)
                        ? CACHED_LOWER_XHTML
                        : (raw.equals(element.name) && element.name.equals(local) ? CACHED_UPPER_XHTML : null);
            }
            else {
                cache = null;
            }
            if (cache != null) {
                final Info cached = cache[element.code];
                if (cached != null) {
                    return cached;
                }
            }
        }
        if (needAttrs && element.code >= 0 && element.code < ELEMENT_COUNT) {
            Info[] pool = fPooledAttrInfoByCode_;
            if (pool == null) {
                pool = new Info[ELEMENT_COUNT];
                fPooledAttrInfoByCode_ = pool;
            }
            else {
                final Info pooled = pool[element.code];
                if (pooled != null && pooled.element == element) {
                    pool[element.code] = null;
                    pooled.reinit(elem, attrs);
                    return pooled;
                }
            }
            return new Info(element, elem, attrs, true);
        }
        return new Info(element, elem, needAttrs ? attrs : null);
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
            final Augmentations hAugs = fHeadEndDeferred_ ? fHeadEndAugs_ : synthesizedAugs();
            fHeadEndAugs_ = null;
            fHeadEndDeferred_ = false;
            closeElementUpTo(HTMLElements.HEAD, hAugs);
            flushDeferredIgnoredHeadEnd();
        }
        flushAfterHeadEntries();
        if (!fSeenBodyElement) {
            fSeenBodyElement = true;
            fSeenBodyOrFrameset_ = true;
            fBodySynthesized_ = true;
            fInBodyStart_ = true;
            forceStartElement(HTMLElements.BODY, "body");
            fInBodyStart_ = false;
            if (!fLostText_.isEmpty()) {
                fLostText_.refeed(fDocumentHandler_);
            }
        }
    }

    private void flushDeferredIgnoredHeadEnd() {
        if (fDeferredIgnoredHeadEndQName_ != null) {
            final QName q = fDeferredIgnoredHeadEndQName_;
            final Augmentations a = fDeferredIgnoredHeadEndAugs_;
            fDeferredIgnoredHeadEndQName_ = null;
            fDeferredIgnoredHeadEndAugs_ = null;
            notifyIgnoredEnd(q, a);
        }
    }

    private void forceStartElement(final short code, final String rawLower) {
        final String name = modifyName(rawLower);
        final String uri = fNamespaces ? org.htmlunit.cyberneko.filters.NamespaceBinder.XHTML_1_0_URI : null;
        fTempQName_.setValues(null, name, name, uri);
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
        if (code == HTMLElements.HEAD && fHeadEndDeferred_) {
            final Augmentations augs = fHeadEndAugs_;
            fHeadEndAugs_ = null;
            fHeadEndDeferred_ = false;
            closeElementUpTo(code, augs);
            flushDeferredIgnoredHeadEnd();
            return;
        }
        closeElementUpTo(code, synthesizedAugs());
    }

    private void closeElementUpTo(final short code, final Augmentations augs) {
        final int minIdx = ((code == HTMLElements.SVG || code == HTMLElements.HEAD)
                && fFragmentContextDepth_ > 0) ? 0 : fFragmentContextDepth_;
        for (int i = fElementStack.length - 1; i >= minIdx; i--) {
            if (fElementStack.data[i].element.code == code) {
                popDownTo(i, augs);
                return;
            }
        }
    }

    private void popDownTo(final int targetIndex, final Augmentations augs) {
        if (targetIndex < fFragmentContextDepth_) {
            fFragmentContextDepth_ = targetIndex;
        }
        final int popCount = fElementStack.length - targetIndex;
        for (int i = 0; i < popCount; i++) {
            final Info info = fElementStack.pop();
            final boolean isTarget = i == popCount - 1;
            if (fReportErrors && !isTarget) {
                fErrorReporter.reportWarning("HTML2007",
                        new Object[] {fElementStack.length > 0 ? fElementStack.peek().qname.getRawname() : "",
                                info.qname.getRawname()});
            }
            if (info.element.code == HTMLElements.FORM && isTarget && augs != null && !augs.isSynthesized()) {
                fOpenedForm = false;
            }
            removeFromFormattingStack(info.element.code);
            callEndElement(info.qname, isTarget ? augs : synthesizedAugs());
        }
    }

    private boolean closeInsideSvgAndCheck(final QName elem, final Augmentations augs) {
        for (int i = fElementStack.length - 1; i >= fFragmentContextDepth_; i--) {
            final Info info = fElementStack.data[i];
            if (info.element.code == HTMLElements.SVG) {
                break;
            }
            if (info.qname.getRawname().equalsIgnoreCase(elem.getRawname())) {
                popDownTo(i, augs);
                return true;
            }
        }
        return false;
    }

    private static boolean closesSvg(final short code) {
        return switch (code) {
            case HTMLElements.B, HTMLElements.BIG, HTMLElements.BLOCKQUOTE, HTMLElements.BODY,
                    HTMLElements.BR, HTMLElements.CENTER, HTMLElements.CODE, HTMLElements.DD,
                    HTMLElements.DIV, HTMLElements.DL, HTMLElements.DT, HTMLElements.EM,
                    HTMLElements.EMBED, HTMLElements.H1, HTMLElements.H2, HTMLElements.H3,
                    HTMLElements.H4, HTMLElements.H5, HTMLElements.H6, HTMLElements.HEAD,
                    HTMLElements.HR, HTMLElements.I, HTMLElements.IMG, HTMLElements.LI,
                    HTMLElements.LISTING, HTMLElements.MENU, HTMLElements.META, HTMLElements.NOBR,
                    HTMLElements.OL, HTMLElements.P, HTMLElements.PRE, HTMLElements.RUBY,
                    HTMLElements.S, HTMLElements.SMALL, HTMLElements.SPAN, HTMLElements.STRONG,
                    HTMLElements.STRIKE, HTMLElements.SUB, HTMLElements.SUP,
                    HTMLElements.TT, HTMLElements.U,
                    HTMLElements.UL, HTMLElements.VAR -> true;
            default -> false;
        };
    }

    private void handleAutoCloseOnStart(final Element element) {
        final short elemCode = element.code;
        if (fElementStack.length <= fFragmentContextDepth_
                && !(elemCode == HTMLElements.LI && fFragmentContextDepth_ > 0)) {
            return;
        }
        final int minIndex = Math.max(
                (elemCode == HTMLElements.LI && fFragmentContextDepth_ > 0) ? 0 : fFragmentContextDepth_,
                fElementStack.length - fMaxCloseSearchDepth_);

        // Close <option>/<optgroup> (and stray inner elements like <p>/<li>) inside <select>.
        if (elemCode == HTMLElements.OPTION || elemCode == HTMLElements.OPTGROUP) {
            final boolean inSelect = fElementStack.isOpen(HTMLElements.SELECT);
            if (inSelect) {
                for (int i = fElementStack.length - 1; i >= fFragmentContextDepth_; i--) {
                    final short openCode = fElementStack.data[i].element.code;
                    if (openCode == HTMLElements.SELECT) {
                        break;
                    }
                    if (openCode == HTMLElements.OPTION
                            || (elemCode == HTMLElements.OPTGROUP && openCode == HTMLElements.OPTGROUP)
                            || openCode == HTMLElements.P || openCode == HTMLElements.LI) {
                        popDownTo(i, synthesizedAugs());
                        continue;
                    }
                }
            }
            else if (elemCode == HTMLElements.OPTION && fElementStack.length > fFragmentContextDepth_
                    && fElementStack.peek().element.code == HTMLElements.OPTION) {
                popOne(synthesizedAugs());
            }
            return;
        }

        // Ruby elements only auto-close siblings inside an open <ruby> (never across <svg>).
        if ((elemCode == HTMLElements.RB || elemCode == HTMLElements.RT
                || elemCode == HTMLElements.RP || elemCode == HTMLElements.RTC
                || elemCode == HTMLElements.RBC)
                && (isSvgOpen() || !isOpenInScope(HTMLElements.RUBY, fMaxCloseSearchDepth_))) {
            return;
        }

        // Nested <button> auto-closes an open <button> in scope.
        if (elemCode == HTMLElements.BUTTON) {
            for (int i = fElementStack.length - 1; i >= minIndex; i--) {
                final short openCode = fElementStack.data[i].element.code;
                if (openCode == HTMLElements.BUTTON) {
                    popDownTo(i, synthesizedAugs());
                    return;
                }
                if (openCode == HTMLElements.TABLE || openCode == HTMLElements.TD
                        || openCode == HTMLElements.TH || openCode == HTMLElements.CAPTION
                        || openCode == HTMLElements.TEMPLATE
                        || openCode == HTMLElements.HTML || openCode == HTMLElements.BODY) {
                    break;
                }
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
                if (element.closes(openCode) && !(elemCode == HTMLElements.TABLE && openCode == HTMLElements.P)) {
                    if (fReportErrors) {
                        fErrorReporter.reportWarning("HTML2005",
                                new Object[] {element.name, open.qname.getRawname()});
                    }
                    popDownTo(i, synthesizedAugs());
                    continue;
                }
                // Respect scoping bounds so e.g. <table> isolates inner <p>/<li> and lists isolate nested <li>.
                if (openCode == HTMLElements.TABLE || openCode == HTMLElements.TD
                        || openCode == HTMLElements.TH || openCode == HTMLElements.CAPTION
                        || openCode == HTMLElements.OBJECT || openCode == HTMLElements.APPLET
                        || openCode == HTMLElements.MARQUEE || openCode == HTMLElements.BUTTON
                        || (isHeading(elemCode) && (openCode == HTMLElements.A || openCode == HTMLElements.SECTION))
                        || (elemCode == HTMLElements.LI && (openCode == HTMLElements.UL
                                || openCode == HTMLElements.OL || openCode == HTMLElements.MENU
                                || openCode == HTMLElements.DIR))) {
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
            if (fElementStack.length > 0 && fElementStack.peek().element.code == HTMLElements.TEMPLATE) {
                return;
            }
            if (fElementStack.length >= fFragmentContextDepth_ && fElementStack.length > 0) {
                final int limit = Math.max(fFragmentContextDepth_,
                        fElementStack.length - Math.max(fMaxParentSearchDepth_, 100));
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
        final boolean inSvg = isSvgOpen();
        final int minIdx = Math.max(fFragmentContextDepth_, fElementStack.length - fMaxAdoptionDepth_);
        int matchIdx = -1;
        for (int i = fElementStack.length - 1; i >= minIdx; i--) {
            final Info info = fElementStack.data[i];
            if (info.element.code == element.code) {
                matchIdx = i;
                break;
            }
            if (!isStart && isAdoptionBarrier(info.element.code)) {
                break;
            }
            if (isStart && inSvg && (info.element.code == HTMLElements.BODY
                    || info.element.code == HTMLElements.SVG)) {
                break;
            }
            if (isStart && !inSvg && (info.element.code == HTMLElements.HTML
                    || info.element.code == HTMLElements.BODY
                    || info.element.code == HTMLElements.TABLE)) {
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
            popOne(isStart ? synthesizedAugs() : augs);
            return;
        }

        // Save intervening elements (for a/nobr un-nesting, include blocks like <div>).
        if (fReopenList_ != null) {
            fReopenList_.clear();
        }
        for (int i = fElementStack.length - 1; i > matchIdx; i--) {
            final Info top = fElementStack.pop();
            final boolean isBarrier = top.element.code != HTMLElements.TEMPLATE
                    && !(inSvg && top.element.code == HTMLElements.HTML)
                    && isAdoptionBarrier(top.element.code);
            if (isStart && !inSvg && isBarrier) {
                if (fReopenList_ != null) {
                    fReopenList_.clear();
                }
            }
            else if ((isStart && !isBarrier && (top.element.isBlock()
                    || top.element.isFormatting()
                    || top.element.code == HTMLElements.A
                    || top.element.code == HTMLElements.NOBR
                    || top.element.code == HTMLElements.BUTTON
                    || top.element.code == HTMLElements.TEMPLATE
                    || (inSvg && (top.element.code == HTMLElements.UNKNOWN
                            || top.element.code == HTMLElements.HTML))))
                    || (!isStart && (top.element.isInline() || top.element.isFormatting()))) {
                if (fReopenList_ == null) {
                    fReopenList_ = new ArrayList<>(8);
                }
                fReopenList_.add(top);
            }
            callEndElement(top.qname, synthesizedAugs());
        }

        // Pop the matching formatting element itself.
        final Info target = fElementStack.pop();
        removeFromFormattingStack(target.element.code);
        callEndElement(target.qname, isStart ? synthesizedAugs() : augs);

        // Reopen intervening elements in original order (capped by max adoption depth).
        // For formatting end tags, defer reopening lazily so immediately closing the inner tag (<b><i>x</b></i>)
        // does not emit an empty element pair.
        final int reopenCount = fReopenList_ != null ? Math.min(fReopenList_.size(), fMaxAdoptionDepth_) : 0;
        if (isStart) {
            for (int i = reopenCount - 1; i >= 0; i--) {
                final Info saved = fReopenList_.get(i);
                if (!isElementDepthExceeded()) {
                    final XMLAttributes attrs = saved.attributes != null ? saved.attributes : EMPTY_ATTRS;
                    pushAndEmitStart(saved.element, saved.qname, attrs, synthesizedAugs());
                }
            }
        }
        else if (reopenCount > 0) {
            if (fPendingReopen_ == null) {
                fPendingReopen_ = new ArrayList<>(8);
            }
            for (int i = reopenCount - 1; i >= 0; i--) {
                fPendingReopen_.add(fReopenList_.get(i));
            }
        }
        if (isStart && reopenCount > 0) {
            // Re-open clone of original <a>/<nobr> inside the innermost reopened element.
            final XMLAttributes cloneAttrs = target.attributes != null ? target.attributes : EMPTY_ATTRS;
            callStartElement(target.qname, cloneAttrs, synthesizedAugs());
            callEndElement(target.qname, synthesizedAugs());
        }
        if (fReopenList_ != null) {
            fReopenList_.clear();
        }
    }

    private void popOne(final Augmentations augs) {
        final Info info = fElementStack.pop();
        if (info.element.code == HTMLElements.FORM && augs != null && !augs.isSynthesized()) {
            fOpenedForm = false;
        }
        removeFromFormattingStack(info.element.code);
        callEndElement(info.qname, augs);
        if (info.poolable_
                && (fPendingReopen_ == null || fPendingReopen_.isEmpty())
                && (fReopenList_ == null || fReopenList_.isEmpty())
                && !containsFormattingRef(info)) {
            final Info[] pool = fPooledAttrInfoByCode_;
            final short code = info.element.code;
            if (pool != null && code >= 0 && code < ELEMENT_COUNT && pool[code] == null) {
                info.clearForPool();
                pool[code] = info;
            }
        }
    }

    private boolean containsFormattingRef(final Info target) {
        for (int i = 0; i < fFormattingStack.length; i++) {
            if (fFormattingStack.data[i] == target) {
                return true;
            }
        }
        return false;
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
            final boolean crossHeading = isHeading(code)
                    || code == HTMLElements.BODY || code == HTMLElements.HTML;
            final boolean crossTable = isTableSubElement(code) || code == HTMLElements.TABLE
                    || code == HTMLElements.BODY || code == HTMLElements.HTML;
            for (int i = fElementStack.length - 1; i >= minIdx; i--) {
                final short c = fElementStack.data[i].element.code;
                if (c == code) {
                    return i;
                }
                if (c == HTMLElements.TEMPLATE) {
                    return -1;
                }
                if (code == HTMLElements.FORM && c == HTMLElements.DIV) {
                    return -1;
                }
                if (!crossTable && (c == HTMLElements.TABLE || c == HTMLElements.TD
                        || c == HTMLElements.TH || c == HTMLElements.CAPTION)) {
                    return -1;
                }
                if (!crossHeading && isHeading(c)) {
                    return -1;
                }
            }
            return -1;
        }
        for (int i = fElementStack.length - 1; i >= minIdx; i--) {
            if (fElementStack.data[i].element.code == HTMLElements.TEMPLATE) {
                return -1;
            }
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

    private static boolean isPrefixedXhtmlBody(final QName elem, final XMLAttributes attrs) {
        final String raw = elem.getRawname();
        if (raw == null || attrs == null) {
            return false;
        }
        final int colon = raw.indexOf(':');
        if (colon <= 0 || !"body".equalsIgnoreCase(raw.substring(colon + 1))) {
            return false;
        }
        final String xmlnsAttr = "xmlns:" + raw.substring(0, colon);
        final int count = attrs.getLength();
        for (int i = 0; i < count; i++) {
            if (xmlnsAttr.equalsIgnoreCase(attrs.getQName(i))
                    && org.htmlunit.cyberneko.filters.NamespaceBinder.XHTML_1_0_URI.equals(attrs.getValue(i))) {
                return true;
            }
        }
        return false;
    }

    private boolean isSvgTitleOpen() {
        for (int i = fElementStack.length - 1; i >= 0; i--) {
            final short c = fElementStack.data[i].element.code;
            if (c == HTMLElements.TITLE) {
                return true;
            }
            if (c == HTMLElements.SVG) {
                return false;
            }
        }
        return false;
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
                && (!fElementStack.isOpen(HTMLElements.HEAD) || fHeadEndDeferred_)
                && fElementStack.isOpen(HTMLElements.HTML);
    }

    private void bufferAfterHead(final XMLString text, final Augmentations augs,
            final boolean isComment, final String target) {
        if (fAfterHeadEntries_ == null) {
            fAfterHeadEntries_ = new ArrayList<>(4);
        }
        fAfterHeadEntries_.add(new AfterHeadEntry(text.clone(),
                augs != null ? augs.clone() : null, isComment, target));
        if (fAfterHeadEntries_.size() >= MAX_BUFFERED_PRE_BODY_ENTRIES) {
            forceStartBody();
        }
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

    /** Immutable {@link QName} used inside shared static {@link Info} descriptors. */
    private static final class ImmutableQName extends QName {
        ImmutableQName(final String prefix, final String localpart, final String rawname, final String uri) {
            super(prefix, localpart, rawname, uri);
        }

        @Override
        public void setPrefix(final String prefix) {
            throw new UnsupportedOperationException("Shared QName is immutable");
        }

        @Override
        public void setRawname(final String rawname) {
            throw new UnsupportedOperationException("Shared QName is immutable");
        }

        @Override
        public void setUri(final String uri) {
            throw new UnsupportedOperationException("Shared QName is immutable");
        }

        @Override
        public void setValues(final QName qname) {
            throw new UnsupportedOperationException("Shared QName is immutable");
        }

        @Override
        public void setValues(final String prefix, final String localpart, final String rawname, final String uri) {
            throw new UnsupportedOperationException("Shared QName is immutable");
        }

        @Override
        public QName splitQName() {
            throw new UnsupportedOperationException("Shared QName is immutable");
        }
    }

    /** Open-element descriptor storing metadata, deep-copied {@link QName}, and optional attributes. */
    public static class Info {
        public final Element element;
        public final QName qname;
        public XMLAttributes attributes;
        final boolean poolable_;
        private XMLAttributesImpl pooledAttrs_;

        Info(final Element element, final ImmutableQName immutableQName) {
            this.element = element;
            this.qname = immutableQName;
            this.poolable_ = false;
        }

        public Info(final Element element, final QName qname) {
            this(element, qname, null);
        }

        public Info(final Element element, final QName qname, final XMLAttributes attributes) {
            this(element, qname, attributes, false);
        }

        Info(final Element element, final QName qname, final XMLAttributes attributes, final boolean poolable) {
            this.element = element;
            this.qname = new QName(qname);
            this.poolable_ = poolable;
            if (attributes != null && attributes.getLength() > 0) {
                if (poolable) {
                    final XMLAttributesImpl copy = attributes instanceof XMLAttributesImpl impl
                            ? new XMLAttributesImpl(impl) : new XMLAttributesImpl();
                    if (!(attributes instanceof XMLAttributesImpl)) {
                        copy.copyFrom(attributes);
                    }
                    this.pooledAttrs_ = copy;
                    this.attributes = copy;
                }
                else if (attributes instanceof XMLAttributesImpl impl) {
                    this.attributes = new XMLAttributesImpl(impl);
                }
                else {
                    final XMLAttributesImpl copy = new XMLAttributesImpl();
                    copy.copyFrom(attributes);
                    this.attributes = copy;
                }
            }
        }

        void reinit(final QName elem, final XMLAttributes attrs) {
            qname.setValues(elem);
            if (attrs != null && attrs.getLength() > 0) {
                if (pooledAttrs_ == null) {
                    pooledAttrs_ = new XMLAttributesImpl();
                }
                pooledAttrs_.copyFrom(attrs);
                attributes = pooledAttrs_;
            }
            else {
                if (pooledAttrs_ != null) {
                    pooledAttrs_.removeAllAttributes();
                }
                attributes = null;
            }
        }

        void clearForPool() {
            qname.setValues(null, null, null, null);
            if (pooledAttrs_ != null) {
                pooledAttrs_.removeAllAttributes();
            }
            attributes = null;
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
