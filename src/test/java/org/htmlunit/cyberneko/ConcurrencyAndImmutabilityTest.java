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
import static org.junit.jupiter.api.Assertions.assertNotEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.io.StringReader;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.concurrent.Callable;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.concurrent.TimeUnit;

import org.htmlunit.cyberneko.filters.DefaultFilter;
import org.htmlunit.cyberneko.filters.NamespaceBinder;
import org.htmlunit.cyberneko.html.dom.HTMLDocumentImpl;
import org.htmlunit.cyberneko.parsers.DOMParser;
import org.htmlunit.cyberneko.parsers.SAXParser;
import org.htmlunit.cyberneko.xerces.util.XMLAttributesImpl;
import org.htmlunit.cyberneko.xerces.util.XMLAttributesImpl.EmptyXMLAttributesImpl;
import org.htmlunit.cyberneko.xerces.xni.Augmentations;
import org.htmlunit.cyberneko.xerces.xni.QName;
import org.htmlunit.cyberneko.xerces.xni.XMLAttributes;
import org.htmlunit.cyberneko.xerces.xni.XMLString;
import org.htmlunit.cyberneko.xerces.xni.parser.XMLDocumentFilter;
import org.htmlunit.cyberneko.xerces.xni.parser.XMLInputSource;
import org.junit.jupiter.api.Test;
import org.xml.sax.Attributes;
import org.xml.sax.InputSource;
import org.xml.sax.helpers.DefaultHandler;

/**
 * Regression tests for multi-threaded parsing isolation and shared singleton immutability.
 *
 * @author Ronald Brill
 */
public class ConcurrencyAndImmutabilityTest {

    @Test
    public void concurrentParsingWithInPlaceQNameMutatingFilter() throws Exception {
        final int threads = 8;
        final int iterations = 40;
        final String sampleHtml = "<!DOCTYPE html><html><head><title>Title</title></head>"
                + "<body><div id='main'><p><b><i>Hello &amp; welcome</i></b></p>"
                + "<a href='/link'>anchor</a><form><input name='q'></form>"
                + "<img src='x.png'><table><tr><td>cell</td></tr></table></div></body></html>";

        final ExecutorService pool = Executors.newFixedThreadPool(threads);
        final CountDownLatch startGate = new CountDownLatch(1);
        final List<Future<Void>> futures = new ArrayList<>();

        for (int t = 0; t < threads; t++) {
            final int threadId = t;
            final Callable<Void> task = () -> {
                startGate.await(10, TimeUnit.SECONDS);
                for (int i = 0; i < iterations; i++) {
                    if ((threadId + i) % 2 == 0) {
                        final SAXParser sax = new SAXParser();
                        final XMLDocumentFilter mutatingFilter = new DefaultFilter() {
                            @Override
                            public void startElement(final QName element, final XMLAttributes attrs,
                                    final Augmentations augs) {
                                final String upper = element.getRawname().toUpperCase(Locale.ROOT);
                                element.setValues("p" + threadId, upper, "p" + threadId + ":" + upper, "urn:test");
                                super.startElement(element, attrs, augs);
                            }
                        };
                        sax.setProperty("http://cyberneko.org/html/properties/filters",
                                new XMLDocumentFilter[] {mutatingFilter});
                        final List<String> seen = new ArrayList<>();
                        sax.setContentHandler(new DefaultHandler() {
                            @Override
                            public void startElement(final String uri, final String localName,
                                    final String qName, final Attributes attributes) {
                                seen.add(qName);
                            }
                        });
                        sax.parse(new InputSource(new StringReader(sampleHtml)));
                        assertTrue(seen.contains("p" + threadId + ":DIV"));
                        assertTrue(seen.contains("p" + threadId + ":TABLE"));
                    }
                    else {
                        final DOMParser dom = new DOMParser(HTMLDocumentImpl.class);
                        dom.parse(new XMLInputSource(null, null, null, new StringReader(sampleHtml), null));
                        final HTMLDocumentImpl doc = (HTMLDocumentImpl) dom.getDocument();
                        assertEquals("Title", doc.getTitle());
                        assertNotNull(doc.getElementById("main"));
                        assertEquals(1, doc.getImages().getLength());
                        assertEquals(1, doc.getLinks().getLength());
                        assertEquals(1, doc.getForms().getLength());
                    }
                }
                return null;
            };
            futures.add(pool.submit(task));
        }

        startGate.countDown();
        pool.shutdown();
        for (final Future<Void> f : futures) {
            f.get(30, TimeUnit.SECONDS);
        }
        assertTrue(pool.awaitTermination(30, TimeUnit.SECONDS));

        // Verify clean standard parser output after heavy QName-mutating concurrent runs.
        final SAXParser clean = new SAXParser();
        final List<String> cleanTags = new ArrayList<>();
        clean.setContentHandler(new DefaultHandler() {
            @Override
            public void startElement(final String uri, final String localName,
                    final String qName, final Attributes attributes) {
                cleanTags.add(qName);
            }
        });
        clean.parse(new InputSource(new StringReader("<div><span>ok</span></div>")));
        assertEquals(List.of("html", "head", "body", "div", "span"),
                cleanTags.stream().map(s -> s.toLowerCase(Locale.ROOT)).toList());

        // Direct subclass/stack inspection of cached Info.qname must also reject in-place mutation.
        final HTMLConfiguration cfg = new HTMLConfiguration();
        final boolean[] checkedImmutableStackQName = {false};
        cfg.setDocumentHandler(new DefaultFilter() {
            @Override
            public void startElement(final QName element, final XMLAttributes attrs, final Augmentations augs) {
                if ("div".equalsIgnoreCase(element.getRawname())) {
                    final HTMLTagBalancer.Info top = cfg.getTagBalancer().fElementStack.peek();
                    assertThrows(UnsupportedOperationException.class,
                            () -> top.qname.setValues("x", "y", "x:y", "urn:x"));
                    checkedImmutableStackQName[0] = true;
                }
            }
        });
        cfg.parse(new XMLInputSource(null, null, null, new StringReader("<div>ok</div>"), null));
        assertTrue(checkedImmutableStackQName[0]);
    }

