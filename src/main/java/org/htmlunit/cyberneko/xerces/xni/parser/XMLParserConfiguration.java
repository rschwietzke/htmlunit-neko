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
package org.htmlunit.cyberneko.xerces.xni.parser;

import java.io.IOException;

import org.htmlunit.cyberneko.xerces.xni.XMLDocumentHandler;
import org.htmlunit.cyberneko.xerces.xni.XNIException;

/**
 * Configuration and execution entry point for an XNI parser pipeline (push and pull modes).
 */
public interface XMLParserConfiguration {

    /**
     * Parses a complete document from {@code inputSource}.
     *
     * @param inputSource document input
     * @throws XNIException on handler or parse error
     * @throws IOException on I/O failure
     */
    void parse(XMLInputSource inputSource) throws XNIException, IOException;

    /**
     * Registers additional recognized feature identifiers.
     *
     * @param featureIds feature IDs to recognize
     */
    void addRecognizedFeatures(String[] featureIds);

    /**
     * Sets a feature state.
     *
     * @param featureId feature ID
     * @param state new state
     * @throws XMLConfigurationException if unrecognized or unsupported
     */
    void setFeature(String featureId, boolean state) throws XMLConfigurationException;

    /**
     * Gets a feature state.
     *
     * @param featureId feature ID
     * @return current state
     * @throws XMLConfigurationException if unrecognized
     */
    boolean getFeature(String featureId) throws XMLConfigurationException;

    /**
     * Registers additional recognized property identifiers.
     *
     * @param propertyIds property IDs to recognize
     */
    void addRecognizedProperties(String[] propertyIds);

    /**
     * Sets a property value.
     *
     * @param propertyId property ID
     * @param value new value
     * @throws XMLConfigurationException if unrecognized or unsupported
     */
    void setProperty(String propertyId, Object value) throws XMLConfigurationException;

    /**
     * Gets a property value.
     *
     * @param propertyId property ID
     * @return current value
     * @throws XMLConfigurationException if unrecognized
     */
    Object getProperty(String propertyId) throws XMLConfigurationException;

    /**
     * Sets the error handler for this configuration.
     *
     * @param errorHandler error handler
     */
    void setErrorHandler(XMLErrorHandler errorHandler);

    /**
     * Returns the configured error handler.
     *
     * @return error handler or {@code null}
     */
    XMLErrorHandler getErrorHandler();

    /**
     * Sets the terminal document handler receiving pipeline events.
     *
     * @param documentHandler document handler
     */
    void setDocumentHandler(XMLDocumentHandler documentHandler);

    /**
     * Returns the terminal document handler.
     *
     * @return document handler or {@code null}
     */
    XMLDocumentHandler getDocumentHandler();

    /**
     * Prepares the parser for incremental pull parsing via {@link #parse(boolean)}.
     *
     * @param inputSource document input
     * @throws XMLConfigurationException on configuration error
     * @throws IOException on I/O failure
     */
    void setInputSource(XMLInputSource inputSource) throws XMLConfigurationException, IOException;

    /**
     * Parses either the remainder of the document ({@code complete == true}) or one step
     * ({@code complete == false}).
     *
     * @param complete whether to parse to EOF
     * @return {@code true} if more input remains to be parsed
     * @throws XNIException on handler or parse error
     * @throws IOException on I/O failure
     */
    boolean parse(boolean complete) throws XNIException, IOException;

    /**
     * Releases resources (readers, streams, large buffers) after parsing finishes.
     */
    void cleanup();
}
