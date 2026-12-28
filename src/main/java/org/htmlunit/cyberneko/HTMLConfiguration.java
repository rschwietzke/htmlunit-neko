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

import java.io.IOException;
import java.text.MessageFormat;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.MissingResourceException;
import java.util.ResourceBundle;
import java.util.Set;

import org.htmlunit.cyberneko.HTMLScanner.IncrementalEvaluation;
import org.htmlunit.cyberneko.filters.NamespaceBinder;
import org.htmlunit.cyberneko.xerces.xni.XMLDocumentHandler;
import org.htmlunit.cyberneko.xerces.xni.XNIException;
import org.htmlunit.cyberneko.xerces.xni.parser.XMLConfigurationException;
import org.htmlunit.cyberneko.xerces.xni.parser.XMLDocumentFilter;
import org.htmlunit.cyberneko.xerces.xni.parser.XMLDocumentSource;
import org.htmlunit.cyberneko.xerces.xni.parser.XMLErrorHandler;
import org.htmlunit.cyberneko.xerces.xni.parser.XMLInputSource;
import org.htmlunit.cyberneko.xerces.xni.parser.XMLParseException;
import org.htmlunit.cyberneko.xerces.xni.parser.XMLParserConfiguration;

/**
 * Default XNI parser configuration wiring {@link HTMLScanner} &rarr; {@link HTMLTagBalancer}
 * &rarr; {@link NamespaceBinder} &rarr; optional user {@link XMLDocumentFilter}s &rarr;
 * {@link XMLDocumentHandler}.
 */
public class HTMLConfiguration implements XMLParserConfiguration {

    protected static final String NAMESPACES = "http://xml.org/sax/features/namespaces";
    protected static final String AUGMENTATIONS = "http://cyberneko.org/html/features/augmentations";
    protected static final String REPORT_ERRORS = "http://cyberneko.org/html/features/report-errors";
    protected static final String SIMPLE_ERROR_FORMAT =
            "http://cyberneko.org/html/features/report-errors/simple";

    protected static final String NAMES_ELEMS = "http://cyberneko.org/html/properties/names/elems";
    protected static final String NAMES_ATTRS = "http://cyberneko.org/html/properties/names/attrs";
    public static final String FILTERS = "http://cyberneko.org/html/properties/filters";
    protected static final String ERROR_REPORTER = "http://cyberneko.org/html/properties/error-reporter";
    private static final String ERROR_HANDLER = "http://apache.org/xml/properties/internal/error-handler";
    protected static final String ERROR_DOMAIN = "http://cyberneko.org/html";

    private static final String BALANCE_TAGS = "http://cyberneko.org/html/features/balance-tags";
    private static final String ERROR_MESSAGES_BUNDLE = "org.htmlunit.cyberneko.res.ErrorMessages";

    private final HTMLElementsProvider htmlElementsProvider_;
    private final List<HTMLComponent> htmlComponents_ = new ArrayList<>(4);
    private final List<HTMLComponent> filterComponents_ = new ArrayList<>(2);
    private final Set<String> recognizedFeatures_ = new HashSet<>(32);
    private final Set<String> recognizedProperties_ = new HashSet<>(32);
    private final Map<String, Boolean> features_ = new HashMap<>(32);
    private final Map<String, Object> properties_ = new HashMap<>(32);

    private XMLDocumentHandler documentHandler_;
    private final ErrorReporter errorReporter_ = new ErrorReporter();
    private final HTMLTagBalancer tagBalancer_;
    private final NamespaceBinder namespaceBinder_;

    XMLErrorHandler errorHandler_;
    final HTMLScanner documentScanner_;

    public HTMLConfiguration() {
        this(new HTMLElements());
    }

    public HTMLConfiguration(final HTMLElements htmlElements) {
        this((HTMLElementsProvider) htmlElements);
    }

