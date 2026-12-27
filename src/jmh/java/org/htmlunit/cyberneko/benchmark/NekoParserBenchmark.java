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
package org.htmlunit.cyberneko.benchmark;

import java.io.ByteArrayInputStream;
import java.io.IOException;
import java.io.StringReader;
import java.nio.charset.StandardCharsets;
import java.util.concurrent.TimeUnit;

import org.htmlunit.cyberneko.HTMLConfiguration;
import org.htmlunit.cyberneko.html.dom.HTMLDocumentImpl;
import org.htmlunit.cyberneko.parsers.DOMParser;
import org.htmlunit.cyberneko.parsers.SAXParser;
import org.htmlunit.cyberneko.xerces.xni.Augmentations;
import org.htmlunit.cyberneko.xerces.xni.NamespaceContext;
import org.htmlunit.cyberneko.xerces.xni.QName;
import org.htmlunit.cyberneko.xerces.xni.XMLAttributes;
import org.htmlunit.cyberneko.xerces.xni.XMLDocumentHandler;
import org.htmlunit.cyberneko.xerces.xni.XMLLocator;
import org.htmlunit.cyberneko.xerces.xni.XMLString;
import org.htmlunit.cyberneko.xerces.xni.XNIException;
import org.htmlunit.cyberneko.xerces.xni.parser.XMLDocumentSource;
import org.htmlunit.cyberneko.xerces.xni.parser.XMLInputSource;
import org.openjdk.jmh.annotations.Benchmark;
import org.openjdk.jmh.annotations.BenchmarkMode;
import org.openjdk.jmh.annotations.Fork;
import org.openjdk.jmh.annotations.Measurement;
import org.openjdk.jmh.annotations.Mode;
import org.openjdk.jmh.annotations.OutputTimeUnit;
import org.openjdk.jmh.annotations.Scope;
import org.openjdk.jmh.annotations.Setup;
import org.openjdk.jmh.annotations.State;
import org.openjdk.jmh.annotations.Warmup;
import org.openjdk.jmh.infra.Blackhole;
import org.w3c.dom.Document;
import org.xml.sax.Attributes;
import org.xml.sax.InputSource;
import org.xml.sax.SAXException;
import org.xml.sax.helpers.DefaultHandler;

/**
 * JMH benchmark suite measuring parsing throughput and allocation rate (with {@code -prof gc})
 * across representative HTML workloads for SAX, DOM, and XNI entry points.
 */
@BenchmarkMode(Mode.Throughput)
@OutputTimeUnit(TimeUnit.SECONDS)
@Warmup(iterations = 3, time = 1, timeUnit = TimeUnit.SECONDS)
@Measurement(iterations = 5, time = 1, timeUnit = TimeUnit.SECONDS)
@Fork(1)
@State(Scope.Benchmark)
public class NekoParserBenchmark {

    private String smallHtml_;
    private String largeHtml_;
    private String entityHeavyHtml_;
    private String rawTextHeavyHtml_;
    private String malformedTagSoup_;
    private byte[] utf8WithMetaBytes_;

    private CountingSaxHandler saxHandler_;
    private CountingXniHandler xniHandler_;

    @Setup
    public void setup() {
        smallHtml_ = buildSmallHtml();
        largeHtml_ = buildLargeHtml();
        entityHeavyHtml_ = buildEntityHeavyHtml();
        rawTextHeavyHtml_ = buildRawTextHeavyHtml();
        malformedTagSoup_ = buildMalformedTagSoup();
        utf8WithMetaBytes_ = largeHtml_.getBytes(StandardCharsets.UTF_8);

        saxHandler_ = new CountingSaxHandler();
        xniHandler_ = new CountingXniHandler();
    }

    @Benchmark
    public int parseSmallHtmlSax() throws IOException, SAXException {
        saxHandler_.reset();
        final SAXParser parser = new SAXParser();
        parser.setContentHandler(saxHandler_);
        parser.parse(new InputSource(new StringReader(smallHtml_)));
        return saxHandler_.checksum;
    }

