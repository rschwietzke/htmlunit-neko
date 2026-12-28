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
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.io.ByteArrayInputStream;
import java.io.StringReader;
import java.io.StringWriter;
import java.nio.charset.Charset;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.List;

import javax.xml.parsers.SAXParserFactory;

import org.htmlunit.cyberneko.filters.HTMLWriterFilter;
import org.htmlunit.cyberneko.html.dom.HTMLDocumentImpl;
import org.htmlunit.cyberneko.io.PlaybackInputStream;
import org.htmlunit.cyberneko.parsers.DOMParser;
import org.htmlunit.cyberneko.parsers.SAXParser;
import org.htmlunit.cyberneko.sax.helpers.NekoSAXParserFactory;
import org.htmlunit.cyberneko.xerces.xni.parser.XMLDocumentFilter;
import org.htmlunit.cyberneko.xerces.xni.parser.XMLInputSource;
import org.junit.jupiter.api.Test;
import org.w3c.dom.DocumentType;
import org.w3c.dom.Element;
import org.xml.sax.Attributes;
import org.xml.sax.InputSource;
import org.xml.sax.ext.Attributes2;
import org.xml.sax.helpers.DefaultHandler;

/**
 * Regression tests for HTML5 tokenization, {@code <meta>} charset switching, tag balancing,
 * {@link HTMLWriterFilter} XSS escaping, and SAX2 / JAXP compliance.
 *
 * @author Ronald Brill
 */
public class Html5AndSaxStandardsRegressionTest {

    @Test
    public void metaCharsetSwitchingSupportsKoreanCyrillicAndIso2022Jp() throws Exception {
        assertMetaCharsetRoundTrip("windows-949", "\uD55C\uAE00");
        assertMetaCharsetRoundTrip("IBM866", "\u041F\u0440\u0438\u0432\u0435\u0442");
        assertMetaCharsetRoundTrip("ISO-2022-JP", "\u65E5\u672C\u8A9E");
    }

    private static void assertMetaCharsetRoundTrip(final String charsetName, final String payload) throws Exception {
        if (!Charset.isSupported(charsetName)) {
            return;
        }
        final Charset cs = Charset.forName(charsetName);
        final String html = "<html><head><meta charset='" + charsetName + "'></head>"
                + "<body><p id='msg'>" + payload + "</p></body></html>";
        final byte[] bytes = html.getBytes(cs);

        final DOMParser parser = new DOMParser(HTMLDocumentImpl.class);
        parser.parse(new XMLInputSource(null, null, null, new ByteArrayInputStream(bytes), null));
        final HTMLDocumentImpl doc = (HTMLDocumentImpl) parser.getDocument();
        assertEquals(payload, doc.getElementById("msg").getTextContent());
    }

    @Test
    public void metaCharsetSwitchAfterMultiBytePrefixAndQuotedSemicolonsAndInvalidCharset() throws Exception {
        // Multi-byte UTF-8 characters before <meta charset='windows-1252'> must align exact byte offset.
        final byte[] prefix = "<html><head><!-- \u00E4\u00F6\u00FC --><meta http-equiv='Content-Type' "
                .getBytes(StandardCharsets.UTF_8);
        final byte[] rest = ("content=\"text/html; param='a;charset=koi8-r'; charset=windows-1252\">"
                + "</head><body><span id='s'>\u00E9clair</span></body></html>")
                .getBytes(Charset.forName("windows-1252"));
        final byte[] combined = new byte[prefix.length + rest.length];
        System.arraycopy(prefix, 0, combined, 0, prefix.length);
        System.arraycopy(rest, 0, combined, prefix.length, rest.length);

        final DOMParser parser = new DOMParser(HTMLDocumentImpl.class);
        parser.parse(new XMLInputSource(null, null, null, new ByteArrayInputStream(combined), null));
        final HTMLDocumentImpl doc = (HTMLDocumentImpl) parser.getDocument();
        assertEquals("\u00E9clair", doc.getElementById("s").getTextContent());

        // Malformed charset name with illegal characters must never throw IllegalCharsetNameException.
        final byte[] badMeta = "<html><head><meta charset='utf-8;bad!charset'></head><body><p id='p'>ok</p></body>"
                .getBytes(StandardCharsets.UTF_8);
        parser.parse(new XMLInputSource(null, null, null, new ByteArrayInputStream(badMeta), null));
        assertEquals("ok", ((HTMLDocumentImpl) parser.getDocument()).getElementById("p").getTextContent());
    }

