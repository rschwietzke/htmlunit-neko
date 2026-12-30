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

import java.util.Arrays;
import java.util.Locale;

import org.htmlunit.cyberneko.util.FastHashMap;

/**
 * Metadata registry for all known HTML elements, precomputing O(1) bitsets for {@code closes}
 * and {@code parent} checks so tag balancing avoids linear array scans on every start/end tag.
 * <p>Thread-safe when used as a shared read-only catalog; wrap in {@link HTMLElementsWithCache}
 * per parse run if caching unknown element names is desired.</p>
 */
public class HTMLElements implements HTMLElementsProvider {

    public static final short A = 0;
    public static final short ABBR = 1;
    public static final short ACRONYM = 2;
    public static final short ADDRESS = 3;
    public static final short APPLET = 4;
    public static final short AREA = 5;
    public static final short ARTICLE = 6;
    public static final short ASIDE = 7;
    public static final short AUDIO = 8;
    public static final short B = 9;
    public static final short BASE = 10;
    public static final short BASEFONT = 11;
    public static final short BDI = 12;
    public static final short BDO = 13;
    public static final short BGSOUND = 14;
    public static final short BIG = 15;
    public static final short BLOCKQUOTE = 16;
    public static final short BODY = 17;
    public static final short BR = 18;
    public static final short BUTTON = 19;
    public static final short CANVAS = 20;
    public static final short CAPTION = 21;
    public static final short CENTER = 22;
    public static final short CITE = 23;
    public static final short CODE = 24;
    public static final short COL = 25;
    public static final short COLGROUP = 26;
    public static final short DATA = 27;
    public static final short DATALIST = 28;
    public static final short DEL = 29;
    public static final short DETAILS = 30;
    public static final short DFN = 31;
    public static final short DIALOG = 32;
    public static final short DIR = 33;
    public static final short DIV = 34;
    public static final short DD = 35;
    public static final short DL = 36;
    public static final short DT = 37;
    public static final short EM = 38;
    public static final short EMBED = 39;
    public static final short FIELDSET = 40;
    public static final short FIGCAPTION = 41;
    public static final short FIGURE = 42;
    public static final short FONT = 43;
    public static final short FOOTER = 44;
    public static final short FORM = 45;
    public static final short FRAME = 46;
    public static final short FRAMESET = 47;
    public static final short H1 = 48;
    public static final short H2 = 49;
    public static final short H3 = 50;
    public static final short H4 = 51;
    public static final short H5 = 52;
    public static final short H6 = 53;
    public static final short HEAD = 54;
    public static final short HEADER = 55;
    public static final short HGROUP = 56;
    public static final short HR = 57;
    public static final short HTML = 58;
    public static final short I = 59;
    public static final short IFRAME = 60;
    public static final short IMG = 61;
    public static final short IMAGE = 62;
    public static final short INPUT = 63;
    public static final short INS = 64;
    public static final short KBD = 65;
    public static final short KEYGEN = 66;
    public static final short LABEL = 67;
    public static final short LEGEND = 68;
    public static final short LI = 69;
    public static final short LINK = 70;
    public static final short LISTING = 71;
    public static final short MAIN = 72;
    public static final short MAP = 73;
    public static final short MARK = 74;
    public static final short MARQUEE = 75;
    public static final short MENU = 76;
    public static final short META = 77;
    public static final short METER = 78;
    public static final short NAV = 79;
    public static final short NOBR = 80;
    public static final short NOEMBED = 81;
    public static final short NOFRAMES = 82;
    public static final short NOSCRIPT = 83;
    public static final short OBJECT = 84;
    public static final short OL = 85;
    public static final short OPTGROUP = 86;
    public static final short OPTION = 87;
    public static final short P = 88;
    public static final short PARAM = 89;
    public static final short PICTURE = 90;
    public static final short PLAINTEXT = 91;
    public static final short PRE = 92;
    public static final short PROGRESS = 93;
    public static final short Q = 94;
    public static final short RB = 95;
    public static final short RBC = 96;
    public static final short RP = 97;
    public static final short RT = 98;
    public static final short RTC = 99;
    public static final short RUBY = 100;
    public static final short S = 101;
    public static final short SAMP = 80 + 22; // 102
    public static final short SCRIPT = 103;
    public static final short SECTION = 104;
    public static final short SELECT = 105;
    public static final short SLOT = 106;
    public static final short SMALL = 107;
    public static final short SOURCE = 108;
    public static final short SPAN = 109;
    public static final short STRIKE = 110;
    public static final short STRONG = 111;
    public static final short STYLE = 112;
    public static final short SUB = 113;
    public static final short SUMMARY = 114;
    public static final short SUP = 115;
    public static final short SVG = 116;
    public static final short TABLE = 117;
    public static final short TBODY = 118;
    public static final short TD = 119;
    public static final short TEMPLATE = 120;
    public static final short TEXTAREA = 121;
    public static final short TFOOT = 122;
    public static final short TH = 123;
    public static final short THEAD = 124;
    public static final short TIME = 125;
    public static final short TITLE = 126;
    public static final short TR = 127;
    public static final short TRACK = 128;
    public static final short TT = 129;
    public static final short OUTPUT = 130;
    public static final short U = 131;
    public static final short UL = 132;
    public static final short VAR = 133;
    public static final short VIDEO = 134;
    public static final short WBR = 135;
    public static final short XMP = 136;
    public static final short UNKNOWN = 137;

