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

import java.io.IOException;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.io.Reader;
import java.io.StringReader;
import java.io.UnsupportedEncodingException;
import java.nio.charset.Charset;
import java.util.Arrays;
import java.util.Locale;

import org.htmlunit.cyberneko.io.PlaybackInputStream;
import org.htmlunit.cyberneko.util.FastNameSet;
import org.htmlunit.cyberneko.util.MiniStack;
import org.htmlunit.cyberneko.util.SystemIdResolver;
import org.htmlunit.cyberneko.xerces.util.EncodingTranslator;
import org.htmlunit.cyberneko.xerces.util.NamespaceSupport;
import org.htmlunit.cyberneko.xerces.util.StandardEncodingTranslator;
import org.htmlunit.cyberneko.xerces.util.XMLAttributesImpl;
import org.htmlunit.cyberneko.xerces.util.XMLChar;
import org.htmlunit.cyberneko.xerces.xni.Augmentations;
import org.htmlunit.cyberneko.xerces.xni.QName;
import org.htmlunit.cyberneko.xerces.xni.XMLAttributes;
import org.htmlunit.cyberneko.xerces.xni.XMLDocumentHandler;
import org.htmlunit.cyberneko.xerces.xni.XMLLocator;
import org.htmlunit.cyberneko.xerces.xni.XMLString;
import org.htmlunit.cyberneko.xerces.xni.XNIException;
import org.htmlunit.cyberneko.xerces.xni.parser.XMLConfigurationException;
import org.htmlunit.cyberneko.xerces.xni.parser.XMLDocumentSource;
import org.htmlunit.cyberneko.xerces.xni.parser.XMLInputSource;
import org.htmlunit.cyberneko.xerces.xni.parser.XMLParserConfiguration;

/**
 * High-speed, low-allocation HTML5-compatible tokenizer and scanner producing XNI events.
 * <p>
 * Key performance techniques:
 * <ul>
 *   <li>Hoisted local buffer references ({@code char[] buf}, {@code int off}, {@code int len})
 *       with bulk {@link XMLString#append(char[], int, int)} run copying for text, comments,
 *       CDATA, raw-text/RCDATA elements, and attribute values.</li>
 *   <li>Static zero-allocation intern table for common lowercase/uppercase HTML element and
 *       attribute names so standard tags avoid {@code new String(char[], int, int)}.</li>
 *   <li>Precomputed ASCII classification table for O(1) HTML whitespace and delimiter checks.</li>
 *   <li>Reused {@link QName}, {@link XMLAttributesImpl}, {@link FastNameSet}, and
 *       {@link LocationItem} instances across the entire document.</li>
 * </ul>
 */
public class HTMLScanner implements XMLDocumentSource, XMLLocator, HTMLComponent {

    // ---- standard DOCTYPE constants ----
    public static final String HTML_4_01_STRICT_PUBID = "-//W3C//DTD HTML 4.01//EN";
    public static final String HTML_4_01_STRICT_SYSID = "http://www.w3.org/TR/html4/strict.dtd";
    public static final String HTML_4_01_TRANSITIONAL_PUBID = "-//W3C//DTD HTML 4.01 Transitional//EN";
    public static final String HTML_4_01_TRANSITIONAL_SYSID = "http://www.w3.org/TR/html4/loose.dtd";
    public static final String HTML_4_01_FRAMESET_PUBID = "-//W3C//DTD HTML 4.01 Frameset//EN";
    public static final String HTML_4_01_FRAMESET_SYSID = "http://www.w3.org/TR/html4/frameset.dtd";

    // ---- features ----
    public static final String AUGMENTATIONS = "http://cyberneko.org/html/features/augmentations";
    public static final String REPORT_ERRORS = "http://cyberneko.org/html/features/report-errors";
    public static final String SCRIPT_STRIP_COMMENT_DELIMS =
            "http://cyberneko.org/html/features/scanner/script/strip-comment-delims";
    public static final String SCRIPT_STRIP_CDATA_DELIMS =
            "http://cyberneko.org/html/features/scanner/script/strip-cdata-delims";
    public static final String STYLE_STRIP_COMMENT_DELIMS =
            "http://cyberneko.org/html/features/scanner/style/strip-comment-delims";
    public static final String STYLE_STRIP_CDATA_DELIMS =
            "http://cyberneko.org/html/features/scanner/style/strip-cdata-delims";
    public static final String IGNORE_SPECIFIED_CHARSET =
            "http://cyberneko.org/html/features/scanner/ignore-specified-charset";
    public static final String CDATA_SECTIONS = "http://cyberneko.org/html/features/scanner/cdata-sections";
    public static final String CDATA_EARLY_CLOSING =
            "http://cyberneko.org/html/features/scanner/cdata-early-closing";
    public static final String OVERRIDE_DOCTYPE = "http://cyberneko.org/html/features/override-doctype";
    public static final String INSERT_DOCTYPE = "http://cyberneko.org/html/features/insert-doctype";
    public static final String PARSE_NOSCRIPT_CONTENT = "http://cyberneko.org/html/features/parse-noscript-content";
    public static final String ALLOW_SELFCLOSING_IFRAME =
            "http://cyberneko.org/html/features/scanner/allow-selfclosing-iframe";
    public static final String ALLOW_SELFCLOSING_SCRIPT =
            "http://cyberneko.org/html/features/scanner/allow-selfclosing-script";
    public static final String ALLOW_SELFCLOSING_TAGS =
            "http://cyberneko.org/html/features/scanner/allow-selfclosing-tags";
    public static final String NORMALIZE_ATTRIBUTES =
            "http://cyberneko.org/html/features/scanner/normalize-attrs";
    public static final String PLAIN_ATTRIBUTE_VALUES =
            "http://cyberneko.org/html/features/scanner/plain-attr-values";

    // ---- properties ----
    public static final String NAMES_ELEMS = "http://cyberneko.org/html/properties/names/elems";
    public static final String NAMES_ATTRS = "http://cyberneko.org/html/properties/names/attrs";
    public static final String DEFAULT_ENCODING = "http://cyberneko.org/html/properties/default-encoding";
    public static final String ERROR_REPORTER = "http://cyberneko.org/html/properties/error-reporter";
    public static final String ENCODING_TRANSLATOR = "http://cyberneko.org/html/properties/encoding-translator";
    public static final String DOCTYPE_PUBID = "http://cyberneko.org/html/properties/doctype/pubid";
    public static final String DOCTYPE_SYSID = "http://cyberneko.org/html/properties/doctype/sysid";
    public static final String READER_BUFFER_SIZE = "http://cyberneko.org/html/properties/reader-buffer-size";
    public static final String MAX_PLAYBACK_BYTES = "http://cyberneko.org/html/properties/max-playback-bytes";

    protected static final short STATE_CONTENT = 0;
    protected static final short STATE_MARKUP_BRACKET = 1;
    protected static final short STATE_START_DOCUMENT = 10;
    protected static final short STATE_END_DOCUMENT = 11;

    protected static final short NAMES_NO_CHANGE = 0;
    protected static final short NAMES_UPPERCASE = 1;
    protected static final short NAMES_LOWERCASE = 2;

    protected static final boolean DEBUG_CALLBACKS = false;

    private static final int DEFAULT_BUFFER_SIZE = 2048;

    private static final String[] RECOGNIZED_FEATURES = {
        AUGMENTATIONS, REPORT_ERRORS,
        SCRIPT_STRIP_COMMENT_DELIMS, SCRIPT_STRIP_CDATA_DELIMS,
        STYLE_STRIP_COMMENT_DELIMS, STYLE_STRIP_CDATA_DELIMS,
        IGNORE_SPECIFIED_CHARSET, CDATA_SECTIONS, CDATA_EARLY_CLOSING,
        OVERRIDE_DOCTYPE, INSERT_DOCTYPE, PARSE_NOSCRIPT_CONTENT,
        ALLOW_SELFCLOSING_IFRAME, ALLOW_SELFCLOSING_SCRIPT, ALLOW_SELFCLOSING_TAGS,
        NORMALIZE_ATTRIBUTES, PLAIN_ATTRIBUTE_VALUES
    };

    private static final String[] RECOGNIZED_PROPERTIES = {
        NAMES_ELEMS, NAMES_ATTRS, DEFAULT_ENCODING, ERROR_REPORTER,
        ENCODING_TRANSLATOR, DOCTYPE_PUBID, DOCTYPE_SYSID,
        READER_BUFFER_SIZE, MAX_PLAYBACK_BYTES
    };

    /** ASCII character classification bits. */
    private static final byte WS_BIT = 0x01;
    private static final byte END_TAG_TERM_BIT = 0x02;
    private static final byte[] ASCII_CLASS = new byte[128];

    /** Static zero-allocation intern table for common HTML tag & attribute names. */
    private static final int NAME_TABLE_SIZE = 512;
    private static final int NAME_TABLE_MASK = NAME_TABLE_SIZE - 1;
    private static final String[] INTERN_LOWER = new String[NAME_TABLE_SIZE];
    private static final String[] INTERN_UPPER = new String[NAME_TABLE_SIZE];

    static {
        ASCII_CLASS['\t'] = WS_BIT | END_TAG_TERM_BIT;
        ASCII_CLASS['\n'] = WS_BIT | END_TAG_TERM_BIT;
        ASCII_CLASS['\f'] = WS_BIT | END_TAG_TERM_BIT;
        ASCII_CLASS['\r'] = WS_BIT | END_TAG_TERM_BIT;
        ASCII_CLASS[' '] = WS_BIT | END_TAG_TERM_BIT;
        ASCII_CLASS['/'] = END_TAG_TERM_BIT;
        ASCII_CLASS['>'] = END_TAG_TERM_BIT;

        final String[] commonNames = {
            "a", "abbr", "acronym", "address", "applet", "area", "article", "aside", "audio",
            "b", "base", "basefont", "bdi", "bdo", "bgsound", "big", "blockquote", "body", "br", "button",
            "canvas", "caption", "center", "cite", "code", "col", "colgroup", "data", "datalist", "dd",
            "del", "details", "dfn", "dialog", "dir", "div", "dl", "dt", "em", "embed", "fieldset",
            "figcaption", "figure", "font", "footer", "form", "frame", "frameset", "h1", "h2", "h3",
            "h4", "h5", "h6", "head", "header", "hgroup", "hr", "html", "i", "iframe", "image", "img",
            "input", "ins", "kbd", "keygen", "label", "legend", "li", "link", "listing", "main", "map",
            "mark", "marquee", "menu", "meta", "meter", "nav", "nobr", "noembed", "noframes", "noscript",
            "object", "ol", "optgroup", "option", "output", "p", "param", "picture", "plaintext", "pre",
            "progress", "q", "rb", "rbc", "rp", "rt", "rtc", "ruby", "s", "samp", "script", "section",
            "select", "slot", "small", "source", "span", "strike", "strong", "style", "sub", "summary",
            "sup", "svg", "table", "tbody", "td", "template", "textarea", "tfoot", "th", "thead", "time",
            "title", "tr", "track", "tt", "u", "ul", "var", "video", "wbr", "xmp",
            // common attributes
            "id", "class", "href", "src", "alt", "type", "name", "value", "rel", "target", "action",
            "method", "content", "charset", "http-equiv", "lang", "dir", "role", "tabindex", "placeholder",
            "disabled", "checked", "selected", "readonly", "multiple", "required", "autofocus", "autocomplete",
            "width", "height", "colspan", "rowspan", "align", "valign", "border", "cellpadding", "cellspacing",
            "scope", "headers", "for", "size", "maxlength", "min", "max", "step", "rows", "cols", "wrap",
            "media", "crossorigin", "integrity", "async", "defer", "nonce", "loading", "decoding", "sizes",
            "srcset", "poster", "controls", "loop", "muted", "preload", "sandbox", "allow", "frameborder",
            "scrolling", "onclick", "onchange", "onload", "onsubmit", "oninput", "onfocus", "onblur",
            "data-id", "data-idx", "data-k", "data-action", "data-sku", "data-rows", "data-value", "data-type",
            "aria-label", "aria-hidden", "aria-expanded", "aria-controls", "aria-selected", "viewbox", "xmlns"
        };
        for (final String lower : commonNames) {
            final int h = hashChars(lower);
            int pos = mix(h) & NAME_TABLE_MASK;
            while (INTERN_LOWER[pos] != null) {
                pos = (pos + 1) & NAME_TABLE_MASK;
            }
            INTERN_LOWER[pos] = lower;
            INTERN_UPPER[pos] = lower.toUpperCase(Locale.ROOT);
        }
    }

