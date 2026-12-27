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
package org.htmlunit.cyberneko.filters;

import java.io.OutputStream;
import java.io.OutputStreamWriter;
import java.io.PrintWriter;
import java.io.UnsupportedEncodingException;
import java.io.Writer;
import java.nio.charset.Charset;
import java.nio.charset.StandardCharsets;

import org.htmlunit.cyberneko.HTMLElements;
import org.htmlunit.cyberneko.HTMLNamedEntitiesParser;
import org.htmlunit.cyberneko.xerces.xni.Augmentations;
import org.htmlunit.cyberneko.xerces.xni.NamespaceContext;
import org.htmlunit.cyberneko.xerces.xni.QName;
import org.htmlunit.cyberneko.xerces.xni.XMLAttributes;
import org.htmlunit.cyberneko.xerces.xni.XMLLocator;
import org.htmlunit.cyberneko.xerces.xni.XMLString;
import org.htmlunit.cyberneko.xerces.xni.XNIException;

/**
 * XNI filter that serializes HTML events to a {@link Writer} or {@link OutputStream}.
 * <p>
 * Properly escapes attribute values ({@code &amp;}, {@code &quot;}, {@code &lt;}, {@code &gt;},
 * {@code &nbsp;}) and entity-encodes decoded content of {@code <textarea>} and {@code <title>}
 * so round-tripping prevents double-decoding and injection (CVE-2026-104828).
 */
public class HTMLWriterFilter extends DefaultFilter {

    private final HTMLElements htmlElements_;
    private final PrintWriter fPrinter_;
    private final String fEncoding_;
    private final HTMLNamedEntitiesParser entitiesParser_ = HTMLNamedEntitiesParser.get();

    private boolean fSeenRootElement_;
    private boolean fSeenHttpEquiv_;
    private int fElementDepth_;
    private boolean fPrintChars_ = true;
    private boolean fNormalize_ = true;
    private int fInRawText_;
    private boolean fInEscapableRawText_;

    public HTMLWriterFilter() {
        this(new OutputStreamWriter(System.out, StandardCharsets.UTF_8), "UTF-8", new HTMLElements());
    }

    public HTMLWriterFilter(final OutputStream outputStream, final String encoding)
            throws UnsupportedEncodingException {
        this(new OutputStreamWriter(outputStream, resolveCharset(encoding)), encoding, new HTMLElements());
    }

    public HTMLWriterFilter(final Writer writer, final String encoding, final HTMLElements htmlElements) {
        fPrinter_ = writer instanceof PrintWriter pw ? pw : new PrintWriter(writer);
        fEncoding_ = encoding;
        htmlElements_ = htmlElements != null ? htmlElements : new HTMLElements();
    }

    private static Charset resolveCharset(final String encoding) throws UnsupportedEncodingException {
        if (encoding == null) {
            return StandardCharsets.UTF_8;
        }
        try {
            return Charset.forName(encoding);
        }
        catch (final IllegalArgumentException ex) {
            throw new UnsupportedEncodingException(encoding);
        }
    }

    @Override
    public void startDocument(final XMLLocator locator, final String encoding,
            final NamespaceContext nscontext, final Augmentations augs) throws XNIException {
        fSeenRootElement_ = false;
        fSeenHttpEquiv_ = false;
        fElementDepth_ = 0;
        fPrintChars_ = true;
        fInRawText_ = 0;
        fInEscapableRawText_ = false;
        super.startDocument(locator, encoding, nscontext, augs);
    }

    @Override
    public void comment(final XMLString text, final Augmentations augs) throws XNIException {
        if (fSeenRootElement_ && fElementDepth_ <= 0) {
            fPrinter_.println();
        }
        fPrinter_.print("<!--");
        printCharacters(text, false);
        fPrinter_.print("-->");
        if (!fSeenRootElement_) {
            fPrinter_.println();
        }
        fPrinter_.flush();
        super.comment(text, augs);
    }

    @Override
    public void startElement(final QName element, final XMLAttributes attributes,
            final Augmentations augs) throws XNIException {
        fSeenRootElement_ = true;
        fElementDepth_++;
        final String rawname = element.getRawname();
        fNormalize_ = !isRawTextOrPre(rawname);
        printStartElement(element, attributes, false);
        if (isNonEscapedRawText(rawname)) {
            fInRawText_++;
        }
        else if (isEscapableRawText(rawname)) {
            fInEscapableRawText_ = true;
        }
        super.startElement(element, attributes, augs);
    }

    @Override
    public void emptyElement(final QName element, final XMLAttributes attributes,
            final Augmentations augs) throws XNIException {
        fSeenRootElement_ = true;
        printStartElement(element, attributes, true);
        super.emptyElement(element, attributes, augs);
    }

    @Override
    public void characters(final XMLString text, final Augmentations augs) throws XNIException {
        if (fPrintChars_) {
            final boolean normalize = fNormalize_ && fInRawText_ == 0;
            printCharacters(text, fInRawText_ == 0 && (normalize || fInEscapableRawText_));
            fPrinter_.flush();
        }
        super.characters(text, augs);
    }

    @Override
    public void endElement(final QName element, final Augmentations augs) throws XNIException {
        fElementDepth_--;
        final String rawname = element.getRawname();
        if (isNonEscapedRawText(rawname) && fInRawText_ > 0) {
            fInRawText_--;
        }
        else if (isEscapableRawText(rawname)) {
            fInEscapableRawText_ = false;
        }
        fNormalize_ = true;
        printEndElement(element);
        super.endElement(element, augs);
    }