    private static final int ELEMENT_COUNT = UNKNOWN + 1;

    private static final short[] CLOSES_HEADING = {
        H1, H2, H3, H4, H5, H6, P
    };
    private static final short[] CLOSES_BLOCK_WITH_P = {
        P
    };
    private static final short[] CLOSES_LI = {
        LI, P
    };
    private static final short[] CLOSES_DD_DT = {
        DD, DT, P
    };
    private static final short[] CLOSES_TABLE_SECTION = {
        THEAD, TBODY, TFOOT, TR, TD, TH, CAPTION, COLGROUP
    };
    private static final short[] CLOSES_CELL = {
        TD, TH
    };
    private static final short[] CLOSES_TR = {
        TR, TD, TH
    };
    private static final short[] CLOSES_OPTION = {
        OPTION
    };
    private static final short[] CLOSES_OPTGROUP = {
        OPTION, OPTGROUP
    };
    private static final short[] CLOSES_RUBY = {
        RB, RP, RT, RTC
    };
    private static final short[] CLOSES_HEAD_CONTENT = {
        HEAD
    };

    /** Fallback sentinel representing unknown elements. */
    private static final Element DEFAULT_NO_SUCH_ELEMENT;

    /** Shared immutable default lookup map keyed by lowercase element name. */
    private static final FastHashMap<String, Element> DEFAULT_BY_NAME;

    /** Shared immutable default element array indexed by element code. */
    private static final Element[] DEFAULT_BY_CODE;

    static {
        final Element[] byCode = new Element[ELEMENT_COUNT];
        final FastHashMap<String, Element> byName = new FastHashMap<>(512, 0.5f);
        DEFAULT_NO_SUCH_ELEMENT = new Element(UNKNOWN, "", Element.CONTAINER,
                new short[] {BODY, HEAD}, null);
        initDefaultElements(byCode, byName, DEFAULT_NO_SUCH_ELEMENT);
        DEFAULT_BY_CODE = byCode;
        DEFAULT_BY_NAME = byName;
    }

    /** Fallback sentinel representing unknown elements. */
    public final Element NO_SUCH_ELEMENT = DEFAULT_NO_SUCH_ELEMENT;

    /** Fast lookup map keyed by lowercase element name (shared read-only until mutated). */
    FastHashMap<String, Element> elementsByName_;

    /** Flat element array indexed by element code (shared read-only until mutated). */
    private Element[] elementsByCode_;

    /** True while this instance aliases the shared immutable default catalog. */
    private boolean shared_;

    /**
     * Creates a catalog aliasing the shared immutable standard HTML element definitions.
     * Calling {@link #setElement(Element)} triggers a copy-on-write detach so the shared
     * defaults remain safe across threads and parser instances.
     */
    public HTMLElements() {
        elementsByName_ = DEFAULT_BY_NAME;
        elementsByCode_ = DEFAULT_BY_CODE;
        shared_ = true;
    }

    /**
     * Package-private accessor for the shared immutable default element table.
     *
     * @return immutable default element array indexed by element code
     */
    static Element[] defaultElementsByCode() {
        return DEFAULT_BY_CODE;
    }

    private static void registerDefault(final Element[] byCode,
            final FastHashMap<String, Element> byName, final Element element) {
        if (element.code >= 0 && element.code < byCode.length) {
            byCode[element.code] = element;
        }
        if (element.lowercaseName != null && !element.lowercaseName.isEmpty()) {
            byName.put(element.lowercaseName, element);
        }
        if (element.name != null && !element.name.isEmpty() && !element.name.equals(element.lowercaseName)) {
            byName.put(element.name, element);
        }
    }

