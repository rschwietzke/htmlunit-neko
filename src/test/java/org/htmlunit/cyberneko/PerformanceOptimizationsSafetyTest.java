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

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertSame;

import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.io.Reader;
import java.io.StringReader;
import java.nio.charset.Charset;
import java.nio.charset.CodingErrorAction;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.List;

import org.htmlunit.cyberneko.html.dom.HTMLDocumentImpl;
import org.htmlunit.cyberneko.io.PlaybackInputStream;
import org.htmlunit.cyberneko.parsers.DOMFragmentParser;
import org.htmlunit.cyberneko.parsers.DOMParser;
import org.htmlunit.cyberneko.parsers.SAXParser;
import org.htmlunit.cyberneko.xerces.dom.CoreDocumentImpl;
import org.htmlunit.cyberneko.xerces.dom.DOMImplementationImpl;
import org.junit.jupiter.api.Test;
import org.w3c.dom.Attr;
import org.w3c.dom.CDATASection;
import org.w3c.dom.Document;
import org.w3c.dom.DocumentFragment;
import org.w3c.dom.DocumentType;
import org.w3c.dom.Element;
import org.w3c.dom.Node;
import org.xml.sax.Attributes;
import org.xml.sax.InputSource;
import org.xml.sax.helpers.DefaultHandler;

/**
 * Edge-case verification tests for {@link FastCharsetReaders}, inline {@link PlaybackInputStream}
 * BOM probes, scanner dynamic name/attribute-value interning, parser text/CDATA coalescing, SAX
 * namespace stack elision, and compact DOM user-data/attribute-case storage.
 */
public class PerformanceOptimizationsSafetyTest {

    @Test
    public void fastUtf8ReaderMatchesJdkReplacementDecoderAcrossChunkSizes() throws Exception {
        final ByteArrayOutputStream raw = new ByteArrayOutputStream();
        // Valid ASCII, 2-byte, 3-byte, 4-byte supplementary code points, plus Unicode Table 3-7
        // ill-formed sequences (overlongs, lone continuations, UTF-16 surrogates, > U+10FFFF, truncated).
        raw.write("<div>Hello ".getBytes(StandardCharsets.UTF_8));
        raw.write("© € 😀 ".getBytes(StandardCharsets.UTF_8));
        raw.write(new byte[] {(byte) 0x80, '<'});
        raw.write(new byte[] {(byte) 0xC0, (byte) 0xAF, '<'});
        raw.write(new byte[] {(byte) 0xC2, '<'});
        raw.write(new byte[] {(byte) 0xE0, (byte) 0x80, (byte) 0xAF, '<'});
        raw.write(new byte[] {(byte) 0xE2, (byte) 0x82, '<'});
        raw.write(new byte[] {(byte) 0xED, (byte) 0xA0, (byte) 0x80, '<'});
        raw.write(new byte[] {(byte) 0xED, (byte) 0xA0, '<'});
        raw.write(new byte[] {(byte) 0xF0, (byte) 0x80, (byte) 0x80, (byte) 0xAF, '<'});
        raw.write(new byte[] {(byte) 0xF0, (byte) 0x9F, (byte) 0x98, '<'});
        raw.write(new byte[] {(byte) 0xF4, (byte) 0x90, (byte) 0x80, (byte) 0x80, '<'});
        raw.write("</div>".getBytes(StandardCharsets.UTF_8));
        // Truncated 3-byte prefix at EOF
        raw.write(new byte[] {(byte) 0xE2, (byte) 0x82});
        final byte[] data = raw.toByteArray();

        final String expected = decodeWithJdk(data, StandardCharsets.UTF_8);

        for (final int streamStep : new int[] {1, 2, 3, 7, 64, 4096}) {
            for (final int readStep : new int[] {1, 2, 3, 5, 32, 1024}) {
                try (Reader r = FastCharsetReaders.tryCreate(
                        new TrickleInputStream(data, streamStep), "UTF-8", new byte[16])) {
                    assertNotNull(r);
                    assertEquals(expected, readAll(r, readStep),
                            "Mismatch for streamStep=" + streamStep + ", readStep=" + readStep);
                }
            }
        }
    }