    @Benchmark
    public Document parseSmallHtmlDom(final Blackhole bh) throws IOException, SAXException {
        final DOMParser parser = new DOMParser(HTMLDocumentImpl.class);
        parser.parse(new XMLInputSource(null, "small", null, new StringReader(smallHtml_), null));
        final Document doc = parser.getDocument();
        bh.consume(doc.getDocumentElement());
        return doc;
    }

    @Benchmark
    public int parseSmallHtmlXni() throws IOException {
        xniHandler_.reset();
        final HTMLConfiguration config = new HTMLConfiguration();
        config.setDocumentHandler(xniHandler_);
        config.parse(new XMLInputSource(null, "small", null, new StringReader(smallHtml_), null));
        return xniHandler_.checksum;
    }

    @Benchmark
    public int parseLargeHtmlSax() throws IOException, SAXException {
        saxHandler_.reset();
        final SAXParser parser = new SAXParser();
        parser.setContentHandler(saxHandler_);
        parser.parse(new InputSource(new StringReader(largeHtml_)));
        return saxHandler_.checksum;
    }

    @Benchmark
    public Document parseLargeHtmlDom(final Blackhole bh) throws IOException, SAXException {
        final DOMParser parser = new DOMParser(HTMLDocumentImpl.class);
        parser.parse(new XMLInputSource(null, "large", null, new StringReader(largeHtml_), null));
        final Document doc = parser.getDocument();
        bh.consume(doc.getDocumentElement());
        return doc;
    }

    @Benchmark
    public int parseLargeHtmlXni() throws IOException {
        xniHandler_.reset();
        final HTMLConfiguration config = new HTMLConfiguration();
        config.setDocumentHandler(xniHandler_);
        config.parse(new XMLInputSource(null, "large", null, new StringReader(largeHtml_), null));
        return xniHandler_.checksum;
    }

    @Benchmark
    public int parseEntityHeavyHtml() throws IOException {
        xniHandler_.reset();
        final HTMLConfiguration config = new HTMLConfiguration();
        config.setDocumentHandler(xniHandler_);
        config.parse(new XMLInputSource(null, "entities", null, new StringReader(entityHeavyHtml_), null));
        return xniHandler_.checksum;
    }

    @Benchmark
    public int parseRawTextHeavyHtml() throws IOException {
        xniHandler_.reset();
        final HTMLConfiguration config = new HTMLConfiguration();
        config.setDocumentHandler(xniHandler_);
        config.parse(new XMLInputSource(null, "rawtext", null, new StringReader(rawTextHeavyHtml_), null));
        return xniHandler_.checksum;
    }

    @Benchmark
    public int parseMalformedTagSoup() throws IOException {
        xniHandler_.reset();
        final HTMLConfiguration config = new HTMLConfiguration();
        config.setDocumentHandler(xniHandler_);
        config.parse(new XMLInputSource(null, "soup", null, new StringReader(malformedTagSoup_), null));
        return xniHandler_.checksum;
    }

    @Benchmark
    public int parseUtf8ByteStreamWithMeta() throws IOException {
        xniHandler_.reset();
        final HTMLConfiguration config = new HTMLConfiguration();
        config.setDocumentHandler(xniHandler_);
        config.parse(new XMLInputSource(null, "bytes", null,
                new ByteArrayInputStream(utf8WithMetaBytes_), null));
        return xniHandler_.checksum;
    }