    // ---- feature flags (package-private per api_spec) ----
    boolean fReportErrors_;
    boolean fScriptStripCDATADelims_;
    boolean fScriptStripCommentDelims_;
    boolean fStyleStripCDATADelims_;
    boolean fStyleStripCommentDelims_;
    boolean fIgnoreSpecifiedCharset_;
    boolean fCDATASections_;
    boolean fCDATAEarlyClosing_ = true;
    boolean fInsertDoctype_;
    boolean fNormalizeAttributes_;
    boolean fPlainAttributeValues_;
    boolean fParseNoScriptContent_ = true;
    boolean fAllowSelfclosingIframe_;
    boolean fAllowSelfclosingScript_;
    boolean fAllowSelfclosingTags_;

    private boolean fAugmentations_;
    private boolean fOverrideDoctype_;
    private int fReaderBufferSize_ = DEFAULT_BUFFER_SIZE;
    private int fMaxPlaybackBytes_ = PlaybackInputStream.DEFAULT_MAX_PLAYBACK_BYTES;

    // ---- protected properties/state ----
    protected short fNamesElems = NAMES_NO_CHANGE;
    protected short fNamesAttrs = NAMES_NO_CHANGE;
    protected String fDefaultIANAEncoding = "Windows-1252";
    protected HTMLErrorReporter fErrorReporter;
    protected EncodingTranslator fEncodingTranslator = StandardEncodingTranslator.INSTANCE;
    protected String fDoctypePubid = HTML_4_01_TRANSITIONAL_PUBID;
    protected String fDoctypeSysid = HTML_4_01_TRANSITIONAL_SYSID;

    protected int fBeginLineNumber;
    protected int fBeginColumnNumber;
    protected int fBeginCharacterOffset;
    protected PlaybackInputStream fByteStream;
    protected CurrentEntity fCurrentEntity;
    protected final MiniStack<CurrentEntity> fCurrentEntityStack = new MiniStack<>();
    protected Scanner fScanner;
    protected short fScannerState;
    protected XMLDocumentHandler fDocumentHandler;
    protected String fIANAEncoding;
    protected String fJavaEncoding;
    protected int fElementCount;
    protected int fElementDepth;

    protected Scanner fContentScanner = new ContentScanner();
    protected final SpecialScanner fSpecialScanner = new SpecialScanner();
    protected final ScriptScanner fScriptScanner = new ScriptScanner();
    protected final PlainTextScanner fPlainTextScanner = new PlainTextScanner();

    protected final XMLString fStringBuffer = new XMLString(256);
    final XMLString fStringBufferEntityRef = new XMLString(32);
    final XMLString fStringBufferPlainAttribValue = new XMLString(64);
    final XMLString fScanUntilEndTag = new XMLString(256);
    final XMLString fScanComment = new XMLString(128);
    final boolean[] fSingleBoolean = new boolean[1];
    final HTMLConfiguration htmlConfiguration_;

    private final QName fQName_ = new QName();
    private final XMLAttributesImpl fAttributes_ = new XMLAttributesImpl();
    private final FastNameSet fSeenAttrs_ = new FastNameSet();
    private final LocationItem fLocationItem_ = new LocationItem();
    private final HTMLUnicodeEntitiesParser fUnicodeEntities_ = new HTMLUnicodeEntitiesParser();
    private final NamespaceSupport fNamespaceContext_ = new NamespaceSupport();
    private final XMLString fNameBuffer_ = new XMLString(32);

    private boolean fHasBomEncoding_;
    private boolean fCanChangeEncoding_;
    private boolean fSeenDoctype_;
    private boolean fIsEndDocumentSent_;
    private IncrementalEvaluation fActiveIncremental_;

    HTMLScanner(final HTMLConfiguration htmlConfiguration) {
        htmlConfiguration_ = htmlConfiguration;
        fScanner = fContentScanner;
    }

    public void pushInputSource(final XMLInputSource inputSource) {
        final CurrentEntity entity = createEntity(inputSource, false);
        if (fCurrentEntity != null) {
            fCurrentEntityStack.push(fCurrentEntity);
        }
        fCurrentEntity = entity;
        fScanner = fContentScanner;
    }

    public void evaluateInputSource(final XMLInputSource inputSource) {
        final Scanner savedScanner = fScanner;
        final short savedState = fScannerState;
        final CurrentEntity savedEntity = fCurrentEntity;
        try {
            fCurrentEntity = createEntity(inputSource, false);
            fScanner = fContentScanner;
            fScannerState = STATE_CONTENT;
            while (fScanner.scan(true) != Scanner.DONE) {
                // drain pushed entity completely
            }
        }
        catch (final IOException ignored) {
            // match historical silent termination for evaluateInputSource
        }
        finally {
            if (fCurrentEntity != null) {
                fCurrentEntity.closeQuietly();
            }
            fCurrentEntity = savedEntity;
            if (fScanner != fPlainTextScanner) {
                fScanner = savedScanner;
            }
            fScannerState = savedState;
        }
    }

    void setFragmentPlainText() {
        setScanner(fPlainTextScanner);
    }

    public IncrementalEvaluation startIncrementalEvaluation(final String systemId) {
        final IncrementalEvaluation eval = new IncrementalEvaluation(this, systemId);
        return eval;
    }

    public IncrementalEvaluation startScriptCreatedDocument(final String systemId) {
        final IncrementalEvaluation eval = new IncrementalEvaluation(this, systemId);
        eval.scriptCreated_ = true;
        fScanner = fContentScanner;
        fScannerState = STATE_CONTENT;
        fIsEndDocumentSent_ = false;
        fSeenDoctype_ = false;
        fElementCount = 0;
        fElementDepth = 0;
        fCurrentEntity = new CurrentEntity(new IncrementalReader(""), fReaderBufferSize_,
                null, systemId, null, systemId, fDefaultIANAEncoding);
        if (fDocumentHandler != null) {
            fNamespaceContext_.reset();
            fDocumentHandler.startDocument(this, fDefaultIANAEncoding, fNamespaceContext_,
                    fAugmentations_ ? locationAugs(fCurrentEntity) : null);
        }
        return eval;
    }

    void tokenStart(final int startOffset) {
        if (fActiveIncremental_ != null) {
            fActiveIncremental_.tokenStart(startOffset);
        }
    }

    void tokenEnd() {
        if (fActiveIncremental_ != null) {
            fActiveIncremental_.tokenEnd();
        }
    }

    boolean isIncrementalEntity() {
        return fActiveIncremental_ != null;
    }

    public void cleanup(final boolean closeall) {
        if (closeall) {
            while (!fCurrentEntityStack.isEmpty()) {
                final CurrentEntity e = fCurrentEntityStack.pop();
                if (e != null) {
                    e.closeQuietly();
                }
            }
        }
        if (fCurrentEntity != null) {
            fCurrentEntity.closeQuietly();
            fCurrentEntity = null;
        }
        fByteStream = null;
        fActiveIncremental_ = null;
    }

    // ---- XMLLocator ----

    @Override
    public String getEncoding() {
        return fIANAEncoding;
    }

    @Override
    public String getPublicId() {
        return fCurrentEntity != null ? fCurrentEntity.publicId : null;
    }

    @Override
    public String getBaseSystemId() {
        return fCurrentEntity != null ? fCurrentEntity.baseSystemId : null;
    }

    @Override
    public String getLiteralSystemId() {
        return fCurrentEntity != null ? fCurrentEntity.literalSystemId : null;
    }

    @Override
    public String getSystemId() {
        return fCurrentEntity != null ? fCurrentEntity.systemId : null;
    }

    @Override
    public int getLineNumber() {
        return fCurrentEntity != null ? fCurrentEntity.getLineNumber() : -1;
    }

    @Override
    public int getColumnNumber() {
        return fCurrentEntity != null ? fCurrentEntity.getColumnNumber() : -1;
    }

    @Override
    public String getXMLVersion() {
        return fCurrentEntity != null ? fCurrentEntity.version : "1.0";
    }

    @Override
    public int getCharacterOffset() {
        return fCurrentEntity != null ? fCurrentEntity.getCharacterOffset() : -1;
    }

    // ---- HTMLComponent ----

    @Override
    public Boolean getFeatureDefault(final String featureId) {
        return switch (featureId) {
            case CDATA_EARLY_CLOSING, PARSE_NOSCRIPT_CONTENT -> Boolean.TRUE;
            case AUGMENTATIONS, REPORT_ERRORS,
                 SCRIPT_STRIP_COMMENT_DELIMS, SCRIPT_STRIP_CDATA_DELIMS,
                 STYLE_STRIP_COMMENT_DELIMS, STYLE_STRIP_CDATA_DELIMS,
                 IGNORE_SPECIFIED_CHARSET, CDATA_SECTIONS,
                 OVERRIDE_DOCTYPE, INSERT_DOCTYPE,
                 ALLOW_SELFCLOSING_IFRAME, ALLOW_SELFCLOSING_SCRIPT, ALLOW_SELFCLOSING_TAGS,
                 NORMALIZE_ATTRIBUTES, PLAIN_ATTRIBUTE_VALUES -> Boolean.FALSE;
            default -> null;
        };
    }

    @Override
    public Object getPropertyDefault(final String propertyId) {
        return switch (propertyId) {
            case NAMES_ELEMS, NAMES_ATTRS -> "default";
            case DEFAULT_ENCODING -> "Windows-1252";
            case ENCODING_TRANSLATOR -> StandardEncodingTranslator.INSTANCE;
            case DOCTYPE_PUBID -> HTML_4_01_TRANSITIONAL_PUBID;
            case DOCTYPE_SYSID -> HTML_4_01_TRANSITIONAL_SYSID;
            case READER_BUFFER_SIZE -> DEFAULT_BUFFER_SIZE;
            case MAX_PLAYBACK_BYTES -> PlaybackInputStream.DEFAULT_MAX_PLAYBACK_BYTES;
            default -> null;
        };
    }

    @Override
    public String[] getRecognizedFeatures() {
        return RECOGNIZED_FEATURES;
    }

    @Override
    public String[] getRecognizedProperties() {
        return RECOGNIZED_PROPERTIES;
    }

