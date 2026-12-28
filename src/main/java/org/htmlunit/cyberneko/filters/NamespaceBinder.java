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

import java.util.Arrays;
import java.util.Locale;

import org.htmlunit.cyberneko.HTMLConfiguration;
import org.htmlunit.cyberneko.HTMLElements;
import org.htmlunit.cyberneko.HTMLElements.Element;
import org.htmlunit.cyberneko.HTMLElementsProvider;
import org.htmlunit.cyberneko.xerces.xni.Augmentations;
import org.htmlunit.cyberneko.xerces.xni.NamespaceContext;
import org.htmlunit.cyberneko.xerces.xni.QName;
import org.htmlunit.cyberneko.xerces.xni.XMLAttributes;
import org.htmlunit.cyberneko.xerces.xni.XMLLocator;
import org.htmlunit.cyberneko.xerces.xni.XNIException;
import org.htmlunit.cyberneko.xerces.xni.parser.XMLConfigurationException;
import org.htmlunit.cyberneko.xerces.xni.parser.XMLParserConfiguration;

/**
 * Filter that binds XML namespaces on HTML elements and attributes, with optional XHTML namespace
 * insertion and zero-allocation prefix lookup.
 */
public class NamespaceBinder extends DefaultFilter {

    public static final String XHTML_1_0_URI = "http://www.w3.org/1999/xhtml";
    public static final String XML_URI = "http://www.w3.org/XML/1998/namespace";
    public static final String XMLNS_URI = "http://www.w3.org/2000/xmlns/";

    private static final String NAMESPACES = "http://xml.org/sax/features/namespaces";
    private static final String OVERRIDE_NAMESPACES =
            "http://cyberneko.org/html/features/override-namespaces";
    private static final String INSERT_NAMESPACES =
            "http://cyberneko.org/html/features/insert-namespaces";
    private static final String NAMES_ELEMS = "http://cyberneko.org/html/properties/names/elems";
    private static final String NAMES_ATTRS = "http://cyberneko.org/html/properties/names/attrs";
    private static final String NAMESPACES_URI = "http://cyberneko.org/html/properties/namespaces-uri";

    private static final String[] RECOGNIZED_FEATURES = {
        NAMESPACES,
        OVERRIDE_NAMESPACES,
        INSERT_NAMESPACES
    };

    private static final Boolean[] RECOGNIZED_FEATURES_DEFAULTS = {
        Boolean.TRUE,
        Boolean.FALSE,
        Boolean.FALSE
    };

    private static final String[] RECOGNIZED_PROPERTIES = {
        NAMES_ELEMS,
        NAMES_ATTRS,
        NAMESPACES_URI
    };

    private static final Object[] RECOGNIZED_PROPERTIES_DEFAULTS = {
        null,
        null,
        XHTML_1_0_URI
    };

    private static final short NAMES_NO_CHANGE = 0;
    private static final short NAMES_UPPERCASE = 1;
    private static final short NAMES_LOWERCASE = 2;

    private final HTMLElementsProvider htmlElements_;
    private final NamespaceSupport fNamespaceContext_ = new NamespaceSupport();
    private final QName fQName_ = new QName();

    private boolean fNamespaces_ = true;
    private boolean fOverrideNamespaces_;
    private boolean fInsertNamespaces_;
    private short fNamesElems_ = NAMES_NO_CHANGE;
    private String fNamespacesURI_ = XHTML_1_0_URI;
    private boolean fNamespaceDeclSeen_;
    private boolean fCurrentSynthesized_;

    public NamespaceBinder(final HTMLConfiguration htmlConfiguration) {
        htmlElements_ = htmlConfiguration.getHtmlElements();
    }

    @Override
    public String[] getRecognizedFeatures() {
        return RECOGNIZED_FEATURES.clone();
    }

    @Override
    public Boolean getFeatureDefault(final String featureId) {
        for (int i = 0; i < RECOGNIZED_FEATURES.length; i++) {
            if (RECOGNIZED_FEATURES[i].equals(featureId)) {
                return RECOGNIZED_FEATURES_DEFAULTS[i];
            }
        }
        return null;
    }

    @Override
    public String[] getRecognizedProperties() {
        return RECOGNIZED_PROPERTIES.clone();
    }

    @Override
    public Object getPropertyDefault(final String propertyId) {
        for (int i = 0; i < RECOGNIZED_PROPERTIES.length; i++) {
            if (RECOGNIZED_PROPERTIES[i].equals(propertyId)) {
                return RECOGNIZED_PROPERTIES_DEFAULTS[i];
            }
        }
        return null;
    }

    @Override
    public void reset(final XMLParserConfiguration manager) throws XMLConfigurationException {
        fNamespaces_ = manager.getFeature(NAMESPACES);
        fOverrideNamespaces_ = manager.getFeature(OVERRIDE_NAMESPACES);
        fInsertNamespaces_ = manager.getFeature(INSERT_NAMESPACES);
        fNamesElems_ = getNamesValue(String.valueOf(manager.getProperty(NAMES_ELEMS)));
        final Object uriObj = manager.getProperty(NAMESPACES_URI);
        fNamespacesURI_ = uriObj != null ? uriObj.toString() : XHTML_1_0_URI;
        fNamespaceContext_.reset();
        fNamespaceDeclSeen_ = false;
    }