    @Test
    public void fastSingleByteReadersMatchJdkAll256ByteValues() throws Exception {
        final byte[] allBytes = new byte[256];
        for (int i = 0; i < 256; i++) {
            allBytes[i] = (byte) i;
        }
        for (final String enc : new String[] {"Cp1252", "Windows-1252", "ISO-8859-1", "ISO-8859-15", "US-ASCII"}) {
            final String expected = decodeWithJdk(allBytes, Charset.forName(enc));
            try (Reader r = FastCharsetReaders.tryCreate(new ByteArrayInputStream(allBytes), enc, new byte[64])) {
                assertNotNull(r, "Expected fast reader for " + enc);
                assertEquals(expected, readAll(r, 17), "Mismatch for " + enc);
            }
        }
    }

    @Test
    public void fastUtf16ReadersMatchJdkAcrossChunkSizesAndSurrogates() throws Exception {
        final String text = "<div>Übersicht € 🚀🔥🧪 東京</div>";
        for (final boolean be : new boolean[] {true, false}) {
            final Charset cs = be ? StandardCharsets.UTF_16BE : StandardCharsets.UTF_16LE;
            final String name = be ? "UnicodeBigUnmarked" : "UnicodeLittleUnmarked";
            final ByteArrayOutputStream raw = new ByteArrayOutputStream();
            raw.write(text.getBytes(cs));
            // Unpaired low surrogate (0xDC00), unpaired high surrogate (0xD800) before '<', and odd EOF byte
            if (be) {
                raw.write(new byte[] {(byte) 0xDC, 0x00, (byte) 0xD8, 0x00, 0x00, '<', 0x41});
            }
            else {
                raw.write(new byte[] {0x00, (byte) 0xDC, 0x00, (byte) 0xD8, '<', 0x00, 0x41});
            }
            final byte[] data = raw.toByteArray();
            final String expected = decodeWithJdk(data, cs);
            for (final int streamStep : new int[] {1, 2, 3, 7, 64}) {
                for (final int readStep : new int[] {1, 2, 5, 32}) {
                    try (Reader r = FastCharsetReaders.tryCreate(
                            new TrickleInputStream(data, streamStep), name, new byte[16])) {
                        assertNotNull(r);
                        assertEquals(expected, readAll(r, readStep),
                                "UTF-16 mismatch be=" + be + " streamStep=" + streamStep + " readStep=" + readStep);
                    }
                }
            }
        }
    }

    @Test
    public void playbackInputStreamZeroMaxBytesPreservesPartialBomProbes() throws Exception {
        // 1, 2, and 3-byte non-BOM sequences with maxPlaybackBytes = 0 (inline probe fields).
        for (final byte[] sample : new byte[][] {
            new byte[] {},
            new byte[] {(byte) 0xEF},
            new byte[] {(byte) 0xEF, (byte) 0xBB},
            new byte[] {(byte) 0xEF, (byte) 0xBB, 'A', 'B', 'C'},
            new byte[] {'<', 'p', '>'}
        }) {
            try (PlaybackInputStream pbis = new PlaybackInputStream(new ByteArrayInputStream(sample), 0)) {
                final String[] enc = new String[2];
                pbis.detectBomEncoding(enc);
                assertNull(enc[0]);
                assertEquals(sample.length, pbis.available());
                final byte[] actual = pbis.readAllBytes();
                assertEquals(sample.length, actual.length);
                for (int i = 0; i < sample.length; i++) {
                    assertEquals(sample[i], actual[i]);
                }
            }
        }
    }

    @Test
    public void dynamicNameCaseFoldingAndAttributeValueInterningDeduplicateStrings() throws Exception {
        final DOMParser parser = new DOMParser(HTMLDocumentImpl.class);
        final StringBuilder html = new StringBuilder("<html><body>");
        for (int i = 0; i < 20; i++) {
            html.append("<x-widget-card DATA-ROLE='primary-badge' data-idx='1' title='repeated-short-value'>")
                .append("item</x-widget-card>");
        }
        html.append("</body></html>");

        parser.parse(new InputSource(new StringReader(html.toString())));
        final Document doc = parser.getDocument();
        final var cards = doc.getElementsByTagName("x-widget-card");
        assertEquals(20, cards.getLength());

        final Element card10 = (Element) cards.item(10);
        final Element card19 = (Element) cards.item(19);
        assertSame(card10.getAttribute("data-role"), card19.getAttribute("data-role"));
        assertSame(card10.getAttribute("data-idx"), card19.getAttribute("data-idx"));
        assertSame(card10.getAttribute("title"), card19.getAttribute("title"));
    }