    @Override
    public void reset(final XMLParserConfiguration manager) throws XMLConfigurationException {
        fAugmentations_ = manager.getFeature(AUGMENTATIONS);
        fReportErrors_ = manager.getFeature(REPORT_ERRORS);
        fScriptStripCommentDelims_ = manager.getFeature(SCRIPT_STRIP_COMMENT_DELIMS);
        fScriptStripCDATADelims_ = manager.getFeature(SCRIPT_STRIP_CDATA_DELIMS);
        fStyleStripCommentDelims_ = manager.getFeature(STYLE_STRIP_COMMENT_DELIMS);
        fStyleStripCDATADelims_ = manager.getFeature(STYLE_STRIP_CDATA_DELIMS);
        fIgnoreSpecifiedCharset_ = manager.getFeature(IGNORE_SPECIFIED_CHARSET);
        fCDATASections_ = manager.getFeature(CDATA_SECTIONS);
        fCDATAEarlyClosing_ = manager.getFeature(CDATA_EARLY_CLOSING);
        fOverrideDoctype_ = manager.getFeature(OVERRIDE_DOCTYPE);
        fInsertDoctype_ = manager.getFeature(INSERT_DOCTYPE);
        fParseNoScriptContent_ = manager.getFeature(PARSE_NOSCRIPT_CONTENT);
        fAllowSelfclosingIframe_ = manager.getFeature(ALLOW_SELFCLOSING_IFRAME);
        fAllowSelfclosingScript_ = manager.getFeature(ALLOW_SELFCLOSING_SCRIPT);
        fAllowSelfclosingTags_ = manager.getFeature(ALLOW_SELFCLOSING_TAGS);
        fNormalizeAttributes_ = manager.getFeature(NORMALIZE_ATTRIBUTES);
        fPlainAttributeValues_ = manager.getFeature(PLAIN_ATTRIBUTE_VALUES);

        fNamesElems = getNamesValue(String.valueOf(manager.getProperty(NAMES_ELEMS)));
        fNamesAttrs = getNamesValue(String.valueOf(manager.getProperty(NAMES_ATTRS)));
        final Object defEnc = manager.getProperty(DEFAULT_ENCODING);
        fDefaultIANAEncoding = defEnc instanceof String s ? s : "Windows-1252";
        fErrorReporter = (HTMLErrorReporter) manager.getProperty(ERROR_REPORTER);
        final Object translator = manager.getProperty(ENCODING_TRANSLATOR);
        fEncodingTranslator = translator instanceof EncodingTranslator t
                ? t : StandardEncodingTranslator.INSTANCE;
        final Object pubid = manager.getProperty(DOCTYPE_PUBID);
        fDoctypePubid = pubid instanceof String s ? s : HTML_4_01_TRANSITIONAL_PUBID;
        final Object sysid = manager.getProperty(DOCTYPE_SYSID);
        fDoctypeSysid = sysid instanceof String s ? s : HTML_4_01_TRANSITIONAL_SYSID;
        fReaderBufferSize_ = parsePositiveInt(manager.getProperty(READER_BUFFER_SIZE), DEFAULT_BUFFER_SIZE);
        fMaxPlaybackBytes_ = parseNonNegativeInt(manager.getProperty(MAX_PLAYBACK_BYTES),
                PlaybackInputStream.DEFAULT_MAX_PLAYBACK_BYTES);

        fScanner = fContentScanner;
        fScannerState = STATE_START_DOCUMENT;
        fElementCount = 0;
        fElementDepth = 0;
        fSeenDoctype_ = false;
        fIsEndDocumentSent_ = false;
        fHasBomEncoding_ = false;
        fCanChangeEncoding_ = false;
        fByteStream = null;
        fCurrentEntity = null;
        fCurrentEntityStack.clear();
        fActiveIncremental_ = null;
        fIANAEncoding = fDefaultIANAEncoding;
        fJavaEncoding = fEncodingTranslator.encodingNameFromLabel(fDefaultIANAEncoding);
        if (fJavaEncoding == null) {
            fJavaEncoding = fDefaultIANAEncoding;
        }
    }

    @Override
    public void setFeature(final String featureId, final boolean state) {
        switch (featureId) {
            case AUGMENTATIONS -> fAugmentations_ = state;
            case REPORT_ERRORS -> fReportErrors_ = state;
            case SCRIPT_STRIP_COMMENT_DELIMS -> fScriptStripCommentDelims_ = state;
            case SCRIPT_STRIP_CDATA_DELIMS -> fScriptStripCDATADelims_ = state;
            case STYLE_STRIP_COMMENT_DELIMS -> fStyleStripCommentDelims_ = state;
            case STYLE_STRIP_CDATA_DELIMS -> fStyleStripCDATADelims_ = state;
            case IGNORE_SPECIFIED_CHARSET -> fIgnoreSpecifiedCharset_ = state;
            case CDATA_SECTIONS -> fCDATASections_ = state;
            case CDATA_EARLY_CLOSING -> fCDATAEarlyClosing_ = state;
            case OVERRIDE_DOCTYPE -> fOverrideDoctype_ = state;
            case INSERT_DOCTYPE -> fInsertDoctype_ = state;
            case PARSE_NOSCRIPT_CONTENT -> fParseNoScriptContent_ = state;
            case ALLOW_SELFCLOSING_IFRAME -> fAllowSelfclosingIframe_ = state;
            case ALLOW_SELFCLOSING_SCRIPT -> fAllowSelfclosingScript_ = state;
            case ALLOW_SELFCLOSING_TAGS -> fAllowSelfclosingTags_ = state;
            case NORMALIZE_ATTRIBUTES -> fNormalizeAttributes_ = state;
            case PLAIN_ATTRIBUTE_VALUES -> fPlainAttributeValues_ = state;
            default -> {
                // ignore unrelated features
            }
        }
    }

    @Override
    public void setProperty(final String propertyId, final Object value) throws XMLConfigurationException {
        switch (propertyId) {
            case NAMES_ELEMS -> fNamesElems = getNamesValue(String.valueOf(value));
            case NAMES_ATTRS -> fNamesAttrs = getNamesValue(String.valueOf(value));
            case DEFAULT_ENCODING -> {
                if (value instanceof String s) {
                    fDefaultIANAEncoding = s;
                }
            }
            case ERROR_REPORTER -> fErrorReporter = (HTMLErrorReporter) value;
            case ENCODING_TRANSLATOR -> {
                if (value instanceof EncodingTranslator t) {
                    fEncodingTranslator = t;
                }
            }
            case DOCTYPE_PUBID -> fDoctypePubid = value instanceof String s ? s : null;
            case DOCTYPE_SYSID -> fDoctypeSysid = value instanceof String s ? s : null;
            case READER_BUFFER_SIZE -> fReaderBufferSize_ = parsePositiveInt(value, DEFAULT_BUFFER_SIZE);
            case MAX_PLAYBACK_BYTES -> fMaxPlaybackBytes_ = parseNonNegativeInt(value,
                    PlaybackInputStream.DEFAULT_MAX_PLAYBACK_BYTES);
            default -> {
                // ignore unrelated properties
            }
        }
    }

    public void setInputSource(final XMLInputSource source) throws IOException {
        fCurrentEntityStack.clear();
        fByteStream = null;
        fHasBomEncoding_ = false;
        fCanChangeEncoding_ = false;
        fIsEndDocumentSent_ = false;
        fSeenDoctype_ = false;
        fElementCount = 0;
        fElementDepth = 0;
        fScanner = fContentScanner;
        fScannerState = STATE_START_DOCUMENT;
        fCurrentEntity = createEntity(source, true);
    }

    public boolean scanDocument(final boolean complete) throws XNIException, IOException {
        while (true) {
            if (fScannerState == STATE_START_DOCUMENT) {
                fScannerState = STATE_CONTENT;
                if (fDocumentHandler != null) {
                    fNamespaceContext_.reset();
                    fDocumentHandler.startDocument(this, fIANAEncoding, fNamespaceContext_,
                            fAugmentations_ ? locationAugs(fCurrentEntity) : null);
                }
                if (!complete) {
                    return true;
                }
            }
            else if (fScannerState == STATE_END_DOCUMENT) {
                endDocument();
                return false;
            }
            else {
                final int result = fScanner.scan(complete);
                if (result == Scanner.DONE) {
                    if (!fCurrentEntityStack.isEmpty()) {
                        fCurrentEntity.closeQuietly();
                        fCurrentEntity = fCurrentEntityStack.pop();
                        fScanner = fContentScanner;
                        if (!complete) {
                            return true;
                        }
                        continue;
                    }
                    fScannerState = STATE_END_DOCUMENT;
                    endDocument();
                    return false;
                }
                if (!complete) {
                    return true;
                }
            }
        }
    }

    void endDocument() {
        if (!fIsEndDocumentSent_) {
            fIsEndDocumentSent_ = true;
            if (fDocumentHandler != null) {
                if (fInsertDoctype_ && !fSeenDoctype_) {
                    fSeenDoctype_ = true;
                    fDocumentHandler.doctypeDecl("HTML", fDoctypePubid, fDoctypeSysid,
                            fAugmentations_ ? synthesizedAugs() : null);
                }
                fDocumentHandler.endDocument(fAugmentations_ ? synthesizedAugs() : null);
            }
        }
    }

    @Override
    public void setDocumentHandler(final XMLDocumentHandler handler) {
        if (handler == null) {
            throw new IllegalArgumentException("Document handler must not be null");
        }
        fDocumentHandler = handler;
        handler.setDocumentSource(this);
    }

    @Override
    public XMLDocumentHandler getDocumentHandler() {
        return fDocumentHandler;
    }

    // ---- shared static helpers ----

    protected static String getValue(final XMLAttributes attrs, final String aname) {
        final int len = attrs.getLength();
        for (int i = 0; i < len; i++) {
            final String qn = attrs.getQName(i);
            if (qn != null && qn.equalsIgnoreCase(aname)) {
                return attrs.getValue(i);
            }
        }
        return null;
    }

    static boolean isHtmlWhitespace(final XMLString text) {
        final char[] chars = text.getChars();
        final int len = text.length();
        for (int i = 0; i < len; i++) {
            if (!isHtmlWhitespace(chars[i])) {
                return false;
            }
        }
        return true;
    }

    static boolean isHtmlWhitespace(final int c) {
        return c < 128 && (ASCII_CLASS[c] & WS_BIT) != 0;
    }

    static boolean isEndTagNameTerminator(final int c) {
        return c < 0 || (c < 128 && (ASCII_CLASS[c] & END_TAG_TERM_BIT) != 0);
    }

    protected static short getNamesValue(final String value) {
        if ("upper".equals(value)) {
            return NAMES_UPPERCASE;
        }
        if ("lower".equals(value)) {
            return NAMES_LOWERCASE;
        }
        return NAMES_NO_CHANGE;
    }

    protected void setScanner(final Scanner scanner) {
        fScanner = scanner;
    }

    protected void setScannerState(final short state) {
        fScannerState = state;
    }

    protected String modifyElementName(final String name) {
        return switch (fNamesElems) {
            case NAMES_UPPERCASE -> toUpperAscii(name);
            case NAMES_LOWERCASE -> toLowerAscii(name);
            default -> name;
        };
    }

    protected final Augmentations locationAugs(final CurrentEntity entity) {
        final int endLine = entity != null ? entity.getLineNumber() : -1;
        final int endCol = entity != null ? entity.getColumnNumber() : -1;
        final int endOff = entity != null ? entity.getCharacterOffset() : -1;
        fLocationItem_.setValues(fBeginLineNumber, fBeginColumnNumber, fBeginCharacterOffset,
                endLine, endCol, endOff);
        return fLocationItem_;
    }

    protected final Augmentations synthesizedAugs() {
        return SynthesizedItem.INSTANCE;
    }

    static boolean isEncodingCompatible(final String enc1, final String enc2) {
        if (enc1 == null || enc2 == null) {
            return false;
        }
        final String c1 = enc1.toLowerCase(Locale.ROOT);
        final String c2 = enc2.toLowerCase(Locale.ROOT);
        if (c1.equals(c2)) {
            return true;
        }
        final boolean utf16a = c1.contains("utf-16") || c1.contains("unicode");
        final boolean utf16b = c2.contains("utf-16") || c2.contains("unicode");
        if (utf16a || utf16b) {
            return utf16a && utf16b;
        }
        return isAsciiCompatible(c1) && isAsciiCompatible(c2);
    }

    private static boolean isAsciiCompatible(final String lower) {
        return lower.startsWith("utf-8") || lower.equals("utf8")
                || lower.startsWith("iso-8859") || lower.startsWith("iso8859")
                || lower.startsWith("us-ascii") || lower.equals("ascii")
                || lower.startsWith("windows-125") || lower.startsWith("cp125")
                || lower.startsWith("koi8") || lower.startsWith("mac")
                || lower.startsWith("shift_jis") || lower.equals("sjis")
                || lower.startsWith("windows-31j") || lower.startsWith("euc-")
                || lower.startsWith("gb") || lower.startsWith("big5");
    }

    // ---- scanning helpers ----

    protected int scanDoctype() throws IOException {
        final CurrentEntity entity = fCurrentEntity;
        entity.skipSpaces();
        final String root = scanName(true, NAMES_NO_CHANGE);
        if (root == null && fReportErrors_ && fErrorReporter != null) {
            fErrorReporter.reportError("HTML1014", null);
        }
        entity.skipSpaces();
        String pubid = null;
        String sysid = null;
        if (entity.skip("PUBLIC")) {
            entity.skipSpaces();
            scanLiteral();
            pubid = fStringBuffer.toString();
            entity.skipSpaces();
            final int ch = entity.load(0);
            if (ch == '"' || ch == '\'') {
                scanLiteral();
                sysid = fStringBuffer.toString();
            }
        }
        else if (entity.skip("SYSTEM")) {
            entity.skipSpaces();
            scanLiteral();
            sysid = fStringBuffer.toString();
        }
        // Consume until '>'
        while (true) {
            final int c = entity.read();
            if (c == -1 || c == '>') {
                break;
            }
        }
        fSeenDoctype_ = true;
        if (fOverrideDoctype_) {
            pubid = fDoctypePubid;
            sysid = fDoctypeSysid;
        }
        if (fDocumentHandler != null) {
            fDocumentHandler.doctypeDecl(root, pubid, sysid,
                    fAugmentations_ ? locationAugs(entity) : null);
        }
        return '>';
    }