    protected void printAttributeValue(final String text) {
        if (text == null || text.isEmpty()) {
            return;
        }
        final int length = text.length();
        for (int i = 0; i < length; i++) {
            final char c = text.charAt(i);
            switch (c) {
                case '&' -> fPrinter_.print("&amp;");
                case '"' -> fPrinter_.print("&quot;");
                case '\u00a0' -> fPrinter_.print("&nbsp;");
                default -> fPrinter_.print(c);
            }
        }
    }

    protected void printCharacters(final XMLString text, final boolean normalize) {
        if (text == null || text.length() == 0) {
            return;
        }
        if (normalize) {
            final int length = text.length();
            for (int i = 0; i < length; i++) {
                final char c = text.charAt(i);
                switch (c) {
                    case '&' -> fPrinter_.print("&amp;");
                    case '<' -> fPrinter_.print("&lt;");
                    case '>' -> fPrinter_.print("&gt;");
                    default -> {
                        if (c > 0x7f || (c != ' ' && c != '\n' && c != '\r'
                                && !(c >= 'a' && c <= 'z') && !(c >= 'A' && c <= 'Z')
                                && !(c >= '0' && c <= '9') && c != '-' && c != '_')) {
                            final String ref = entitiesParser_.lookupEntityRefFor(String.valueOf(c));
                            if (ref != null) {
                                fPrinter_.print(ref);
                                continue;
                            }
                        }
                        fPrinter_.print(c);
                    }
                }
            }
        }
        else {
            fPrinter_.write(text.getChars(), 0, text.length());
        }
    }

    protected void printStartElement(final QName element, final XMLAttributes attributes,
            final boolean isEmpty) {
        final String rawname = element.getRawname();
        int contentIndex = -1;
        String originalContent = null;
        if ("meta".equalsIgnoreCase(rawname) && attributes != null) {
            String httpEquiv = null;
            final int attrCount = attributes.getLength();
            for (int i = 0; i < attrCount; i++) {
                final String aname = attributes.getQName(i);
                if ("http-equiv".equalsIgnoreCase(aname)) {
                    httpEquiv = attributes.getValue(i);
                }
                else if ("content".equalsIgnoreCase(aname)) {
                    contentIndex = i;
                }
            }
            if ("content-type".equalsIgnoreCase(httpEquiv)) {
                fSeenHttpEquiv_ = true;
                if (contentIndex != -1 && fEncoding_ != null) {
                    originalContent = attributes.getValue(contentIndex);
                }
            }
        }

        fPrinter_.print('<');
        fPrinter_.print(rawname);
        final int attrCount = attributes != null ? attributes.getLength() : 0;
        for (int i = 0; i < attrCount; i++) {
            final String aname = attributes.getQName(i);
            final String avalue = attributes.getValue(i);
            fPrinter_.print(' ');
            fPrinter_.print(aname);
            fPrinter_.print("=\"");
            if (i == contentIndex && originalContent != null) {
                printAttributeValue(replaceCharset(originalContent, fEncoding_));
            }
            else {
                printAttributeValue(avalue);
            }
            fPrinter_.print('"');
        }
        fPrinter_.print(isEmpty ? " />" : ">");
        fPrinter_.flush();
    }

    protected void printEndElement(final QName element) {
        fPrinter_.print("</");
        fPrinter_.print(element.getRawname());
        fPrinter_.print('>');
        fPrinter_.flush();
    }

    protected void print(final String s) {
        if (s != null) {
            fPrinter_.print(s);
            fPrinter_.flush();
        }
    }

    protected boolean hasSeenRootElement() {
        return fSeenRootElement_;
    }

    protected int getElementDepth() {
        return fElementDepth_;
    }

    protected boolean getNormalize() {
        return fNormalize_;
    }

    private boolean isRawTextOrPre(final String name) {
        final HTMLElements.Element elem = htmlElements_.getElement(name);
        return elem != null && (elem.code == HTMLElements.PRE || elem.code == HTMLElements.SCRIPT
                || elem.code == HTMLElements.STYLE || elem.code == HTMLElements.TEXTAREA
                || elem.code == HTMLElements.TITLE || elem.code == HTMLElements.XMP
                || elem.code == HTMLElements.PLAINTEXT);
    }

    private boolean isNonEscapedRawText(final String name) {
        final HTMLElements.Element elem = htmlElements_.getElement(name);
        return elem != null && (elem.code == HTMLElements.SCRIPT || elem.code == HTMLElements.STYLE
                || elem.code == HTMLElements.XMP || elem.code == HTMLElements.PLAINTEXT);
    }

    private boolean isEscapableRawText(final String name) {
        final HTMLElements.Element elem = htmlElements_.getElement(name);
        return elem != null && (elem.code == HTMLElements.TEXTAREA || elem.code == HTMLElements.TITLE);
    }

    private static String replaceCharset(final String content, final String encoding) {
        final String lower = content.toLowerCase(java.util.Locale.ROOT);
        final int idx = lower.indexOf("charset=");
        if (idx < 0) {
            // Also normalize whitespace-padded charset declarations (e.g. "charset = ISO8859-1 ").
            final int wsIdx = lower.indexOf("charset");
            if (wsIdx >= 0) {
                int p = wsIdx + 7;
                while (p < lower.length() && isAsciiWhitespace(lower.charAt(p))) {
                    p++;
                }
                if (p < lower.length() && lower.charAt(p) == '=') {
                    return lower + ";charset=" + encoding;
                }
            }
            return content + ";charset=" + encoding;
        }
        int end = content.indexOf(';', idx + 8);
        if (end < 0) {
            end = content.length();
        }
        return content.substring(0, idx + 8) + encoding + content.substring(end);
    }

    private static boolean isAsciiWhitespace(final char c) {
        return c == ' ' || c == '\t' || c == '\n' || c == '\f' || c == '\r';
    }
}
