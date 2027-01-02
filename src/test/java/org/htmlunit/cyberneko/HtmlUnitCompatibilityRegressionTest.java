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
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.io.ByteArrayInputStream;
import java.io.StringReader;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.List;

import org.htmlunit.cyberneko.filters.DefaultFilter;
import org.htmlunit.cyberneko.html.dom.HTMLDocumentImpl;
import org.htmlunit.cyberneko.parsers.DOMParser;
import org.htmlunit.cyberneko.xerces.xni.Augmentations;
import org.htmlunit.cyberneko.xerces.xni.QName;
import org.htmlunit.cyberneko.xerces.xni.XMLAttributes;
import org.htmlunit.cyberneko.xerces.xni.parser.XMLErrorHandler;
import org.htmlunit.cyberneko.xerces.xni.parser.XMLInputSource;
import org.htmlunit.cyberneko.xerces.xni.parser.XMLParseException;
import org.junit.jupiter.api.Test;
import org.w3c.dom.Element;
import org.w3c.dom.Node;
import org.w3c.dom.NodeList;

/**
 * Regression tests for HtmlUnit 5.10.0 compatibility.
 *
 * @author Ronald Brill
 */
public class HtmlUnitCompatibilityRegressionTest {

    private static HTMLDocumentImpl parseHtml(final String html) throws Exception {
        final DOMParser parser = new DOMParser(HTMLDocumentImpl.class);
        parser.parse(new XMLInputSource(null, null, null, new StringReader(html), null));
        return (HTMLDocumentImpl) parser.getDocument();
    }

    @Test
    public void prematureBodyEndBeforeDivCreatesBody() throws Exception {
        final HTMLDocumentImpl doc = parseHtml(
                "<!DOCTYPE html><html><head></head></body><div id='d1'>hello</div></body></html>");
        final Element body = (Element) doc.getElementsByTagName("BODY").item(0);
        assertNotNull(body, "<body> should be created even after premature </body>");
        final Element div = doc.getElementById("d1");
        assertNotNull(div, "<div id='d1'> should be present");
        assertEquals(body, div.getParentNode(), "<div id='d1'> should be inside <body>");
    }

    @Test
    public void prematureBodyEndBeforeScriptCreatesBody() throws Exception {
        final HTMLDocumentImpl doc = parseHtml(
                "<!DOCTYPE html><html></body><script>var x=1;</script></body></html>");
        final Element body = (Element) doc.getElementsByTagName("BODY").item(0);
        assertNotNull(body, "<body> should be created even after premature </body>");
        final Element script = (Element) doc.getElementsByTagName("SCRIPT").item(0);
        assertNotNull(script, "<script> should be present");
    }

    @Test
    public void prematureBodyEndInHeadAllowsBodyCreation() throws Exception {
        final HTMLDocumentImpl doc = parseHtml(
                "<!DOCTYPE html><html><head></body></head><body></body></html>");
        final Node html = doc.getDocumentElement();
        int elementCount = 0;
        final NodeList children = html.getChildNodes();
        for (int i = 0; i < children.getLength(); i++) {
            if (children.item(i).getNodeType() == Node.ELEMENT_NODE) {
                elementCount++;
            }
        }
        assertEquals(2, elementCount, "<html> should contain both <head> and <body>");
    }

    @Test
    public void duplicateIgnoredBodyEndDoesNotDropSubsequentWhitespace() throws Exception {
        final HTMLDocumentImpl doc = parseHtml(
                "<!DOCTYPE html><html><head></head><body>\n"
                + "<p id='p1'> <body></body> </p>\n"
                + "<p id='p2'><body></body> </p>\n"
                + "<p id='p3'> <body></body></p>\n"
                + "</body></html>");
        for (final String id : new String[] {"p1", "p2", "p3"}) {
            final Element p = doc.getElementById(id);
            assertNotNull(p, id + " should exist");
            assertTrue(p.getChildNodes().getLength() > 0, id + " should retain whitespace child node");
        }
    }

    private static List<String> parseFragmentEvents(final String html, final QName[] contextStack) throws Exception {
        final List<String> events = new ArrayList<>();
        final HTMLConfiguration config = new HTMLConfiguration();
        config.setFeature("http://cyberneko.org/html/features/balance-tags/document-fragment", true);
        config.setFeature("http://cyberneko.org/html/features/augmentations", true);
        config.setProperty(HTMLTagBalancer.FRAGMENT_CONTEXT_STACK, contextStack);
        config.setDocumentHandler(new DefaultFilter() {
            @Override
            public void startElement(final QName element, final XMLAttributes attrs, final Augmentations augs) {
                events.add("<" + element.getLocalpart() + ">");
            }

            @Override
            public void endElement(final QName element, final Augmentations augs) {
                events.add("</" + element.getLocalpart() + ">");
            }
        });
        config.parse(new XMLInputSource(null, null, null, new StringReader(html), null));
        return events;
    }

