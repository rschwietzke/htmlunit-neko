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

import org.htmlunit.cyberneko.HTMLComponent;
import org.htmlunit.cyberneko.xerces.xni.Augmentations;
import org.htmlunit.cyberneko.xerces.xni.NamespaceContext;
import org.htmlunit.cyberneko.xerces.xni.QName;
import org.htmlunit.cyberneko.xerces.xni.XMLAttributes;
import org.htmlunit.cyberneko.xerces.xni.XMLDocumentHandler;
import org.htmlunit.cyberneko.xerces.xni.XMLLocator;
import org.htmlunit.cyberneko.xerces.xni.XMLString;
import org.htmlunit.cyberneko.xerces.xni.XNIException;
import org.htmlunit.cyberneko.xerces.xni.parser.XMLConfigurationException;
import org.htmlunit.cyberneko.xerces.xni.parser.XMLDocumentFilter;
import org.htmlunit.cyberneko.xerces.xni.parser.XMLDocumentSource;
import org.htmlunit.cyberneko.xerces.xni.parser.XMLParserConfiguration;

/**
 * Pass-through base class for custom XNI document filters.
 */
public class DefaultFilter implements XMLDocumentFilter, HTMLComponent {

    private XMLDocumentHandler fDocumentHandler_;
    private XMLDocumentSource fDocumentSource_;

    public DefaultFilter() {
        // default constructor
    }

    @Override
    public void setDocumentHandler(final XMLDocumentHandler handler) {
        fDocumentHandler_ = handler;
    }

    @Override
    public XMLDocumentHandler getDocumentHandler() {
        return fDocumentHandler_;
    }

    @Override
    public void setDocumentSource(final XMLDocumentSource source) {
        fDocumentSource_ = source;
    }

    @Override
    public XMLDocumentSource getDocumentSource() {
        return fDocumentSource_;
    }

    @Override
    public void startDocument(final XMLLocator locator, final String encoding,
            final NamespaceContext namespaceContext, final Augmentations augs) throws XNIException {
        if (fDocumentHandler_ != null) {
            fDocumentHandler_.startDocument(locator, encoding, namespaceContext, augs);
        }
    }

    @Override
    public void xmlDecl(final String version, final String encoding, final String standalone,
            final Augmentations augs) throws XNIException {
        if (fDocumentHandler_ != null) {
            fDocumentHandler_.xmlDecl(version, encoding, standalone, augs);
        }
    }

    @Override
    public void doctypeDecl(final String rootElementName, final String publicId, final String systemId,
            final Augmentations augs) throws XNIException {
        if (fDocumentHandler_ != null) {
            fDocumentHandler_.doctypeDecl(rootElementName, publicId, systemId, augs);
        }
    }

    @Override
    public void comment(final XMLString text, final Augmentations augs) throws XNIException {
        if (fDocumentHandler_ != null) {
            fDocumentHandler_.comment(text, augs);
        }
    }

    @Override
    public void processingInstruction(final String target, final XMLString data,
            final Augmentations augs) throws XNIException {
        if (fDocumentHandler_ != null) {
            fDocumentHandler_.processingInstruction(target, data, augs);
        }
    }

    @Override
    public void startElement(final QName element, final XMLAttributes attributes,
            final Augmentations augs) throws XNIException {
        if (fDocumentHandler_ != null) {
            fDocumentHandler_.startElement(element, attributes, augs);
        }
    }

    @Override
    public void emptyElement(final QName element, final XMLAttributes attributes,
            final Augmentations augs) throws XNIException {
        if (fDocumentHandler_ != null) {
            fDocumentHandler_.emptyElement(element, attributes, augs);
        }
    }

    @Override
    public void characters(final XMLString text, final Augmentations augs) throws XNIException {
        if (fDocumentHandler_ != null) {
            fDocumentHandler_.characters(text, augs);
        }
    }

    @Override
    public void startCDATA(final Augmentations augs) throws XNIException {
        if (fDocumentHandler_ != null) {
            fDocumentHandler_.startCDATA(augs);
        }
    }

    @Override
    public void endCDATA(final Augmentations augs) throws XNIException {
        if (fDocumentHandler_ != null) {
            fDocumentHandler_.endCDATA(augs);
        }
    }

    @Override
    public void endElement(final QName element, final Augmentations augs) throws XNIException {
        if (fDocumentHandler_ != null) {
            fDocumentHandler_.endElement(element, augs);
        }
    }

    @Override
    public void endDocument(final Augmentations augs) throws XNIException {
        if (fDocumentHandler_ != null) {
            fDocumentHandler_.endDocument(augs);
        }
    }

    @Override
    public String[] getRecognizedFeatures() {
        return null;
    }

    @Override
    public Boolean getFeatureDefault(final String featureId) {
        return null;
    }

    @Override
    public String[] getRecognizedProperties() {
        return null;
    }

    @Override
    public Object getPropertyDefault(final String propertyId) {
        return null;
    }

    @Override
    public void reset(final XMLParserConfiguration manager) throws XMLConfigurationException {
        // nothing to reset
    }

    @Override
    public void setFeature(final String featureId, final boolean state) throws XMLConfigurationException {
        // nothing to set
    }

    @Override
    public void setProperty(final String propertyId, final Object value) throws XMLConfigurationException {
        // nothing to set
    }

    protected static String[] merge(final String[] array1, final String[] array2) {
        if (array1 == null) {
            return array2;
        }
        if (array2 == null) {
            return array1;
        }
        final String[] merged = new String[array1.length + array2.length];
        System.arraycopy(array1, 0, merged, 0, array1.length);
        System.arraycopy(array2, 0, merged, array1.length, array2.length);
        return merged;
    }
}
