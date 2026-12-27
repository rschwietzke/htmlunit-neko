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

import org.htmlunit.cyberneko.xerces.xni.XNIException;

/**
 * Receives warnings, recoverable errors, and fatal errors from an XNI parser.
 */
public interface XMLErrorHandler {

    /**
     * Reports a warning.
     *
     * @param domain error domain URI
     * @param key message key
     * @param exception parse exception containing location and message
     * @throws XNIException to abort parsing
     */
    void warning(String domain, String key, XMLParseException exception) throws XNIException;

    /**
     * Reports a recoverable error.
     *
     * @param domain error domain URI
     * @param key message key
     * @param exception parse exception containing location and message
     * @throws XNIException to abort parsing
     */
    void error(String domain, String key, XMLParseException exception) throws XNIException;

    /**
     * Reports a fatal error.
     *
     * @param domain error domain URI
     * @param key message key
     * @param exception parse exception containing location and message
     * @throws XNIException to abort parsing
     */
    void fatalError(String domain, String key, XMLParseException exception) throws XNIException;
}