    protected int scanLiteral() throws IOException {
        final CurrentEntity entity = fCurrentEntity;
        fStringBuffer.clear();
        final int quote = entity.read();
        if (quote != '"' && quote != '\'') {
            if (quote != -1) {
                entity.rewind();
            }
            return -1;
        }
        while (true) {
            final int c = entity.read();
            if (c == -1 || c == quote) {
                break;
            }
            if (c == 0) {
                fStringBuffer.append('\uFFFD');
            }
            else if (c == '\r') {
                final int next = entity.read();
                if (next != '\n' && next != -1) {
                    entity.rewind();
                }
                entity.incLine();
                fStringBuffer.append('\n');
            }
            else {
                if (c == '\n') {
                    entity.incLine();
                }
                fStringBuffer.append((char) c);
            }
        }
        return quote;
    }

    protected String scanTagName() throws IOException {
        return scanName(true, fNamesElems);
    }

    protected String scanName(final boolean isTagName, final short namesMode) throws IOException {
        final CurrentEntity entity = fCurrentEntity;
        if (entity.offset_ == entity.length_ && entity.load(0) == -1) {
            return null;
        }
        // Fast path: scan contiguous ASCII name characters directly out of the read buffer.
        final char[] buf = entity.buffer_;
        final int start = entity.offset_;
        final int len = entity.length_;
        int pos = start;
        int hash = 0;
        boolean hasUpper = false;
        boolean hasLower = false;
        boolean hasNull = false;
        while (pos < len) {
            final char c = buf[pos];
            if (isTagName) {
                if (c < 128 && (ASCII_CLASS[c] & END_TAG_TERM_BIT) != 0) {
                    break;
                }
            }
            else if (c == '=' || c == '>' || c == '/' || (c < 128 && (ASCII_CLASS[c] & WS_BIT) != 0)) {
                break;
            }
            if (c == 0) {
                hasNull = true;
                break;
            }
            if (c >= 'A' && c <= 'Z') {
                hasUpper = true;
                hash = 31 * hash + (c + 32);
            }
            else if (c >= 'a' && c <= 'z') {
                hasLower = true;
                hash = 31 * hash + c;
            }
            else {
                hash = 31 * hash + c;
            }
            pos++;
        }

        final int count = pos - start;
        // If we hit a terminator inside the current buffer without NUL, avoid XMLString copy entirely!
        if (!hasNull && pos < len) {
            if (count == 0) {
                return null;
            }
            entity.consumeTo(pos);
            return internOrCreateName(buf, start, count, hash, hasUpper, hasLower, namesMode);
        }

        // Slow path: crosses buffer boundary or contains NUL.
        final XMLString nameBuf = fNameBuffer_.clear();
        if (count > 0) {
            nameBuf.append(buf, start, count);
            entity.consumeTo(pos);
        }
        while (true) {
            final int c = entity.read();
            if (c == -1) {
                break;
            }
            if (isTagName) {
                if (isEndTagNameTerminator(c)) {
                    entity.rewind();
                    break;
                }
            }
            else if (c == '=' || c == '>' || c == '/' || isHtmlWhitespace(c)) {
                entity.rewind();
                break;
            }
            nameBuf.append(c == 0 ? '\uFFFD' : (char) c);
        }
        if (nameBuf.length() == 0) {
            return null;
        }
        return switch (namesMode) {
            case NAMES_UPPERCASE -> nameBuf.toUpperCase(Locale.ROOT).toString();
            case NAMES_LOWERCASE -> nameBuf.toLowerCase(Locale.ROOT).toString();
            default -> nameBuf.toString();
        };
    }

    protected void scanEntityRef(final XMLString str, final XMLString content, final boolean isAttribute)
            throws IOException {
        final CurrentEntity entity = fCurrentEntity;
        str.clearAndAppend('&');
        final int next = entity.read();
        if (next == -1) {
            content.append('&');
            return;
        }
        if (next == '#') {
            str.append('#');
            final HTMLUnicodeEntitiesParser num = fUnicodeEntities_;
            num.reset();
            int c;
            while ((c = entity.read()) != -1) {
                str.append((char) c);
                if (!num.parseNumeric(c)) {
                    break;
                }
            }
            if (c == -1) {
                num.finalizeNumericAtEOF();
            }
            final String match = num.getMatch();
            final int rewind = num.getRewindCount();
            if (rewind > 0) {
                entity.rewind(rewind);
                str.shortenBy(rewind);
            }
            if (match != null) {
                content.append(match);
            }
            else {
                if (fReportErrors_ && fErrorReporter != null) {
                    fErrorReporter.reportError("HTML1005", new Object[] {str.toString()});
                }
                content.append(str);
            }
            return;
        }

        // Named entity lookup via flat trie.
        final HTMLNamedEntitiesParser named = HTMLNamedEntitiesParser.get();
        HTMLNamedEntitiesParser.State state = named.lookup(next, null);
        if (state == null) {
            entity.rewind();
            content.append('&');
            return;
        }
        str.append((char) next);
        int consumed = 1;
        HTMLNamedEntitiesParser.State lastMatch = state.isMatch_ ? state : null;
        int lastMatchLen = state.isMatch_ ? 1 : 0;
        while (!state.endNode_) {
            final int c = entity.read();
            if (c == -1) {
                break;
            }
            final HTMLNamedEntitiesParser.State nextState = named.lookup(c, state);
            if (nextState == null) {
                entity.rewind();
                break;
            }
            state = nextState;
            str.append((char) c);
            consumed++;
            if (state.isMatch_) {
                lastMatch = state;
                lastMatchLen = consumed;
            }
        }
        if (lastMatch != null) {
            final int extra = consumed - lastMatchLen;
            if (extra > 0) {
                entity.rewind(extra);
                str.shortenBy(extra);
            }
            if (!lastMatch.endsWithSemicolon_ && isAttribute) {
                final int peek = entity.load(0);
                if (peek != -1 && (peek == '=' || isAsciiAlnum(peek))) {
                    content.append(str);
                    return;
                }
            }
            content.append(lastMatch.resolvedValue_);
        }
        else {
            if (fReportErrors_ && fErrorReporter != null) {
                fErrorReporter.reportError("HTML1006", new Object[] {str.toString()});
            }
            content.append(str);
        }
    }

    protected boolean skipEndTagRest() throws IOException {
        final CurrentEntity entity = fCurrentEntity;
        boolean inSingle = false;
        boolean inDouble = false;
        while (true) {
            final int c = entity.read();
            if (c == -1) {
                return false;
            }
            if (c == '\n') {
                entity.incLine();
            }
            else if (c == '\r') {
                final int n = entity.read();
                if (n != '\n' && n != -1) {
                    entity.rewind();
                }
                entity.incLine();
            }
            else if (inSingle) {
                if (c == '\'') {
                    inSingle = false;
                }
            }
            else if (inDouble) {
                if (c == '"') {
                    inDouble = false;
                }
            }
            else if (c == '\'') {
                inSingle = true;
            }
            else if (c == '"') {
                inDouble = true;
            }
            else if (c == '>') {
                return true;
            }
        }
    }

    private CurrentEntity createEntity(final XMLInputSource source, final boolean topLevel) {
        final String pubid = source.getPublicId();
        final String sysid = SystemIdResolver.expandSystemId(source.getSystemId(), source.getBaseSystemId());
        final String baseSysid = source.getBaseSystemId();
        final String litSysid = source.getSystemId();

        Reader reader = source.getCharacterStream();
        String encoding = source.getEncoding();
        if (reader == null) {
            InputStream stream = source.getByteStream();
            if (stream == null && sysid != null) {
                try {
                    stream = SystemIdResolver.toURL(sysid).openStream();
                }
                catch (final IOException ex) {
                    throw new XNIException(ex);
                }
            }
            if (stream == null) {
                throw new XNIException("No input stream or reader available");
            }
            if (topLevel) {
                final PlaybackInputStream pbis = new PlaybackInputStream(stream,
                        fIgnoreSpecifiedCharset_ ? 0 : fMaxPlaybackBytes_);
                fByteStream = pbis;
                final String[] bomEnc = new String[2];
                try {
                    pbis.detectBomEncoding(bomEnc);
                }
                catch (final IOException ex) {
                    throw new XNIException(ex);
                }
                if (bomEnc[0] != null) {
                    fHasBomEncoding_ = true;
                    fCanChangeEncoding_ = false;
                    fIANAEncoding = bomEnc[0];
                    fJavaEncoding = bomEnc[1];
                    pbis.clear();
                    encoding = bomEnc[1];
                }
                else {
                    fHasBomEncoding_ = false;
                    fCanChangeEncoding_ = !fIgnoreSpecifiedCharset_;
                    if (encoding == null) {
                        encoding = fDefaultIANAEncoding;
                    }
                    fIANAEncoding = encoding;
                    fJavaEncoding = resolveJavaEncoding(encoding);
                }
                stream = pbis;
            }
            else if (encoding == null) {
                encoding = fDefaultIANAEncoding;
            }
            reader = createReader(stream, topLevel ? fJavaEncoding : resolveJavaEncoding(encoding));
        }
        else if (topLevel) {
            fIANAEncoding = encoding != null ? encoding : fDefaultIANAEncoding;
            fJavaEncoding = resolveJavaEncoding(fIANAEncoding);
            fCanChangeEncoding_ = false;
        }
        return new CurrentEntity(reader, fReaderBufferSize_, pubid, sysid, baseSysid, litSysid, fIANAEncoding);
    }

    private String resolveJavaEncoding(final String label) {
        if (label == null) {
            return "Cp1252";
        }
        final String mapped = fEncodingTranslator.encodingNameFromLabel(label);
        if (StandardEncodingTranslator.REPLACEMENT.equals(mapped)) {
            return StandardEncodingTranslator.REPLACEMENT;
        }
        if (mapped != null && Charset.isSupported(mapped)) {
            return mapped;
        }
        if (Charset.isSupported(label)) {
            return label;
        }
        return "Cp1252";
    }

    private static Reader createReader(final InputStream stream, final String javaEncoding) {
        if (StandardEncodingTranslator.REPLACEMENT.equals(javaEncoding)) {
            try {
                return new StringReader(stream.read() == -1 ? "" : "\uFFFD");
            }
            catch (final IOException ignored) {
                return new StringReader("");
            }
        }
        try {
            return new InputStreamReader(stream, javaEncoding);
        }
        catch (final UnsupportedEncodingException ignored) {
            return new InputStreamReader(stream, Charset.forName("Cp1252"));
        }
    }

    private void trySwitchEncoding(final String declared) throws IOException {
        if (!fCanChangeEncoding_ || fHasBomEncoding_ || fByteStream == null || declared == null) {
            return;
        }
        final String trimmed = declared.trim();
        if (trimmed.isEmpty()) {
            return;
        }
        final String javaEnc = fEncodingTranslator.encodingNameFromLabel(trimmed);
        if (javaEnc == null || !Charset.isSupported(javaEnc)) {
            if (fReportErrors_ && fErrorReporter != null) {
                fErrorReporter.reportWarning("HTML1010", new Object[] {trimmed});
            }
            return;
        }
        if (javaEnc.equalsIgnoreCase(fJavaEncoding)) {
            return;
        }
        if (!fByteStream.canPlayback()) {
            if (fReportErrors_ && fErrorReporter != null) {
                fErrorReporter.reportWarning("HTML1018",
                        new Object[] {trimmed, Integer.toString(fMaxPlaybackBytes_)});
            }
            return;
        }
        if (!isEncodingCompatible(fJavaEncoding, javaEnc)) {
            if (fReportErrors_ && fErrorReporter != null) {
                fErrorReporter.reportWarning("HTML1015", new Object[] {trimmed, fIANAEncoding});
            }
            return;
        }
        fIANAEncoding = javaEnc.toLowerCase(Locale.ROOT);
        fJavaEncoding = javaEnc;
        fCanChangeEncoding_ = false;
        fByteStream.playback();
        fCurrentEntity.setStream(createReader(fByteStream, javaEnc), fIANAEncoding);
    }