    @Test
    public void fragmentAndDomParsersCoalesceLargeMultiChunkTextAndCdata() throws Exception {
        final String largeText = "abcd1234".repeat(2500); // 20,000 chars (> 9 scanner chunks)
        final String cdataBody = "xyz987".repeat(1500);   // 9,000 chars

        final HTMLDocumentImpl owner = new HTMLDocumentImpl();
        final DocumentFragment frag = owner.createDocumentFragment();
        final DOMFragmentParser fragParser = new DOMFragmentParser();
        fragParser.setFeature("http://cyberneko.org/html/features/scanner/cdata-sections", true);
        fragParser.parse(new InputSource(new StringReader(
                "<div>" + largeText + "</div><p><![CDATA[" + cdataBody + "]]></p>")), frag);

        final Node div = frag.getFirstChild();
        assertEquals(1, div.getChildNodes().getLength());
        assertEquals(largeText, div.getFirstChild().getNodeValue());

        final Node p = div.getNextSibling();
        assertEquals(1, p.getChildNodes().getLength());
        assertEquals(Node.CDATA_SECTION_NODE, p.getFirstChild().getNodeType());
        assertEquals(cdataBody, p.getFirstChild().getNodeValue());

        final DOMParser domParser = new DOMParser(HTMLDocumentImpl.class);
        domParser.setFeature("http://cyberneko.org/html/features/scanner/cdata-sections", true);
        domParser.parse(new InputSource(new StringReader(
                "<html><body><div>" + largeText + "</div><p><![CDATA[" + cdataBody + "]]></p></body></html>")));
        final Document doc = domParser.getDocument();
        final Element domDiv = (Element) doc.getElementsByTagName("DIV").item(0);
        assertEquals(1, domDiv.getChildNodes().getLength());
        assertEquals(largeText, domDiv.getFirstChild().getNodeValue());
        final Element domP = (Element) doc.getElementsByTagName("P").item(0);
        assertEquals(1, domP.getChildNodes().getLength());
        assertEquals(cdataBody, ((CDATASection) domP.getFirstChild()).getData());
    }

    @Test
    public void saxNamespacePrefixMappingWorksAtDeepNestingAndReusedParses() throws Exception {
        final SAXParser sax = new SAXParser();
        final List<String> events = new ArrayList<>();
        sax.setContentHandler(new DefaultHandler() {
            @Override
            public void startPrefixMapping(final String prefix, final String uri) {
                events.add("+" + prefix + "=" + uri);
            }

            @Override
            public void endPrefixMapping(final String prefix) {
                events.add("-" + prefix);
            }

            @Override
            public void startElement(final String uri, final String localName, final String qName,
                    final Attributes attributes) {
                if ("svg".equalsIgnoreCase(localName)) {
                    events.add("<" + localName + ">");
                }
            }
        });

        final StringBuilder nested = new StringBuilder("<html><body>");
        for (int i = 0; i < 40; i++) {
            nested.append("<div class='lvl'>");
        }
        nested.append("<svg xmlns='http://www.w3.org/2000/svg' xmlns:xlink='http://www.w3.org/1999/xlink'>"
                + "<g class='inner'><path d='M0 0'/></g></svg>");
        for (int i = 0; i < 40; i++) {
            nested.append("</div>");
        }
        nested.append("</body></html>");

        sax.parse(new InputSource(new StringReader(nested.toString())));
        assertEquals(List.of("+=http://www.w3.org/2000/svg", "+xlink=http://www.w3.org/1999/xlink",
                "<svg>", "-xlink", "-"), events);

        events.clear();
        sax.parse(new InputSource(new StringReader("<html><body><p class='plain'>ok</p></body></html>")));
        assertEquals(List.of(), events);
    }