    private static String buildSmallHtml() {
        final StringBuilder sb = new StringBuilder(6000);
        sb.append("<!DOCTYPE html><html lang=\"en\"><head><meta charset=\"UTF-8\">")
          .append("<title>Small Benchmark Page &mdash; Neko</title>")
          .append("<meta name=\"viewport\" content=\"width=device-width, initial-scale=1\">")
          .append("<style>body { font-family: sans-serif; margin: 0; } .item { color: #333; }</style>")
          .append("</head><body><header><nav><ul>");
        for (int i = 0; i < 12; i++) {
            sb.append("<li><a href=\"/section/").append(i)
              .append("\" class=\"nav-link\" data-idx=\"").append(i).append("\">Nav Item ")
              .append(i).append("</a></li>");
        }
        sb.append("</ul></nav></header><main><article><h1>Headline &amp; Summary</h1>");
        for (int i = 0; i < 12; i++) {
            sb.append("<p class=\"para\">Paragraph ").append(i)
              .append(" with <strong>bold</strong>, <em>italic</em>, and a <a href=\"https://example.com/")
              .append(i).append("?a=1&amp;b=2\">link &raquo;</a> plus text content.</p>");
        }
        sb.append("<table><thead><tr><th>ID</th><th>Name</th><th>Value</th></tr></thead><tbody>");
        for (int i = 0; i < 15; i++) {
            sb.append("<tr class=\"row\"><td data-k=\"id\">").append(i)
              .append("</td><td>Item &quot;").append(i).append("&quot;</td><td>")
              .append(i * 42).append("</td></tr>");
        }
        sb.append("</tbody></table></article></main>")
          .append("<script>var x = 1; if (x < 2 && x > 0) { console.log('ok'); }</script>")
          .append("<footer><p>&copy; 2026 HtmlUnit Benchmark</p></footer></body></html>");
        return sb.toString();
    }

    private static String buildLargeHtml() {
        final StringBuilder sb = new StringBuilder(260_000);
        sb.append("<!DOCTYPE html><html lang=\"en\"><head>")
          .append("<meta http-equiv=\"Content-Type\" content=\"text/html; charset=UTF-8\">")
          .append("<title>Large Benchmark Page &mdash; Catalog</title>")
          .append("<style>\n");
        for (int i = 0; i < 80; i++) {
            sb.append(".cls-").append(i)
              .append(" { padding: 4px 8px; margin: 2px; border: 1px solid #ddd; color: #222; }\n");
        }
        sb.append("</style></head><body><div id=\"app\" class=\"container\">");
        sb.append("<table id=\"data\" class=\"table table-striped\" data-rows=\"1200\"><thead>")
          .append("<tr><th>#</th><th>Title</th><th>Category</th><th>Price</th><th>Actions</th></tr>")
          .append("</thead><tbody>\n");
        for (int i = 0; i < 900; i++) {
            sb.append("<tr data-id=\"").append(i).append("\" class=\"row-")
              .append(i % 2 == 0 ? "even" : "odd").append("\">")
              .append("<td>").append(i).append("</td>")
              .append("<td><a href=\"/product/").append(i).append("?ref=list&amp;page=")
              .append(i / 20).append("\" title=\"Product ").append(i).append(" &amp; Details\">")
              .append("Widget Model ").append(i).append(" &mdash; Edition</a></td>")
              .append("<td><span class=\"badge\">Cat ").append(i % 10).append("</span></td>")
              .append("<td class=\"num\">&euro;").append(i).append(".99</td>")
              .append("<td><button type=\"button\" data-action=\"buy\" data-sku=\"SKU-")
              .append(i).append("\">Add</button></td></tr>\n");
        }
        sb.append("</tbody></table>");
        sb.append("<script type=\"text/javascript\">\n");
        for (int i = 0; i < 150; i++) {
            sb.append("function handler").append(i)
              .append("(a, b) { if (a < b && b > 0) { return a + b; } return '<div>not a tag</div>'; }\n");
        }
        sb.append("</script></div><!-- trailing comment --></body></html>");
        return sb.toString();
    }

    private static String buildEntityHeavyHtml() {
        final StringBuilder sb = new StringBuilder(120_000);
        sb.append("<!DOCTYPE html><html><head><title>Entities</title></head><body>");
        final String snippet = "<p data-attr=\"&amp;&lt;&gt;&quot;&apos;&euro;&#65;&#x42;\">"
                + "&copy; &reg; &trade; &mdash; &ndash; &hellip; &nbsp; &alpha; &beta; &gamma; "
                + "&lt;tag&gt; &amp; &quot;quoted&quot; &#8364; &#x20AC; &#128512; &unknown; &bad</p>\n";
        for (int i = 0; i < 600; i++) {
            sb.append(snippet);
        }
        sb.append("</body></html>");
        return sb.toString();
    }