    @Test
    public void fragmentTdInsideDetachedTrContextDoesNotSynthesizeTbodyOrTr() throws Exception {
        final QName[] detachedTrContext = {
            new QName(null, "tr", null, null),
            new QName(null, "html", null, null),
            new QName(null, "body", null, null)
        };
        assertEquals(List.of("<td>", "</td>", "<td>", "</td>"),
                parseFragmentEvents("<td>1</td><td>Item 1</td>", detachedTrContext));

        final QName[] fullTrContext = {
            new QName(null, "html", null, null),
            new QName(null, "body", null, null),
            new QName(null, "table", null, null),
            new QName(null, "tbody", null, null),
            new QName(null, "tr", null, null)
        };
        assertEquals(List.of("<td>", "</td>", "<td>", "</td>"),
                parseFragmentEvents("<td>1</td><td>Item 1</td>", fullTrContext));
    }

    @Test
    public void fragmentTdInsideTbodyContextSynthesizesTrOnly() throws Exception {
        final QName[] tbodyContext = {
            new QName(null, "html", null, null),
            new QName(null, "body", null, null),
            new QName(null, "table", null, null),
            new QName(null, "tbody", null, null)
        };
        assertEquals(List.of("<tr>", "<td>", "</td>", "<td>", "</td>", "</tr>"),
                parseFragmentEvents("<td>1</td><td>Item 1</td>", tbodyContext));
    }

    @Test
    public void fragmentParagraphContextPreservesLocalpartOnClose() throws Exception {
        final List<String> events = new ArrayList<>();
        final HTMLConfiguration config = new HTMLConfiguration();
        config.setFeature("http://cyberneko.org/html/features/balance-tags/document-fragment", true);
        config.setFeature("http://cyberneko.org/html/features/augmentations", true);
        config.setProperty(HTMLTagBalancer.FRAGMENT_CONTEXT_STACK, new QName[] {
            new QName(null, "html", null, null),
            new QName(null, "body", null, null),
            new QName(null, "p", null, null)
        });
        config.setDocumentHandler(new DefaultFilter() {
            @Override
            public void startElement(final QName element, final XMLAttributes attrs, final Augmentations augs) {
                events.add("START:" + element.getLocalpart() + ":" + element.getRawname());
            }

            @Override
            public void endElement(final QName element, final Augmentations augs) {
                events.add("END:" + element.getLocalpart() + ":" + element.getRawname());
            }
        });
        config.parse(new XMLInputSource(null, null, null, new StringReader("<p>HtmlUnit</p>"), null));
        assertEquals(List.of("END:p:null", "START:p:p", "END:p:p"), events);
    }

    @Test
    public void formInsideTableDivClosesImmediately() throws Exception {
        final HTMLDocumentImpl doc = parseHtml(
                "<html><body><table><div>"
                + "<form name='form1'><input type='hidden' name='1a'>"
                + "<tr><td><input type='hidden' name='1b'></td></tr></form>"
                + "</div></table></body></html>");
        final Element form = (Element) doc.getElementsByTagName("FORM").item(0);
        assertNotNull(form, "<form> should exist");
        assertEquals(0, form.getChildNodes().getLength(), "<form> inside <table><div> should close immediately");
    }

    @Test
    public void mismatchedFormEndInsideDivIsIgnoredWithoutClosingDiv() throws Exception {
        final List<String> ignoredStarts = new ArrayList<>();
        final List<String> ignoredEnds = new ArrayList<>();
        final List<String> events = new ArrayList<>();
        final String html = "<html><body>"
                + "<form name='f1'><input id='i1'><div><input id='i2'></form>"
                + "<input id='i3'><form name='f2'><input id='i4'><div><input id='i5'></form>"
                + "<input id='i6'></div><input id='i7'></div><input id='i8'>"
                + "</body></html>";

        final HTMLConfiguration config = new HTMLConfiguration();
        config.setFeature("http://cyberneko.org/html/features/augmentations", true);
        class RecordingFilter extends DefaultFilter implements HTMLTagBalancingListener {
            @Override
            public void startElement(final QName element, final XMLAttributes attrs, final Augmentations augs) {
                final String id = attrs != null ? attrs.getValue("id") : null;
                final String name = attrs != null ? attrs.getValue("name") : null;
                events.add("<" + element.getRawname()
                        + (name != null ? ":" + name : "")
                        + (id != null ? "#" + id : "") + ">");
            }

            @Override
            public void emptyElement(final QName element, final XMLAttributes attrs, final Augmentations augs) {
                final String id = attrs != null ? attrs.getValue("id") : null;
                events.add("<" + element.getRawname() + (id != null ? "#" + id : "") + "/>");
            }

            @Override
            public void endElement(final QName element, final Augmentations augs) {
                events.add("</" + element.getRawname() + ">");
            }

            @Override
            public void ignoredStartElement(final QName element, final XMLAttributes attrs, final Augmentations augs) {
                ignoredStarts.add(element.getRawname());
            }

            @Override
            public void ignoredEndElement(final QName element, final Augmentations augs) {
                ignoredEnds.add(element.getRawname());
            }
        }
        config.setDocumentHandler(new RecordingFilter());
        config.parse(new XMLInputSource(null, null, null, new StringReader(html), null));

        assertEquals(List.of("form", "form"), ignoredEnds, "Both mismatched </form> tags should be ignored");
        assertTrue(ignoredStarts.isEmpty(), "<form name='f2'> should not be ignored");
        final int outerDivStart = events.indexOf("<div>");
        final int outerDivEnd = events.lastIndexOf("</div>");
        final int i3 = events.indexOf("<input#i3/>");
        final int i6 = events.indexOf("<input#i6/>");
        final int i7 = events.indexOf("<input#i7/>");
        assertTrue(outerDivStart < i3 && i3 < i6 && i6 < i7 && i7 < outerDivEnd,
                "i3, i6, and i7 should remain inside the outer <div>: " + events);
    }