    private static void initDefaultElements(final Element[] byCode,
            final FastHashMap<String, Element> byName, final Element noSuchElement) {
        final int inlineFmt = Element.INLINE | Element.FORMATTING;
        final int inlineContainer = Element.INLINE;
        final int block = Element.BLOCK;
        final int blockSpecial = Element.BLOCK | Element.HTML5_SPECIAL;
        final int emptySpecial = Element.EMPTY | Element.HTML5_SPECIAL;
        final int container = Element.CONTAINER;
        final int special = Element.SPECIAL;
        final int scriptSupp = Element.SCRIPT_SUPPORTING;

        registerDefault(byCode, byName, new Element(A, "A", inlineFmt, BODY, new short[] {A}));
        registerDefault(byCode, byName, new Element(ABBR, "ABBR", inlineContainer, BODY, null));
        registerDefault(byCode, byName, new Element(ACRONYM, "ACRONYM", inlineContainer, BODY, null));
        registerDefault(byCode, byName, new Element(ADDRESS, "ADDRESS", blockSpecial, BODY, CLOSES_BLOCK_WITH_P));
        registerDefault(byCode, byName,
                new Element(APPLET, "APPLET", inlineContainer | Element.HTML5_SPECIAL, BODY, null));
        registerDefault(byCode, byName, new Element(AREA, "AREA", emptySpecial, BODY, null));
        registerDefault(byCode, byName, new Element(ARTICLE, "ARTICLE", blockSpecial, BODY, CLOSES_BLOCK_WITH_P));
        registerDefault(byCode, byName, new Element(ASIDE, "ASIDE", blockSpecial, BODY, CLOSES_BLOCK_WITH_P));
        registerDefault(byCode, byName, new Element(AUDIO, "AUDIO", container, BODY, null));
        registerDefault(byCode, byName, new Element(B, "B", inlineFmt, BODY, null));
        registerDefault(byCode, byName, new Element(BASE, "BASE", emptySpecial, HEAD, null));
        registerDefault(byCode, byName, new Element(BASEFONT, "BASEFONT", emptySpecial, HEAD, null));
        registerDefault(byCode, byName, new Element(BDI, "BDI", inlineContainer, BODY, null));
        registerDefault(byCode, byName, new Element(BDO, "BDO", inlineContainer, BODY, null));
        registerDefault(byCode, byName, new Element(BGSOUND, "BGSOUND", emptySpecial, HEAD, null));
        registerDefault(byCode, byName, new Element(BIG, "BIG", inlineFmt, BODY, null));
        registerDefault(byCode, byName, new Element(BLOCKQUOTE, "BLOCKQUOTE", blockSpecial, BODY, CLOSES_BLOCK_WITH_P));
        registerDefault(byCode, byName,
                new Element(BODY, "BODY", container | Element.HTML5_SPECIAL, HTML, CLOSES_HEAD_CONTENT));
        registerDefault(byCode, byName, new Element(BR, "BR", emptySpecial, BODY, null));
        registerDefault(byCode, byName,
                new Element(BUTTON, "BUTTON", Element.INLINE | Element.HTML5_SPECIAL, BODY, null));
        registerDefault(byCode, byName, new Element(CANVAS, "CANVAS", container, BODY, null));
        registerDefault(byCode, byName, new Element(CAPTION, "CAPTION", Element.INLINE | Element.HTML5_SPECIAL, TABLE,
                TABLE, CLOSES_TABLE_SECTION));
        registerDefault(byCode, byName, new Element(CENTER, "CENTER", blockSpecial, BODY, CLOSES_BLOCK_WITH_P));
        registerDefault(byCode, byName, new Element(CITE, "CITE", inlineContainer, BODY, null));
        registerDefault(byCode, byName, new Element(CODE, "CODE", inlineFmt, BODY, null));
        registerDefault(byCode, byName, new Element(COL, "COL", emptySpecial, COLGROUP, TABLE, null));
        registerDefault(byCode, byName, new Element(COLGROUP, "COLGROUP", container | Element.HTML5_SPECIAL, TABLE,
                TABLE, new short[] {COLGROUP, CAPTION, THEAD, TBODY, TFOOT, TR, TD, TH}));
        registerDefault(byCode, byName, new Element(DATA, "DATA", inlineContainer, BODY, null));
        registerDefault(byCode, byName, new Element(DATALIST, "DATALIST", container, BODY, null));
        registerDefault(byCode, byName, new Element(DD, "DD", blockSpecial, BODY, CLOSES_DD_DT));
        registerDefault(byCode, byName, new Element(DEL, "DEL", inlineContainer, BODY, null));
        registerDefault(byCode, byName, new Element(DETAILS, "DETAILS", blockSpecial, BODY, CLOSES_BLOCK_WITH_P));
        registerDefault(byCode, byName, new Element(DFN, "DFN", inlineContainer, BODY, null));
        registerDefault(byCode, byName, new Element(DIALOG, "DIALOG", blockSpecial, BODY, CLOSES_BLOCK_WITH_P));
        registerDefault(byCode, byName, new Element(DIR, "DIR", blockSpecial, BODY, CLOSES_BLOCK_WITH_P));
        registerDefault(byCode, byName, new Element(DIV, "DIV", blockSpecial, BODY, CLOSES_BLOCK_WITH_P));
        registerDefault(byCode, byName, new Element(DL, "DL", blockSpecial, BODY, CLOSES_BLOCK_WITH_P));
        registerDefault(byCode, byName, new Element(DT, "DT", blockSpecial, BODY, CLOSES_DD_DT));
        registerDefault(byCode, byName, new Element(EM, "EM", inlineFmt, BODY, null));
        registerDefault(byCode, byName, new Element(EMBED, "EMBED", emptySpecial, BODY, null));
        registerDefault(byCode, byName, new Element(FIELDSET, "FIELDSET", blockSpecial, BODY, CLOSES_BLOCK_WITH_P));
        registerDefault(byCode, byName, new Element(FIGCAPTION, "FIGCAPTION", blockSpecial, BODY, CLOSES_BLOCK_WITH_P));
        registerDefault(byCode, byName, new Element(FIGURE, "FIGURE", blockSpecial, BODY, CLOSES_BLOCK_WITH_P));
        registerDefault(byCode, byName, new Element(FONT, "FONT", inlineFmt, BODY, null));
        registerDefault(byCode, byName, new Element(FOOTER, "FOOTER", blockSpecial, BODY, CLOSES_BLOCK_WITH_P));
        registerDefault(byCode, byName, new Element(FORM, "FORM", blockSpecial, BODY, CLOSES_BLOCK_WITH_P));
        registerDefault(byCode, byName, new Element(FRAME, "FRAME", emptySpecial, FRAMESET, null));
        registerDefault(byCode, byName,
                new Element(FRAMESET, "FRAMESET", container | Element.HTML5_SPECIAL, HTML, CLOSES_HEAD_CONTENT));
        registerDefault(byCode, byName, new Element(H1, "H1", blockSpecial, BODY, CLOSES_HEADING));
        registerDefault(byCode, byName, new Element(H2, "H2", blockSpecial, BODY, CLOSES_HEADING));
        registerDefault(byCode, byName, new Element(H3, "H3", blockSpecial, BODY, CLOSES_HEADING));
        registerDefault(byCode, byName, new Element(H4, "H4", blockSpecial, BODY, CLOSES_HEADING));
        registerDefault(byCode, byName, new Element(H5, "H5", blockSpecial, BODY, CLOSES_HEADING));
        registerDefault(byCode, byName, new Element(H6, "H6", blockSpecial, BODY, CLOSES_HEADING));
        registerDefault(byCode, byName, new Element(HEAD, "HEAD", Element.HTML5_SPECIAL, HTML, null));
        registerDefault(byCode, byName, new Element(HEADER, "HEADER", blockSpecial, BODY, CLOSES_BLOCK_WITH_P));
        registerDefault(byCode, byName, new Element(HGROUP, "HGROUP", blockSpecial, BODY, CLOSES_BLOCK_WITH_P));
        registerDefault(byCode, byName, new Element(HR, "HR", emptySpecial, BODY, CLOSES_BLOCK_WITH_P));
        registerDefault(byCode, byName, new Element(HTML, "HTML", Element.HTML5_SPECIAL, (short) -1, null));
        registerDefault(byCode, byName, new Element(I, "I", inlineFmt, BODY, null));
        registerDefault(byCode, byName, new Element(IFRAME, "IFRAME", special | Element.HTML5_SPECIAL, BODY, null));
        registerDefault(byCode, byName, new Element(IMAGE, "IMAGE", emptySpecial, BODY, null));
        registerDefault(byCode, byName, new Element(IMG, "IMG", emptySpecial, BODY, null));
        registerDefault(byCode, byName, new Element(INPUT, "INPUT", emptySpecial, BODY, null));
        registerDefault(byCode, byName, new Element(INS, "INS", inlineContainer, BODY, null));
        registerDefault(byCode, byName, new Element(KBD, "KBD", inlineContainer, BODY, null));
        registerDefault(byCode, byName, new Element(KEYGEN, "KEYGEN", emptySpecial, BODY, null));
        registerDefault(byCode, byName, new Element(LABEL, "LABEL", inlineContainer, BODY, null));
        registerDefault(byCode, byName, new Element(LEGEND, "LEGEND", inlineContainer, BODY, null));
        registerDefault(byCode, byName, new Element(LI, "LI", blockSpecial, BODY, CLOSES_LI));
        registerDefault(byCode, byName, new Element(LINK, "LINK", emptySpecial, HEAD, null));
        registerDefault(byCode, byName, new Element(LISTING, "LISTING", blockSpecial, BODY, CLOSES_BLOCK_WITH_P));
        registerDefault(byCode, byName, new Element(MAIN, "MAIN", blockSpecial, BODY, CLOSES_BLOCK_WITH_P));
        registerDefault(byCode, byName, new Element(MAP, "MAP", inlineContainer, BODY, null));
        registerDefault(byCode, byName, new Element(MARK, "MARK", inlineContainer, BODY, null));
        registerDefault(byCode, byName, new Element(MARQUEE, "MARQUEE", blockSpecial, BODY, null));
        registerDefault(byCode, byName, new Element(MENU, "MENU", blockSpecial, BODY, CLOSES_BLOCK_WITH_P));
        registerDefault(byCode, byName, new Element(META, "META", emptySpecial, HEAD, null));
        registerDefault(byCode, byName, new Element(METER, "METER", inlineContainer, BODY, null));
        registerDefault(byCode, byName, new Element(NAV, "NAV", blockSpecial, BODY, CLOSES_BLOCK_WITH_P));
        registerDefault(byCode, byName, new Element(NOBR, "NOBR", inlineFmt, BODY, new short[] {NOBR}));
        registerDefault(byCode, byName, new Element(NOEMBED, "NOEMBED", special | Element.HTML5_SPECIAL, BODY, null));
        registerDefault(byCode, byName, new Element(NOFRAMES, "NOFRAMES", special | Element.HTML5_SPECIAL,
                new short[] {HEAD, BODY}, null));
        registerDefault(byCode, byName, new Element(NOSCRIPT, "NOSCRIPT", special | Element.HTML5_SPECIAL,
                new short[] {HEAD, BODY}, null));
        registerDefault(byCode, byName, new Element(OBJECT, "OBJECT", container | Element.HTML5_SPECIAL,
                new short[] {HEAD, BODY}, null));
        registerDefault(byCode, byName, new Element(OL, "OL", blockSpecial, BODY, CLOSES_BLOCK_WITH_P));
        registerDefault(byCode, byName, new Element(OPTGROUP, "OPTGROUP", container, BODY, CLOSES_OPTGROUP));
        registerDefault(byCode, byName, new Element(OPTION, "OPTION", container, BODY, CLOSES_OPTION));
        registerDefault(byCode, byName, new Element(OUTPUT, "OUTPUT", inlineContainer, BODY, null));
        registerDefault(byCode, byName, new Element(P, "P", blockSpecial, BODY, CLOSES_BLOCK_WITH_P));
        registerDefault(byCode, byName, new Element(PARAM, "PARAM", emptySpecial, BODY, null));
        registerDefault(byCode, byName, new Element(PICTURE, "PICTURE", container, BODY, null));
        registerDefault(byCode, byName,
                new Element(PLAINTEXT, "PLAINTEXT", special | Element.HTML5_SPECIAL, BODY, CLOSES_BLOCK_WITH_P));
        registerDefault(byCode, byName, new Element(PRE, "PRE", blockSpecial, BODY, CLOSES_BLOCK_WITH_P));
        registerDefault(byCode, byName, new Element(PROGRESS, "PROGRESS", inlineContainer, BODY, null));
        registerDefault(byCode, byName, new Element(Q, "Q", inlineContainer, BODY, null));
        registerDefault(byCode, byName, new Element(RB, "RB", inlineContainer, BODY, CLOSES_RUBY));
        registerDefault(byCode, byName, new Element(RBC, "RBC", inlineContainer, BODY, null));
        registerDefault(byCode, byName, new Element(RP, "RP", inlineContainer, BODY, CLOSES_RUBY));
        registerDefault(byCode, byName, new Element(RT, "RT", inlineContainer, BODY, CLOSES_RUBY));
        registerDefault(byCode, byName, new Element(RTC, "RTC", inlineContainer, BODY, new short[] {RB, RP, RT, RTC}));
        registerDefault(byCode, byName, new Element(RUBY, "RUBY", inlineContainer, BODY, null));
        registerDefault(byCode, byName, new Element(S, "S", inlineFmt, BODY, null));
        registerDefault(byCode, byName, new Element(SAMP, "SAMP", inlineContainer, BODY, null));
        registerDefault(byCode, byName, new Element(SCRIPT, "SCRIPT", special | scriptSupp | Element.HTML5_SPECIAL,
                new short[] {HEAD, BODY}, null));
        registerDefault(byCode, byName, new Element(SECTION, "SECTION", blockSpecial, BODY, CLOSES_BLOCK_WITH_P));
        registerDefault(byCode, byName, new Element(SELECT, "SELECT", container | Element.HTML5_SPECIAL, BODY, null));
        registerDefault(byCode, byName, new Element(SLOT, "SLOT", inlineContainer, BODY, null));
        registerDefault(byCode, byName, new Element(SMALL, "SMALL", inlineFmt, BODY, null));
        registerDefault(byCode, byName, new Element(SOURCE, "SOURCE", emptySpecial, BODY, null));
        registerDefault(byCode, byName, new Element(SPAN, "SPAN", inlineContainer, BODY, null));
        registerDefault(byCode, byName, new Element(STRIKE, "STRIKE", inlineFmt, BODY, null));
        registerDefault(byCode, byName, new Element(STRONG, "STRONG", inlineFmt, BODY, null));
        registerDefault(byCode, byName, new Element(STYLE, "STYLE", special | Element.HTML5_SPECIAL,
                new short[] {HEAD, BODY}, null));
        registerDefault(byCode, byName, new Element(SUB, "SUB", inlineContainer, BODY, null));
        registerDefault(byCode, byName, new Element(SUMMARY, "SUMMARY", blockSpecial, BODY, CLOSES_BLOCK_WITH_P));
        registerDefault(byCode, byName, new Element(SUP, "SUP", inlineContainer, BODY, null));
        registerDefault(byCode, byName, new Element(SVG, "SVG", container, BODY, null));
        registerDefault(byCode, byName,
                new Element(TABLE, "TABLE", block | container | Element.HTML5_SPECIAL, BODY, CLOSES_BLOCK_WITH_P));
        registerDefault(byCode, byName, new Element(TBODY, "TBODY", container | Element.HTML5_SPECIAL, TABLE,
                TABLE, CLOSES_TABLE_SECTION));
        registerDefault(byCode, byName,
                new Element(TD, "TD", container | Element.HTML5_SPECIAL, TR, TABLE, CLOSES_CELL));
        registerDefault(byCode, byName,
                new Element(TEMPLATE, "TEMPLATE", container | scriptSupp | Element.HTML5_SPECIAL,
                new short[] {HEAD, BODY}, null));
        registerDefault(byCode, byName, new Element(TEXTAREA, "TEXTAREA", special | Element.HTML5_SPECIAL, BODY, null));
        registerDefault(byCode, byName, new Element(TFOOT, "TFOOT", container | Element.HTML5_SPECIAL, TABLE,
                TABLE, CLOSES_TABLE_SECTION));
        registerDefault(byCode, byName,
                new Element(TH, "TH", container | Element.HTML5_SPECIAL, TR, TABLE, CLOSES_CELL));
        registerDefault(byCode, byName, new Element(THEAD, "THEAD", container | Element.HTML5_SPECIAL, TABLE,
                TABLE, CLOSES_TABLE_SECTION));
        registerDefault(byCode, byName, new Element(TIME, "TIME", inlineContainer, BODY, null));
        registerDefault(byCode, byName, new Element(TITLE, "TITLE", special | Element.HTML5_SPECIAL,
                new short[] {HEAD, BODY}, null));
        registerDefault(byCode, byName,
                new Element(TR, "TR", container | Element.HTML5_SPECIAL, TBODY, TABLE, CLOSES_TR));
        registerDefault(byCode, byName, new Element(TRACK, "TRACK", emptySpecial, BODY, null));
        registerDefault(byCode, byName, new Element(TT, "TT", inlineFmt, BODY, null));
        registerDefault(byCode, byName, new Element(U, "U", inlineFmt, BODY, null));
        registerDefault(byCode, byName, new Element(UL, "UL", blockSpecial, BODY, CLOSES_BLOCK_WITH_P));
        registerDefault(byCode, byName, new Element(VAR, "VAR", inlineContainer, BODY, null));
        registerDefault(byCode, byName, new Element(VIDEO, "VIDEO", container, BODY, null));
        registerDefault(byCode, byName, new Element(WBR, "WBR", emptySpecial, BODY, null));
        registerDefault(byCode, byName,
                new Element(XMP, "XMP", special | Element.HTML5_SPECIAL, BODY, CLOSES_BLOCK_WITH_P));
        registerDefault(byCode, byName, noSuchElement);

        // Resolve parentCode references into Element[] arrays and O(1) bitsets.
        for (final Element el : byCode) {
            if (el != null && el.parentCodes_ != null) {
                el.parent = new Element[el.parentCodes_.length];
                for (int i = 0; i < el.parentCodes_.length; i++) {
                    final short code = el.parentCodes_[i];
                    if (code >= 0 && code < byCode.length) {
                        el.parent[i] = byCode[code];
                        el.setParentBit(code);
                    }
                }
            }
        }
    }