    @Test
    public void scriptEscapedCommentsAndUppercaseElementNames() throws Exception {
        final DOMParser parser = new DOMParser(HTMLDocumentImpl.class);
        parser.parse(new XMLInputSource(null, null, null, new StringReader(
                "<html><body>"
                + "<script id='s1'><!--\nvar a = '<script></script>';\n--></script>"
                + "<script id='s2'><!-->\nvar b = 1;\n</script>"
                + "<script id='s3'><!--->\nvar c = 2;\n</script>"
                + "<script id='s4'><!-- x --->\nvar d = 3;\n</script>"
                + "</body></html>"), null));
        final HTMLDocumentImpl doc = (HTMLDocumentImpl) parser.getDocument();
        assertTrue(doc.getElementById("s1").getTextContent().contains("var a = '<script></script>';"));
        assertTrue(doc.getElementById("s2").getTextContent().contains("var b = 1;"));
        assertTrue(doc.getElementById("s3").getTextContent().contains("var c = 2;"));
        assertTrue(doc.getElementById("s4").getTextContent().contains("var d = 3;"));

        final DOMParser upper = new DOMParser(HTMLDocumentImpl.class);
        upper.setProperty("http://cyberneko.org/html/properties/names/elems", "upper");
        upper.parse(new XMLInputSource(null, null, null,
                new StringReader("<SCRIPT id='up'>var x = 7;</SCRIPT><p id='after'>next</p>"), null));
        final HTMLDocumentImpl upperDoc = (HTMLDocumentImpl) upper.getDocument();
        assertEquals("var x = 7;", upperDoc.getElementById("up").getTextContent());
        assertEquals("next", upperDoc.getElementById("after").getTextContent());
    }

    @Test
    public void overlappingFormattingReopenAndNoahsArkLimit() throws Exception {
        final DOMParser parser = new DOMParser(HTMLDocumentImpl.class);
        parser.parse(new XMLInputSource(null, null, null,
                new StringReader("<body><div id='d'><b><i>x</b></i>outside</div></body>"), null));
        final HTMLDocumentImpl doc = (HTMLDocumentImpl) parser.getDocument();
        final Element div = doc.getElementById("d");
        assertEquals(2, div.getChildNodes().getLength());
        assertEquals("b", div.getFirstChild().getNodeName());
        assertEquals("outside", div.getLastChild().getNodeValue());

        // Noah's Ark: 8 nested identical <b class='ark'> tags keep at most 3 active formatting elements.
        final String arkHtml = "<div id='ark'>" + "<b class='ark'>".repeat(8) + "<p>leaf</p></div>";
        parser.parse(new XMLInputSource(null, null, null, new StringReader(arkHtml), null));
        final HTMLDocumentImpl arkDoc = (HTMLDocumentImpl) parser.getDocument();
        final Element p = (Element) arkDoc.getElementsByTagName("p").item(0);
        int bInsideP = 0;
        for (org.w3c.dom.Node n = p.getFirstChild(); n instanceof Element el; n = el.getFirstChild()) {
            if ("B".equalsIgnoreCase(el.getTagName())) {
                bInsideP++;
            }
        }
        assertTrue(bInsideP <= 3, "Expected Noah's Ark limit <= 3 inside <p>, got " + bInsideP);
    }

    @Test
    public void templateScopeBarriersAndForeignObjectSvgDepthRestoration() throws Exception {
        final DOMParser parser = new DOMParser(HTMLDocumentImpl.class);
        parser.parse(new XMLInputSource(null, null, null, new StringReader(
                "<body>"
                + "<div id='outer'><template></div><span id='in'>t</span></template><em id='after'>ok</em></div>"
                + "<svg><foreignObject><div><title>htmlTitle</title></div></foreignObject>"
                + "<title><b id='svgChild'>inSvgTitle</b></title></svg>"
                + "</body>"), null));
        final HTMLDocumentImpl doc = (HTMLDocumentImpl) parser.getDocument();
        final Element outer = doc.getElementById("outer");
        final Element after = doc.getElementById("after");
        assertEquals(outer, after.getParentNode(), "</div> inside <template> must not close outer <div>");
        assertNotNull(doc.getElementById("svgChild"),
                "SVG <title> after </foreignObject> must parse child elements instead of HTML raw text");
    }