    private static List<String> collectWarnings(final XMLInputSource source) throws Exception {
        final List<String> warnings = new ArrayList<>();
        final HTMLConfiguration config = new HTMLConfiguration();
        config.setFeature("http://cyberneko.org/html/features/report-errors", true);
        config.setFeature("http://cyberneko.org/html/features/augmentations", true);
        config.setErrorHandler(new XMLErrorHandler() {
            @Override
            public void warning(final String domain, final String key, final XMLParseException ex) {
                warnings.add(key + "@" + ex.getLineNumber() + ":" + ex.getColumnNumber() + " " + ex.getMessage());
            }

            @Override
            public void error(final String domain, final String key, final XMLParseException ex) {
                // ignore
            }

            @Override
            public void fatalError(final String domain, final String key, final XMLParseException ex) {
                // ignore
            }
        });
        config.parse(source);
        return warnings;
    }

    @Test
    public void html1000OnlyForByteStreamsWithoutBomOrExplicitEncoding() throws Exception {
        final String html = "<html><head></head><body><p>ok</p></body></html>";

        final List<String> readerWarnings = collectWarnings(
                new XMLInputSource(null, null, null, new StringReader(html), null));
        assertTrue(readerWarnings.stream().noneMatch(w -> w.startsWith("HTML1000")),
                "Reader input must not emit HTML1000: " + readerWarnings);

        final List<String> explicitEncWarnings = collectWarnings(
                new XMLInputSource(null, null, null,
                        new ByteArrayInputStream(html.getBytes(StandardCharsets.UTF_8)), "UTF-8"));
        assertTrue(explicitEncWarnings.stream().noneMatch(w -> w.startsWith("HTML1000")),
                "Byte stream with explicit encoding must not emit HTML1000: " + explicitEncWarnings);

        final List<String> missingEncWarnings = collectWarnings(
                new XMLInputSource(null, null, null,
                        new ByteArrayInputStream(html.getBytes(StandardCharsets.UTF_8)), null));
        assertTrue(missingEncWarnings.stream().anyMatch(w -> w.startsWith("HTML1000")),
                "Byte stream without BOM or explicit encoding must emit HTML1000: " + missingEncWarnings);
    }

    @Test
    public void html2007OnBodyEndReportsAtEndDocumentLocation() throws Exception {
        final String html = "<html>\n<body>\n<p>foo\n</body>\n</html>";
        final List<String> warnings = collectWarnings(
                new XMLInputSource(null, null, null,
                        new ByteArrayInputStream(html.getBytes(StandardCharsets.UTF_8)), "UTF-8"));
        assertEquals(
                List.of("HTML2007@5:8 End element <body> automatically closes element <p>."),
                warnings);
    }

    @Test
    public void strayBrAndPEndTagsInsideSvgSynthesizeSiblings() throws Exception {
        final HTMLDocumentImpl brDoc = parseHtml("<html><body><svg></br></body></html>");
        final Node brBody = brDoc.getElementsByTagName("BODY").item(0);
        final List<String> brChildren = new ArrayList<>();
        for (int i = 0; i < brBody.getChildNodes().getLength(); i++) {
            final Node child = brBody.getChildNodes().item(i);
            if (child.getNodeType() == Node.ELEMENT_NODE) {
                brChildren.add(child.getNodeName());
            }
        }
        assertEquals(List.of("svg", "br"), brChildren);

        final HTMLDocumentImpl pDoc = parseHtml("<html><body><svg></p></body></html>");
        final Node pBody = pDoc.getElementsByTagName("BODY").item(0);
        final List<String> pChildren = new ArrayList<>();
        for (int i = 0; i < pBody.getChildNodes().getLength(); i++) {
            final Node child = pBody.getChildNodes().item(i);
            if (child.getNodeType() == Node.ELEMENT_NODE) {
                pChildren.add(child.getNodeName());
            }
        }
        assertEquals(List.of("svg", "p"), pChildren);
    }
}