    /**
     * Registers or overrides an element definition (triggers copy-on-write on first mutation).
     *
     * @param element element descriptor to register
     */
    public void setElement(final Element element) {
        if (shared_) {
            final Element[] detached = new Element[elementsByCode_.length];
            final FastHashMap<String, Element> copy = new FastHashMap<>(512, 0.5f);
            for (int i = 0; i < elementsByCode_.length; i++) {
                final Element existing = elementsByCode_[i];
                if (existing != null) {
                    final Element cloned = existing.copyDescriptor();
                    detached[i] = cloned;
                    if (cloned.lowercaseName != null && !cloned.lowercaseName.isEmpty()) {
                        copy.put(cloned.lowercaseName, cloned);
                    }
                    if (cloned.name != null && !cloned.name.isEmpty()
                            && !cloned.name.equals(cloned.lowercaseName)) {
                        copy.put(cloned.name, cloned);
                    }
                }
            }
            elementsByCode_ = detached;
            elementsByName_ = copy;
            shared_ = false;
        }
        // Avoid mutating a shared default Element descriptor in place if caller passed one in.
        Element target = element;
        if (element.code >= 0 && element.code < DEFAULT_BY_CODE.length
                && DEFAULT_BY_CODE[element.code] == element) {
            target = element.copyDescriptor();
        }
        if (target.code >= 0 && target.code < elementsByCode_.length) {
            final Element previous = elementsByCode_[target.code];
            if (previous != null) {
                if (previous.lowercaseName != null && !previous.lowercaseName.isEmpty()
                        && !previous.lowercaseName.equals(target.lowercaseName)) {
                    elementsByName_.remove(previous.lowercaseName);
                }
                if (previous.name != null && !previous.name.isEmpty()
                        && !previous.name.equals(target.name)
                        && !previous.name.equals(target.lowercaseName)) {
                    elementsByName_.remove(previous.name);
                }
            }
            elementsByCode_[target.code] = target;
        }
        if (target.lowercaseName != null && !target.lowercaseName.isEmpty()) {
            elementsByName_.put(target.lowercaseName, target);
        }
        if (target.name != null && !target.name.isEmpty() && !target.name.equals(target.lowercaseName)) {
            elementsByName_.put(target.name, target);
        }
        // Rebuild parent Element[] references across the detached catalog so overriding a parent
        // (such as BODY, TABLE, or TR) updates every child element's parent graph consistently.
        for (final Element el : elementsByCode_) {
            if (el != null && el.parentCodes_ != null) {
                el.parent = new Element[el.parentCodes_.length];
                el.clearParentBits();
                for (int i = 0; i < el.parentCodes_.length; i++) {
                    final short code = el.parentCodes_[i];
                    if (code >= 0 && code < elementsByCode_.length && elementsByCode_[code] != null) {
                        el.parent[i] = elementsByCode_[code];
                        el.setParentBit(code);
                    }
                }
            }
        }
        if (target.code < 0 || target.code >= elementsByCode_.length) {
            if (target.parentCodes_ != null) {
                target.parent = new Element[target.parentCodes_.length];
                target.clearParentBits();
                for (int i = 0; i < target.parentCodes_.length; i++) {
                    final short code = target.parentCodes_[i];
                    if (code >= 0 && code < elementsByCode_.length && elementsByCode_[code] != null) {
                        target.parent[i] = elementsByCode_[code];
                        target.setParentBit(code);
                    }
                }
            }
        }
    }

