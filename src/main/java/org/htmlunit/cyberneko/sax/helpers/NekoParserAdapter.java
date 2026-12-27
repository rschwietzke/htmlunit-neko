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
package org.htmlunit.cyberneko.sax.helpers;

import java.io.IOException;
import java.util.Locale;

import org.htmlunit.cyberneko.parsers.SAXParser;
import org.xml.sax.Attributes;
import org.xml.sax.ContentHandler;
import org.xml.sax.DTDHandler;
import org.xml.sax.DocumentHandler;
import org.xml.sax.EntityResolver;
import org.xml.sax.ErrorHandler;
import org.xml.sax.InputSource;
import org.xml.sax.Locator;
import org.xml.sax.Parser;
import org.xml.sax.SAXException;
import org.xml.sax.helpers.AttributeListImpl;

/**
 * Legacy SAX1 {@link Parser} adapter delegating to {@link SAXParser}.
 */
@SuppressWarnings("deprecation")
public class NekoParserAdapter implements Parser {

    private final SAXParser parser_ = new SAXParser();

    public NekoParserAdapter() {
        // default constructor
    }

    public SAXParser getSAXParser() {
        return parser_;
    }

    @Override
    public void parse(final InputSource source) throws SAXException, IOException {
        parser_.parse(source);
    }

    @Override
    public void parse(final String systemId) throws SAXException, IOException {
        parser_.parse(systemId);
    }

    @Override
    public void setLocale(final Locale locale) throws SAXException {
        // no-op for HTML
    }

    @Override
    public void setEntityResolver(final EntityResolver resolver) {
        parser_.setEntityResolver(resolver);
    }

    @Override
    public void setDTDHandler(final DTDHandler handler) {
        parser_.setDTDHandler(handler);
    }

    @Override
    public void setDocumentHandler(final DocumentHandler handler) {
        if (handler == null) {
            parser_.setContentHandler(null);
            return;
        }
        parser_.setContentHandler(new DocumentHandlerBridge(handler));
    }

    @Override
    public void setErrorHandler(final ErrorHandler handler) {
        parser_.setErrorHandler(handler);
    }

    private static final class DocumentHandlerBridge implements ContentHandler {
        private final DocumentHandler target_;
        private final AttributeListImpl attrs_ = new AttributeListImpl();

        DocumentHandlerBridge(final DocumentHandler target) {
            target_ = target;
        }

        @Override
        public void setDocumentLocator(final Locator locator) {
            target_.setDocumentLocator(locator);
        }

        @Override
        public void startDocument() throws SAXException {
            target_.startDocument();
        }

        @Override
        public void endDocument() throws SAXException {
            target_.endDocument();
        }

        @Override
        public void startPrefixMapping(final String prefix, final String uri) throws SAXException {
            // SAX1 does not expose prefix mappings
        }

        @Override
        public void endPrefixMapping(final String prefix) throws SAXException {
            // SAX1 does not expose prefix mappings
        }

        @Override
        public void startElement(final String uri, final String localName, final String qName,
                final Attributes atts) throws SAXException {
            attrs_.clear();
            final int count = atts.getLength();
            for (int i = 0; i < count; i++) {
                attrs_.addAttribute(atts.getQName(i), atts.getType(i), atts.getValue(i));
            }
            target_.startElement(qName, attrs_);
        }

        @Override
        public void endElement(final String uri, final String localName, final String qName)
                throws SAXException {
            target_.endElement(qName);
        }

        @Override
        public void characters(final char[] ch, final int start, final int length) throws SAXException {
            target_.characters(ch, start, length);
        }

        @Override
        public void ignorableWhitespace(final char[] ch, final int start, final int length)
                throws SAXException {
            target_.ignorableWhitespace(ch, start, length);
        }

        @Override
        public void processingInstruction(final String target, final String data) throws SAXException {
            target_.processingInstruction(target, data);
        }

        @Override
        public void skippedEntity(final String name) throws SAXException {
            // SAX1 does not expose skipped entities
        }
    }
}