    public HTMLConfiguration(final HTMLElementsProvider htmlElementsProvider) {
        htmlElementsProvider_ = htmlElementsProvider;

        final String[] baseFeatures = {
            NAMESPACES,
            AUGMENTATIONS,
            REPORT_ERRORS,
            SIMPLE_ERROR_FORMAT,
            BALANCE_TAGS
        };
        addRecognizedFeatures(baseFeatures);
        features_.put(NAMESPACES, Boolean.TRUE);
        features_.put(AUGMENTATIONS, Boolean.FALSE);
        features_.put(REPORT_ERRORS, Boolean.FALSE);
        features_.put(SIMPLE_ERROR_FORMAT, Boolean.FALSE);
        features_.put(BALANCE_TAGS, Boolean.TRUE);

        final String[] baseProperties = {
            NAMES_ELEMS,
            NAMES_ATTRS,
            FILTERS,
            ERROR_REPORTER,
            ERROR_HANDLER
        };
        addRecognizedProperties(baseProperties);
        properties_.put(NAMES_ELEMS, "no-change");
        properties_.put(NAMES_ATTRS, "lower");
        properties_.put(ERROR_REPORTER, errorReporter_);

        documentScanner_ = createDocumentScanner();
        addComponent(documentScanner_);

        tagBalancer_ = new HTMLTagBalancer(this);
        addComponent(tagBalancer_);

        namespaceBinder_ = new NamespaceBinder(this);
        addComponent(namespaceBinder_);
    }

    protected HTMLScanner createDocumentScanner() {
        return new HTMLScanner(this);
    }

    public void pushInputSource(final XMLInputSource inputSource) {
        documentScanner_.pushInputSource(inputSource);
    }

    public void evaluateInputSource(final XMLInputSource inputSource) {
        documentScanner_.evaluateInputSource(inputSource);
    }

    public IncrementalEvaluation startIncrementalEvaluation(final String systemId) {
        return documentScanner_.startIncrementalEvaluation(systemId);
    }

    public IncrementalEvaluation startScriptCreatedParser(final String systemId) throws IOException {
        reset();
        return documentScanner_.startScriptCreatedDocument(systemId);
    }

    public void closeScriptCreatedParser(final IncrementalEvaluation evaluation) throws IOException {
        if (evaluation != null) {
            evaluation.finish();
        }
        documentScanner_.endDocument();
    }

    @Override
    public void setFeature(final String featureId, final boolean state) throws XMLConfigurationException {
        checkFeature(featureId);
        features_.put(featureId, Boolean.valueOf(state));
        for (int i = 0; i < htmlComponents_.size(); i++) {
            htmlComponents_.get(i).setFeature(featureId, state);
        }
    }

    @Override
    public void setProperty(final String propertyId, final Object value) throws XMLConfigurationException {
        checkProperty(propertyId);
        properties_.put(propertyId, value);
        if (NAMES_ELEMS.equals(propertyId) || NAMES_ATTRS.equals(propertyId)) {
            for (int i = 0; i < htmlComponents_.size(); i++) {
                htmlComponents_.get(i).setProperty(propertyId, value);
            }
            return;
        }
        if (FILTERS.equals(propertyId)) {
            if (!filterComponents_.isEmpty()) {
                htmlComponents_.removeAll(filterComponents_);
                filterComponents_.clear();
            }
            if (value instanceof XMLDocumentFilter[] filters) {
                for (final XMLDocumentFilter filter : filters) {
                    if (filter instanceof HTMLComponent component
                            && component != documentScanner_
                            && component != tagBalancer_
                            && component != namespaceBinder_) {
                        filterComponents_.add(component);
                        addComponent(component);
                    }
                }
            }
            return;
        }
        for (int i = 0; i < htmlComponents_.size(); i++) {
            htmlComponents_.get(i).setProperty(propertyId, value);
        }
    }

    @Override
    public void setDocumentHandler(final XMLDocumentHandler handler) {
        documentHandler_ = handler;
        if (handler instanceof HTMLTagBalancingListener listener) {
            tagBalancer_.setTagBalancingListener(listener);
        }
        else {
            tagBalancer_.setTagBalancingListener(null);
        }
    }