    private void checkMetaEncoding(final XMLAttributes attrs) throws IOException {
        if (!fCanChangeEncoding_ || fHasBomEncoding_ || fByteStream == null) {
            return;
        }
        final String charset = getValue(attrs, "charset");
        if (charset != null) {
            trySwitchEncoding(charset);
            return;
        }
        final String httpEquiv = getValue(attrs, "http-equiv");
        if (httpEquiv != null && "content-type".equalsIgnoreCase(httpEquiv)) {
            final String content = getValue(attrs, "content");
            if (content != null) {
                final String extracted = extractCharset(content);
                if (extracted != null) {
                    trySwitchEncoding(extracted);
                }
            }
        }
    }

    private static String extractCharset(final String contentType) {
        final String lower = contentType.toLowerCase(Locale.ROOT);
        int idx = lower.indexOf("charset");
        if (idx < 0) {
            return null;
        }
        idx += 7;
        while (idx < lower.length() && isHtmlWhitespace(lower.charAt(idx))) {
            idx++;
        }
        if (idx >= lower.length() || lower.charAt(idx) != '=') {
            return null;
        }
        idx++;
        while (idx < lower.length() && isHtmlWhitespace(lower.charAt(idx))) {
            idx++;
        }
        if (idx >= lower.length()) {
            return null;
        }
        final char quote = lower.charAt(idx);
        if (quote == '"' || quote == '\'') {
            idx++;
            final int end = contentType.indexOf(quote, idx);
            return end > idx ? contentType.substring(idx, end) : contentType.substring(idx);
        }
        int end = idx;
        while (end < contentType.length()) {
            final char c = contentType.charAt(end);
            if (c == ';' || isHtmlWhitespace(c)) {
                break;
            }
            end++;
        }
        return end > idx ? contentType.substring(idx, end) : null;
    }

    private void recordBeginLocation(final CurrentEntity entity) {
        if (fAugmentations_ && entity != null) {
            fBeginLineNumber = entity.getLineNumber();
            fBeginColumnNumber = entity.getColumnNumber();
            fBeginCharacterOffset = entity.getCharacterOffset();
        }
    }

    private void stopPlaybackRecording() {
        if (fCanChangeEncoding_ && fByteStream != null) {
            fCanChangeEncoding_ = false;
            fByteStream.clear();
        }
    }

    private static String internOrCreateName(final char[] buf, final int off, final int len,
            final int hash, final boolean hasUpper, final boolean hasLower, final short namesMode) {
        // Probe static zero-allocation table first.
        int pos = mix(hash) & NAME_TABLE_MASK;
        while (true) {
            final String lower = INTERN_LOWER[pos];
            if (lower == null) {
                break;
            }
            if (lower.length() == len && matchesAsciiFold(lower, buf, off, len)) {
                if (namesMode == NAMES_LOWERCASE || (namesMode == NAMES_NO_CHANGE && !hasUpper)) {
                    return lower;
                }
                if (namesMode == NAMES_UPPERCASE || (namesMode == NAMES_NO_CHANGE && !hasLower)) {
                    return INTERN_UPPER[pos];
                }
                return new String(buf, off, len);
            }
            pos = (pos + 1) & NAME_TABLE_MASK;
        }
        final String raw = new String(buf, off, len);
        return switch (namesMode) {
            case NAMES_UPPERCASE -> toUpperAscii(raw);
            case NAMES_LOWERCASE -> toLowerAscii(raw);
            default -> raw;
        };
    }

    private static boolean matchesAsciiFold(final String lower, final char[] buf, final int off, final int len) {
        for (int i = 0; i < len; i++) {
            char c = buf[off + i];
            if (c >= 'A' && c <= 'Z') {
                c = (char) (c + 32);
            }
            if (c != lower.charAt(i)) {
                return false;
            }
        }
        return true;
    }

    private static String toLowerAscii(final String s) {
        final int len = s.length();
        for (int i = 0; i < len; i++) {
            final char c = s.charAt(i);
            if (c >= 'A' && c <= 'Z') {
                final char[] buf = s.toCharArray();
                buf[i] = (char) (c + 32);
                for (int j = i + 1; j < len; j++) {
                    final char cj = buf[j];
                    if (cj >= 'A' && cj <= 'Z') {
                        buf[j] = (char) (cj + 32);
                    }
                }
                return new String(buf);
            }
        }
        return s;
    }

    private static String toUpperAscii(final String s) {
        final int len = s.length();
        for (int i = 0; i < len; i++) {
            final char c = s.charAt(i);
            if (c >= 'a' && c <= 'z') {
                final char[] buf = s.toCharArray();
                buf[i] = (char) (c - 32);
                for (int j = i + 1; j < len; j++) {
                    final char cj = buf[j];
                    if (cj >= 'a' && cj <= 'z') {
                        buf[j] = (char) (cj - 32);
                    }
                }
                return new String(buf);
            }
        }
        return s;
    }

    private static int hashChars(final String s) {
        int h = 0;
        for (int i = 0; i < s.length(); i++) {
            h = 31 * h + s.charAt(i);
        }
        return h;
    }

    private static int mix(final int h) {
        final int x = h * 0x9E3779B9;
        return x ^ (x >>> 16);
    }

    private static boolean isAsciiLetter(final int c) {
        return (c >= 'a' && c <= 'z') || (c >= 'A' && c <= 'Z');
    }

    private static boolean isAsciiAlnum(final int c) {
        return isAsciiLetter(c) || (c >= '0' && c <= '9');
    }

    private static int parsePositiveInt(final Object value, final int fallback) {
        if (value instanceof Number n) {
            return Math.max(1, n.intValue());
        }
        if (value instanceof String s) {
            try {
                return Math.max(1, Integer.parseInt(s.trim()));
            }
            catch (final NumberFormatException ignored) {
                return fallback;
            }
        }
        return fallback;
    }

    private static int parseNonNegativeInt(final Object value, final int fallback) {
        if (value instanceof Number n) {
            return Math.max(0, n.intValue());
        }
        if (value instanceof String s) {
            try {
                return Math.max(0, Integer.parseInt(s.trim()));
            }
            catch (final NumberFormatException ignored) {
                return fallback;
            }
        }
        return fallback;
    }

    private boolean isSpecialElement(final String lowerName) {
        return switch (lowerName) {
            case "title", "textarea", "style", "xmp", "iframe", "noembed", "noframes" -> true;
            case "noscript" -> !fParseNoScriptContent_;
            default -> false;
        };
    }

    // =========================================================================
    // Inner scanner interface and implementations
    // =========================================================================

    public interface Scanner {
        int MORE = 0;
        int DONE = 2;

        int scan(boolean complete) throws IOException;
    }

    /**
     * Primary content-state scanner handling text, entities, comments, CDATA, PIs, DOCTYPEs,
     * start tags, attributes, and end tags.
     */
    public class ContentScanner implements Scanner {

        public ContentScanner() {
            // outer captured via enclosing instance
        }

        @Override
        public int scan(final boolean complete) throws IOException {
            final CurrentEntity entity = fCurrentEntity;
            if (entity == null) {
                return DONE;
            }
            while (true) {
                if (entity.offset_ == entity.length_ && entity.load(0) == -1) {
                    return DONE;
                }
                if (fInsertDoctype_ && !fSeenDoctype_) {
                    fSeenDoctype_ = true;
                    if (fDocumentHandler != null) {
                        fDocumentHandler.doctypeDecl("HTML", fDoctypePubid, fDoctypeSysid,
                                fAugmentations_ ? synthesizedAugs() : null);
                    }
                }
                recordBeginLocation(entity);
                final int c = entity.read();
                if (c == -1) {
                    return DONE;
                }
                if (c == '<') {
                    final int next = entity.read();
                    if (next == -1) {
                        fStringBuffer.clearAndAppend('<');
                        emitCharacters(entity);
                        return DONE;
                    }
                    if (next == '/') {
                        scanEndElement();
                        if (fScanner != this) {
                            return Scanner.MORE;
                        }
                    }
                    else if (next == '!') {
                        final int n2 = entity.read();
                        if (n2 == '-') {
                            final int n3 = entity.read();
                            if (n3 == '-') {
                                scanComment();
                            }
                            else {
                                if (n3 != -1) {
                                    entity.rewind();
                                }
                                entity.rewind();
                                scanBogusComment(entity);
                            }
                        }
                        else if (n2 == '[') {
                            if (entity.skip("CDATA[")) {
                                scanCDATA();
                            }
                            else {
                                scanBogusComment(entity);
                            }
                        }
                        else if (n2 == 'D' || n2 == 'd') {
                            entity.rewind();
                            if (entity.skip("DOCTYPE")) {
                                scanDoctype();
                            }
                            else {
                                scanBogusComment(entity);
                            }
                        }
                        else if (n2 == -1) {
                            fStringBuffer.clear();
                            if (fDocumentHandler != null) {
                                fDocumentHandler.comment(fStringBuffer,
                                        fAugmentations_ ? locationAugs(entity) : null);
                            }
                        }
                        else if (n2 == '>') {
                            fStringBuffer.clear();
                            if (fDocumentHandler != null) {
                                fDocumentHandler.comment(fStringBuffer,
                                        fAugmentations_ ? locationAugs(entity) : null);
                            }
                        }
                        else {
                            entity.rewind();
                            scanBogusComment(entity);
                        }
                    }
                    else if (next == '?') {
                        scanPI();
                    }
                    else if (isAsciiLetter(next)) {
                        entity.rewind();
                        fSingleBoolean[0] = false;
                        scanStartElement(fSingleBoolean);
                        if (fScanner != this) {
                            return MORE;
                        }
                    }
                    else {
                        if (fReportErrors_ && fErrorReporter != null) {
                            fErrorReporter.reportWarning("HTML1003", null);
                        }
                        fStringBuffer.clearAndAppend('<');
                        entity.rewind();
                        emitCharacters(entity);
                    }
                }
                else {
                    entity.rewind();
                    scanCharacters();
                }

                if (fScanner != this) {
                    return MORE;
                }
                if (!complete) {
                    return MORE;
                }
            }
        }

        private void emitCharacters(final CurrentEntity entity) {
            if (fStringBuffer.length() > 0 && fDocumentHandler != null) {
                if (!isHtmlWhitespace(fStringBuffer)) {
                    stopPlaybackRecording();
                }
                fDocumentHandler.characters(fStringBuffer, fAugmentations_ ? locationAugs(entity) : null);
            }
        }

        private void scanBogusComment(final CurrentEntity entity) throws IOException {
            fScanComment.clear();
            while (true) {
                final int c = entity.read();
                if (c == -1 || c == '>') {
                    break;
                }
                if (c == '\r') {
                    final int n = entity.read();
                    if (n != '\n' && n != -1) {
                        entity.rewind();
                    }
                    entity.incLine();
                    fScanComment.append('\n');
                }
                else {
                    if (c == '\n') {
                        entity.incLine();
                    }
                    fScanComment.append(c == 0 ? '\uFFFD' : (char) c);
                }
            }
            if (fDocumentHandler != null) {
                fDocumentHandler.comment(fScanComment, fAugmentations_ ? locationAugs(entity) : null);
            }
        }