    @Test
    public void xmlStringEmptySingletonIsImmutableAndOversizedBufferShrinks() {
        assertThrows(UnsupportedOperationException.class, () -> XMLString.EMPTY.append('x'));
        assertThrows(UnsupportedOperationException.class, () -> XMLString.EMPTY.append('x', 'y'));
        assertThrows(UnsupportedOperationException.class, () -> XMLString.EMPTY.append("abc"));
        assertThrows(UnsupportedOperationException.class, () -> XMLString.EMPTY.append(new XMLString("a")));
        assertThrows(UnsupportedOperationException.class,
                () -> XMLString.EMPTY.append(new char[] {'a'}, 0, 1));
        assertThrows(UnsupportedOperationException.class, () -> XMLString.EMPTY.prepend('x'));
        assertThrows(UnsupportedOperationException.class, () -> XMLString.EMPTY.clear());
        assertThrows(UnsupportedOperationException.class, () -> XMLString.EMPTY.clearAndAppend('x'));
        assertThrows(UnsupportedOperationException.class, () -> XMLString.EMPTY.shortenBy(1));
        assertThrows(UnsupportedOperationException.class, () -> XMLString.EMPTY.trimLeading());
        assertThrows(UnsupportedOperationException.class, () -> XMLString.EMPTY.trimTrailing());
        assertThrows(UnsupportedOperationException.class, () -> XMLString.EMPTY.trim());
        assertThrows(UnsupportedOperationException.class, () -> XMLString.EMPTY.trimToContent("<!--", "-->"));
        assertThrows(UnsupportedOperationException.class, () -> XMLString.EMPTY.appendCodePoint(65));
        assertThrows(UnsupportedOperationException.class, () -> XMLString.EMPTY.appendReplacementChar());
        assertThrows(UnsupportedOperationException.class, () -> XMLString.EMPTY.toUpperCase(Locale.ROOT));
        assertThrows(UnsupportedOperationException.class, () -> XMLString.EMPTY.toLowerCase(Locale.ROOT));
        assertEquals(0, XMLString.EMPTY.length());
        assertEquals("", XMLString.EMPTY.toString());

        final XMLString large = new XMLString();
        large.append("x".repeat(100_000));
        assertEquals(100_000, large.length());
        large.clear();
        assertEquals(0, large.length());
        assertTrue(large.capacity() <= 1_024);
        large.append("ok");
        assertEquals("ok", large.toString());
    }