    @Test
    public void multilineDoctypePlaybackInputStreamBoundsAndPlainAttributeNumericPrefix() throws Exception {
        final DOMParser parser = new DOMParser(HTMLDocumentImpl.class);
        parser.parse(new XMLInputSource(null, null, null, new StringReader(
                "<!DOCTYPE html PUBLIC \"-//W3C//DTD HTML 4.01//EN\"\n"
                + "  \"http://www.w3.org/TR/html4/strict.dtd\">\n"
                + "<html><body><p id='p'>ok</p></body></html>"), null));
        final HTMLDocumentImpl doc = (HTMLDocumentImpl) parser.getDocument();
        final DocumentType dt = doc.getDoctype();
        assertNotNull(dt);
        assertEquals("-//W3C//DTD HTML 4.01//EN", dt.getPublicId());
        assertEquals("http://www.w3.org/TR/html4/strict.dtd", dt.getSystemId());

        // PLAIN_ATTRIBUTE_VALUES on broken numeric reference &#Z preserves literal "&#Z".
        final DOMParser plainParser = new DOMParser(HTMLDocumentImpl.class);
        plainParser.setFeature(HTMLScanner.PLAIN_ATTRIBUTE_VALUES, true);
        plainParser.parse(new XMLInputSource(null, null, null,
                new StringReader("<div id='d' data-v='prefix&#Zsuffix'></div>"), null));
        assertEquals("prefix&#Zsuffix",
                ((HTMLDocumentImpl) plainParser.getDocument()).getElementById("d").getAttribute("data-v"));

        // PlaybackInputStream bounds validation & small maxPlaybackBytes
        try (PlaybackInputStream pis = new PlaybackInputStream(
                new ByteArrayInputStream(new byte[] {'<', 'p', '>', 'x'}), 2)) {
            final byte[] buf = new byte[4];
            assertThrows(IndexOutOfBoundsException.class, () -> pis.read(buf, -1, 0));
            assertThrows(IndexOutOfBoundsException.class, () -> pis.read(buf, 5, 0));
            final String[] enc = new String[2];
            pis.detectBomEncoding(enc);
            assertNull(enc[0]);
            assertEquals("<p>x", new String(pis.readNBytes(4), StandardCharsets.US_ASCII));
        }

        // HTMLScanner.setDocumentHandler(null) must be permitted by XNI XMLDocumentSource contract.
        final HTMLScanner scanner = new HTMLScanner(new HTMLConfiguration());
        scanner.setDocumentHandler(null);
        assertNull(scanner.getDocumentHandler());
    }

    @Test
    public void htmlWriterFilterEscapesMarkupInsidePrePreventingHtmlInjection() throws Exception {
        final StringWriter out = new StringWriter();
        final HTMLWriterFilter writer = new HTMLWriterFilter(out, "UTF-8", new HTMLElements());
        final SAXParser parser = new SAXParser();
        parser.setProperty("http://cyberneko.org/html/properties/filters", new XMLDocumentFilter[] {writer});
        parser.parse(new InputSource(new StringReader(
                "<html><body><pre>&lt;script&gt;alert(1)&lt;/script&gt;</pre></body></html>")));

        final String serialized = out.toString();
        assertFalse(serialized.contains("<script>"),
                "Decoded markup inside <pre> must be entity-escaped on serialization: " + serialized);
        assertTrue(serialized.contains("&lt;script&gt;"));
    }

    @Test
    public void saxPrefixMappingsAreBalancedAndAttributes2AcceptsEmptyUriAndFactoryPersistsFeatures()
            throws Exception {
        final SAXParser sax = new SAXParser();
        final List<String> events = new ArrayList<>();
        final boolean[] checkedAttrs2 = {false};

        sax.setContentHandler(new DefaultHandler() {
            @Override
            public void startPrefixMapping(final String prefix, final String uri) {
                events.add("+ns:" + prefix + "=" + uri);
            }

            @Override
            public void endPrefixMapping(final String prefix) {
                events.add("-ns:" + prefix);
            }

            @Override
            public void startElement(final String uri, final String localName,
                    final String qName, final Attributes attributes) {
                if ("a".equalsIgnoreCase(localName) && attributes instanceof Attributes2 attrs2) {
                    assertTrue(attrs2.isSpecified("", "href"));
                    assertTrue(attrs2.isSpecified("href"));
                    checkedAttrs2[0] = true;
                }
            }
        });

        sax.parse(new InputSource(new StringReader(
                "<html xmlns='http://www.w3.org/1999/xhtml' xmlns:svg='http://www.w3.org/2000/svg'>"
                + "<body><a href='/ok'>link</a><svg:svg/></body></html>")));

        assertTrue(checkedAttrs2[0]);
        assertFalse(events.contains("-ns:xmlns"));
        assertFalse(events.contains("-ns:xml"));
        assertEquals(List.of(
                "+ns:=http://www.w3.org/1999/xhtml",
                "+ns:svg=http://www.w3.org/2000/svg",
                "-ns:svg",
                "-ns:"), events);

        // NekoSAXParserFactory must persist setFeature and setNamespaceAware into newSAXParser().
        final SAXParserFactory factory = new NekoSAXParserFactory();
        factory.setNamespaceAware(false);
        factory.setFeature("http://cyberneko.org/html/features/scanner/cdata-sections", true);
        final javax.xml.parsers.SAXParser jaxpParser = factory.newSAXParser();
        assertFalse(jaxpParser.isNamespaceAware());
        assertTrue(jaxpParser.getXMLReader().getFeature(
                "http://cyberneko.org/html/features/scanner/cdata-sections"));
    }
}