        protected void scanCharacters() throws IOException {
            final CurrentEntity entity = fCurrentEntity;
            final XMLString out = fStringBuffer.clear();
            while (true) {
                if (entity.offset_ == entity.length_) {
                    if (out.length() > 0 || entity.load(0) == -1) {
                        break;
                    }
                }
                // Tight hoisted bulk-scan loop over the current buffer slice.
                final char[] buf = entity.buffer_;
                final int len = entity.length_;
                final int start = entity.offset_;
                int pos = start;
                while (pos < len) {
                    final char c = buf[pos];
                    if (c == '<' || c == '&' || c == '\r' || c == '\n' || c == 0) {
                        break;
                    }
                    pos++;
                }
                if (pos > start) {
                    out.append(buf, start, pos - start);
                    entity.consumeTo(pos);
                    continue;
                }
                final char special = buf[pos];
                if (special == '<') {
                    break;
                }
                entity.consumeTo(pos + 1);
                if (special == 0) {
                    // NUL in regular HTML text is ignored (dropped).
                    continue;
                }
                if (special == '&') {
                    scanEntityRef(fStringBufferEntityRef, out, false);
                }
                else if (special == '\r') {
                    final int next = entity.read();
                    if (next != '\n' && next != -1) {
                        entity.rewind();
                    }
                    entity.incLine();
                    out.append('\n');
                }
                else {
                    entity.incLine();
                    out.append('\n');
                }
            }
            emitCharacters(entity);
        }

        protected int scanCDATA() throws IOException {
            final CurrentEntity entity = fCurrentEntity;
            final XMLString out = fScanComment.clear();
            scanCDataContent(out);
            if (fDocumentHandler != null) {
                if (fCDATASections_) {
                    final Augmentations augs = fAugmentations_ ? locationAugs(entity) : null;
                    fDocumentHandler.startCDATA(augs);
                    fDocumentHandler.characters(out, augs);
                    fDocumentHandler.endCDATA(augs);
                }
                else {
                    final XMLString commentBuf = fStringBuffer.clear();
                    commentBuf.append("[CDATA[").append(out);
                    fDocumentHandler.comment(commentBuf, fAugmentations_ ? locationAugs(entity) : null);
                }
            }
            return 0;
        }

        protected int scanCDataContent(final XMLString out) throws IOException {
            final CurrentEntity entity = fCurrentEntity;
            int brackets = 0;
            while (true) {
                final int c = entity.read();
                if (c == -1) {
                    // Preserve trailing ']' characters on unclosed CDATA at EOF.
                    while (brackets-- > 0) {
                        out.append(']');
                    }
                    return -1;
                }
                if (c == ']') {
                    brackets++;
                    continue;
                }
                if (c == '>') {
                    if (brackets >= 2) {
                        brackets -= 2;
                        while (brackets-- > 0) {
                            out.append(']');
                        }
                        return '>';
                    }
                    if (fCDATAEarlyClosing_) {
                        while (brackets-- > 0) {
                            out.append(']');
                        }
                        return '>';
                    }
                }
                while (brackets > 0) {
                    out.append(']');
                    brackets--;
                }
                if (c == '\r') {
                    final int n = entity.read();
                    if (n != '\n' && n != -1) {
                        entity.rewind();
                    }
                    entity.incLine();
                    out.append('\n');
                }
                else {
                    if (c == '\n') {
                        entity.incLine();
                    }
                    out.append(c == 0 ? '\uFFFD' : (char) c);
                }
            }
        }

        protected int scanComment() throws IOException {
            final CurrentEntity entity = fCurrentEntity;
            final XMLString out = fScanComment.clear();
            scanCommentContent(out);
            if (fDocumentHandler != null) {
                fDocumentHandler.comment(out, fAugmentations_ ? locationAugs(entity) : null);
            }
            return 0;
        }

        protected int scanCommentContent(final XMLString out) throws IOException {
            final CurrentEntity entity = fCurrentEntity;
            int dashes = 0;
            while (true) {
                final int c = entity.read();
                if (c == -1) {
                    return -1;
                }
                if (c == '-') {
                    dashes++;
                    continue;
                }
                if (c == '>' && dashes >= 2) {
                    dashes -= 2;
                    while (dashes-- > 0) {
                        out.append('-');
                    }
                    return '>';
                }
                while (dashes > 0) {
                    out.append('-');
                    dashes--;
                }
                if (c == '\r') {
                    final int n = entity.read();
                    if (n != '\n' && n != -1) {
                        entity.rewind();
                    }
                    entity.incLine();
                    out.append('\n');
                }
                else {
                    if (c == '\n') {
                        entity.incLine();
                    }
                    out.append(c == 0 ? '\uFFFD' : (char) c);
                }
            }
        }

        protected int scanPI() throws IOException {
            final CurrentEntity entity = fCurrentEntity;
            final String target = scanName(true, NAMES_NO_CHANGE);
            if (target == null || target.isEmpty()) {
                scanBogusComment(entity);
                return 0;
            }
            entity.skipSpaces();
            final XMLString data = fScanComment.clear();
            boolean closed = false;
            while (true) {
                final int c = entity.read();
                if (c == -1) {
                    break;
                }
                if (c == '?') {
                    final int n = entity.read();
                    if (n == '>') {
                        closed = true;
                        break;
                    }
                    if (n != -1) {
                        entity.rewind();
                    }
                    data.append('?');
                    continue;
                }
                if (c == '>') {
                    closed = true;
                    break;
                }
                if (c == '\r') {
                    final int n = entity.read();
                    if (n != '\n' && n != -1) {
                        entity.rewind();
                    }
                    entity.incLine();
                    data.append('\n');
                }
                else {
                    if (c == '\n') {
                        entity.incLine();
                    }
                    data.append(c == 0 ? '\uFFFD' : (char) c);
                }
            }
            if (!closed) {
                return 0;
            }
            if ("xml".equalsIgnoreCase(target)) {
                final String enc = extractXmlDeclEncoding(data);
                if (enc != null) {
                    trySwitchEncoding(enc);
                }
                if (fDocumentHandler != null) {
                    fDocumentHandler.xmlDecl(extractXmlDeclAttr(data, "version"), enc,
                            extractXmlDeclAttr(data, "standalone"),
                            fAugmentations_ ? locationAugs(entity) : null);
                }
                return 0;
            }
            // Skip invalid PI targets containing XML-disallowed characters (e.g. "<?a/>").
            if (!isValidPiTarget(target)) {
                return 0;
            }
            if (fDocumentHandler != null) {
                fDocumentHandler.processingInstruction(target, data,
                        fAugmentations_ ? locationAugs(entity) : null);
            }
            return 0;
        }

        private static boolean isValidPiTarget(final String target) {
            if (target.isEmpty() || !XMLChar.isNameStart(target.charAt(0))) {
                return false;
            }
            for (int i = 1; i < target.length(); i++) {
                if (!XMLChar.isName(target.charAt(i))) {
                    return false;
                }
            }
            return true;
        }

        private String extractXmlDeclEncoding(final XMLString data) {
            return extractXmlDeclAttr(data, "encoding");
        }

        private String extractXmlDeclAttr(final XMLString data, final String attr) {
            final String s = data.toString();
            final int idx = s.indexOf(attr);
            if (idx < 0) {
                return null;
            }
            int i = idx + attr.length();
            while (i < s.length() && isHtmlWhitespace(s.charAt(i))) {
                i++;
            }
            if (i >= s.length() || s.charAt(i) != '=') {
                return null;
            }
            i++;
            while (i < s.length() && isHtmlWhitespace(s.charAt(i))) {
                i++;
            }
            if (i >= s.length()) {
                return null;
            }
            final char quote = s.charAt(i);
            if (quote == '"' || quote == '\'') {
                final int end = s.indexOf(quote, i + 1);
                return end > i ? s.substring(i + 1, end) : null;
            }
            return null;
        }

        protected int scanStartElement(final boolean[] empty) throws IOException {
            final CurrentEntity entity = fCurrentEntity;
            final String rawname = scanTagName();
            if (rawname == null) {
                return -1;
            }
            final String lower = toLowerAscii(rawname);
            fAttributes_.removeAllAttributes();
            fSeenAttrs_.clear();
            boolean selfClosing = false;

            while (true) {
                entity.skipSpaces();
                final int c = entity.read();
                if (c == -1) {
                    return -1;
                }
                if (c == '>') {
                    break;
                }
                if (c == '/') {
                    selfClosing = true;
                    continue;
                }
                // Any non-slash attribute resets a stray self-closing flag.
                selfClosing = false;
                entity.rewind();
                scanAttribute(fAttributes_, empty);
            }

            if ("meta".equals(lower)) {
                checkMetaEncoding(fAttributes_);
            }
            else if ("body".equals(lower)) {
                stopPlaybackRecording();
            }

            final boolean honorSlash;
            if ("iframe".equals(lower)) {
                honorSlash = selfClosing && fAllowSelfclosingIframe_;
            }
            else if ("script".equals(lower)) {
                honorSlash = selfClosing && fAllowSelfclosingScript_;
            }
            else {
                honorSlash = selfClosing && fAllowSelfclosingTags_;
            }
            empty[0] = honorSlash;

            fQName_.setValues(null, rawname, rawname, null);
            fElementCount++;
            final Augmentations augs = fAugmentations_ ? locationAugs(entity) : null;
            if (fDocumentHandler != null) {
                if (honorSlash) {
                    fDocumentHandler.emptyElement(fQName_, fAttributes_, augs);
                }
                else {
                    fDocumentHandler.startElement(fQName_, fAttributes_, augs);
                }
            }

            if (!honorSlash) {
                if ("script".equals(lower)) {
                    setScanner(fScriptScanner);
                }
                else if ("plaintext".equals(lower)) {
                    setScanner(fPlainTextScanner);
                }
                else if (isSpecialElement(lower)) {
                    setScanner(fSpecialScanner.setElementName(rawname, lower));
                }
            }
            return 0;
        }

        protected int scanAttribute(final XMLAttributesImpl attributes, final boolean[] empty) throws IOException {
            final CurrentEntity entity = fCurrentEntity;
            final String attrName = scanName(false, fNamesAttrs);
            if (attrName == null) {
                return -1;
            }
            entity.skipSpaces();
            String value = "";
            String plainValue = null;
            final int eq = entity.read();
            if (eq == '=') {
                entity.skipSpaces();
                final int quote = entity.read();
                fStringBuffer.clear();
                fStringBufferPlainAttribValue.clear();
                if (quote == '"' || quote == '\'') {
                    scanAttributeQuotedValue(quote, entity, fStringBuffer,
                            fPlainAttributeValues_ ? fStringBufferPlainAttribValue : null, fNormalizeAttributes_);
                }
                else if (quote != -1) {
                    entity.rewind();
                    scanAttributeUnquotedValue(entity, fStringBuffer,
                            fPlainAttributeValues_ ? fStringBufferPlainAttribValue : null);
                }
                value = fStringBuffer.toString();
                if (fPlainAttributeValues_) {
                    plainValue = fStringBufferPlainAttribValue.toString();
                }
            }
            else if (eq != -1) {
                entity.rewind();
            }

            // First attribute wins on duplicate names (HTML5 rule).
            if (!fSeenAttrs_.add(attrName)) {
                if (fReportErrors_ && fErrorReporter != null) {
                    fErrorReporter.reportWarning("HTML1017", new Object[] {attrName});
                }
                return 0;
            }

            fQName_.setValues(null, attrName, attrName, null);
            if (fPlainAttributeValues_) {
                attributes.addAttribute(fQName_, "CDATA", value, plainValue, true);
            }
            else {
                attributes.addAttribute(fQName_, "CDATA", value, true);
            }
            return 0;
        }

        protected int scanAttributeUnquotedValue(final CurrentEntity entity, final XMLString out,
                final XMLString plainOut) throws IOException {
            while (true) {
                if (entity.offset_ == entity.length_ && entity.load(0) == -1) {
                    return -1;
                }
                final char[] buf = entity.buffer_;
                final int len = entity.length_;
                final int start = entity.offset_;
                int pos = start;
                while (pos < len) {
                    final char c = buf[pos];
                    if (c == '>' || c == '&' || c == 0 || (c < 128 && (ASCII_CLASS[c] & WS_BIT) != 0)) {
                        break;
                    }
                    pos++;
                }
                if (pos > start) {
                    out.append(buf, start, pos - start);
                    if (plainOut != null) {
                        plainOut.append(buf, start, pos - start);
                    }
                    entity.consumeTo(pos);
                    continue;
                }
                final char c = buf[pos];
                if (c == '>' || (c < 128 && (ASCII_CLASS[c] & WS_BIT) != 0)) {
                    return c;
                }
                entity.consumeTo(pos + 1);
                if (c == 0) {
                    out.append('\uFFFD');
                    if (plainOut != null) {
                        plainOut.append('\uFFFD');
                    }
                }
                else if (c == '&') {
                    scanEntityRef(fStringBufferEntityRef, out, true);
                    if (plainOut != null) {
                        plainOut.append(fStringBufferEntityRef);
                    }
                }
            }
        }