    @Test
    public void compactNodeUserDataSurvivesSubtreeAdoptionAndClearsOnClone() {
        final CoreDocumentImpl doc1 = new CoreDocumentImpl();
        final Element div = doc1.createElement("div");
        final Attr attr = doc1.createAttribute("data-key");
        attr.setValue("v");
        div.setAttributeNode(attr);
        final Node text = doc1.createTextNode("hello");
        div.appendChild(text);

        div.setUserData("u1", "divVal", null);
        attr.setUserData("u2", "attrVal", null);
        text.setUserData("u3", "textVal", null);

        final Node cloned = div.cloneNode(true);
        assertNull(cloned.getUserData("u1"));
        assertNull(cloned.getAttributes().getNamedItem("data-key").getUserData("u2"));
        assertNull(cloned.getFirstChild().getUserData("u3"));

        final CoreDocumentImpl doc2 = new CoreDocumentImpl();
        doc2.adoptNode(div);
        assertSame(doc2, div.getOwnerDocument());
        assertEquals("divVal", div.getUserData("u1"));
        assertEquals("attrVal", div.getAttributeNode("data-key").getUserData("u2"));
        assertEquals("textVal", div.getFirstChild().getUserData("u3"));

        // Removal cleans up flag and entry
        assertEquals("divVal", div.setUserData("u1", null, null));
        assertNull(div.getUserData("u1"));

        // Orphan DocumentType user data migrates when attached to a document
        final DocumentType dt = DOMImplementationImpl.getDOMImplementation()
                .createDocumentType("html", null, null);
        dt.setUserData("dtKey", 42, null);
        assertEquals(42, dt.getUserData("dtKey"));
        final CoreDocumentImpl doc3 = new CoreDocumentImpl(dt);
        assertSame(doc3, dt.getOwnerDocument());
        assertEquals(42, dt.getUserData("dtKey"));
    }

    @Test
    public void htmlElementCaseInsensitiveAttributesHandleLowerAndMixedCaseNames() {
        final HTMLDocumentImpl doc = new HTMLDocumentImpl();
        final Element el = doc.createElement("div");
        // Lowercase attributes in reverse alphabetical order exercise sz==0, sz==1, and binary search
        el.setAttribute("title", "t");
        el.setAttribute("id", "myId");
        el.setAttribute("class", "cls");
        el.setAttribute("z-last", "z");

        assertEquals("myId", el.getAttribute("id"));
        assertEquals("myId", el.getAttribute("ID"));
        assertEquals("", el.getAttribute("missing"));
        assertEquals("", el.getAttribute("MISSING"));

        // Mixed-case attribute node sets HAS_NON_LOWER_NAMES and still resolves case-insensitively
        final Attr camel = doc.createAttribute("viewBox");
        camel.setValue("0 0 10 10");
        el.setAttributeNode(camel);
        assertEquals("0 0 10 10", el.getAttribute("viewbox"));
        assertEquals("0 0 10 10", el.getAttribute("VIEWBOX"));
        assertEquals("0 0 10 10", el.getAttribute("viewBox"));

        final Element cloned = (Element) el.cloneNode(false);
        assertEquals("0 0 10 10", cloned.getAttribute("VIEWBOX"));
    }

    private static String decodeWithJdk(final byte[] bytes, final Charset cs) throws IOException {
        final var decoder = cs.newDecoder()
                .onMalformedInput(CodingErrorAction.REPLACE)
                .onUnmappableCharacter(CodingErrorAction.REPLACE);
        try (Reader r = new InputStreamReader(new ByteArrayInputStream(bytes), decoder)) {
            return readAll(r, 64);
        }
    }

    private static String readAll(final Reader r, final int chunkSize) throws IOException {
        final StringBuilder sb = new StringBuilder();
        final char[] buf = new char[chunkSize];
        int n;
        while ((n = r.read(buf, 0, buf.length)) != -1) {
            sb.append(buf, 0, n);
        }
        return sb.toString();
    }

    private static final class TrickleInputStream extends InputStream {
        private final byte[] data_;
        private final int maxChunk_;
        private int pos_;

        TrickleInputStream(final byte[] data, final int maxChunk) {
            data_ = data;
            maxChunk_ = maxChunk;
        }

        @Override
        public int available() {
            return Math.min(maxChunk_, data_.length - pos_);
        }

        @Override
        public int read() {
            return pos_ < data_.length ? (data_[pos_++] & 0xFF) : -1;
        }

        @Override
        public int read(final byte[] b, final int off, final int len) {
            if (pos_ >= data_.length) {
                return -1;
            }
            final int take = Math.min(Math.min(len, maxChunk_), data_.length - pos_);
            System.arraycopy(data_, pos_, b, off, take);
            pos_ += take;
            return take;
        }
    }
}
