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
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.io.ByteArrayInputStream;
import java.io.IOException;
import java.io.InputStream;
import java.io.StringReader;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.List;

import org.htmlunit.cyberneko.filters.DefaultFilter;
import org.htmlunit.cyberneko.html.dom.HTMLDocumentImpl;
import org.htmlunit.cyberneko.parsers.DOMParser;
import org.htmlunit.cyberneko.parsers.SAXParser;
import org.htmlunit.cyberneko.xerces.dom.DocumentImpl;
import org.htmlunit.cyberneko.xerces.xni.Augmentations;
import org.htmlunit.cyberneko.xerces.xni.QName;
import org.htmlunit.cyberneko.xerces.xni.XMLAttributes;
import org.htmlunit.cyberneko.xerces.xni.parser.XMLDocumentFilter;
import org.htmlunit.cyberneko.xerces.xni.parser.XMLInputSource;
import org.junit.jupiter.api.Test;
import org.w3c.dom.Element;
import org.xml.sax.InputSource;

/**
 * Regression tests for stream/resource leak prevention, DOM identifier retention, and algorithmic DoS bounds.
 *
 * @author Ronald Brill
 */
public class ResourceLeakAndDosRegressionTest {

    private static final class CloseTrackingInputStream extends ByteArrayInputStream {
        private boolean closed_;

        CloseTrackingInputStream(final byte[] data) {
            super(data);
        }

        @Override
        public void close() throws IOException {
            closed_ = true;
            super.close();
        }

        boolean isClosed() {
            return closed_;
        }
    }

    @Test
    public void evaluateInputSourceFailureDoesNotCloseOuterEntityStream() throws Exception {
        final byte[] outerBytes = "<html><body><script>write()</script><p id='after'>alive</p></body></html>"
                .getBytes(StandardCharsets.UTF_8);
        final CloseTrackingInputStream outerStream = new CloseTrackingInputStream(outerBytes);

        final HTMLConfiguration config = new HTMLConfiguration();
        final List<String> pIds = new ArrayList<>();
        final boolean[] sawOuterOpenDuringFailure = {false};

        final XMLDocumentFilter filter = new DefaultFilter() {
            @Override
            public void endElement(final QName element, final Augmentations augs) {
                super.endElement(element, augs);
                if ("script".equalsIgnoreCase(element.getRawname())) {
                    final InputStream brokenStream = new InputStream() {
                        @Override
                        public int read() throws IOException {
                            throw new IOException("simulated injected stream failure");
                        }
                    };
                    config.evaluateInputSource(new XMLInputSource(null, null, null, brokenStream, "UTF-8"));
                    sawOuterOpenDuringFailure[0] = !outerStream.isClosed();
                }
            }

            @Override
            public void startElement(final QName element, final XMLAttributes attrs, final Augmentations augs) {
                if ("p".equalsIgnoreCase(element.getRawname()) && attrs != null) {
                    pIds.add(attrs.getValue("id"));
                }
                super.startElement(element, attrs, augs);
            }
        };
        config.setProperty("http://cyberneko.org/html/properties/filters", new XMLDocumentFilter[] {filter});
        config.parse(new XMLInputSource(null, null, null, outerStream, "UTF-8"));

        assertTrue(sawOuterOpenDuringFailure[0], "Outer stream must remain open while outer parse continues");
        assertEquals(List.of("after"), pIds);
        assertTrue(outerStream.isClosed(), "Outer stream must be closed once outer parse completes");
    }

    @Test
    public void streamClosedOnReplacementCharsetAndMetaSwitchAndAbortedPullParse() throws Exception {
        // 1. Direct replacement encoding on input source
        final CloseTrackingInputStream replacementStream =
                new CloseTrackingInputStream("<p>ignored</p>".getBytes(StandardCharsets.UTF_8));
        final SAXParser parser = new SAXParser();
        parser.parse(new XMLInputSource(null, null, null, replacementStream, "HZ-GB-2312"));
        assertTrue(replacementStream.isClosed());

        // 2. Mid-stream <meta charset="replacement"> switch
        final CloseTrackingInputStream metaReplacementStream = new CloseTrackingInputStream(
                "<html><head><meta charset='ISO-2022-KR'></head><body>hi</body></html>"
                        .getBytes(StandardCharsets.ISO_8859_1));
        parser.parse(new XMLInputSource(null, null, null, metaReplacementStream, null));
        assertTrue(metaReplacementStream.isClosed());

        // 3. Aborted pull-parse cleaned up via reset()/cleanup()
        final byte[] largeHtml = ("<html><body>" + "<p>chunk</p>".repeat(1_000) + "</body></html>")
                .getBytes(StandardCharsets.UTF_8);
        final CloseTrackingInputStream pullStream = new CloseTrackingInputStream(largeHtml);
        final HTMLConfiguration pullConfig = new HTMLConfiguration();
        pullConfig.setInputSource(new XMLInputSource(null, null, null, pullStream, "UTF-8"));
        assertTrue(pullConfig.parse(false));
        assertFalse(pullStream.isClosed());
        pullConfig.cleanup();
        assertTrue(pullStream.isClosed());
    }