    static Element defaultElementByCode(final short code) {
        return code >= 0 && code < DEFAULT_BY_CODE.length ? DEFAULT_BY_CODE[code] : null;
    }

    @Override
    public final Element getElement(final String ename) {
        return getElement(ename, NO_SUCH_ELEMENT);
    }

    @Override
    public final Element getElement(final String ename, final Element defaultElement) {
        if (ename == null || ename.isEmpty()) {
            return defaultElement;
        }
        Element el = elementsByName_.get(ename);
        if (el != null) {
            return el;
        }
        final String lower = toLowerAsciiFast(ename);
        if (lower != ename) {
            el = elementsByName_.get(lower);
            if (el != null) {
                return el;
            }
        }
        return defaultElement;
    }

    @Override
    public final Element getElementLC(final String enameLC, final Element defaultElement) {
        if (enameLC == null || enameLC.isEmpty()) {
            return defaultElement;
        }
        final Element el = elementsByName_.get(enameLC);
        return el != null ? el : defaultElement;
    }

    private static String toLowerAsciiFast(final String s) {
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

    /**
     * Metadata descriptor for a single HTML element type. Precomputes three-word {@code long}
     * bitsets for {@link #closes(short)} and {@link #isParent(Element)} so hot-path checks compile
     * to a single shift and bit-test.
     */
    public static class Element {

        public static final int INLINE = 0x01;
        public static final int BLOCK = 0x02;
        public static final int EMPTY = 0x04;
        public static final int CONTAINER = 0x08;
        public static final int SPECIAL = 0x10;
        public static final int SCRIPT_SUPPORTING = 0x20;
        public static final int FORMATTING = 0x40;
        public static final int HTML5_SPECIAL = 0x80;

        public final short code;
        public final String name;
        public final String lowercaseName;
        public final int flags;
        public Element[] parent;
        public final short bounds;
        public final short[] closes;
        short[] parentCodes_;

        // Bitsets covering element codes 0..191 (ELEMENT_COUNT == 138).
        private long closes0_;
        private long closes1_;
        private long closes2_;
        private long parent0_;
        private long parent1_;
        private long parent2_;

        public Element(final short code, final String name, final int flags,
                final short parent, final short[] closes) {
            this(code, name, flags, parent >= 0 ? new short[] {parent} : null, (short) -1, closes);
        }

        public Element(final short code, final String name, final int flags,
                final short parent, final short bounds, final short[] closes) {
            this(code, name, flags, parent >= 0 ? new short[] {parent} : null, bounds, closes);
        }

        public Element(final short code, final String name, final int flags,
                final short[] parents, final short[] closes) {
            this(code, name, flags, parents, (short) -1, closes);
        }

        public Element(final short code, final String name, final int flags,
                final short[] parents, final short bounds, final short[] closes) {
            this.code = code;
            this.name = name;
            this.lowercaseName = name != null ? name.toLowerCase(Locale.ROOT) : "";
            this.flags = flags;
            this.parentCodes_ = parents;
            this.bounds = bounds;
            this.closes = closes;
            if (closes != null) {
                for (final short c : closes) {
                    setClosesBit(c);
                }
            }
            if (parents != null) {
                for (final short p : parents) {
                    setParentBit(p);
                }
            }
        }

        private void setClosesBit(final short c) {
            if (c >= 0 && c < 64) {
                closes0_ |= 1L << c;
            }
            else if (c < 128) {
                closes1_ |= 1L << (c - 64);
            }
            else if (c < 192) {
                closes2_ |= 1L << (c - 128);
            }
        }

        void clearParentBits() {
            parent0_ = 0L;
            parent1_ = 0L;
            parent2_ = 0L;
        }

        void setParentBit(final short p) {
            if (p >= 0 && p < 64) {
                parent0_ |= 1L << p;
            }
            else if (p < 128) {
                parent1_ |= 1L << (p - 64);
            }
            else if (p < 192) {
                parent2_ |= 1L << (p - 128);
            }
        }

        public final boolean isInline() {
            return (flags & INLINE) != 0;
        }

        public final boolean isBlock() {
            return (flags & BLOCK) != 0;
        }

        public final boolean isEmpty() {
            return (flags & EMPTY) != 0;
        }

        public final boolean isContainer() {
            return (flags & CONTAINER) != 0;
        }

        public final boolean isSpecial() {
            return (flags & SPECIAL) != 0;
        }

        public final boolean isScriptSupporting() {
            return (flags & SCRIPT_SUPPORTING) != 0;
        }

        public final boolean isFormatting() {
            return (flags & FORMATTING) != 0;
        }

        public boolean isHtml5Special() {
            return (flags & HTML5_SPECIAL) != 0;
        }

        public boolean closes(final short tag) {
            if (tag < 0) {
                return false;
            }
            if (tag < 64) {
                return (closes0_ & (1L << tag)) != 0;
            }
            if (tag < 128) {
                return (closes1_ & (1L << (tag - 64))) != 0;
            }
            if (tag < 192) {
                return (closes2_ & (1L << (tag - 128))) != 0;
            }
            if (closes != null) {
                for (final short c : closes) {
                    if (c == tag) {
                        return true;
                    }
                }
            }
            return false;
        }

        @Override
        public int hashCode() {
            return name != null ? name.hashCode() : 0;
        }

        @Override
        public boolean equals(final Object o) {
            if (this == o) {
                return true;
            }
            if (!(o instanceof Element other)) {
                return false;
            }
            return code == other.code && Arrays.equals(parentCodes_, other.parentCodes_)
                    && (name != null ? name.equals(other.name) : other.name == null);
        }

        @Override
        public String toString() {
            return "Element[code=" + code + ", name=" + name + "]";
        }

        Element copyDescriptor() {
            return new Element(code, name, flags,
                    parentCodes_ != null ? parentCodes_.clone() : null,
                    bounds,
                    closes != null ? closes.clone() : null);
        }

        public boolean isParent(final Element element) {
            if (element == null || parent == null) {
                return false;
            }
            final short c = element.code;
            if (c >= 0 && c < 64) {
                return (parent0_ & (1L << c)) != 0;
            }
            if (c >= 64 && c < 128) {
                return (parent1_ & (1L << (c - 64))) != 0;
            }
            if (c >= 128 && c < 192) {
                return (parent2_ & (1L << (c - 128))) != 0;
            }
            for (final Element p : parent) {
                if (p == element) {
                    return true;
                }
            }
            return false;
        }
    }

    /**
     * Per-parse caching wrapper around a shared {@link HTMLElements} instance.
     */
    public static class HTMLElementsWithCache implements HTMLElementsProvider {
        private static final Element MISS = new Element(UNKNOWN, "", 0, (short) -1, null);
        private static final int MAX_CACHE_SIZE = 4096;

        private final HTMLElements elements_;
        private final FastHashMap<String, Element> cache_ = new FastHashMap<>(64, 0.5f);

        public HTMLElementsWithCache(final HTMLElements elements) {
            elements_ = elements;
        }

        @Override
        public Element getElement(final String ename) {
            return getElement(ename, elements_.NO_SUCH_ELEMENT);
        }

        @Override
        public Element getElement(final String ename, final Element defaultElement) {
            if (ename == null || ename.isEmpty()) {
                return defaultElement;
            }
            final Element cached = cache_.get(ename);
            if (cached != null) {
                return cached == MISS ? defaultElement : cached;
            }
            final Element resolved = elements_.getElement(ename, null);
            if (cache_.size() >= MAX_CACHE_SIZE) {
                cache_.clear();
            }
            cache_.put(ename, resolved != null ? resolved : MISS);
            return resolved != null ? resolved : defaultElement;
        }

        @Override
        public Element getElementLC(final String enameLC, final Element defaultElement) {
            if (enameLC == null || enameLC.isEmpty()) {
                return defaultElement;
            }
            final Element cached = cache_.get(enameLC);
            if (cached != null) {
                return cached == MISS ? defaultElement : cached;
            }
            final Element resolved = elements_.getElementLC(enameLC, null);
            if (cache_.size() >= MAX_CACHE_SIZE) {
                cache_.clear();
            }
            cache_.put(enameLC, resolved != null ? resolved : MISS);
            return resolved != null ? resolved : defaultElement;
        }
    }
}