    @Test
    public void emptyXmlAttributesSingletonIsImmutableAndPoolIsCapped() {
        final EmptyXMLAttributesImpl empty = EmptyXMLAttributesImpl.INSTANCE;
        assertEquals(0, empty.getLength());
        empty.getAttributes().add(null);
        assertEquals(0, empty.getLength());
        assertTrue(empty.getAttributes().isEmpty());

        final XMLAttributesImpl attrs = new XMLAttributesImpl();
        for (int i = 0; i < 128; i++) {
            final String name = "a" + i;
            attrs.addAttribute(new QName(null, name, name, null), "CDATA", "v" + i);
        }
        assertEquals(128, attrs.getLength());
        attrs.removeAllAttributes();
        assertEquals(0, attrs.getLength());
        assertTrue(attrs.getAttributes().size() <= 64);
    }

    @Test
    public void htmlElementsSetElementDoesNotMutateSharedDescriptorsAndCacheHandlesMisses() {
        final HTMLElements baseline = new HTMLElements();
        final int baselineFlags = baseline.getElement("div").flags;

        final HTMLElements custom = new HTMLElements();
        custom.setElement(new HTMLElements.Element(HTMLElements.DIV, "DIV",
                HTMLElements.Element.EMPTY, HTMLElements.BODY, null));

        assertEquals(HTMLElements.Element.EMPTY, custom.getElement("div").flags);
        assertEquals(baselineFlags, baseline.getElement("div").flags);
        assertNotEquals(HTMLElements.Element.EMPTY, new HTMLElements().getElement("div").flags);

        final HTMLElements.HTMLElementsWithCache cached = new HTMLElements.HTMLElementsWithCache(baseline);
        assertEquals(HTMLElements.UNKNOWN, cached.getElement("custom-unknown-tag").code);
        assertEquals(HTMLElements.UNKNOWN, cached.getElement("custom-unknown-tag").code);
        for (int i = 0; i < 5_000; i++) {
            assertEquals(HTMLElements.UNKNOWN, cached.getElement("x-miss-" + i).code);
        }
        assertNotNull(cached.getElement("div"));

        assertNull(cached.getElement("missing", null));
        assertNull(cached.getElement("missing", null));
        assertEquals(HTMLElements.UNKNOWN, cached.getElement("missing").code,
                "Cached MISS sentinel must return caller's defaultElement on subsequent calls");
    }

    @Test
    public void namedEntitiesParserTrieIsFrozenAfterConstruction() {
        final HTMLNamedEntitiesParser parser = HTMLNamedEntitiesParser.get();
        final HTMLNamedEntitiesParser.State stateA = parser.lookup('a', null);
        assertNotNull(stateA);
        assertThrows(UnsupportedOperationException.class, () -> stateA.add("evil;", "X"));
    }

    @Test
    public void recognizedFeaturesAndPropertiesReturnDefensiveCopies() {
        final HTMLScanner scanner = new HTMLScanner(new HTMLConfiguration());
        final String[] scannerFeatures = scanner.getRecognizedFeatures();
        final String origScannerFeature = scannerFeatures[0];
        scannerFeatures[0] = "corrupted";
        assertEquals(origScannerFeature, scanner.getRecognizedFeatures()[0]);

        final HTMLTagBalancer balancer = new HTMLTagBalancer(new HTMLConfiguration());
        final String[] balancerProps = balancer.getRecognizedProperties();
        final String origBalancerProp = balancerProps[0];
        balancerProps[0] = "corrupted";
        assertEquals(origBalancerProp, balancer.getRecognizedProperties()[0]);

        final NamespaceBinder binder = new NamespaceBinder(new HTMLConfiguration());
        final String[] binderFeatures = binder.getRecognizedFeatures();
        final String origBinderFeature = binderFeatures[0];
        binderFeatures[0] = "corrupted";
        assertEquals(origBinderFeature, binder.getRecognizedFeatures()[0]);
    }
}
