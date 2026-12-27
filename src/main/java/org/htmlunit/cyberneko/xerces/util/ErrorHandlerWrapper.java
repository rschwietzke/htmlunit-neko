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

import org.htmlunit.cyberneko.xerces.xni.XNIException;
import org.htmlunit.cyberneko.xerces.xni.parser.XMLErrorHandler;
import org.htmlunit.cyberneko.xerces.xni.parser.XMLParseException;
import org.xml.sax.ErrorHandler;
import org.xml.sax.SAXException;
import org.xml.sax.SAXParseException;

/**
 * Adapts a SAX {@link ErrorHandler} to the XNI {@link XMLErrorHandler} contract.
 */
public class ErrorHandlerWrapper implements XMLErrorHandler {

    private ErrorHandler errorHandler_;

    /**
     * Wraps the given SAX error handler.
     *
     * @param errorHandler SAX handler (may be {@code null})
     */
    public ErrorHandlerWrapper(final ErrorHandler errorHandler) {
        errorHandler_ = errorHandler;
    }

    /**
     * Replaces the wrapped SAX error handler.
     *
     * @param errorHandler new SAX handler
     */
    public void setErrorHandler(final ErrorHandler errorHandler) {
        errorHandler_ = errorHandler;
    }

    /**
     * Returns the wrapped SAX error handler.
     *
     * @return current SAX handler
     */
    public ErrorHandler getErrorHandler() {
        return errorHandler_;
    }

    @Override
    public void warning(final String domain, final String key, final XMLParseException exception)
            throws XNIException {
        if (errorHandler_ != null) {
            try {
                errorHandler_.warning(createSAXParseException(exception));
            }
            catch (final SAXParseException e) {
                throw createXMLParseException(e);
            }
            catch (final SAXException e) {
                throw createXNIException(e);
            }
        }
    }

    @Override
    public void error(final String domain, final String key, final XMLParseException exception)
            throws XNIException {
        if (errorHandler_ != null) {
            try {
                errorHandler_.error(createSAXParseException(exception));
            }
            catch (final SAXParseException e) {
                throw createXMLParseException(e);
            }
            catch (final SAXException e) {
                throw createXNIException(e);
            }
        }
    }

    @Override
    public void fatalError(final String domain, final String key, final XMLParseException exception)
            throws XNIException {
        if (errorHandler_ != null) {
            try {
                errorHandler_.fatalError(createSAXParseException(exception));
            }
            catch (final SAXParseException e) {
                throw createXMLParseException(e);
            }
            catch (final SAXException e) {
                throw createXNIException(e);
            }
        }
    }

    /**
     * Converts an XNI {@link XMLParseException} into a {@link SAXParseException}.
     *
     * @param exception source XNI exception
     * @return equivalent SAX exception
     */
    protected static SAXParseException createSAXParseException(final XMLParseException exception) {
        return new SAXParseException(
                exception.getMessage(),
                exception.getPublicId(),
                exception.getSystemId(),
                exception.getLineNumber(),
                exception.getColumnNumber(),
                exception.getException());
    }

    /**
     * Converts a {@link SAXParseException} into an XNI {@link XMLParseException}.
     *
     * @param exception source SAX exception
     * @return equivalent XNI parse exception
     */
    protected static XMLParseException createXMLParseException(final SAXParseException exception) {
        final XMLLocatorImpl locator = new XMLLocatorImpl(
                exception.getPublicId(),
                exception.getSystemId(),
                exception.getLineNumber(),
                exception.getColumnNumber());
        final Exception wrapped = exception.getException();
        return new XMLParseException(locator, exception.getMessage(), wrapped != null ? wrapped : exception);
    }

    /**
     * Wraps a {@link SAXException} in an {@link XNIException}.
     *
     * @param exception source SAX exception
     * @return wrapped XNI exception
     */
    protected static XNIException createXNIException(final SAXException exception) {
        return new XNIException(exception.getMessage(), exception);
    }
}