    @Test
    public void preBodyWhitespaceAndAfterHeadCommentsAreBounded() throws Exception {
        final String bigPreBody = " ".repeat(100_000) + "<html><head></head>"
                + "<!--c-->".repeat(1_200) + "<body><div id='ok'>done</div></body></html>";
        final DOMParser dom = new DOMParser(HTMLDocumentImpl.class);
        dom.parse(new InputSource(new StringReader(bigPreBody)));
        final HTMLDocumentImpl doc = (HTMLDocumentImpl) dom.getDocument();
        assertNotNull(doc.getElementById("ok"));
        assertEquals("done", doc.getElementById("ok").getTextContent());
    }

    @Test
    public void hugeLeadingZeroNumericEntityStaysBoundedInTextAndAttribute() throws Exception {
        final String zeros = "0".repeat(100_000);
        final String html = "<div title='&#" + zeros + "65;'>&#x" + zeros + "42;</div>";
        final DOMParser dom = new DOMParser(HTMLDocumentImpl.class);
        dom.parse(new XMLInputSource(null, null, null,
                new ByteArrayInputStream(html.getBytes(StandardCharsets.UTF_8)), "UTF-8"));
        final HTMLDocumentImpl doc = (HTMLDocumentImpl) dom.getDocument();
        final Element div = (Element) doc.getElementsByTagName("div").item(0);
        assertEquals("A", div.getAttribute("title"));
        assertEquals("B", div.getTextContent());
    }

    @Test
    public void incrementalScriptCreatedDocumentRunsInLinearTimeAndFlushesTrailingInput() throws Exception {
        final HTMLConfiguration config = new HTMLConfiguration();
        final int[] pCount = {0};
        final StringBuilder text = new StringBuilder();
        config.setDocumentHandler(new DefaultFilter() {
            @Override
            public void startElement(final QName element, final XMLAttributes attrs, final Augmentations augs) {
                if ("p".equalsIgnoreCase(element.getRawname())) {
                    pCount[0]++;
                }
            }

            @Override
            public void characters(final org.htmlunit.cyberneko.xerces.xni.XMLString chars,
                    final Augmentations augs) {
                text.append(chars.toString());
            }
        });

        final long startNs = System.nanoTime();
        final HTMLScanner.IncrementalEvaluation eval = config.startScriptCreatedParser("http://example.com/");
        for (int i = 0; i < 1_500; i++) {
            eval.evaluate("<p>x</p>");
        }
        // Trailing unclosed fragment without closing '>' must still flush on closeScriptCreatedParser().
        eval.evaluate("tail");
        config.closeScriptCreatedParser(eval);
        final long elapsedMs = (System.nanoTime() - startNs) / 1_000_000L;

        assertEquals(1_500, pCount[0]);
        assertTrue(text.toString().endsWith("tail"));
        assertTrue(elapsedMs < 5_000L, "Expected linear-time incremental evaluation, took " + elapsedMs + " ms");
    }

    @Test
    public void detachedAndClonedElementsDoNotLeakOrHijackDocumentGetElementById() {
        final DocumentImpl doc = new DocumentImpl();
        final Element root = doc.createElement("root");
        doc.appendChild(root);

        final Element live = doc.createElement("item");
        live.setAttribute("id", "target");
        live.setIdAttribute("id", true);
        root.appendChild(live);
        assertSame(live, doc.getElementById("target"));

        // Cloning live element and mutating clone's id while detached must not remove or overwrite live entry.
        final Element clone = (Element) live.cloneNode(true);
        clone.setAttribute("id", "other");
        assertSame(live, doc.getElementById("target"));
        assertNull(doc.getElementById("other"));

        clone.setAttribute("id", "target");
        assertSame(live, doc.getElementById("target"));

        // Removing live element from document tree must purge it from getElementById.
        root.removeChild(live);
        assertNull(doc.getElementById("target"));

        // Re-attaching live element restores ID lookup.
        root.appendChild(live);
        assertSame(live, doc.getElementById("target"));
    }
}