    @Override
    public void startDocument(final XMLLocator locator, final String encoding,
            final NamespaceContext nscontext, final Augmentations augs) throws XNIException {
        fNamespaceContext_.reset();
        fNamespaceDeclSeen_ = false;
        super.startDocument(locator, encoding, fNamespaceContext_, augs);
    }

    @Override
    public void startElement(final QName element, final XMLAttributes attrs,
            final Augmentations augs) throws XNIException {
        if (fNamespaces_) {
            fNamespaceContext_.pushContext();
            fCurrentSynthesized_ = isSynthesizedAugs(augs);
            try {
                bindNamespaces(element, attrs);
            }
            finally {
                fCurrentSynthesized_ = false;
            }
        }
        super.startElement(element, attrs, augs);
    }

    @Override
    public void emptyElement(final QName element, final XMLAttributes attrs,
            final Augmentations augs) throws XNIException {
        if (fNamespaces_) {
            fNamespaceContext_.pushContext();
            fCurrentSynthesized_ = isSynthesizedAugs(augs);
            try {
                bindNamespaces(element, attrs);
            }
            finally {
                fCurrentSynthesized_ = false;
            }
        }
        super.emptyElement(element, attrs, augs);
        if (fNamespaces_) {
            fNamespaceContext_.popContext();
        }
    }

    private static boolean isSynthesizedAugs(final Augmentations augs) {
        return augs != null && augs.isSynthesized();
    }

    @Override
    public void endElement(final QName element, final Augmentations augs) throws XNIException {
        if (fNamespaces_) {
            splitQName(element);
            if (!"xmlns".equals(element.getPrefix())) {
                final String p = element.getPrefix() != null ? element.getPrefix() : "";
                final String uri = fNamespaceContext_.getURI(p);
                if (uri != null) {
                    element.setUri(uri);
                    if (element.getPrefix() == null && !isSynthesizedAugs(augs)) {
                        element.setPrefix("");
                    }
                }
            }
        }
        super.endElement(element, augs);
        if (fNamespaces_) {
            fNamespaceContext_.popContext();
        }
    }

    protected static short getNamesValue(final String value) {
        if ("lower".equals(value)) {
            return NAMES_LOWERCASE;
        }
        if ("upper".equals(value)) {
            return NAMES_UPPERCASE;
        }
        return NAMES_NO_CHANGE;
    }

    protected static String modifyName(final String name, final short mode) {
        return switch (mode) {
            case NAMES_UPPERCASE -> name.toUpperCase(Locale.ROOT);
            case NAMES_LOWERCASE -> name.toLowerCase(Locale.ROOT);
            default -> name;
        };
    }

    protected void bindNamespaces(final QName element, final XMLAttributes attrs) {
        splitQName(element);

        // First scan attributes for xmlns declarations (without allocating lowercased names).
        final int attrCount = attrs != null ? attrs.getLength() : 0;
        boolean hasColon = false;
        for (int i = 0; i < attrCount; i++) {
            final String rawname = attrs.getQName(i);
            final int colon = rawname.indexOf(':');
            if (colon > 0 && colon < rawname.length() - 1) {
                hasColon = true;
            }
            final int anamelen = rawname.length();
            if (anamelen >= 5) {
                final char c0 = rawname.charAt(0);
                if ((c0 == 'x' || c0 == 'X')
                        && (anamelen == 5 || (anamelen >= 6 && rawname.charAt(5) == ':'))
                        && rawname.regionMatches(true, 0, "xmlns", 0, 5)) {
                    final String local = anamelen == 5 ? "xmlns" : rawname.substring(6);
                    final String prefix = anamelen == 5 ? "" : modifyName(local, fNamesElems_);
                    String uri = attrs.getValue(i);
                    if (uri == null || uri.isEmpty()) {
                        uri = null;
                    }
                    else if (fOverrideNamespaces_ && prefix.isEmpty()) {
                        uri = fNamespacesURI_;
                    }
                    if (!("xmlns".equalsIgnoreCase(prefix)
                            || ("xml".equalsIgnoreCase(prefix) && !XML_URI.equals(uri)))) {
                        fNamespaceContext_.declarePrefix(prefix, uri);
                        fNamespaceDeclSeen_ = true;
                    }
                    fQName_.setValues(anamelen == 5 ? "" : "xmlns", local, rawname, XMLNS_URI);
                    attrs.setName(i, fQName_);
                }
            }
        }

        // Insert default XHTML namespace on <html> when requested and no explicit xmlns was seen.
        final String elemPrefix = element.getPrefix() != null ? element.getPrefix() : "";
        if (fInsertNamespaces_ && !fNamespaceDeclSeen_ && elemPrefix.isEmpty()) {
            final Element elem = htmlElements_.getElement(element.getRawname());
            if (elem != null && elem.code == HTMLElements.HTML) {
                fNamespaceContext_.declarePrefix("", fNamespacesURI_);
            }
        }

        // Bind element URI (preserve pre-set URI on synthesized elements when unbound).
        // Elements named "xmlns:foo" do not inherit the attribute-only xmlns namespace URI.
        if (!"xmlns".equals(elemPrefix)) {
            final String boundUri = fNamespaceContext_.getURI(elemPrefix);
            if (boundUri != null || fOverrideNamespaces_) {
                element.setUri(boundUri);
                if (boundUri != null && elemPrefix.isEmpty() && !fCurrentSynthesized_) {
                    element.setPrefix("");
                }
            }
        }

        // Bind prefixed attributes (skipped entirely in the common no-colon case).
        if (hasColon) {
            for (int i = 0; i < attrCount; i++) {
                final String rawname = attrs.getQName(i);
                final int colon = rawname.indexOf(':');
                if (colon > 0 && colon < rawname.length() - 1) {
                    final String prefix = rawname.substring(0, colon);
                    final String localpart = rawname.substring(colon + 1);
                    if (!"xmlns".equalsIgnoreCase(prefix)) {
                        String uri = fNamespaceContext_.getURI(prefix);
                        if (uri == null && fNamesElems_ != NAMES_NO_CHANGE) {
                            uri = fNamespaceContext_.getURI(modifyName(prefix, fNamesElems_));
                        }
                        if (uri != null) {
                            fQName_.setValues(prefix, localpart, rawname, uri);
                            attrs.setName(i, fQName_);
                        }
                    }
                }
            }
        }
    }