    @Override
    public XMLDocumentHandler getDocumentHandler() {
        return documentHandler_;
    }

    @Override
    public void setErrorHandler(final XMLErrorHandler handler) {
        errorHandler_ = handler;
    }

    @Override
    public XMLErrorHandler getErrorHandler() {
        return errorHandler_;
    }

    public HTMLElementsProvider getHtmlElements() {
        return htmlElementsProvider_;
    }

    public List<HTMLComponent> getHtmlComponents() {
        return htmlComponents_;
    }

    public HTMLScanner getDocumentScanner() {
        return documentScanner_;
    }

    public HTMLTagBalancer getTagBalancer() {
        return tagBalancer_;
    }

    public NamespaceBinder getNamespaceBinder() {
        return namespaceBinder_;
    }

    @Override
    public void parse(final XMLInputSource source) throws XNIException, IOException {
        try {
            setInputSource(source);
            parse(true);
        }
        finally {
            documentScanner_.cleanup(true);
            tagBalancer_.cleanup();
        }
    }

    @Override
    public void setInputSource(final XMLInputSource inputSource)
            throws XMLConfigurationException, IOException {
        reset();
        documentScanner_.setInputSource(inputSource);
    }

    @Override
    public boolean parse(final boolean complete) throws XNIException, IOException {
        return documentScanner_.scanDocument(complete);
    }

    @Override
    public void cleanup() {
        documentScanner_.cleanup(true);
        tagBalancer_.cleanup();
    }

    protected void addComponent(final HTMLComponent component) {
        if (!htmlComponents_.contains(component)) {
            htmlComponents_.add(component);
        }
        final String[] compFeatures = component instanceof HTMLScanner
                ? HTMLScanner.recognizedFeaturesInternal()
                : component instanceof HTMLTagBalancer
                        ? HTMLTagBalancer.recognizedFeaturesInternal()
                        : component.getRecognizedFeatures();
        addRecognizedFeatures(compFeatures);
        if (compFeatures != null) {
            for (final String fid : compFeatures) {
                if (!features_.containsKey(fid)) {
                    final Boolean def = component.getFeatureDefault(fid);
                    if (def != null) {
                        features_.put(fid, def);
                    }
                }
            }
        }
        final String[] compProps = component instanceof HTMLScanner
                ? HTMLScanner.recognizedPropertiesInternal()
                : component instanceof HTMLTagBalancer
                        ? HTMLTagBalancer.recognizedPropertiesInternal()
                        : component.getRecognizedProperties();
        addRecognizedProperties(compProps);
        if (compProps != null) {
            for (final String pid : compProps) {
                if (!properties_.containsKey(pid)) {
                    final Object def = component.getPropertyDefault(pid);
                    if (def != null) {
                        properties_.put(pid, def);
                    }
                }
            }
        }
    }

    protected void reset() throws XMLConfigurationException {
        // Wire pipeline: scanner -> namespaceBinder -> tagBalancer -> user filters -> documentHandler
        XMLDocumentSource lastSource = documentScanner_;
        final boolean namespaces = getFeature(NAMESPACES);
        if (namespaces) {
            lastSource.setDocumentHandler(namespaceBinder_);
            namespaceBinder_.setDocumentSource(lastSource);
            lastSource = namespaceBinder_;
        }

        final boolean balanceTags = getFeatureOrDefault("http://cyberneko.org/html/features/balance-tags", true);
        if (balanceTags) {
            lastSource.setDocumentHandler(tagBalancer_);
            tagBalancer_.setDocumentSource(lastSource);
            lastSource = tagBalancer_;
        }

        final Object filtersObj = properties_.get(FILTERS);
        if (filtersObj instanceof XMLDocumentFilter[] filters) {
            for (final XMLDocumentFilter filter : filters) {
                if (filter != null) {
                    lastSource.setDocumentHandler(filter);
                    filter.setDocumentSource(lastSource);
                    lastSource = filter;
                }
            }
        }

        lastSource.setDocumentHandler(documentHandler_);

        // Reset all registered components.
        for (int i = 0; i < htmlComponents_.size(); i++) {
            htmlComponents_.get(i).reset(this);
        }
    }