        protected int scanAttributeQuotedValue(final int quote, final CurrentEntity entity, final XMLString out,
                final XMLString plainOut, final boolean normalize) throws IOException {
            while (true) {
                if (entity.offset_ == entity.length_ && entity.load(0) == -1) {
                    return -1;
                }
                final char[] buf = entity.buffer_;
                final int len = entity.length_;
                final int start = entity.offset_;
                int pos = start;
                while (pos < len) {
                    final char c = buf[pos];
                    if (c == quote || c == '&' || c == '\r' || c == '\n' || c == 0
                            || (normalize && isHtmlWhitespace(c))) {
                        break;
                    }
                    pos++;
                }
                if (pos > start) {
                    out.append(buf, start, pos - start);
                    if (plainOut != null) {
                        plainOut.append(buf, start, pos - start);
                    }
                    entity.consumeTo(pos);
                    continue;
                }
                final char c = buf[pos];
                entity.consumeTo(pos + 1);
                if (c == quote) {
                    if (normalize) {
                        out.trim();
                    }
                    return quote;
                }
                if (c == 0) {
                    out.append('\uFFFD');
                    if (plainOut != null) {
                        plainOut.append('\uFFFD');
                    }
                }
                else if (c == '&') {
                    scanEntityRef(fStringBufferEntityRef, out, true);
                    if (plainOut != null) {
                        plainOut.append(fStringBufferEntityRef);
                    }
                }
                else if (c == '\r') {
                    final int next = entity.read();
                    if (next != '\n' && next != -1) {
                        entity.rewind();
                    }
                    entity.incLine();
                    out.append(normalize ? ' ' : '\n');
                    if (plainOut != null) {
                        plainOut.append('\n');
                    }
                }
                else if (c == '\n') {
                    entity.incLine();
                    out.append(normalize ? ' ' : '\n');
                    if (plainOut != null) {
                        plainOut.append('\n');
                    }
                }
                else if (normalize) {
                    if (out.length() > 0 && out.unsafeCharAt(out.length() - 1) != ' ') {
                        out.append(' ');
                    }
                    if (plainOut != null) {
                        plainOut.append(c);
                    }
                }
            }
        }

        protected void scanEndElement() throws IOException {
            final CurrentEntity entity = fCurrentEntity;
            final String rawname = scanTagName();
            if (rawname == null) {
                final int next = entity.read();
                if (next == '>') {
                    return;
                }
                if (next != -1) {
                    entity.rewind();
                }
                scanBogusComment(entity);
                return;
            }
            skipEndTagRest();
            fQName_.setValues(null, rawname, rawname, null);
            if (fDocumentHandler != null) {
                fDocumentHandler.endElement(fQName_, fAugmentations_ ? locationAugs(entity) : null);
            }
        }
    }

    /**
     * Bulk raw-text/RCDATA scanner for {@code title}, {@code textarea}, {@code style},
     * {@code xmp}, {@code iframe}, {@code noembed}, {@code noframes}, and raw {@code noscript}.
     */
    public final class SpecialScanner implements Scanner {

        private String elementName_;
        private String lowerName_;
        private boolean isRcData_;

        public SpecialScanner() {
            // outer captured via enclosing instance
        }

        public Scanner setElementName(final String rawname, final String lowerName) {
            elementName_ = rawname;
            lowerName_ = lowerName;
            isRcData_ = "title".equals(lowerName) || "textarea".equals(lowerName);
            return this;
        }

        @Override
        public int scan(final boolean complete) throws IOException {
            final CurrentEntity entity = fCurrentEntity;
            final XMLString out = fScanUntilEndTag.clear();
            scanCharacters(out);
            if (out.length() > 0 && fDocumentHandler != null) {
                if ("style".equals(lowerName_)) {
                    if (fStyleStripCommentDelims_) {
                        out.trimToContent("<!--", "-->");
                    }
                    if (fStyleStripCDATADelims_) {
                        out.trimToContent("<![CDATA[", "]]>");
                    }
                }
                fDocumentHandler.characters(out, fAugmentations_ ? locationAugs(entity) : null);
            }
            if (fScanner == this && entity.offset_ == entity.length_ && entity.load(0) == -1) {
                return DONE;
            }
            return MORE;
        }

        protected void scanCharacters(final XMLString out) throws IOException {
            final CurrentEntity entity = fCurrentEntity;
            final String target = lowerName_;
            final int targetLen = target.length();
            while (true) {
                if (entity.offset_ == entity.length_ && entity.load(0) == -1) {
                    return;
                }
                final char[] buf = entity.buffer_;
                final int len = entity.length_;
                final int start = entity.offset_;
                int pos = start;
                while (pos < len) {
                    final char c = buf[pos];
                    if (c == '<' || c == '\r' || c == '\n' || c == 0 || (isRcData_ && c == '&')) {
                        break;
                    }
                    pos++;
                }
                if (pos > start) {
                    out.append(buf, start, pos - start);
                    entity.consumeTo(pos);
                    continue;
                }
                final char c = buf[pos];
                entity.consumeTo(pos + 1);
                if (c == 0) {
                    out.append('\uFFFD');
                }
                else if (c == '\r') {
                    final int next = entity.read();
                    if (next != '\n' && next != -1) {
                        entity.rewind();
                    }
                    entity.incLine();
                    out.append('\n');
                }
                else if (c == '\n') {
                    entity.incLine();
                    out.append('\n');
                }
                else if (c == '&') {
                    scanEntityRef(fStringBufferEntityRef, out, false);
                }
                else if (c == '<') {
                    final int slash = entity.read();
                    if (slash == '/') {
                        if (matchEndTag(entity, target, targetLen)) {
                            if (out.length() > 0 && fDocumentHandler != null) {
                                fDocumentHandler.characters(out, fAugmentations_ ? locationAugs(entity) : null);
                                out.clear();
                            }
                            skipEndTagRest();
                            fQName_.setValues(null, elementName_, elementName_, null);
                            setScanner(fContentScanner);
                            if (fDocumentHandler != null) {
                                fDocumentHandler.endElement(fQName_,
                                        fAugmentations_ ? locationAugs(entity) : null);
                            }
                            return;
                        }
                        if (out.length() > 0 && fDocumentHandler != null) {
                            fDocumentHandler.characters(out, fAugmentations_ ? locationAugs(entity) : null);
                            out.clear();
                        }
                        out.append('<', '/');
                    }
                    else if (slash == -1) {
                        out.append('<');
                        return;
                    }
                    else {
                        out.append('<');
                        entity.rewind();
                    }
                }
            }
        }
    }

    /**
     * Dedicated bulk scanner for {@code <script>} contents.
     */
    public class ScriptScanner implements Scanner {

        final XMLString fScanScriptContent = new XMLString(256);

        public ScriptScanner() {
            // outer captured via enclosing instance
        }

        @Override
        public int scan(final boolean complete) throws IOException {
            final CurrentEntity entity = fCurrentEntity;
            final XMLString out = fScanScriptContent.clear();
            while (true) {
                if (entity.offset_ == entity.length_ && entity.load(0) == -1) {
                    if (fActiveIncremental_ != null && !fActiveIncremental_.scriptCreated_) {
                        if (out.length() > 0) {
                            fActiveIncremental_.pending_.insert(0, out.toString());
                            out.clear();
                        }
                    }
                    else {
                        emitScript(entity, out);
                    }
                    return DONE;
                }
                final char[] buf = entity.buffer_;
                final int len = entity.length_;
                final int start = entity.offset_;
                int pos = start;
                while (pos < len) {
                    final char c = buf[pos];
                    if (c == '<' || c == '\r' || c == '\n' || c == 0) {
                        break;
                    }
                    pos++;
                }
                if (pos > start) {
                    out.append(buf, start, pos - start);
                    entity.consumeTo(pos);
                    continue;
                }
                final char c = buf[pos];
                entity.consumeTo(pos + 1);
                if (c == 0) {
                    out.append('\uFFFD');
                }
                else if (c == '\r') {
                    final int next = entity.read();
                    if (next != '\n' && next != -1) {
                        entity.rewind();
                    }
                    entity.incLine();
                    out.append('\n');
                }
                else if (c == '\n') {
                    entity.incLine();
                    out.append('\n');
                }
                else if (c == '<') {
                    final int slash = entity.read();
                    if (slash == '/') {
                        if (matchEndTag(entity, "script", 6)) {
                            emitScript(entity, out);
                            skipEndTagRest();
                            fQName_.setValues(null, "script", "script", null);
                            setScanner(fContentScanner);
                            if (fDocumentHandler != null) {
                                fDocumentHandler.endElement(fQName_,
                                        fAugmentations_ ? locationAugs(entity) : null);
                            }
                            return MORE;
                        }
                        out.append('<', '/');
                    }
                    else if (slash == -1) {
                        out.append('<');
                        emitScript(entity, out);
                        return DONE;
                    }
                    else {
                        out.append('<');
                        entity.rewind();
                    }
                }
            }
        }

        private void emitScript(final CurrentEntity entity, final XMLString out) {
            if (out.length() > 0 && fDocumentHandler != null) {
                if (fScriptStripCommentDelims_) {
                    out.trimToContent("<!--", "-->");
                }
                if (fScriptStripCDATADelims_) {
                    out.trimToContent("<![CDATA[", "]]>");
                }
                fDocumentHandler.characters(out, fAugmentations_ ? locationAugs(entity) : null);
                out.clear();
            }
        }
    }

    /**
     * Scanner for {@code <plaintext>} consuming the entire remainder of the input verbatim.
     */
    public class PlainTextScanner implements Scanner {

        public PlainTextScanner() {
            // outer captured via enclosing instance
        }

        @Override
        public int scan(final boolean complete) throws IOException {
            final CurrentEntity entity = fCurrentEntity;
            final XMLString out = fStringBuffer.clear();
            while (true) {
                if (entity.offset_ == entity.length_ && entity.load(0) == -1) {
                    break;
                }
                final char[] buf = entity.buffer_;
                final int len = entity.length_;
                final int start = entity.offset_;
                int pos = start;
                while (pos < len) {
                    final char c = buf[pos];
                    if (c == '\r' || c == '\n' || c == 0) {
                        break;
                    }
                    pos++;
                }
                if (pos > start) {
                    out.append(buf, start, pos - start);
                    entity.consumeTo(pos);
                    continue;
                }
                final char c = buf[pos];
                entity.consumeTo(pos + 1);
                if (c == 0) {
                    out.append('\uFFFD');
                }
                else if (c == '\r') {
                    final int next = entity.read();
                    if (next != '\n' && next != -1) {
                        entity.rewind();
                    }
                    entity.incLine();
                    out.append('\n');
                }
                else {
                    entity.incLine();
                    out.append('\n');
                }
            }
            if (out.length() > 0 && fDocumentHandler != null) {
                fDocumentHandler.characters(out, fAugmentations_ ? locationAugs(entity) : null);
            }
            return DONE;
        }
    }

    private static boolean matchEndTag(final CurrentEntity entity, final String target, final int targetLen)
            throws IOException {
        for (int i = 0; i < targetLen; i++) {
            final int c = entity.read();
            if (c == -1) {
                entity.rewind(i);
                return false;
            }
            final int lower = (c >= 'A' && c <= 'Z') ? c + 32 : c;
            if (lower != target.charAt(i)) {
                entity.rewind(i + 1);
                return false;
            }
        }
        final int term = entity.read();
        if (isEndTagNameTerminator(term)) {
            if (term != -1) {
                entity.rewind();
            }
            return true;
        }
        entity.rewind(targetLen + 1);
        return false;
    }

    // =========================================================================
    // Entity buffer & incremental evaluation support
    // =========================================================================

    static final class CurrentEntity {
        String encoding_;
        public final String publicId;
        public final String baseSystemId;
        public final String literalSystemId;
        final String systemId;
        public final String version = "1.0";