    private static String buildRawTextHeavyHtml() {
        final StringBuilder sb = new StringBuilder(260_000);
        sb.append("<!DOCTYPE html><html><head><style>\n");
        final String css = ".selector-a > .selector-b:hover { color: #123456; background: #abcdef; "
                + "font-size: 14px; line-height: 1.5; border-radius: 4px; }\n";
        for (int i = 0; i < 1000; i++) {
            sb.append(css);
        }
        sb.append("</style></head><body><script>\n");
        final String js = "const fn = (x, y) => { if (x < y) { return x + y; } "
                + "const s = '<span>fake</span>'; return s.length > 0 ? x : y; };\n";
        for (int i = 0; i < 1200; i++) {
            sb.append(js);
        }
        sb.append("</script><textarea>");
        for (int i = 0; i < 500; i++) {
            sb.append("Line ").append(i).append(" with <b>markup</b> &amp; entities.\n");
        }
        sb.append("</textarea></body></html>");
        return sb.toString();
    }

    private static String buildMalformedTagSoup() {
        final StringBuilder sb = new StringBuilder(120_000);
        sb.append("<html><body>");
        for (int i = 0; i < 400; i++) {
            sb.append("<div><p>para <b>bold <i>both</b> still italic</i>")
              .append("<ul><li>one<li>two<li>three</ul>")
              .append("<a href=\"1\">first <span><a href=\"2\">second</a></span></a>")
              .append("<nobr>a<div><nobr>b</div></nobr>")
              .append("<table><tr><td>c1<td>c2<tr><td>c3<th>c4</table>")
              .append("<select><option>a<option>b<optgroup label=g><option>c</select>")
              .append("<img src=x / alt=y title=z data-a=1></div>\n");
        }
        sb.append("</body></html>");
        return sb.toString();
    }

    private static final class CountingSaxHandler extends DefaultHandler {
        int checksum;

        void reset() {
            checksum = 0;
        }

        @Override
        public void startElement(final String uri, final String localName, final String qName,
                final Attributes attributes) {
            checksum += qName.length() + attributes.getLength();
        }

        @Override
        public void endElement(final String uri, final String localName, final String qName) {
            checksum += 1;
        }

        @Override
        public void characters(final char[] ch, final int start, final int length) {
            checksum += length;
        }
    }

    private static final class CountingXniHandler implements XMLDocumentHandler {
        int checksum;

        void reset() {
            checksum = 0;
        }

        @Override
        public void startDocument(final XMLLocator locator, final String encoding,
                final NamespaceContext namespaceContext, final Augmentations augs) throws XNIException {
            checksum += 1;
        }

        @Override
        public void xmlDecl(final String version, final String encoding, final String standalone,
                final Augmentations augs) throws XNIException {
            checksum += 1;
        }

        @Override
        public void doctypeDecl(final String rootElement, final String publicId, final String systemId,
                final Augmentations augs) throws XNIException {
            checksum += 1;
        }

        @Override
        public void comment(final XMLString text, final Augmentations augs) throws XNIException {
            checksum += text.length();
        }

        @Override
        public void processingInstruction(final String target, final XMLString data,
                final Augmentations augs) throws XNIException {
            checksum += target.length();
        }

        @Override
        public void startElement(final QName element, final XMLAttributes attributes,
                final Augmentations augs) throws XNIException {
            checksum += element.getRawname().length() + attributes.getLength();
        }

        @Override
        public void emptyElement(final QName element, final XMLAttributes attributes,
                final Augmentations augs) throws XNIException {
            checksum += element.getRawname().length() + attributes.getLength();
        }

        @Override
        public void characters(final XMLString text, final Augmentations augs) throws XNIException {
            checksum += text.length();
        }

        @Override
        public void endElement(final QName element, final Augmentations augs) throws XNIException {
            checksum += 1;
        }

        @Override
        public void startCDATA(final Augmentations augs) throws XNIException {
            checksum += 1;
        }

        @Override
        public void endCDATA(final Augmentations augs) throws XNIException {
            checksum += 1;
        }

        @Override
        public void endDocument(final Augmentations augs) throws XNIException {
            checksum += 1;
        }

        @Override
        public void setDocumentSource(final XMLDocumentSource source) {
            // unused
        }

        @Override
        public XMLDocumentSource getDocumentSource() {
            return null;
        }
    }
}
