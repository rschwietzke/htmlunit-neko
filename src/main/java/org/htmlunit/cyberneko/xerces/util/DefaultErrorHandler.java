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
package org.htmlunit.cyberneko.xerces.util;

import java.io.OutputStreamWriter;
import java.io.PrintWriter;
import java.nio.charset.StandardCharsets;

import org.htmlunit.cyberneko.xerces.xni.XNIException;
import org.htmlunit.cyberneko.xerces.xni.parser.XMLErrorHandler;
import org.htmlunit.cyberneko.xerces.xni.parser.XMLParseException;

/**
 * Default {@link XMLErrorHandler} writing diagnostics to a {@link PrintWriter} (defaulting to
 * {@code System.err}) and rethrowing fatal errors.
 */
public class DefaultErrorHandler implements XMLErrorHandler {

    private final PrintWriter out_;

    /**
     * Creates a handler printing to {@code System.err}.
     */
    public DefaultErrorHandler() {
        this(new PrintWriter(new OutputStreamWriter(System.err, StandardCharsets.UTF_8)));
    }

    /**
     * Creates a handler printing to the specified writer.
     *
     * @param out diagnostic output writer
     */
    public DefaultErrorHandler(final PrintWriter out) {
        out_ = out;
    }

    @Override
    public void warning(final String domain, final String key, final XMLParseException exception)
            throws XNIException {
        printError("Warning", exception);
    }

    @Override
    public void error(final String domain, final String key, final XMLParseException exception)
            throws XNIException {
        printError("Error", exception);
    }

    @Override
    public void fatalError(final String domain, final String key, final XMLParseException exception)
            throws XNIException {
        printError("Fatal Error", exception);
        throw exception;
    }

    private void printError(final String type, final XMLParseException ex) {
        out_.print('[');
        out_.print(type);
        out_.print("] ");
        final String systemId = ex.getSystemId();
        if (systemId != null) {
            final int slash = systemId.lastIndexOf('/');
            out_.print(slash >= 0 ? systemId.substring(slash + 1) : systemId);
        }
        out_.print(':');
        out_.print(ex.getLineNumber());
        out_.print(':');
        out_.print(ex.getColumnNumber());
        out_.print(": ");
        out_.println(ex.getMessage());
        out_.flush();
    }
}