        char[] buffer_;
        int offset_;
        int length_;

        private Reader stream_;
        private int lineNumber_ = 1;
        private int columnNumber_ = 1;
        private int characterOffset_;
        private boolean endReached_;

        CurrentEntity(final Reader stream, final int bufferSize, final String publicId,
                final String systemId, final String baseSystemId, final String literalSystemId,
                final String encoding) {
            stream_ = stream;
            buffer_ = new char[Math.max(64, bufferSize)];
            this.publicId = publicId;
            this.systemId = systemId;
            this.baseSystemId = baseSystemId;
            this.literalSystemId = literalSystemId;
            encoding_ = encoding;
        }

        char getCurrentChar() {
            return buffer_[offset_];
        }

        char getNextChar() {
            return buffer_[offset_ + 1];
        }

        void consumeTo(final int newOffset) {
            final int delta = newOffset - offset_;
            offset_ = newOffset;
            columnNumber_ += delta;
            characterOffset_ += delta;
        }

        void closeQuietly() {
            try {
                if (stream_ != null) {
                    stream_.close();
                }
            }
            catch (final IOException ignored) {
                // ignore close errors
            }
        }

        boolean hasNext() {
            return offset_ < length_;
        }

        int load(final int offset) throws IOException {
            if (offset_ < length_) {
                return buffer_[offset_] & 0xFFFF;
            }
            if (endReached_ || stream_ == null) {
                return -1;
            }
            if (offset == 0) {
                offset_ = 0;
                length_ = 0;
            }
            else if (length_ >= buffer_.length) {
                buffer_ = Arrays.copyOf(buffer_, buffer_.length << 1);
            }
            final int count = stream_.read(buffer_, length_, buffer_.length - length_);
            if (count == -1) {
                endReached_ = true;
                return -1;
            }
            length_ += count;
            return buffer_[offset_] & 0xFFFF;
        }

        int loadWholeBuffer() throws IOException {
            if (endReached_ || stream_ == null) {
                return -1;
            }
            if (offset_ > 0 && length_ > offset_) {
                System.arraycopy(buffer_, offset_, buffer_, 0, length_ - offset_);
                length_ -= offset_;
                offset_ = 0;
            }
            else if (offset_ == length_) {
                offset_ = 0;
                length_ = 0;
            }
            final int count = stream_.read(buffer_, length_, buffer_.length - length_);
            if (count == -1) {
                endReached_ = true;
                return -1;
            }
            length_ += count;
            return count;
        }

        int read() throws IOException {
            if (offset_ == length_ && load(0) == -1) {
                return -1;
            }
            final char c = buffer_[offset_++];
            columnNumber_++;
            characterOffset_++;
            return c;
        }

        void nextContent(final XMLString out, final int len) throws IOException {
            int remaining = len;
            while (remaining > 0) {
                if (offset_ == length_ && load(0) == -1) {
                    return;
                }
                final int take = Math.min(remaining, length_ - offset_);
                out.append(buffer_, offset_, take);
                consumeTo(offset_ + take);
                remaining -= take;
            }
        }

        int readPreservingBufferContent() throws IOException {
            if (offset_ == length_ && load(length_) == -1) {
                return -1;
            }
            final char c = buffer_[offset_++];
            columnNumber_++;
            characterOffset_++;
            return c;
        }

        void setStream(final Reader stream, final String encoding) {
            stream_ = stream;
            encoding_ = encoding;
            offset_ = 0;
            length_ = 0;
            endReached_ = false;
            lineNumber_ = 1;
            columnNumber_ = 1;
            characterOffset_ = 0;
        }

        void rewind() {
            offset_--;
            columnNumber_--;
            characterOffset_--;
        }

        void rewind(final int count) {
            offset_ -= count;
            columnNumber_ -= count;
            characterOffset_ -= count;
        }

        void insert(final String text) {
            final int add = text.length();
            if (add == 0) {
                return;
            }
            final int remaining = length_ - offset_;
            final int needed = add + remaining;
            if (needed > buffer_.length) {
                final char[] grown = new char[Math.max(needed, buffer_.length << 1)];
                System.arraycopy(buffer_, offset_, grown, add, remaining);
                buffer_ = grown;
            }
            else {
                System.arraycopy(buffer_, offset_, buffer_, add, remaining);
            }
            text.getChars(0, add, buffer_, 0);
            offset_ = 0;
            length_ = needed;
        }

        void incLine() {
            lineNumber_++;
            columnNumber_ = 1;
        }

        void incLine(final int count) {
            lineNumber_ += count;
            columnNumber_ = 1;
        }

        public int getLineNumber() {
            return lineNumber_;
        }

        int getColumnNumber() {
            return columnNumber_;
        }

        int getCharacterOffset() {
            return characterOffset_;
        }

        boolean skip(final String s) throws IOException {
            final int slen = s.length();
            for (int i = 0; i < slen; i++) {
                final int c = read();
                if (c == -1) {
                    rewind(i);
                    return false;
                }
                final int cl = (c >= 'A' && c <= 'Z') ? c + 32 : c;
                final int tl = s.charAt(i);
                final int tlower = (tl >= 'A' && tl <= 'Z') ? tl + 32 : tl;
                if (cl != tlower) {
                    rewind(i + 1);
                    return false;
                }
            }
            return true;
        }

        boolean skipMarkup(final boolean balance) throws IOException {
            final int c = read();
            if (c == -1) {
                return false;
            }
            if (c == '>') {
                return true;
            }
            rewind();
            return false;
        }

        boolean skipSpaces() throws IOException {
            boolean skipped = false;
            while (true) {
                if (offset_ == length_ && load(0) == -1) {
                    return skipped;
                }
                final char c = buffer_[offset_];
                if (!isHtmlWhitespace(c)) {
                    return skipped;
                }
                offset_++;
                characterOffset_++;
                if (c == '\r') {
                    if (offset_ < length_ && buffer_[offset_] == '\n') {
                        offset_++;
                        characterOffset_++;
                    }
                    incLine();
                }
                else if (c == '\n') {
                    incLine();
                }
                else {
                    columnNumber_++;
                }
                skipped = true;
            }
        }

        int skipNewlines() throws IOException {
            return skipNewlines(Integer.MAX_VALUE);
        }

        int skipNewlines(final int maxLines) throws IOException {
            int count = 0;
            while (count < maxLines) {
                final int c = read();
                if (c == '\n') {
                    incLine();
                    count++;
                }
                else if (c == '\r') {
                    final int n = read();
                    if (n != '\n' && n != -1) {
                        rewind();
                    }
                    incLine();
                    count++;
                }
                else {
                    if (c != -1) {
                        rewind();
                    }
                    break;
                }
            }
            return count;
        }
    }

    static final class IncompleteInputException extends IOException {
        static final IncompleteInputException INSTANCE = new IncompleteInputException();

        private IncompleteInputException() {
            super();
        }

        @Override
        public synchronized Throwable fillInStackTrace() {
            return this;
        }
    }

    static final class IncrementalReader extends Reader {
        private final String data_;
        private int pos_;

        IncrementalReader(final String data) {
            data_ = data;
        }

        @Override
        public int read(final char[] cbuf, final int off, final int len) throws IOException {
            if (pos_ >= data_.length()) {
                return -1;
            }
            final int count = Math.min(len, data_.length() - pos_);
            data_.getChars(pos_, pos_ + count, cbuf, off);
            pos_ += count;
            return count;
        }

        @Override
        public void close() {
            // nothing to close
        }
    }

    enum ScanScriptState {
        DATA,
        ESCAPED,
        ESCAPED_LT,
        DOUBLE_ESCAPED,
        DOUBLE_ESCAPED_LT
    }

    /**
     * Supports incremental {@code document.write()} and {@code document.open()} evaluation while
     * preserving unfinished markup across consecutive writes.
     */
    public final class IncrementalEvaluation {
        private final String systemId_;
        final StringBuilder pending_ = new StringBuilder();
        private Scanner evalScanner_ = fContentScanner;
        boolean scriptCreated_;
        private int tokenStart_ = -1;

        IncrementalEvaluation(final HTMLScanner outer, final String systemId) {
            systemId_ = systemId;
        }

        public void evaluate(final String chunk) {
            if (chunk == null || chunk.isEmpty()) {
                return;
            }
            pending_.append(chunk);
            final String input = pending_.toString();
            final CurrentEntity savedEntity = fCurrentEntity;
            final Scanner savedScanner = fScanner;
            final short savedState = fScannerState;
            final IncrementalEvaluation savedEval = fActiveIncremental_;

            final int safeEnd = computeSafeEnd(input);
            if (safeEnd == 0) {
                return;
            }

            final String ready = input.substring(0, safeEnd);
            pending_.delete(0, safeEnd);

            try {
                fActiveIncremental_ = this;
                fCurrentEntity = new CurrentEntity(new IncrementalReader(ready),
                        Math.max(DEFAULT_BUFFER_SIZE, ready.length() + 16),
                        null, systemId_, null, systemId_, fDefaultIANAEncoding);
                if (!scriptCreated_) {
                    fScanner = evalScanner_;
                }
                fScannerState = STATE_CONTENT;
                while (true) {
                    final int res = fScanner.scan(true);
                    if (res == Scanner.DONE) {
                        break;
                    }
                }
            }
            catch (final IOException ignored) {
                // in-memory reader does not throw
            }
            finally {
                if (!scriptCreated_) {
                    evalScanner_ = fScanner;
                    fScanner = savedScanner;
                }
                fActiveIncremental_ = savedEval;
                fCurrentEntity = savedEntity;
                fScannerState = savedState;
            }
        }

        private int computeSafeEnd(final String input) {
            final Scanner active = scriptCreated_ ? fScanner : evalScanner_;
            // Script content is only flushed once a closing </script...> tag appears.
            if (active == fScriptScanner) {
                final String lower = input.toLowerCase(Locale.ROOT);
                final int endIdx = lower.lastIndexOf("</script");
                if (endIdx < 0 || input.indexOf('>', endIdx) < 0) {
                    return 0;
                }
                return input.length();
            }
            // Special raw-text (e.g. textarea/style/title): stream directly, buffering only trailing partial end tag.
            if (active == fSpecialScanner) {
                final int lastLt = input.lastIndexOf('<');
                if (lastLt >= 0 && input.indexOf('>', lastLt) < 0) {
                    final String tail = input.substring(lastLt).toLowerCase(Locale.ROOT);
                    final String endTag = "</" + fSpecialScanner.lowerName_;
                    if (endTag.startsWith(tail) || tail.startsWith(endTag)) {
                        return lastLt;
                    }
                }
                return input.length();
            }
            // Content mode: buffer only an unfinished comment or unfinished tag starting with '<'.
            final int commentStart = input.indexOf("<!--");
            if (commentStart >= 0 && input.indexOf("-->", commentStart + 4) < 0) {
                return commentStart;
            }
            final int lastLt = input.lastIndexOf('<');
            if (lastLt >= 0 && input.indexOf('>', lastLt) < 0) {
                // A bare '<' followed by whitespace or digit (e.g. "1 < 2") is text, not an incomplete tag.
                if (lastLt + 1 < input.length()) {
                    final char after = input.charAt(lastLt + 1);
                    if (isHtmlWhitespace(after) || (after >= '0' && after <= '9')) {
                        return input.length();
                    }
                }
                return lastLt;
            }
            return input.length();
        }

        public String getUnprocessed() {
            return pending_.toString();
        }

        public boolean isInsideRawText() {
            final Scanner active = scriptCreated_ ? fScanner : evalScanner_;
            return active == fScriptScanner || active == fSpecialScanner || active == fPlainTextScanner;
        }

        public void finish() {
            final String leftover = pending_.toString();
            pending_.setLength(0);
            if (!scriptCreated_) {
                if (!leftover.isEmpty() && fCurrentEntity != null) {
                    fCurrentEntity.insert(leftover);
                }
                if (evalScanner_ != fContentScanner) {
                    fScanner = evalScanner_;
                }
            }
        }

        void tokenStart(final int startOffset) {
            tokenStart_ = startOffset;
        }

        void tokenEnd() {
            tokenStart_ = -1;
        }
    }
}