    private boolean getFeatureOrDefault(final String featureId, final boolean defaultValue) {
        final Boolean val = features_.get(featureId);
        return val != null ? val.booleanValue() : defaultValue;
    }

    @Override
    public void addRecognizedFeatures(final String[] featureIds) {
        if (featureIds == null) {
            return;
        }
        for (final String fid : featureIds) {
            recognizedFeatures_.add(fid);
        }
    }

    @Override
    public void addRecognizedProperties(final String[] propertyIds) {
        if (propertyIds == null) {
            return;
        }
        for (final String pid : propertyIds) {
            recognizedProperties_.add(pid);
        }
    }

    @Override
    public boolean getFeature(final String featureId) throws XMLConfigurationException {
        checkFeature(featureId);
        final Boolean val = features_.get(featureId);
        return val != null && val.booleanValue();
    }

    @Override
    public Object getProperty(final String propertyId) throws XMLConfigurationException {
        checkProperty(propertyId);
        return properties_.get(propertyId);
    }

    protected void checkFeature(final String featureId) throws XMLConfigurationException {
        if (!recognizedFeatures_.contains(featureId)) {
            throw new XMLConfigurationException(XMLConfigurationException.NOT_RECOGNIZED, featureId);
        }
    }

    protected void checkProperty(final String propertyId) throws XMLConfigurationException {
        if (!recognizedProperties_.contains(propertyId)) {
            throw new XMLConfigurationException(XMLConfigurationException.NOT_RECOGNIZED, propertyId);
        }
    }

    /**
     * Default {@link HTMLErrorReporter} formatting messages from {@code ErrorMessages.properties}
     * and forwarding warnings/errors to the configured {@link XMLErrorHandler}.
     */
    protected class ErrorReporter implements HTMLErrorReporter {

        private ResourceBundle errorMessages_;

        protected ErrorReporter() {
            // default constructor
        }

        @Override
        public String formatMessage(final String key, final Object[] args) {
            if (Boolean.TRUE.equals(features_.get(SIMPLE_ERROR_FORMAT))) {
                return formatSimpleMessage(key, args);
            }
            if (errorMessages_ == null) {
                try {
                    errorMessages_ = ResourceBundle.getBundle(ERROR_MESSAGES_BUNDLE, Locale.ROOT);
                }
                catch (final MissingResourceException ignored) {
                    return formatSimpleMessage(key, args);
                }
            }
            try {
                final String pattern = errorMessages_.getString(key);
                return MessageFormat.format(pattern, args);
            }
            catch (final MissingResourceException ignored) {
                return formatSimpleMessage(key, args);
            }
        }

        @Override
        public void reportWarning(final String key, final Object[] args) throws XMLParseException {
            if (errorHandler_ != null) {
                errorHandler_.warning(ERROR_DOMAIN, key, createException(key, args));
            }
        }

        @Override
        public void reportError(final String key, final Object[] args) throws XMLParseException {
            if (errorHandler_ != null) {
                errorHandler_.error(ERROR_DOMAIN, key, createException(key, args));
            }
        }

        protected XMLParseException createException(final String key, final Object[] args) {
            return new XMLParseException(documentScanner_, formatMessage(key, args));
        }

        protected String formatSimpleMessage(final String key, final Object[] args) {
            final StringBuilder sb = new StringBuilder();
            sb.append(ERROR_DOMAIN).append('#').append(key);
            if (args != null && args.length > 0) {
                sb.append('\t');
                for (int i = 0; i < args.length; i++) {
                    if (i > 0) {
                        sb.append('\t');
                    }
                    sb.append(args[i]);
                }
            }
            return sb.toString();
        }
    }
}
