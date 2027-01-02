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
import java.nio.ByteBuffer;
import java.nio.CharBuffer;
import java.nio.charset.Charset;
import java.nio.charset.CharsetDecoder;
import java.nio.charset.CoderResult;
import java.nio.charset.CodingErrorAction;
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

    private static final int DEFAULT_BUFFER_SIZE = 616;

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

    /** Static zero-allocation intern table for common HTML/SVG/ARIA tag & attribute names. */
    private static final int NAME_TABLE_SIZE = 1024;
    private static final int NAME_TABLE_MASK = NAME_TABLE_SIZE - 1;
    private static final String[] INTERN_LOWER = new String[NAME_TABLE_SIZE];
    private static final String[] INTERN_UPPER = new String[NAME_TABLE_SIZE];

    /** Preallocated single-character ASCII strings for zero-allocation 1-char attribute values. */
    private static final String[] ASCII_CHAR_STRINGS = new String[128];

    private static final int MAX_CACHED_NAME_LEN = 48;
    private static final int DYN_NAME_CACHE_SIZE = 512;
    private static final int DYN_NAME_CACHE_MASK = DYN_NAME_CACHE_SIZE - 1;

    private static final int MAX_CACHED_ATTR_VALUE_LEN = 32;
    private static final int ATTR_VALUE_CACHE_SIZE = 512;
    private static final int ATTR_VALUE_CACHE_MASK = ATTR_VALUE_CACHE_SIZE - 1;

    static {
        ASCII_CLASS['\t'] = WS_BIT | END_TAG_TERM_BIT;
        ASCII_CLASS['\n'] = WS_BIT | END_TAG_TERM_BIT;
        ASCII_CLASS['\f'] = WS_BIT | END_TAG_TERM_BIT;
        ASCII_CLASS['\r'] = WS_BIT | END_TAG_TERM_BIT;
        ASCII_CLASS[' '] = WS_BIT | END_TAG_TERM_BIT;
        ASCII_CLASS['/'] = END_TAG_TERM_BIT;
        ASCII_CLASS['>'] = END_TAG_TERM_BIT;

        for (int i = 0; i < 128; i++) {
            ASCII_CHAR_STRINGS[i] = String.valueOf((char) i);
        }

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
            "progress", "q", "rb", "rbc", "rp", "rt", "rtc", "ruby", "s", "samp", "script", "search",
            "section", "select", "slot", "small", "source", "span", "strike", "strong", "style", "sub",
            "summary", "sup", "svg", "table", "tbody", "td", "template", "textarea", "tfoot", "th",
            "thead", "time", "title", "tr", "track", "tt", "u", "ul", "var", "video", "wbr", "xmp",
            // common HTML/ARIA/SVG/microdata attributes
            "id", "class", "href", "src", "alt", "type", "name", "value", "rel", "target", "action",
            "method", "content", "charset", "http-equiv", "lang", "dir", "role", "tabindex", "placeholder",
            "disabled", "checked", "selected", "readonly", "multiple", "required", "autofocus", "autocomplete",
            "width", "height", "colspan", "rowspan", "align", "valign", "border", "cellpadding", "cellspacing",
            "scope", "headers", "for", "size", "maxlength", "min", "max", "step", "rows", "cols", "wrap",
            "media", "crossorigin", "integrity", "async", "defer", "nonce", "loading", "decoding", "sizes",
            "srcset", "poster", "controls", "loop", "muted", "preload", "sandbox", "allow", "frameborder",
            "scrolling", "onclick", "onchange", "onload", "onsubmit", "oninput", "onfocus", "onblur",
            "hidden", "draggable", "contenteditable", "spellcheck", "translate", "inputmode", "enterkeyhint",
            "referrerpolicy", "fetchpriority", "datetime", "itemscope", "itemtype", "itemprop", "part",
            "popover", "popovertarget", "inert", "is", "as", "color", "face", "bgcolor", "nowrap",
            "data-id", "data-idx", "data-k", "data-action", "data-sku", "data-rows", "data-value", "data-type",
            "data-index", "data-count", "data-testid", "data-state", "data-target", "data-toggle",
            "data-dfn-type", "data-lt", "data-noindex", "data-level", "data-x", "data-available", "data-stream",
            "aria-label", "aria-hidden", "aria-expanded", "aria-controls", "aria-selected", "aria-describedby",
            "aria-labelledby", "aria-live", "aria-atomic", "aria-current", "aria-disabled", "aria-haspopup",
            "viewbox", "xmlns", "xmlns:xlink", "xlink:href", "focusable", "fill", "stroke", "stroke-width",
            "d", "cx", "cy", "r", "rx", "ry", "x", "y", "x1", "y1", "x2", "y2", "points", "transform",
            "path", "g", "circle", "rect", "line", "polyline", "polygon", "defs", "use", "symbol", "clippath"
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
    final XMLString fStringBufferPlainAttribValue = new XMLString(0);
    final XMLString fScanUntilEndTag = new XMLString(256);
    final XMLString fScanComment = new XMLString(32);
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
    private boolean fPreserveBeginLocation_;
    private boolean fStripLeadingEntityNewline_;
    private boolean fLastWasUnclosedCommentOrCdata_;
    private boolean fCanChangeEncoding_;
    private boolean fSeenDoctype_;
    private boolean fMissingEncoding_;
    private boolean fReportedMissingEncoding_;
    private boolean fIsEndDocumentSent_;
    private int fSvgDepth_;
    private int[] fSavedSvgDepths_;
    private int fSavedSvgTop_;
    private String fLastNumericRawRef_;
    private IncrementalEvaluation fActiveIncremental_;
    private String fLastScannedLowerName_;
    private String[] fDynNames_;
    private int fDynNameMisses_;
    private char[] fCaseFoldBuf_;
    private String[] fAttrValueCache_;
    private int fAttrValueCalls_;
    private byte[] fDecodeBuffer_;
    private char[] fReusableEntityChars_;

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
        fLastWasUnclosedCommentOrCdata_ = false;
        fScanner = fContentScanner;
    }

    public void evaluateInputSource(final XMLInputSource inputSource) {
        final Scanner savedScanner = fScanner;
        final short savedState = fScannerState;
        final CurrentEntity savedEntity = fCurrentEntity;
        final boolean savedUnclosed = fLastWasUnclosedCommentOrCdata_;
        CurrentEntity pushedEntity = null;
        try {
            pushedEntity = createEntity(inputSource, false);
            fCurrentEntity = pushedEntity;
            fScanner = fContentScanner;
            fScannerState = STATE_CONTENT;
            fLastWasUnclosedCommentOrCdata_ = false;
            while (fScanner.scan(true) != Scanner.DONE) {
                // drain pushed entity completely
            }
        }
        catch (final IOException ignored) {
            // match historical silent termination for evaluateInputSource
        }
        finally {
            if (pushedEntity != null) {
                pushedEntity.closeQuietly();
            }
            fCurrentEntity = savedEntity;
            fLastWasUnclosedCommentOrCdata_ = savedUnclosed;
            if (fScanner != fPlainTextScanner) {
                fScanner = savedScanner;
            }
            fScannerState = savedState;
        }
    }

    void setFragmentPlainText() {
        fPlainTextScanner.setDecodeEntities(false);
        setScanner(fPlainTextScanner);
    }

    void setSvgDepth(final int depth) {
        fSvgDepth_ = depth;
        fSavedSvgTop_ = 0;
    }

    void setFragmentRcData() {
        fPlainTextScanner.setDecodeEntities(true);
        setScanner(fPlainTextScanner);
    }

    public IncrementalEvaluation startIncrementalEvaluation(final String systemId) {
        return new IncrementalEvaluation(systemId);
    }

    public IncrementalEvaluation startScriptCreatedDocument(final String systemId) {
        cleanup(true);
        final IncrementalEvaluation eval = new IncrementalEvaluation(systemId);
        eval.scriptCreated_ = true;
        fScanner = fContentScanner;
        fScannerState = STATE_CONTENT;
        fIsEndDocumentSent_ = false;
        fSvgDepth_ = 0;
        fSavedSvgTop_ = 0;
        fLastWasUnclosedCommentOrCdata_ = false;
        fPreserveBeginLocation_ = false;
        fStripLeadingEntityNewline_ = false;
        fSeenDoctype_ = false;
        fMissingEncoding_ = false;
        fReportedMissingEncoding_ = false;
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

    public void cleanup(final boolean closeall) {
        if (closeall) {
            while (!fCurrentEntityStack.isEmpty()) {
                final CurrentEntity e = fCurrentEntityStack.pop();
                if (e != null) {
                    e.closeQuietly();
                }
            }
            fCurrentEntityStack.clear();
        }
        if (fCurrentEntity != null) {
            fCurrentEntity.closeQuietly();
            fCurrentEntity = null;
        }
        if (closeall || fCurrentEntityStack.isEmpty()) {
            closeStreamQuietly(fByteStream);
            fByteStream = null;
        }
        fActiveIncremental_ = null;
        clearReusableBuffers();
    }

    private void clearReusableBuffers() {
        fStringBuffer.clear();
        fStringBufferEntityRef.clear();
        fStringBufferPlainAttribValue.clear();
        fScanUntilEndTag.clear();
        fScanComment.clear();
        fNameBuffer_.clear();
        fScriptScanner.fScanScriptContent.clear();
        fAttributes_.removeAllAttributes();
        fSeenAttrs_.clear();
        fLastNumericRawRef_ = null;
    }

    private static void closeStreamQuietly(final InputStream stream) {
        if (stream != null) {
            try {
                stream.close();
            }
            catch (final IOException ignored) {
                // ignore close errors
            }
        }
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
        cleanup(true);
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
        fMissingEncoding_ = false;
        fReportedMissingEncoding_ = false;
        fIsEndDocumentSent_ = false;
        fSvgDepth_ = 0;
        fSavedSvgTop_ = 0;
        fLastWasUnclosedCommentOrCdata_ = false;
        fPreserveBeginLocation_ = false;
        fStripLeadingEntityNewline_ = false;
        fHasBomEncoding_ = false;
        fCanChangeEncoding_ = false;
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
        cleanup(true);
        fHasBomEncoding_ = false;
        fCanChangeEncoding_ = false;
        fIsEndDocumentSent_ = false;
        fSvgDepth_ = 0;
        fSavedSvgTop_ = 0;
        fLastWasUnclosedCommentOrCdata_ = false;
        fPreserveBeginLocation_ = false;
        fStripLeadingEntityNewline_ = false;
        fSeenDoctype_ = false;
        fMissingEncoding_ = false;
        fReportedMissingEncoding_ = false;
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
                    if (fCurrentEntity != null) {
                        recordBeginLocation(fCurrentEntity);
                    }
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
                        fLastWasUnclosedCommentOrCdata_ = false;
                        if (fScanner != fSpecialScanner && fScanner != fScriptScanner
                                && fScanner != fPlainTextScanner) {
                            fScanner = fContentScanner;
                        }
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
                if (fCurrentEntity != null && !fLastWasUnclosedCommentOrCdata_) {
                    recordBeginLocation(fCurrentEntity);
                }
                fDocumentHandler.endDocument(fAugmentations_
                        ? (fCurrentEntity != null ? locationAugs(fCurrentEntity) : synthesizedAugs()) : null);
            }
        }
    }

    @Override
    public void setDocumentHandler(final XMLDocumentHandler handler) {
        fDocumentHandler = handler;
        if (handler != null) {
            handler.setDocumentSource(this);
        }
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
        final int len = text.length();
        for (int i = 0; i < len; i++) {
            if (!isHtmlWhitespace(text.unsafeCharAt(i))) {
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

    private Augmentations locationAugs(final int bl, final int bc, final int bo,
            final int el, final int ec, final int eo) {
        fLocationItem_.setValues(bl, bc, bo, el, ec, eo);
        return fLocationItem_;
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
        return lower.startsWith("utf-8") || "utf8".equals(lower)
                || lower.startsWith("iso-8859") || lower.startsWith("iso8859")
                || lower.startsWith("us-ascii") || "ascii".equals(lower)
                || lower.startsWith("windows-125") || lower.startsWith("cp125")
                || lower.startsWith("windows-874") || lower.startsWith("x-windows-874")
                || "ms874".equals(lower) || lower.startsWith("tis-620") || "tis620".equals(lower)
                || lower.startsWith("windows-949") || lower.startsWith("x-windows-949")
                || "ms949".equals(lower) || "ms932".equals(lower)
                || lower.startsWith("koi8") || lower.startsWith("mac") || lower.startsWith("x-mac")
                || "ibm866".equals(lower) || "cp866".equals(lower)
                || lower.startsWith("iso-2022-jp") || "iso2022jp".equals(lower)
                || lower.startsWith("shift_jis") || "sjis".equals(lower) || "x-sjis".equals(lower)
                || lower.startsWith("windows-31j") || lower.startsWith("euc-") || lower.startsWith("x-euc-")
                || lower.startsWith("gb") || lower.startsWith("x-gb")
                || lower.startsWith("big5") || lower.startsWith("x-x-big5")
                || "x-user-defined".equals(lower);
    }

    // ---- scanning helpers ----

    protected int scanDoctype() throws IOException {
        final CurrentEntity entity = fCurrentEntity;
        entity.skipSpaces();
        String root = scanName(true, NAMES_NO_CHANGE);
        if (root != null && root.startsWith("[")) {
            root = null;
        }
        if (root == null && fReportErrors_ && fErrorReporter != null) {
            fErrorReporter.reportError("HTML1014", null);
        }
        entity.skipSpaces();
        String pubid = null;
        String sysid = null;
        boolean abruptClose = false;
        if (entity.skip("PUBLIC")) {
            entity.skipSpaces();
            final int pubLit = scanLiteral();
            pubid = fStringBuffer.toString();
            if (pubLit == -2) {
                abruptClose = true;
            }
            else {
                entity.skipSpaces();
                final int ch = entity.load(0);
                if (ch == '"' || ch == '\'') {
                    final int sysLit = scanLiteral();
                    sysid = fStringBuffer.toString();
                    if (sysLit == -2) {
                        abruptClose = true;
                    }
                }
            }
        }
        else if (entity.skip("SYSTEM")) {
            entity.skipSpaces();
            final int sysLit = scanLiteral();
            sysid = fStringBuffer.toString();
            if (sysLit == -2) {
                abruptClose = true;
            }
        }
        // Consume until '>' unless scanLiteral already stopped on '>' or unclosed '<'.
        if (!abruptClose) {
            while (true) {
                final int c = entity.read();
                if (c == -1 || c == '>') {
                    break;
                }
                if (c == '\r') {
                    final int next = entity.read();
                    if (next != '\n' && next != -1) {
                        entity.rewind();
                    }
                    entity.incLine();
                }
                else if (c == '\n') {
                    entity.incLine();
                }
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
            if (c == '>') {
                return -2;
            }
            if (c == '<') {
                entity.rewind();
                return -2;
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
                fStringBuffer.append(' ');
            }
            else if (c == '\n') {
                entity.incLine();
                fStringBuffer.append(' ');
            }
            else {
                fStringBuffer.append((char) c);
            }
        }
        return quote;
    }

    protected String scanTagName() throws IOException {
        fLastScannedLowerName_ = null;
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
            else if ((c == '=' && pos > start) || c == '>' || c == '/'
                    || (c < 128 && (ASCII_CLASS[c] & WS_BIT) != 0)) {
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
            else if (c >= 128) {
                hasNull = true;
                break;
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
            return internOrCreateName(buf, start, count, hash, hasUpper, hasLower, namesMode, isTagName);
        }

        // Slow path: crosses buffer boundary or contains NUL.
        final XMLString nameBuf = fNameBuffer_.clear();
        entity.setMark(start);
        try {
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
        }
        finally {
            entity.clearMark();
        }
        if (nameBuf.length() == 0) {
            return null;
        }
        final String result = switch (namesMode) {
            case NAMES_UPPERCASE -> nameBuf.toUpperCase(Locale.ROOT).toString();
            case NAMES_LOWERCASE -> nameBuf.toLowerCase(Locale.ROOT).toString();
            default -> nameBuf.toString();
        };
        if (isTagName) {
            fLastScannedLowerName_ = namesMode == NAMES_LOWERCASE ? result : toLowerAscii(result);
        }
        return result;
    }

    protected void scanEntityRef(final XMLString str, final XMLString content, final boolean isAttribute)
            throws IOException {
        final CurrentEntity entity = fCurrentEntity;
        if (str == fStringBufferEntityRef && !fPlainAttributeValues_ && !fReportErrors_
                && entity.length_ - entity.offset_ >= 34
                && scanEntityRefFast(entity, content, isAttribute)) {
            return;
        }
        entity.setMark();
        try {
            scanEntityRefMarked(entity, str, content, isAttribute);
        }
        finally {
            entity.clearMark();
        }
    }

    /**
     * Zero-allocation fast path for decoding entities wholly contained inside {@code entity.buffer_}
     * when raw attribute references and error reporting are disabled.
     *
     * @return {@code true} if handled, {@code false} to fall back to {@link #scanEntityRefMarked}
     */
    private static boolean scanEntityRefFast(final CurrentEntity entity,
            final XMLString content, final boolean isAttribute) {
        final char[] buf = entity.buffer_;
        final int start = entity.offset_;
        final int len = entity.length_;
        int pos = start;
        final char first = buf[pos];
        if (first == '#') {
            pos++;
            final boolean hex = buf[pos] == 'x' || buf[pos] == 'X';
            if (hex) {
                pos++;
            }
            int cp = 0;
            boolean hasDigits = false;
            if (hex) {
                while (pos < len) {
                    final int digit = HTMLUnicodeEntitiesParser.hexDigitValue(buf[pos]);
                    if (digit < 0) {
                        break;
                    }
                    hasDigits = true;
                    if (cp <= 0x10FFFF) {
                        cp = (cp << 4) | digit;
                    }
                    pos++;
                }
            }
            else {
                while (pos < len) {
                    final char d = buf[pos];
                    if (d < '0' || d > '9') {
                        break;
                    }
                    hasDigits = true;
                    if (cp <= 0x10FFFF) {
                        cp = cp * 10 + (d - '0');
                    }
                    pos++;
                }
            }
            if (pos >= len) {
                return false;
            }
            if (!hasDigits) {
                content.append('&');
                return true;
            }
            if (buf[pos] == ';') {
                pos++;
            }
            HTMLUnicodeEntitiesParser.appendCodePoint(cp, content);
            entity.consumeTo(pos);
            return true;
        }

        final HTMLNamedEntitiesParser named = HTMLNamedEntitiesParser.get();
        HTMLNamedEntitiesParser.State state = named.lookup(first, null);
        if (state == null) {
            content.append('&');
            return true;
        }
        pos++;
        HTMLNamedEntitiesParser.State lastMatch = state.isMatch_ ? state : null;
        int lastMatchPos = state.isMatch_ ? pos : start;
        while (!state.endNode_) {
            if (pos >= len) {
                return false;
            }
            final HTMLNamedEntitiesParser.State nextState = state.lookup(buf[pos]);
            if (nextState == null) {
                break;
            }
            state = nextState;
            pos++;
            if (state.isMatch_) {
                lastMatch = state;
                lastMatchPos = pos;
            }
        }
        if (lastMatch == null) {
            content.append('&');
            return true;
        }
        if (!lastMatch.endsWithSemicolon_ && isAttribute) {
            if (lastMatchPos >= len) {
                return false;
            }
            final char peek = buf[lastMatchPos];
            if (peek == '=' || isAsciiAlnum(peek)) {
                content.append('&').append(buf, start, lastMatchPos - start);
                entity.consumeTo(lastMatchPos);
                return true;
            }
        }
        content.append(lastMatch.resolvedValue_);
        entity.consumeTo(lastMatchPos);
        return true;
    }

    private void scanEntityRefMarked(final CurrentEntity entity, final XMLString str,
            final XMLString content, final boolean isAttribute) throws IOException {
        final boolean trackRaw = fPlainAttributeValues_ && isAttribute;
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
            boolean markCleared = false;
            int c;
            while ((c = entity.read()) != -1) {
                final boolean accepted = num.parseNumeric(c);
                if (!markCleared && accepted && c != 'x' && c != 'X') {
                    // Once at least one digit is consumed, at most 1 trailing char can ever be rewound
                    // (within CurrentEntity.REWIND_MARGIN = 64), so unpin the entity buffer mark.
                    entity.clearMark();
                    markCleared = true;
                }
                if (trackRaw || fReportErrors_ || str.length() < 64) {
                    str.append((char) c);
                }
                if (!accepted) {
                    break;
                }
            }
            if (c == -1) {
                num.finalizeNumericAtEOF();
            }
            final int rewind = num.getRewindCount();
            final boolean matched = num.getMatch() != null;
            fLastNumericRawRef_ = trackRaw && matched ? str.toString() : null;
            if (rewind > 0) {
                entity.rewind(rewind);
                if (trackRaw || fReportErrors_ || !matched) {
                    str.shortenBy(rewind);
                }
            }
            if (!num.appendMatchTo(content)) {
                if (fReportErrors_ && fErrorReporter != null) {
                    fErrorReporter.reportError("HTML1005", new Object[] {str.toString()});
                }
                if (str.length() > 1) {
                    entity.rewind(str.length() - 1);
                }
                str.clearAndAppend('&');
                content.append('&');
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
                if (trackRaw && lastMatch != null && !lastMatch.endsWithSemicolon_
                        && lastMatchLen == consumed) {
                    fLastNumericRawRef_ = str.toString() + (char) c;
                }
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
            final String rawNamed = trackRaw && extra > 0 ? str.toString() : null;
            if (extra > 0) {
                entity.rewind(extra);
                str.shortenBy(extra);
            }
            if (!lastMatch.endsWithSemicolon_ && isAttribute) {
                final int peek = entity.load(0);
                if (peek != -1 && (peek == '=' || isAsciiAlnum(peek))) {
                    fLastNumericRawRef_ = null;
                    content.append(str);
                    return;
                }
                if (rawNamed != null) {
                    fLastNumericRawRef_ = rawNamed;
                }
            }
            content.append(lastMatch.resolvedValue_);
        }
        else {
            if (fReportErrors_ && fErrorReporter != null) {
                fErrorReporter.reportError("HTML1006", new Object[] {str.toString()});
            }
            if (consumed > 0) {
                entity.rewind(consumed);
            }
            str.clearAndAppend('&');
            content.append('&');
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
            final boolean openedInternally;
            if (stream == null && sysid != null) {
                try {
                    stream = SystemIdResolver.toURL(sysid).openStream();
                    openedInternally = true;
                }
                catch (final IOException ex) {
                    throw new XNIException(ex);
                }
            }
            else {
                openedInternally = false;
            }
            if (stream == null) {
                throw new XNIException("No input stream or reader available");
            }
            try {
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
                            fMissingEncoding_ = true;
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
                final String targetJavaEnc = topLevel ? fJavaEncoding : resolveJavaEncoding(encoding);
                reader = createReader(stream, targetJavaEnc, topLevel);
                if (topLevel && StandardEncodingTranslator.REPLACEMENT.equals(targetJavaEnc)) {
                    fByteStream = null;
                }
            }
            catch (final RuntimeException ex) {
                if (topLevel) {
                    fByteStream = null;
                }
                if (openedInternally) {
                    closeStreamQuietly(stream);
                }
                throw ex;
            }
        }
        else if (topLevel) {
            fIANAEncoding = encoding != null ? encoding : fDefaultIANAEncoding;
            fJavaEncoding = resolveJavaEncoding(fIANAEncoding);
            fCanChangeEncoding_ = false;
        }
        final char[] reusableChars = topLevel ? acquireTopLevelEntityChars(fReaderBufferSize_) : null;
        return new CurrentEntity(reader, fReaderBufferSize_, reusableChars,
                pubid, sysid, baseSysid, litSysid, fIANAEncoding);
    }

    private char[] acquireTopLevelEntityChars(final int bufferSize) {
        final int needed = Math.max(64, bufferSize) + CurrentEntity.REWIND_MARGIN;
        char[] buf = fReusableEntityChars_;
        if (buf == null || buf.length != needed) {
            buf = new char[needed];
            if (needed <= 16_384) {
                fReusableEntityChars_ = buf;
            }
        }
        return buf;
    }

    private byte[] acquireDecodeBuffer(final boolean topLevel) {
        if (!topLevel) {
            return new byte[1024];
        }
        byte[] buf = fDecodeBuffer_;
        if (buf == null) {
            buf = new byte[FastCharsetReaders.DEFAULT_BYTE_BUFFER_SIZE];
            fDecodeBuffer_ = buf;
        }
        return buf;
    }

    private String resolveJavaEncoding(final String label) {
        if (label == null) {
            return "Cp1252";
        }
        final String mapped = fEncodingTranslator.encodingNameFromLabel(label);
        if (StandardEncodingTranslator.REPLACEMENT.equals(mapped)) {
            return StandardEncodingTranslator.REPLACEMENT;
        }
        if (mapped != null && isCharsetSupportedSafe(mapped)) {
            return mapped;
        }
        if (isCharsetSupportedSafe(label)) {
            return label;
        }
        return "Cp1252";
    }

    private static boolean isCharsetSupportedSafe(final String charsetName) {
        if (charsetName == null || charsetName.isEmpty()) {
            return false;
        }
        try {
            return Charset.isSupported(charsetName);
        }
        catch (final IllegalArgumentException ignored) {
            return false;
        }
    }

    private Reader createReader(final InputStream stream, final String javaEncoding, final boolean topLevel) {
        if (StandardEncodingTranslator.REPLACEMENT.equals(javaEncoding)) {
            try {
                return new StringReader(stream.read() == -1 ? "" : "\uFFFD");
            }
            catch (final IOException ignored) {
                return new StringReader("");
            }
            finally {
                closeStreamQuietly(stream);
            }
        }
        final Reader fast = FastCharsetReaders.tryCreate(stream, javaEncoding, acquireDecodeBuffer(topLevel));
        if (fast != null) {
            return fast;
        }
        try {
            return new InputStreamReader(stream, javaEncoding);
        }
        catch (final UnsupportedEncodingException ignored) {
            return new InputStreamReader(stream, Charset.forName("Cp1252"));
        }
    }

    private boolean trySwitchEncoding(final String declared) throws IOException {
        if (!fCanChangeEncoding_ || fHasBomEncoding_ || fByteStream == null || declared == null) {
            return false;
        }
        final String trimmed = declared.trim();
        if (trimmed.isEmpty()) {
            return false;
        }
        final String javaEnc = fEncodingTranslator.encodingNameFromLabel(trimmed);
        if (javaEnc == null || (!StandardEncodingTranslator.REPLACEMENT.equalsIgnoreCase(javaEnc)
                && !isCharsetSupportedSafe(javaEnc))) {
            if (fReportErrors_ && fErrorReporter != null) {
                fErrorReporter.reportWarning("HTML1010", new Object[] {trimmed});
            }
            return false;
        }
        if (javaEnc.equalsIgnoreCase(fJavaEncoding)) {
            return false;
        }
        if (!fByteStream.canPlayback()) {
            if (fReportErrors_ && fErrorReporter != null) {
                fErrorReporter.reportWarning("HTML1018",
                        new Object[] {trimmed, Integer.toString(fMaxPlaybackBytes_)});
            }
            return false;
        }
        final boolean isReplacement = StandardEncodingTranslator.REPLACEMENT.equalsIgnoreCase(javaEnc);
        if (!isReplacement && !isEncodingCompatible(fJavaEncoding, javaEnc)) {
            if (fReportErrors_ && fErrorReporter != null) {
                fErrorReporter.reportWarning("HTML1015", new Object[] {trimmed, fIANAEncoding});
            }
            return false;
        }
        final String previousJavaEnc = fJavaEncoding;
        fIANAEncoding = javaEnc.toLowerCase(Locale.ROOT);
        fJavaEncoding = javaEnc;
        fCanChangeEncoding_ = false;

        final int consumedChars = fCurrentEntity.getCharacterOffset();
        final boolean hasUnreadData = fCurrentEntity.offset_ < fCurrentEntity.length_;
        fByteStream.playback();
        skipDecodedChars(fByteStream, previousJavaEnc, consumedChars);
        if (isReplacement) {
            final boolean hasMore = hasUnreadData || fByteStream.read() != -1;
            fByteStream.clear();
            closeStreamQuietly(fByteStream);
            fByteStream = null;
            fCurrentEntity.switchStreamInPlace(new StringReader(hasMore ? "\uFFFD" : ""), fIANAEncoding);
            return false;
        }
        // Keep unread bytes from fByteStream in pushback_ via clear() while swapping to the new decoder.
        fByteStream.clear();
        fCurrentEntity.switchStreamInPlace(createReader(fByteStream, javaEnc, true), fIANAEncoding);
        return false;
    }

    private static void skipDecodedChars(final InputStream stream, final String javaEncoding,
            final int targetChars) throws IOException {
        if (targetChars <= 0) {
            return;
        }
        if (isSingleByteEncoding(javaEncoding)) {
            skipExactBytes(stream, targetChars);
            return;
        }
        final Charset charset;
        try {
            charset = Charset.forName(javaEncoding);
        }
        catch (final IllegalArgumentException ex) {
            skipExactBytes(stream, targetChars);
            return;
        }
        final CharsetDecoder decoder = charset.newDecoder()
                .onMalformedInput(CodingErrorAction.REPLACE)
                .onUnmappableCharacter(CodingErrorAction.REPLACE);
        final byte[] oneByte = new byte[1];
        final ByteBuffer inBuf = ByteBuffer.wrap(oneByte);
        final CharBuffer outBuf = CharBuffer.allocate(2);
        int decoded = 0;
        while (decoded < targetChars) {
            final int b = stream.read();
            if (b == -1) {
                return;
            }
            oneByte[0] = (byte) b;
            inBuf.clear();
            outBuf.clear();
            final CoderResult cr = decoder.decode(inBuf, outBuf, false);
            if (cr.isError()) {
                decoded += decoder.replacement().length();
            }
            else {
                decoded += outBuf.position();
            }
        }
    }

    private static boolean isSingleByteEncoding(final String javaEncoding) {
        if (javaEncoding == null) {
            return true;
        }
        final String lower = javaEncoding.toLowerCase(Locale.ROOT);
        return "cp1252".equals(lower) || lower.startsWith("windows-125") || lower.startsWith("cp125")
                || lower.startsWith("iso-8859") || lower.startsWith("iso8859")
                || "us-ascii".equals(lower) || "ascii".equals(lower)
                || lower.startsWith("koi8") || lower.startsWith("windows-874") || "ms874".equals(lower)
                || "ibm866".equals(lower) || "cp866".equals(lower)
                || lower.startsWith("x-mac") || lower.startsWith("mac");
    }

    private static void skipExactBytes(final InputStream stream, final int count) throws IOException {
        int remaining = count;
        while (remaining > 0) {
            final long skipped = stream.skip(remaining);
            if (skipped > 0) {
                remaining -= (int) skipped;
            }
            else if (stream.read() == -1) {
                return;
            }
            else {
                remaining--;
            }
        }
    }

    private boolean checkMetaEncoding(final XMLAttributes attrs) throws IOException {
        if (!fCanChangeEncoding_ || fHasBomEncoding_ || fByteStream == null) {
            return false;
        }
        final String charset = getValue(attrs, "charset");
        if (charset != null) {
            return trySwitchEncoding(charset);
        }
        final String httpEquiv = getValue(attrs, "http-equiv");
        if (httpEquiv != null && "content-type".equalsIgnoreCase(httpEquiv)) {
            final String content = getValue(attrs, "content");
            if (content != null) {
                final String extracted = extractCharset(content);
                if (extracted != null) {
                    return trySwitchEncoding(extracted);
                }
            }
        }
        return false;
    }

    private static String extractCharset(final String contentType) {
        final String lower = contentType.toLowerCase(Locale.ROOT);
        final int len = lower.length();
        int i = 0;
        while (i < len) {
            final char ch = lower.charAt(i);
            if (ch == '"' || ch == '\'') {
                final int close = lower.indexOf(ch, i + 1);
                if (close < 0) {
                    return null;
                }
                i = close + 1;
                continue;
            }
            if (ch == 'c' && i + 7 <= len && lower.startsWith("charset", i)
                    && (i == 0 || lower.charAt(i - 1) == ';' || isHtmlWhitespace(lower.charAt(i - 1)))) {
                int idx = i + 7;
                while (idx < len && isHtmlWhitespace(lower.charAt(idx))) {
                    idx++;
                }
                if (idx >= len || lower.charAt(idx) != '=') {
                    i = idx;
                    continue;
                }
                idx++;
                while (idx < len && isHtmlWhitespace(lower.charAt(idx))) {
                    idx++;
                }
                if (idx >= len) {
                    return null;
                }
                final char quote = lower.charAt(idx);
                if (quote == '"' || quote == '\'') {
                    idx++;
                    final int end = contentType.indexOf(quote, idx);
                    if (end < 0) {
                        return null;
                    }
                    return end > idx ? contentType.substring(idx, end) : "";
                }
                int end = idx;
                while (end < len) {
                    final char c = contentType.charAt(end);
                    if (c == ';' || isHtmlWhitespace(c) || c == '"' || c == '\'') {
                        break;
                    }
                    end++;
                }
                return end > idx ? contentType.substring(idx, end) : null;
            }
            i++;
        }
        return null;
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

    private String internOrCreateName(final char[] buf, final int off, final int len,
            final int hash, final boolean hasUpper, final boolean hasLower,
            final short namesMode, final boolean isTagName) {
        // 1. Probe shared static zero-allocation table first.
        int pos = mix(hash) & NAME_TABLE_MASK;
        while (true) {
            final String lower = INTERN_LOWER[pos];
            if (lower == null) {
                break;
            }
            if (lower.length() == len && matchesAsciiFold(lower, buf, off, len)) {
                if (isTagName) {
                    fLastScannedLowerName_ = lower;
                }
                if (namesMode == NAMES_LOWERCASE || (namesMode == NAMES_NO_CHANGE && !hasUpper)) {
                    return lower;
                }
                if (namesMode == NAMES_UPPERCASE || (namesMode == NAMES_NO_CHANGE && !hasLower)) {
                    return INTERN_UPPER[pos];
                }
                return internDynamicName(buf, off, len, hash, false, false);
            }
            pos = (pos + 1) & NAME_TABLE_MASK;
        }

        // 2. Dynamic or custom tag/attribute name: fold case directly from char[] and probe warm-gated cache.
        final boolean forceLower = namesMode == NAMES_LOWERCASE && hasUpper;
        final boolean forceUpper = namesMode == NAMES_UPPERCASE && hasLower;
        final String resolved = internDynamicName(buf, off, len, hash, forceLower, forceUpper);
        if (isTagName) {
            if (namesMode == NAMES_LOWERCASE || !hasUpper) {
                fLastScannedLowerName_ = resolved;
            }
            else {
                fLastScannedLowerName_ = internDynamicName(buf, off, len, hash, true, false);
            }
        }
        return resolved;
    }

    /**
     * Resolves a dynamic/custom tag or attribute name from {@code buf[off..off+len)} using a
     * warm-gated 512-slot 2-way associative per-scanner cache so custom elements, {@code data-*},
     * SVG, and uppercase/mixed-case identifiers avoid repeated {@link String} allocations without
     * imposing eager cache array allocations on tiny single-element {@code innerHTML} snippets.
     */
    private String internDynamicName(final char[] buf, final int off, final int len,
            final int foldedHash, final boolean toLower, final boolean toUpper) {
        if (len > MAX_CACHED_NAME_LEN) {
            return createFoldedString(buf, off, len, toLower, toUpper);
        }
        String[] cache = fDynNames_;
        if (cache == null) {
            if (++fDynNameMisses_ <= 3) {
                return createFoldedString(buf, off, len, toLower, toUpper);
            }
            cache = new String[DYN_NAME_CACHE_SIZE];
            fDynNames_ = cache;
        }
        // Distinguish raw vs lowercased vs uppercased target representations in slot selection.
        final int modeSalt = toLower ? 0x13579BDF : (toUpper ? 0x2468ACE0 : 0);
        final int slot0 = mix(foldedHash ^ modeSalt) & DYN_NAME_CACHE_MASK;
        final String s0 = cache[slot0];
        if (s0 != null && s0.length() == len && matchesTargetCase(s0, buf, off, len, toLower, toUpper)) {
            return s0;
        }
        final int slot1 = slot0 ^ 1;
        final String s1 = cache[slot1];
        if (s1 != null && s1.length() == len && matchesTargetCase(s1, buf, off, len, toLower, toUpper)) {
            cache[slot0] = s1;
            cache[slot1] = s0;
            return s1;
        }
        final String created = createFoldedString(buf, off, len, toLower, toUpper);
        cache[slot1] = s0;
        cache[slot0] = created;
        return created;
    }

    private String createFoldedString(final char[] buf, final int off, final int len,
            final boolean toLower, final boolean toUpper) {
        if (!toLower && !toUpper) {
            return new String(buf, off, len);
        }
        char[] scratch = fCaseFoldBuf_;
        if (scratch == null || scratch.length < len) {
            scratch = new char[Math.max(MAX_CACHED_NAME_LEN, len)];
            if (len <= MAX_CACHED_NAME_LEN) {
                fCaseFoldBuf_ = scratch;
            }
        }
        if (toLower) {
            for (int i = 0; i < len; i++) {
                final char c = buf[off + i];
                scratch[i] = (c >= 'A' && c <= 'Z') ? (char) (c + 32) : c;
            }
        }
        else {
            for (int i = 0; i < len; i++) {
                final char c = buf[off + i];
                scratch[i] = (c >= 'a' && c <= 'z') ? (char) (c - 32) : c;
            }
        }
        return new String(scratch, 0, len);
    }

    private static boolean matchesTargetCase(final String candidate, final char[] buf,
            final int off, final int len, final boolean toLower, final boolean toUpper) {
        if (!toLower && !toUpper) {
            for (int i = 0; i < len; i++) {
                if (candidate.charAt(i) != buf[off + i]) {
                    return false;
                }
            }
            return true;
        }
        if (toLower) {
            for (int i = 0; i < len; i++) {
                char c = buf[off + i];
                if (c >= 'A' && c <= 'Z') {
                    c = (char) (c + 32);
                }
                if (candidate.charAt(i) != c) {
                    return false;
                }
            }
            return true;
        }
        for (int i = 0; i < len; i++) {
            char c = buf[off + i];
            if (c >= 'a' && c <= 'z') {
                c = (char) (c - 32);
            }
            if (candidate.charAt(i) != c) {
                return false;
            }
        }
        return true;
    }

    /**
     * Interns short attribute values ({@code <= 48} chars) directly from {@code buf[off..off+len)}
     * using preallocated single-char ASCII strings and a warm-gated 512-slot 2-way associative cache.
     */
    private String internAttrValue(final char[] buf, final int off, final int len) {
        if (len == 0) {
            return "";
        }
        final char c0 = buf[off];
        if (len == 1) {
            return c0 < 128 ? ASCII_CHAR_STRINGS[c0] : String.valueOf(c0);
        }
        if (len > MAX_CACHED_ATTR_VALUE_LEN || (len > 7 && (c0 == '/' || c0 == '#'))) {
            return new String(buf, off, len);
        }
        String[] cache = fAttrValueCache_;
        if (cache == null) {
            if (++fAttrValueCalls_ <= 4) {
                return new String(buf, off, len);
            }
            cache = new String[ATTR_VALUE_CACHE_SIZE];
            fAttrValueCache_ = cache;
        }
        int h = 0;
        for (int i = 0; i < len; i++) {
            h = 31 * h + buf[off + i];
        }
        final int slot0 = mix(h) & ATTR_VALUE_CACHE_MASK;
        final String s0 = cache[slot0];
        if (s0 != null && s0.length() == len && matchesExact(s0, buf, off, len)) {
            return s0;
        }
        final int slot1 = slot0 ^ 1;
        final String s1 = cache[slot1];
        if (s1 != null && s1.length() == len && matchesExact(s1, buf, off, len)) {
            cache[slot0] = s1;
            cache[slot1] = s0;
            return s1;
        }
        final String created = new String(buf, off, len);
        cache[slot1] = s0;
        cache[slot0] = created;
        return created;
    }

    /**
     * Interns short attribute values accumulated in an {@link XMLString} (unquoted or entity-bearing).
     */
    private String internAttrValue(final XMLString str) {
        final int len = str.length();
        if (len == 0) {
            return "";
        }
        final char c0 = str.unsafeCharAt(0);
        if (len == 1) {
            return c0 < 128 ? ASCII_CHAR_STRINGS[c0] : String.valueOf(c0);
        }
        if (len > MAX_CACHED_ATTR_VALUE_LEN || (len > 7 && (c0 == '/' || c0 == '#'))) {
            return str.toString();
        }
        String[] cache = fAttrValueCache_;
        if (cache == null) {
            if (++fAttrValueCalls_ <= 4) {
                return str.toString();
            }
            cache = new String[ATTR_VALUE_CACHE_SIZE];
            fAttrValueCache_ = cache;
        }
        int h = 0;
        for (int i = 0; i < len; i++) {
            h = 31 * h + str.unsafeCharAt(i);
        }
        final int slot0 = mix(h) & ATTR_VALUE_CACHE_MASK;
        final String s0 = cache[slot0];
        if (s0 != null && s0.length() == len && XMLString.equals(s0, str)) {
            return s0;
        }
        final int slot1 = slot0 ^ 1;
        final String s1 = cache[slot1];
        if (s1 != null && s1.length() == len && XMLString.equals(s1, str)) {
            cache[slot0] = s1;
            cache[slot1] = s0;
            return s1;
        }
        final String created = str.toString();
        cache[slot1] = s0;
        cache[slot0] = created;
        return created;
    }

    private static boolean matchesExact(final String s, final char[] buf, final int off, final int len) {
        for (int i = 0; i < len; i++) {
            if (s.charAt(i) != buf[off + i]) {
                return false;
            }
        }
        return true;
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

    private static boolean skipSingleLeadingNewline(final CurrentEntity entity) throws IOException {
        final int c = entity.read();
        if (c == '\r') {
            final int n = entity.read();
            if (n != '\n' && n != -1) {
                entity.rewind();
            }
            entity.incLine();
            return true;
        }
        else if (c == '\n') {
            entity.incLine();
            return true;
        }
        else if (c != -1) {
            entity.rewind();
        }
        return false;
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
                if (fReportErrors_ && fMissingEncoding_ && !fReportedMissingEncoding_
                        && fErrorReporter != null) {
                    fReportedMissingEncoding_ = true;
                    fErrorReporter.reportWarning("HTML1000", null);
                }
                if (fInsertDoctype_ && !fSeenDoctype_) {
                    fSeenDoctype_ = true;
                    if (fDocumentHandler != null) {
                        fDocumentHandler.doctypeDecl("HTML", fDoctypePubid, fDoctypeSysid,
                                fAugmentations_ ? synthesizedAugs() : null);
                    }
                }
                if (fPreserveBeginLocation_) {
                    fPreserveBeginLocation_ = false;
                }
                else {
                    recordBeginLocation(entity);
                }
                final int c = entity.read();
                if (c == -1) {
                    return DONE;
                }
                fLastWasUnclosedCommentOrCdata_ = false;
                if (c == '<') {
                    fStripLeadingEntityNewline_ = false;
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
                            else if (n3 == '>') {
                                fScanComment.clear();
                                if (fDocumentHandler != null) {
                                    fDocumentHandler.comment(fScanComment,
                                            fAugmentations_ ? locationAugs(entity) : null);
                                }
                            }
                            else {
                                if (n3 == '!') {
                                    entity.rewind();
                                    entity.rewind();
                                    scanBogusComment(entity);
                                }
                                else {
                                    if (n3 == '\r' || n3 == '\n') {
                                        entity.rewind();
                                    }
                                    skipDeclaration(entity);
                                }
                            }
                        }
                        else if (n2 == '[') {
                            if (entity.skip("CDATA[")) {
                                scanCDATA();
                            }
                            else {
                                while (true) {
                                    final int ch = entity.read();
                                    if (ch == -1) {
                                        break;
                                    }
                                    if (ch == '>') {
                                        if (entity.load(0) == '>') {
                                            entity.read();
                                        }
                                        break;
                                    }
                                    if (ch == '\r') {
                                        final int n = entity.read();
                                        if (n != '\n' && n != -1) {
                                            entity.rewind();
                                        }
                                        entity.incLine();
                                    }
                                    else if (ch == '\n') {
                                        entity.incLine();
                                    }
                                }
                            }
                        }
                        else if (n2 == 'D' || n2 == 'd') {
                            entity.rewind();
                            if (entity.skip("DOCTYPE")) {
                                scanDoctype();
                            }
                            else {
                                skipDeclaration(entity);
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
                            if (n2 == '\r' || n2 == '\n') {
                                entity.rewind();
                            }
                            skipDeclaration(entity);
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
                            fErrorReporter.reportError("HTML1009", null);
                        }
                        fStringBuffer.clearAndAppend('<');
                        entity.rewind();
                        if (fDocumentHandler != null) {
                            fDocumentHandler.characters(fStringBuffer, null);
                        }
                        fStringBuffer.clear();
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
                if (fStripLeadingEntityNewline_) {
                    fStripLeadingEntityNewline_ = false;
                    if (fStringBuffer.charAt(0) == '\n') {
                        final char[] rest = fStringBuffer.getChars();
                        fStringBuffer.clear().append(rest, 1, rest.length - 1);
                    }
                }
                if (fStringBuffer.length() > 0) {
                    if (fCanChangeEncoding_ && !isHtmlWhitespace(fStringBuffer)) {
                        stopPlaybackRecording();
                    }
                    fDocumentHandler.characters(fStringBuffer, fAugmentations_ ? locationAugs(entity) : null);
                }
            }
            fPreserveBeginLocation_ = false;
            fStripLeadingEntityNewline_ = false;
        }

        private void skipDeclaration(final CurrentEntity entity) throws IOException {
            while (true) {
                final int c = entity.read();
                if (c == -1) {
                    fLastWasUnclosedCommentOrCdata_ = true;
                    break;
                }
                if (c == '>') {
                    break;
                }
                if (c == '\r') {
                    final int n = entity.read();
                    if (n != '\n' && n != -1) {
                        entity.rewind();
                    }
                    entity.incLine();
                }
                else if (c == '\n') {
                    entity.incLine();
                }
            }
        }

        private void scanBogusComment(final CurrentEntity entity) throws IOException {
            fScanComment.clear();
            while (true) {
                final int c = entity.read();
                if (c == -1) {
                    if (fReportErrors_ && fErrorReporter != null) {
                        fErrorReporter.reportError("HTML1007", null);
                    }
                    fLastWasUnclosedCommentOrCdata_ = true;
                    break;
                }
                if (c == '>') {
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
                int nlCount = 0;
                int lastNl = -1;
                while (pos < len) {
                    final char c = buf[pos];
                    if (c == '<' || c == '&' || c == '\r' || c == 0) {
                        break;
                    }
                    if (c == '\n') {
                        nlCount++;
                        lastNl = pos;
                    }
                    pos++;
                }
                if (pos > start) {
                    out.append(buf, start, pos - start);
                    entity.consumeTo(pos, nlCount, lastNl);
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
                    if (fAugmentations_ || fElementCount == 0) {
                        if (out.length() > 0 && fDocumentHandler != null) {
                            final int entLine = entity.getLineNumber();
                            final int entCol = entity.getColumnNumber();
                            final int entOff = entity.getCharacterOffset() - 1;
                            final Augmentations preAugs = fAugmentations_
                                    ? locationAugs(fBeginLineNumber, fBeginColumnNumber,
                                            fBeginCharacterOffset, entLine, entCol - 1, entOff) : null;
                            if (fCanChangeEncoding_ && !isHtmlWhitespace(out)) {
                                stopPlaybackRecording();
                            }
                            fDocumentHandler.characters(out, preAugs);
                            out.clear();
                            fBeginLineNumber = entLine;
                            fBeginColumnNumber = entCol - 1;
                            fBeginCharacterOffset = entOff;
                        }
                        else if (out.length() == 0 && fAugmentations_) {
                            fBeginLineNumber = entity.getLineNumber();
                            fBeginColumnNumber = entity.getColumnNumber() - 1;
                            fBeginCharacterOffset = entity.getCharacterOffset() - 1;
                        }
                        scanEntityRef(fStringBufferEntityRef, out, false);
                        if (fStripLeadingEntityNewline_) {
                            fStripLeadingEntityNewline_ = false;
                            if (out.length() > 0 && out.charAt(0) == '\n') {
                                final char[] rest = out.getChars();
                                out.clear().append(rest, 1, rest.length - 1);
                                fPreserveBeginLocation_ = false;
                                recordBeginLocation(entity);
                            }
                        }
                        if (out.length() > 0 && fDocumentHandler != null) {
                            if (fCanChangeEncoding_ && !isHtmlWhitespace(out)) {
                                stopPlaybackRecording();
                            }
                            fDocumentHandler.characters(out, fAugmentations_ ? locationAugs(entity) : null);
                            out.clear();
                            recordBeginLocation(entity);
                        }
                    }
                    else {
                        final int prevLen = out.length();
                        scanEntityRef(fStringBufferEntityRef, out, false);
                        if (fStripLeadingEntityNewline_) {
                            fStripLeadingEntityNewline_ = false;
                            if (prevLen == 0 && out.length() > 0 && out.charAt(0) == '\n') {
                                final char[] rest = out.getChars();
                                out.clear().append(rest, 1, rest.length - 1);
                            }
                        }
                    }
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
            final int closed = scanCDataContent(out);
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
                    if (closed == 2) {
                        commentBuf.append("]]");
                    }
                    else if (closed == -1) {
                        fLastWasUnclosedCommentOrCdata_ = true;
                    }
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
                        return 2;
                    }
                    if (fCDATAEarlyClosing_) {
                        while (brackets-- > 0) {
                            out.append(']');
                        }
                        return 1;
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
            // Handle HTML5 abrupt closing of empty comments: <!--> and <!--->
            final int first = entity.read();
            if (first == -1) {
                if (fReportErrors_ && fErrorReporter != null) {
                    fErrorReporter.reportError("HTML1007", null);
                }
                fLastWasUnclosedCommentOrCdata_ = true;
                return -1;
            }
            if (first == '>') {
                return '>';
            }
            if (first == '-') {
                final int second = entity.read();
                if (second == -1) {
                    out.append('-');
                    if (fReportErrors_ && fErrorReporter != null) {
                        fErrorReporter.reportError("HTML1007", null);
                    }
                    fLastWasUnclosedCommentOrCdata_ = true;
                    return -1;
                }
                if (second == '>') {
                    return '>';
                }
                entity.rewind();
            }
            entity.rewind();
            int dashes = 0;
            while (true) {
                final int c = entity.read();
                if (c == -1) {
                    if (fReportErrors_ && fErrorReporter != null) {
                        fErrorReporter.reportError("HTML1007", null);
                    }
                    fLastWasUnclosedCommentOrCdata_ = true;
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
                if (c == '!' && dashes >= 2) {
                    final int next = entity.read();
                    if (next == '>') {
                        dashes -= 2;
                        while (dashes-- > 0) {
                            out.append('-');
                        }
                        return '>';
                    }
                    if (next == -1) {
                        dashes -= 2;
                        while (dashes-- > 0) {
                            out.append('-');
                        }
                        if (fReportErrors_ && fErrorReporter != null) {
                            fErrorReporter.reportError("HTML1007", null);
                        }
                        fLastWasUnclosedCommentOrCdata_ = true;
                        return -1;
                    }
                    entity.rewind();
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
            final XMLString targetBuf = fNameBuffer_.clear();
            final int first = entity.read();
            if (first != -1) {
                if (first != '\uFFFD' && XMLChar.isNameStart(first)) {
                    targetBuf.append((char) first);
                    while (true) {
                        final int ch = entity.read();
                        if (ch == -1 || !XMLChar.isName(ch)) {
                            if (ch != -1) {
                                entity.rewind();
                            }
                            break;
                        }
                        targetBuf.append((char) ch);
                    }
                }
                else {
                    entity.rewind();
                }
            }
            final String target = targetBuf.length() > 0 ? targetBuf.toString() : null;
            if (target == null || target.isEmpty()) {
                boolean closed = false;
                while (true) {
                    final int ch = entity.read();
                    if (ch == -1) {
                        break;
                    }
                    if (ch == '>') {
                        closed = true;
                        break;
                    }
                    if (ch == '\r') {
                        final int n = entity.read();
                        if (n != '\n' && n != -1) {
                            entity.rewind();
                        }
                        entity.incLine();
                    }
                    else if (ch == '\n') {
                        entity.incLine();
                    }
                }
                if (closed && fDocumentHandler != null) {
                    fDocumentHandler.xmlDecl(null, null, null,
                            fAugmentations_ ? locationAugs(entity) : null);
                }
                return 0;
            }
            entity.skipSpaces();
            final XMLString data = fScanComment.clear();
            boolean closed = false;
            boolean closedWithQuestion = false;
            while (true) {
                final int c = entity.read();
                if (c == -1) {
                    break;
                }
                if (c == '?') {
                    final int n = entity.read();
                    if (n == '>') {
                        closed = true;
                        closedWithQuestion = true;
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
                fLastWasUnclosedCommentOrCdata_ = true;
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
            final boolean piEndsWithSlash = data.length() > 0 && data.unsafeCharAt(data.length() - 1) == '/';
            if (!closedWithQuestion && ("doctype".equalsIgnoreCase(target) || !piEndsWithSlash)) {
                final XMLString comment = fStringBuffer.clear();
                comment.append(data);
                comment.append(target);
                if (fDocumentHandler != null) {
                    fDocumentHandler.comment(comment, fAugmentations_ ? locationAugs(entity) : null);
                }
                return 0;
            }
            // Skip invalid PI targets containing XML-disallowed characters (e.g. "<?a/>").
            if (!isValidPiTarget(target)) {
                return 0;
            }
            if (!closedWithQuestion && data.length() > 0 && data.unsafeCharAt(data.length() - 1) == '/') {
                data.shortenBy(1);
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
            final String lower = fLastScannedLowerName_ != null
                    ? fLastScannedLowerName_ : toLowerAscii(rawname);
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
                final int attrLine = entity.getLineNumber();
                final int attrCol = entity.getColumnNumber();
                final int attrOff = entity.getCharacterOffset();
                if (scanAttribute(fAttributes_, empty) == -1) {
                    if (entity.read() == -1) {
                        fBeginLineNumber = attrLine;
                        fBeginColumnNumber = attrCol;
                        fBeginCharacterOffset = attrOff;
                        fLastWasUnclosedCommentOrCdata_ = true;
                        return -1;
                    }
                }
                else if (fLastWasUnclosedCommentOrCdata_) {
                    fBeginLineNumber = attrLine;
                    fBeginColumnNumber = attrCol;
                    fBeginCharacterOffset = attrOff;
                    return -1;
                }
            }

            if ("body".equals(lower)) {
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
                final HTMLElements.Element scannedElem = htmlConfiguration_.getHtmlElements().getElement(lower);
                honorSlash = scannedElem.isEmpty() || (selfClosing && (fAllowSelfclosingTags_
                        || scannedElem.code == HTMLElements.UNKNOWN));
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

            if ("meta".equals(lower)) {
                checkMetaEncoding(fAttributes_);
            }

            if (!honorSlash) {
                if ("svg".equals(lower)) {
                    fSvgDepth_++;
                }
                else if ("foreignobject".equals(lower)) {
                    if (fSvgDepth_ > 0) {
                        if (fSavedSvgDepths_ == null) {
                            fSavedSvgDepths_ = new int[4];
                        }
                        else if (fSavedSvgTop_ == fSavedSvgDepths_.length) {
                            fSavedSvgDepths_ = Arrays.copyOf(fSavedSvgDepths_, fSavedSvgTop_ << 1);
                        }
                        fSavedSvgDepths_[fSavedSvgTop_++] = fSvgDepth_;
                        fSvgDepth_ = 0;
                    }
                }
                else if ("script".equals(lower)) {
                    setScanner(fScriptScanner.setElementName(rawname));
                }
                else if ("plaintext".equals(lower) && fSvgDepth_ == 0) {
                    fPlainTextScanner.setDecodeEntities(false);
                    setScanner(fPlainTextScanner);
                }
                else if (isSpecialElement(lower) && fSvgDepth_ == 0) {
                    if ("textarea".equals(lower)) {
                        recordBeginLocation(entity);
                        if (skipSingleLeadingNewline(entity)) {
                            fPreserveBeginLocation_ = true;
                        }
                        else if (entity.load(0) == '&') {
                            fPreserveBeginLocation_ = true;
                            fStripLeadingEntityNewline_ = true;
                        }
                    }
                    setScanner(fSpecialScanner.setElementName(rawname, lower));
                }
                else if ("pre".equals(lower) || "listing".equals(lower)) {
                    recordBeginLocation(entity);
                    if (skipSingleLeadingNewline(entity)) {
                        final int peek = entity.load(0);
                        fPreserveBeginLocation_ = peek != '<' && peek != -1;
                    }
                    else {
                        final int peek = entity.load(0);
                        fPreserveBeginLocation_ = peek != '<' && peek != -1;
                        fStripLeadingEntityNewline_ = peek == '&';
                    }
                }
            }
            return 0;
        }

        protected int scanAttribute(final XMLAttributesImpl attributes, final boolean[] empty) throws IOException {
            final CurrentEntity entity = fCurrentEntity;
            final String attrName = scanName(false, fNamesAttrs);
            if (attrName == null) {
                if (fReportErrors_ && fErrorReporter != null) {
                    fErrorReporter.reportError("HTML1016", null);
                    fErrorReporter.reportError("HTML1011", null);
                }
                return -1;
            }
            if (fReportErrors_ && fErrorReporter != null && attrName.indexOf('<') >= 0) {
                fErrorReporter.reportError("HTML1016", null);
                fErrorReporter.reportError("HTML1011", null);
            }
            entity.skipSpaces();
            String value = "";
            String plainValue = null;
            final int eq = entity.read();
            if (eq == '=') {
                entity.skipSpaces();
                final int quote = entity.read();
                if (quote == '"' || quote == '\'') {
                    if (!fPlainAttributeValues_ && !fNormalizeAttributes_) {
                        final char[] buf = entity.buffer_;
                        final int len = entity.length_;
                        final int start = entity.offset_;
                        int pos = start;
                        while (pos < len) {
                            final char ch = buf[pos];
                            if (ch == quote || ch == '&' || ch == '\r' || ch == '\n' || ch == 0) {
                                break;
                            }
                            pos++;
                        }
                        if (pos < len && buf[pos] == quote) {
                            value = (pos == start) ? "" : internAttrValue(buf, start, pos - start);
                            entity.consumeTo(pos + 1);
                        }
                        else {
                            fStringBuffer.clear();
                            if (pos > start) {
                                fStringBuffer.append(buf, start, pos - start);
                                entity.consumeTo(pos);
                            }
                            if (scanAttributeQuotedValue(quote, entity, fStringBuffer, null, false) == -1) {
                                fLastWasUnclosedCommentOrCdata_ = true;
                            }
                            value = internAttrValue(fStringBuffer);
                        }
                    }
                    else {
                        fStringBuffer.clear();
                        fStringBufferPlainAttribValue.clear();
                        if (scanAttributeQuotedValue(quote, entity, fStringBuffer,
                                fPlainAttributeValues_ ? fStringBufferPlainAttribValue : null,
                                fNormalizeAttributes_) == -1) {
                            fLastWasUnclosedCommentOrCdata_ = true;
                        }
                        value = internAttrValue(fStringBuffer);
                        if (fPlainAttributeValues_) {
                            plainValue = fStringBufferPlainAttribValue.toString();
                        }
                    }
                }
                else if (quote != -1) {
                    fStringBuffer.clear();
                    fStringBufferPlainAttribValue.clear();
                    entity.rewind();
                    if (scanAttributeUnquotedValue(entity, fStringBuffer,
                            fPlainAttributeValues_ ? fStringBufferPlainAttribValue : null) == -1) {
                        fLastWasUnclosedCommentOrCdata_ = true;
                    }
                    value = internAttrValue(fStringBuffer);
                    if (fPlainAttributeValues_) {
                        plainValue = fStringBufferPlainAttribValue.toString();
                    }
                }
                else {
                    fLastWasUnclosedCommentOrCdata_ = true;
                }
            }
            else if (eq != -1) {
                entity.rewind();
            }
            else {
                fLastWasUnclosedCommentOrCdata_ = true;
            }

            if (fReportErrors_ && fErrorReporter != null && fAttributes_.getLength() > 0
                    && "<".equals(fAttributes_.getQName(fAttributes_.getLength() - 1))) {
                fErrorReporter.reportError("HTML1013", new Object[] {attrName});
            }
            // First attribute wins on duplicate names (HTML5 rule).
            if (!fSeenAttrs_.add(attrName)) {
                if (fReportErrors_ && fErrorReporter != null) {
                    fErrorReporter.reportError("HTML1017", new Object[] {attrName});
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
                    fLastNumericRawRef_ = null;
                    scanEntityRef(fStringBufferEntityRef, out, true);
                    if (plainOut != null) {
                        if (fLastNumericRawRef_ != null) {
                            plainOut.append(fLastNumericRawRef_);
                            fLastNumericRawRef_ = null;
                        }
                        else {
                            plainOut.append(fStringBufferEntityRef);
                        }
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
                    fLastNumericRawRef_ = null;
                    scanEntityRef(fStringBufferEntityRef, out, true);
                    if (plainOut != null) {
                        if (fLastNumericRawRef_ != null) {
                            plainOut.append(fLastNumericRawRef_);
                            fLastNumericRawRef_ = null;
                        }
                        else {
                            plainOut.append(fStringBufferEntityRef);
                        }
                    }
                }
                else if (c == '\r') {
                    final int next = entity.read();
                    if (next != '\n' && next != -1) {
                        entity.rewind();
                    }
                    entity.incLine();
                    if (normalize) {
                        if (out.length() > 0 && out.unsafeCharAt(out.length() - 1) != ' ') {
                            out.append(' ');
                        }
                    }
                    else {
                        out.append('\n');
                    }
                    if (plainOut != null) {
                        plainOut.append('\n');
                    }
                }
                else if (c == '\n') {
                    entity.incLine();
                    if (normalize) {
                        if (out.length() > 0 && out.unsafeCharAt(out.length() - 1) != ' ') {
                            out.append(' ');
                        }
                    }
                    else {
                        out.append('\n');
                    }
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
            final int first = entity.load(0);
            if (first != -1 && first != '>' && !isAsciiLetter(first)) {
                if (fReportErrors_ && fErrorReporter != null) {
                    fErrorReporter.reportError("HTML1012", null);
                }
                skipEndTagRest();
                return;
            }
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
            if (entity.offset_ < entity.length_ && entity.buffer_[entity.offset_] == '>') {
                entity.consumeTo(entity.offset_ + 1);
            }
            else {
                skipEndTagRest();
            }
            if (fSvgDepth_ > 0 && "svg".equalsIgnoreCase(rawname)) {
                fSvgDepth_--;
            }
            else if (fSavedSvgTop_ > 0 && "foreignobject".equalsIgnoreCase(rawname)) {
                fSvgDepth_ = fSavedSvgDepths_[--fSavedSvgTop_];
            }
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
            if (!fPreserveBeginLocation_) {
                recordBeginLocation(entity);
            }
            fPreserveBeginLocation_ = false;
            final boolean canChunk = !fAugmentations_ && fActiveIncremental_ == null
                    && !("style".equals(target) && (fStyleStripCommentDelims_ || fStyleStripCDATADelims_));
            while (true) {
                if (canChunk && out.length() >= 8192 && fDocumentHandler != null) {
                    fDocumentHandler.characters(out, null);
                    out.clear();
                }
                if (entity.offset_ == entity.length_ && entity.load(0) == -1) {
                    return;
                }
                final char[] buf = entity.buffer_;
                final int len = entity.length_;
                final int start = entity.offset_;
                int pos = start;
                int nlCount = 0;
                int lastNl = -1;
                while (pos < len) {
                    final char c = buf[pos];
                    if (c == '<' || c == '\r' || c == 0 || (isRcData_ && c == '&')) {
                        break;
                    }
                    if (c == '\n') {
                        nlCount++;
                        lastNl = pos;
                    }
                    pos++;
                }
                if (pos > start) {
                    out.append(buf, start, pos - start);
                    entity.consumeTo(pos, nlCount, lastNl);
                    continue;
                }
                final char c = buf[pos];
                if (c == '<') {
                    final int ltLine = entity.getLineNumber();
                    final int ltCol = entity.getColumnNumber();
                    final int ltOff = entity.getCharacterOffset();
                    entity.consumeTo(pos + 1);
                    final int slash = entity.read();
                    if (slash == '/') {
                        if (matchEndTag(entity, target, targetLen)) {
                            if (out.length() > 0 && fDocumentHandler != null) {
                                if ("style".equals(target)) {
                                    if (fStyleStripCommentDelims_) {
                                        out.trimToContent("<!--", "-->");
                                    }
                                    if (fStyleStripCDATADelims_) {
                                        out.trimToContent("<![CDATA[", "]]>");
                                    }
                                }
                                final Augmentations charAugs = fAugmentations_
                                        ? locationAugs(fBeginLineNumber, fBeginColumnNumber,
                                                fBeginCharacterOffset, ltLine, ltCol, ltOff) : null;
                                fDocumentHandler.characters(out, charAugs);
                                out.clear();
                            }
                            skipEndTagRest();
                            fBeginLineNumber = ltLine;
                            fBeginColumnNumber = ltCol;
                            fBeginCharacterOffset = ltOff;
                            fQName_.setValues(null, elementName_, elementName_, null);
                            setScanner(fContentScanner);
                            if (fDocumentHandler != null) {
                                fDocumentHandler.endElement(fQName_,
                                        fAugmentations_ ? locationAugs(entity) : null);
                            }
                            return;
                        }
                        if (!"noembed".equals(target) && !"noframes".equals(target)
                                && out.length() > 0 && fDocumentHandler != null) {
                            final Augmentations charAugs = fAugmentations_
                                    ? locationAugs(fBeginLineNumber, fBeginColumnNumber,
                                            fBeginCharacterOffset, ltLine, ltCol, ltOff) : null;
                            fDocumentHandler.characters(out, charAugs);
                            out.clear();
                            fBeginLineNumber = ltLine;
                            fBeginColumnNumber = ltCol;
                            fBeginCharacterOffset = ltOff;
                        }
                        out.append('<', '/');
                    }
                    else if (slash == -1) {
                        out.append('<');
                        return;
                    }
                    else {
                        if (!"noembed".equals(target) && !"noframes".equals(target)
                                && out.length() > 0 && fDocumentHandler != null) {
                            final Augmentations charAugs = fAugmentations_
                                    ? locationAugs(fBeginLineNumber, fBeginColumnNumber,
                                            fBeginCharacterOffset, ltLine, ltCol, ltOff) : null;
                            fDocumentHandler.characters(out, charAugs);
                            out.clear();
                            fBeginLineNumber = ltLine;
                            fBeginColumnNumber = ltCol;
                            fBeginCharacterOffset = ltOff;
                        }
                        out.append('<');
                        entity.rewind();
                    }
                    continue;
                }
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
                    if (fAugmentations_) {
                        if (out.length() > 0 && fDocumentHandler != null) {
                            final int ampLine = entity.getLineNumber();
                            final int ampCol = entity.getColumnNumber() - 1;
                            final int ampOff = entity.getCharacterOffset() - 1;
                            final Augmentations preAugs = locationAugs(fBeginLineNumber, fBeginColumnNumber,
                                    fBeginCharacterOffset, ampLine, ampCol, ampOff);
                            fDocumentHandler.characters(out, preAugs);
                            out.clear();
                        }
                        final int ampBeginLine = entity.getLineNumber();
                        final int ampBeginCol = entity.getColumnNumber() - 1;
                        final int ampBeginOff = entity.getCharacterOffset() - 1;
                        scanEntityRef(fStringBufferEntityRef, out, false);
                        if (fStripLeadingEntityNewline_) {
                            fStripLeadingEntityNewline_ = false;
                            if (out.length() == 1 && out.charAt(0) == '\n') {
                                out.clear();
                                recordBeginLocation(entity);
                                continue;
                            }
                        }
                        if (out.length() > 0 && fDocumentHandler != null) {
                            final Augmentations entAugs = locationAugs(ampBeginLine, ampBeginCol, ampBeginOff,
                                    entity.getLineNumber(), entity.getColumnNumber(),
                                    entity.getCharacterOffset());
                            fDocumentHandler.characters(out, entAugs);
                            out.clear();
                        }
                        recordBeginLocation(entity);
                    }
                    else {
                        final int prevLen = out.length();
                        scanEntityRef(fStringBufferEntityRef, out, false);
                        if (fStripLeadingEntityNewline_) {
                            fStripLeadingEntityNewline_ = false;
                            if (prevLen == 0 && out.length() == 1 && out.charAt(0) == '\n') {
                                out.clear();
                            }
                        }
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
        private String elementName_ = "script";

        public ScriptScanner() {
            // outer captured via enclosing instance
        }

        Scanner setElementName(final String rawname) {
            elementName_ = rawname != null ? rawname : "script";
            return this;
        }

        @Override
        public int scan(final boolean complete) throws IOException {
            final CurrentEntity entity = fCurrentEntity;
            final XMLString out = fScanScriptContent.clear();
            recordBeginLocation(entity);
            boolean inComment = false;
            boolean inDoubleEscaped = false;
            int dashCount = 0;
            final boolean canChunk = !fAugmentations_ && fActiveIncremental_ == null
                    && !fScriptStripCommentDelims_ && !fScriptStripCDATADelims_;
            while (true) {
                if (canChunk && out.length() >= 8192 && fDocumentHandler != null) {
                    fDocumentHandler.characters(out, null);
                    out.clear();
                }
                if (entity.offset_ == entity.length_ && entity.load(0) == -1) {
                    if (fActiveIncremental_ != null) {
                        if (out.length() > 0) {
                            fActiveIncremental_.prependPending(out.toString());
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
                int nlCount = 0;
                int lastNl = -1;
                while (pos < len) {
                    final char c = buf[pos];
                    if (c == '<' || (inComment && (c == '-' || (dashCount == 2 && c == '>')))
                            || c == '\r' || c == 0) {
                        break;
                    }
                    if (c == '\n') {
                        nlCount++;
                        lastNl = pos;
                    }
                    pos++;
                }
                if (pos > start) {
                    out.append(buf, start, pos - start);
                    entity.consumeTo(pos, nlCount, lastNl);
                    dashCount = 0;
                    continue;
                }
                final char c = buf[pos];
                entity.consumeTo(pos + 1);
                if (c == 0) {
                    dashCount = 0;
                    out.append('\uFFFD');
                }
                else if (c == '\r') {
                    final int next = entity.read();
                    if (next != '\n' && next != -1) {
                        entity.rewind();
                    }
                    entity.incLine();
                    dashCount = 0;
                    out.append('\n');
                }
                else if (c == '\n') {
                    entity.incLine();
                    dashCount = 0;
                    out.append('\n');
                }
                else if (c == '-') {
                    if (inComment && dashCount < 2) {
                        dashCount++;
                    }
                    out.append('-');
                }
                else if (c == '>') {
                    inComment = false;
                    inDoubleEscaped = false;
                    dashCount = 0;
                    out.append('>');
                }
                else if (c == '<') {
                    dashCount = 0;
                    final int ltLine = entity.getLineNumber();
                    final int ltCol = entity.getColumnNumber();
                    final int ltOff = entity.getCharacterOffset() - 1;
                    final int slash = entity.read();
                    if (slash == '!') {
                        final int d1 = entity.read();
                        if (d1 == '-') {
                            final int d2 = entity.read();
                            if (d2 == '-') {
                                inComment = true;
                                dashCount = 2;
                                out.append("<!--");
                                continue;
                            }
                            if (d2 != -1) {
                                entity.rewind();
                            }
                        }
                        if (d1 != -1) {
                            entity.rewind();
                        }
                        out.append("<!");
                        continue;
                    }
                    if (inComment && slash != '/' && slash != -1) {
                        entity.rewind();
                        if (matchEndTag(entity, "script", 6)) {
                            inDoubleEscaped = true;
                            out.append("<script");
                            continue;
                        }
                        out.append('<');
                        continue;
                    }
                    if (slash == '/') {
                        if (matchEndTag(entity, "script", 6)) {
                            if (inDoubleEscaped) {
                                inDoubleEscaped = false;
                                out.append("</script");
                                continue;
                            }
                            if (out.length() > 0 && fDocumentHandler != null) {
                                if (fScriptStripCommentDelims_) {
                                    out.trimToContent("<!--", "-->");
                                    out.trimToContent("<!--", "--!>");
                                }
                                if (fScriptStripCDATADelims_) {
                                    out.trimToContent("<![CDATA[", "]]>");
                                }
                                final Augmentations charAugs = fAugmentations_
                                        ? locationAugs(fBeginLineNumber, fBeginColumnNumber,
                                                fBeginCharacterOffset, ltLine, ltCol - 1, ltOff) : null;
                                fDocumentHandler.characters(out, charAugs);
                                out.clear();
                            }
                            skipEndTagRest();
                            fBeginLineNumber = ltLine;
                            fBeginColumnNumber = ltCol - 1;
                            fBeginCharacterOffset = ltOff;
                            fQName_.setValues(null, elementName_, elementName_, null);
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
                        if (fActiveIncremental_ != null) {
                            fActiveIncremental_.prependPending(out.toString());
                            out.clear();
                        }
                        else {
                            emitScript(entity, out);
                        }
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
                    out.trimToContent("<!--", "--!>");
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

        private boolean decodeEntities_;

        public PlainTextScanner() {
            // outer captured via enclosing instance
        }

        void setDecodeEntities(final boolean decodeEntities) {
            decodeEntities_ = decodeEntities;
        }

        @Override
        public int scan(final boolean complete) throws IOException {
            final CurrentEntity entity = fCurrentEntity;
            final XMLString out = fStringBuffer.clear();
            recordBeginLocation(entity);
            final boolean canChunk = !fAugmentations_ && fActiveIncremental_ == null;
            while (true) {
                if (canChunk && out.length() >= 8192 && fDocumentHandler != null) {
                    fDocumentHandler.characters(out, null);
                    out.clear();
                }
                if (entity.offset_ == entity.length_ && entity.load(0) == -1) {
                    break;
                }
                final char[] buf = entity.buffer_;
                final int len = entity.length_;
                final int start = entity.offset_;
                int pos = start;
                while (pos < len) {
                    final char c = buf[pos];
                    if (c == '\r' || c == '\n' || c == 0 || (decodeEntities_ && c == '&')) {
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
                else if (c == '&') {
                    scanEntityRef(fStringBufferEntityRef, out, false);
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
            fLastWasUnclosedCommentOrCdata_ = true;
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
        if (term != -1 && isEndTagNameTerminator(term)) {
            entity.rewind();
            return true;
        }
        entity.rewind(term == -1 ? targetLen : targetLen + 1);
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

        static final int REWIND_MARGIN = 64;

        private final int chunkSize_;
        private Reader stream_;
        private int lineNumber_ = 1;
        private int columnNumber_ = 1;
        private int characterOffset_;
        private boolean endReached_;
        private int mark_ = -1;

        CurrentEntity(final Reader stream, final int bufferSize, final String publicId,
                final String systemId, final String baseSystemId, final String literalSystemId,
                final String encoding) {
            this(stream, bufferSize, null, publicId, systemId, baseSystemId, literalSystemId, encoding);
        }

        CurrentEntity(final Reader stream, final int bufferSize, final char[] reusableBuffer,
                final String publicId, final String systemId, final String baseSystemId,
                final String literalSystemId, final String encoding) {
            stream_ = stream;
            chunkSize_ = Math.max(64, bufferSize);
            final int minLen = chunkSize_ + REWIND_MARGIN;
            buffer_ = (reusableBuffer != null && reusableBuffer.length >= minLen)
                    ? reusableBuffer : new char[minLen];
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

        void consumeTo(final int newOffset, final int nlCount, final int lastNl) {
            final int delta = newOffset - offset_;
            offset_ = newOffset;
            characterOffset_ += delta;
            if (nlCount == 0) {
                columnNumber_ += delta;
            }
            else {
                lineNumber_ += nlCount;
                columnNumber_ = newOffset - lastNl;
            }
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

        void setMark() {
            mark_ = offset_;
        }

        void setMark(final int pos) {
            mark_ = pos;
        }

        void clearMark() {
            mark_ = -1;
        }

        int load(final int offset) throws IOException {
            if (offset_ < length_) {
                return buffer_[offset_] & 0xFFFF;
            }
            if (endReached_ || stream_ == null) {
                return -1;
            }
            if (offset == 0) {
                if (mark_ >= 0) {
                    if (mark_ > 0) {
                        final int remaining = length_ - mark_;
                        if (remaining > 0) {
                            System.arraycopy(buffer_, mark_, buffer_, 0, remaining);
                        }
                        offset_ -= mark_;
                        length_ = remaining;
                        mark_ = 0;
                    }
                    if (length_ >= buffer_.length) {
                        buffer_ = Arrays.copyOf(buffer_, buffer_.length << 1);
                    }
                }
                else {
                    final int keep = Math.min(offset_, REWIND_MARGIN);
                    if (keep > 0) {
                        System.arraycopy(buffer_, offset_ - keep, buffer_, 0, keep);
                    }
                    offset_ = keep;
                    length_ = keep;
                }
            }
            else if (length_ >= buffer_.length) {
                buffer_ = Arrays.copyOf(buffer_, buffer_.length << 1);
            }
            final int maxRead = ((mark_ >= 0 || offset > 0) && length_ < chunkSize_)
                    ? (chunkSize_ - length_)
                    : Math.min(chunkSize_, buffer_.length - length_);
            final int count = stream_.read(buffer_, length_, maxRead);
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
            final int count = stream_.read(buffer_, length_, Math.min(chunkSize_, buffer_.length - length_));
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
            mark_ = -1;
        }

        void switchStreamInPlace(final Reader stream, final String encoding) {
            stream_ = stream;
            encoding_ = encoding;
            offset_ = 0;
            length_ = 0;
            endReached_ = false;
            mark_ = -1;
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
                    if ((offset_ < length_ || load(0) != -1) && buffer_[offset_] == '\n') {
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

    /**
     * Supports incremental {@code document.write()} and {@code document.open()} evaluation while
     * preserving unfinished markup across consecutive writes in amortized {@code O(N)} time.
     */
    public final class IncrementalEvaluation {
        private final String systemId_;
        final StringBuilder pending_ = new StringBuilder();
        private Scanner evalScanner_ = fContentScanner;
        private int scriptScanCursor_;
        private int contentSafeCursor_;
        private int commentScanCursor_;
        boolean scriptCreated_;

        IncrementalEvaluation(final String systemId) {
            systemId_ = systemId;
        }

        void prependPending(final String prefix) {
            pending_.insert(0, prefix);
            scriptScanCursor_ = 0;
            contentSafeCursor_ = 0;
            commentScanCursor_ = 0;
        }

        public void evaluate(final String chunk) {
            if (chunk == null || chunk.isEmpty()) {
                return;
            }
            pending_.append(chunk);
            final int safeEnd = computeSafeEnd();
            if (safeEnd == 0) {
                return;
            }

            final String ready = pending_.substring(0, safeEnd);
            pending_.delete(0, safeEnd);
            scriptScanCursor_ = 0;
            contentSafeCursor_ = 0;
            commentScanCursor_ = 0;

            final CurrentEntity savedEntity = fCurrentEntity;
            final Scanner savedScanner = fScanner;
            final short savedState = fScannerState;
            final IncrementalEvaluation savedEval = fActiveIncremental_;
            final boolean savedUnclosed = fLastWasUnclosedCommentOrCdata_;

            try {
                fActiveIncremental_ = this;
                fLastWasUnclosedCommentOrCdata_ = false;
                fCurrentEntity = new CurrentEntity(new IncrementalReader(ready),
                        Math.max(DEFAULT_BUFFER_SIZE, ready.length() + 16),
                        null, systemId_, null, systemId_, fDefaultIANAEncoding);
                if (!scriptCreated_) {
                    fScanner = evalScanner_;
                }
                fScannerState = STATE_CONTENT;
                while (fScanner.scan(true) != Scanner.DONE) {
                    // process ready chunk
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
                fLastWasUnclosedCommentOrCdata_ = savedUnclosed;
            }
        }

        private int computeSafeEnd() {
            final int len = pending_.length();
            if (len == 0) {
                return 0;
            }
            final Scanner active = scriptCreated_ ? fScanner : evalScanner_;
            // Script content is only flushed once a closing </script...> tag appears.
            if (active == fScriptScanner) {
                final int startFrom = Math.max(0, scriptScanCursor_ - 16);
                final int closeEnd = findScriptCloseTagEnd(pending_, startFrom, len);
                if (closeEnd < 0) {
                    scriptScanCursor_ = len;
                    return 0;
                }
                return len;
            }
            if (active == fPlainTextScanner) {
                return len;
            }
            // Special raw-text (textarea/style/title/etc.): buffer only a trailing partial end tag.
            if (active == fSpecialScanner) {
                for (int i = len - 1; i >= 0; i--) {
                    final char ch = pending_.charAt(i);
                    if (ch == '>') {
                        return len;
                    }
                    if (ch == '<') {
                        if (isPartialEndTagPrefix(pending_, i, len, fSpecialScanner.lowerName_)) {
                            return i;
                        }
                        return len;
                    }
                }
                return len;
            }
            // Content mode: scan forward incrementally respecting quoted tag attributes and comments.
            int i = contentSafeCursor_;
            while (i < len) {
                final int lt = indexOfChar(pending_, '<', i, len);
                if (lt < 0) {
                    contentSafeCursor_ = len;
                    return len;
                }
                if (lt + 1 >= len) {
                    contentSafeCursor_ = lt;
                    return lt;
                }
                final char c1 = pending_.charAt(lt + 1);
                // A bare '<' followed by whitespace or digit (e.g. "1 < 2") is text, not an incomplete tag.
                if (isHtmlWhitespace(c1) || (c1 >= '0' && c1 <= '9')) {
                    i = lt + 1;
                    continue;
                }
                if (c1 == '!') {
                    if (lt + 2 >= len) {
                        contentSafeCursor_ = lt;
                        return lt;
                    }
                    if (pending_.charAt(lt + 2) == '-') {
                        if (lt + 3 >= len) {
                            contentSafeCursor_ = lt;
                            return lt;
                        }
                        if (pending_.charAt(lt + 3) == '-') {
                            final int commentEnd = findCommentEnd(pending_, lt, len);
                            if (commentEnd < 0) {
                                commentScanCursor_ = Math.max(lt + 4, len - 3);
                                contentSafeCursor_ = lt;
                                return lt;
                            }
                            commentScanCursor_ = 0;
                            i = commentEnd;
                            continue;
                        }
                    }
                }
                // Tag, PI, or declaration: find closing '>' outside single/double quotes.
                char quote = 0;
                int gt = -1;
                for (int pos = lt + 1; pos < len; pos++) {
                    final char ch = pending_.charAt(pos);
                    if (quote != 0) {
                        if (ch == quote) {
                            quote = 0;
                        }
                    }
                    else if (ch == '"' || ch == '\'') {
                        quote = ch;
                    }
                    else if (ch == '>') {
                        gt = pos;
                        break;
                    }
                }
                if (gt < 0) {
                    contentSafeCursor_ = lt;
                    return lt;
                }
                // If an opening <script...> tag closes here, treat characters up to </script...> as script data.
                if (startsWithIgnoreAsciiCase(pending_, lt + 1, "script")
                        && (lt + 7 == gt || isEndTagNameTerminator(pending_.charAt(lt + 7)))) {
                    final int closeEnd = findScriptCloseTagEnd(pending_, gt + 1, len);
                    if (closeEnd < 0) {
                        return len;
                    }
                    i = closeEnd;
                    continue;
                }
                i = gt + 1;
            }
            contentSafeCursor_ = len;
            return len;
        }

        private int findCommentEnd(final StringBuilder sb, final int lt, final int len) {
            if (lt + 4 < len && sb.charAt(lt + 4) == '>') {
                return lt + 5;
            }
            if (lt + 5 < len && sb.charAt(lt + 4) == '-' && sb.charAt(lt + 5) == '>') {
                return lt + 6;
            }
            final int from = Math.max(lt + 4, commentScanCursor_);
            for (int p = from; p + 2 < len; p++) {
                if (sb.charAt(p) == '-' && sb.charAt(p + 1) == '-') {
                    final char c2 = sb.charAt(p + 2);
                    if (c2 == '>') {
                        return p + 3;
                    }
                    if (c2 == '!' && p + 3 < len && sb.charAt(p + 3) == '>') {
                        return p + 4;
                    }
                }
            }
            return -1;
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
            scriptScanCursor_ = 0;
            contentSafeCursor_ = 0;
            commentScanCursor_ = 0;
            if (!scriptCreated_) {
                if (!leftover.isEmpty() && fCurrentEntity != null) {
                    fCurrentEntity.insert(leftover);
                }
                if (evalScanner_ != fContentScanner) {
                    fScanner = evalScanner_;
                }
            }
            else if (!leftover.isEmpty()) {
                final CurrentEntity savedEntity = fCurrentEntity;
                final short savedState = fScannerState;
                final IncrementalEvaluation savedEval = fActiveIncremental_;
                try {
                    fActiveIncremental_ = null;
                    fCurrentEntity = new CurrentEntity(new IncrementalReader(leftover),
                            Math.max(DEFAULT_BUFFER_SIZE, leftover.length() + 16),
                            null, systemId_, null, systemId_, fDefaultIANAEncoding);
                    fScannerState = STATE_CONTENT;
                    while (fScanner.scan(true) != Scanner.DONE) {
                        // flush final script-created tokens at EOF
                    }
                }
                catch (final IOException ignored) {
                    // in-memory reader does not throw
                }
                finally {
                    fActiveIncremental_ = savedEval;
                    fCurrentEntity = savedEntity;
                    fScannerState = savedState;
                }
            }
        }
    }

    private static int indexOfChar(final StringBuilder sb, final char target, final int from, final int len) {
        for (int i = from; i < len; i++) {
            if (sb.charAt(i) == target) {
                return i;
            }
        }
        return -1;
    }

    private static boolean startsWithIgnoreAsciiCase(final StringBuilder sb, final int offset, final String lower) {
        final int tlen = lower.length();
        if (offset + tlen > sb.length()) {
            return false;
        }
        for (int i = 0; i < tlen; i++) {
            char c = sb.charAt(offset + i);
            if (c >= 'A' && c <= 'Z') {
                c = (char) (c + 32);
            }
            if (c != lower.charAt(i)) {
                return false;
            }
        }
        return true;
    }

    private static int findScriptCloseTagEnd(final StringBuilder sb, final int from, final int len) {
        for (int i = from; i + 8 < len; i++) {
            if (sb.charAt(i) == '<' && sb.charAt(i + 1) == '/'
                    && startsWithIgnoreAsciiCase(sb, i + 2, "script")
                    && isEndTagNameTerminator(sb.charAt(i + 8))) {
                final int gt = indexOfChar(sb, '>', i + 8, len);
                if (gt >= 0) {
                    return gt + 1;
                }
                return -1;
            }
        }
        return -1;
    }

    private static boolean isPartialEndTagPrefix(final StringBuilder sb, final int lt, final int len,
            final String lowerTagName) {
        final int avail = len - lt;
        if (avail == 1) {
            return true;
        }
        if (sb.charAt(lt + 1) != '/') {
            return false;
        }
        final int nameLen = lowerTagName.length();
        final int compareLen = Math.min(avail - 2, nameLen);
        for (int i = 0; i < compareLen; i++) {
            char c = sb.charAt(lt + 2 + i);
            if (c >= 'A' && c <= 'Z') {
                c = (char) (c + 32);
            }
            if (c != lowerTagName.charAt(i)) {
                return false;
            }
        }
        return avail - 2 <= nameLen || isEndTagNameTerminator(sb.charAt(lt + 2 + nameLen));
    }
}