    private static void splitQName(final QName qname) {
        final String raw = qname.getRawname();
        if (raw == null) {
            return;
        }
        final int colon = raw.indexOf(':');
        if (colon > 0) {
            qname.setValues(raw.substring(0, colon), raw.substring(colon + 1), raw, qname.getUri());
        }
        else if (qname.getPrefix() != null || !raw.equals(qname.getLocalpart())) {
            qname.setValues(null, raw, raw, qname.getUri());
        }
    }

    /**
     * Lightweight, stack-based {@link NamespaceContext} avoiding per-element map allocations.
     */
    public static class NamespaceSupport implements NamespaceContext {

        private int fTop_;
        private int[] fLevels_ = new int[10];
        private Entry[] fEntries_ = new Entry[10];

        public NamespaceSupport() {
            reset();
        }

        @Override
        public String getURI(final String prefix) {
            final int end = fLevels_[fTop_];
            if (end == 2 && prefix.isEmpty()) {
                return null;
            }
            for (int i = end - 1; i >= 0; i--) {
                if (fEntries_[i].prefix_.equals(prefix)) {
                    return fEntries_[i].uri_;
                }
            }
            return null;
        }

        @Override
        public int getDeclaredPrefixCount() {
            return fTop_ > 0 ? fLevels_[fTop_] - fLevels_[fTop_ - 1] : 0;
        }

        @Override
        public String getDeclaredPrefixAt(final int index) {
            final int base = fTop_ > 0 ? fLevels_[fTop_ - 1] : 0;
            return fEntries_[base + index].prefix_;
        }

        public NamespaceContext getParentContext() {
            return this;
        }

        @Override
        public void reset() {
            Arrays.fill(fEntries_, 0, fLevels_[fTop_], null);
            fTop_ = 0;
            fLevels_[0] = 0;
            declarePrefix("xml", XML_URI);
            declarePrefix("xmlns", XMLNS_URI);
            pushContext();
        }

        @Override
        public void pushContext() {
            if (++fTop_ == fLevels_.length) {
                fLevels_ = Arrays.copyOf(fLevels_, fLevels_.length * 2);
            }
            fLevels_[fTop_] = fLevels_[fTop_ - 1];
        }

        @Override
        public void popContext() {
            if (fTop_ > 1) {
                final int newEnd = fLevels_[fTop_ - 1];
                final int oldEnd = fLevels_[fTop_];
                if (oldEnd > newEnd) {
                    Arrays.fill(fEntries_, newEnd, oldEnd, null);
                }
                fTop_--;
            }
        }

        @Override
        public boolean declarePrefix(final String prefix, final String uri) {
            if ("xmlns".equals(prefix) && !XMLNS_URI.equals(uri)) {
                return false;
            }
            if ("xml".equals(prefix) && !XML_URI.equals(uri)) {
                return false;
            }
            final int start = fTop_ > 0 ? fLevels_[fTop_ - 1] : 0;
            final int end = fLevels_[fTop_];
            for (int i = start; i < end; i++) {
                if (fEntries_[i].prefix_.equals(prefix)) {
                    fEntries_[i] = new Entry(prefix, uri);
                    return true;
                }
            }
            if (end == fEntries_.length) {
                fEntries_ = Arrays.copyOf(fEntries_, fEntries_.length * 2);
            }
            fEntries_[end] = new Entry(prefix, uri);
            fLevels_[fTop_] = end + 1;
            return true;
        }

        static final class Entry {
            public final String prefix_;
            public final String uri_;

            Entry(final String prefix, final String uri) {
                prefix_ = prefix;
                uri_ = uri;
            }
        }
    }
}
