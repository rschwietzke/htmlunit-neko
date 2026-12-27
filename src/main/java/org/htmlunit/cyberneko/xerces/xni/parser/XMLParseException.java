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

import org.htmlunit.cyberneko.xerces.xni.XMLLocator;
import org.htmlunit.cyberneko.xerces.xni.XNIException;

/**
 * Parse exception capturing source location information from an {@link XMLLocator}.
 */
public class XMLParseException extends XNIException {

    private final String publicId_;
    private final String literalSystemId_;
    private final String expandedSystemId_;
    private final String baseSystemId_;
    private final int lineNumber_;
    private final int columnNumber_;
    private final int characterOffset_;

    /**
     * Creates a parse exception snapshot from {@code locator}.
     *
     * @param locator current locator (may be {@code null})
     * @param message detail message
     */
    public XMLParseException(final XMLLocator locator, final String message) {
        super(message);
        if (locator != null) {
            publicId_ = locator.getPublicId();
            literalSystemId_ = locator.getLiteralSystemId();
            expandedSystemId_ = locator.getSystemId();
            baseSystemId_ = locator.getBaseSystemId();
            lineNumber_ = locator.getLineNumber();
            columnNumber_ = locator.getColumnNumber();
            characterOffset_ = locator.getCharacterOffset();
        }
        else {
            publicId_ = null;
            literalSystemId_ = null;
            expandedSystemId_ = null;
            baseSystemId_ = null;
            lineNumber_ = -1;
            columnNumber_ = -1;
            characterOffset_ = -1;
        }
    }

    /**
     * Creates a parse exception snapshot with a wrapped cause.
     *
     * @param locator current locator (may be {@code null})
     * @param message detail message
     * @param exception wrapped cause
     */
    public XMLParseException(final XMLLocator locator, final String message, final Exception exception) {
        super(message, exception);
        if (locator != null) {
            publicId_ = locator.getPublicId();
            literalSystemId_ = locator.getLiteralSystemId();
            expandedSystemId_ = locator.getSystemId();
            baseSystemId_ = locator.getBaseSystemId();
            lineNumber_ = locator.getLineNumber();
            columnNumber_ = locator.getColumnNumber();
            characterOffset_ = locator.getCharacterOffset();
        }
        else {
            publicId_ = null;
            literalSystemId_ = null;
            expandedSystemId_ = null;
            baseSystemId_ = null;
            lineNumber_ = -1;
            columnNumber_ = -1;
            characterOffset_ = -1;
        }
    }

    /**
     * Returns public ID at error location.
     *
     * @return public ID at error location
     */
    public String getPublicId() {
        return publicId_;
    }

    /**
     * Returns expanded system ID at error location.
     *
     * @return expanded system ID at error location
     */
    public String getSystemId() {
        return expandedSystemId_;
    }

    /**
     * Returns literal system ID at error location.
     *
     * @return literal system ID at error location
     */
    public String getLiteralSystemId() {
        return literalSystemId_;
    }

    /**
     * Returns base system ID at error location.
     *
     * @return base system ID at error location
     */
    public String getBaseSystemId() {
        return baseSystemId_;
    }

    /**
     * Returns 1-based line number, or {@code -1}.
     *
     * @return 1-based line number, or {@code -1}
     */
    public int getLineNumber() {
        return lineNumber_;
    }

    /**
     * Returns 1-based column number, or {@code -1}.
     *
     * @return 1-based column number, or {@code -1}
     */
    public int getColumnNumber() {
        return columnNumber_;
    }

    /**
     * Returns 0-based character offset, or {@code -1}.
     *
     * @return 0-based character offset, or {@code -1}
     */
    public int getCharacterOffset() {
        return characterOffset_;
    }

    @Override
    public String toString() {
        final StringBuilder sb = new StringBuilder();
        if (publicId_ != null) {
            sb.append(publicId_);
        }
        sb.append(':');
        if (literalSystemId_ != null) {
            sb.append(literalSystemId_);
        }
        sb.append(':');
        if (expandedSystemId_ != null) {
            sb.append(expandedSystemId_);
        }
        sb.append(':');
        if (lineNumber_ != -1) {
            sb.append(lineNumber_);
        }
        sb.append(':');
        if (columnNumber_ != -1) {
            sb.append(columnNumber_);
        }
        sb.append(':');
        if (characterOffset_ != -1) {
            sb.append(characterOffset_);
        }
        sb.append(':');
        final String msg = getMessage();
        if (msg != null) {
            sb.append(msg);
        }
        return sb.toString();
    }
}
