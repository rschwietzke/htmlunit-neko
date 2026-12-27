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
 * Thrown when an unrecognized or unsupported feature or property is configured on a parser.
 */
public class XMLConfigurationException extends XNIException {

    /** Indicates an unrecognized feature or property identifier. */
    public static final short NOT_RECOGNIZED = 0;

    /** Indicates a recognized but unsupported feature or property value. */
    public static final short NOT_SUPPORTED = 1;

    private final short type_;
    private final String identifier_;

    /**
     * Creates a configuration exception using the identifier as message.
     *
     * @param type {@link #NOT_RECOGNIZED} or {@link #NOT_SUPPORTED}
     * @param identifier feature or property identifier
     */
    public XMLConfigurationException(final short type, final String identifier) {
        this(type, identifier, identifier);
    }

    /**
     * Creates a configuration exception with an explicit message.
     *
     * @param type {@link #NOT_RECOGNIZED} or {@link #NOT_SUPPORTED}
     * @param identifier feature or property identifier
     * @param message detail message
     */
    public XMLConfigurationException(final short type, final String identifier, final String message) {
        super(message);
        type_ = type;
        identifier_ = identifier;
    }

    /**
     * Returns {@link #NOT_RECOGNIZED} or {@link #NOT_SUPPORTED}.
     *
     * @return {@link #NOT_RECOGNIZED} or {@link #NOT_SUPPORTED}
     */
    public short getType() {
        return type_;
    }

    /**
     * Returns offending feature or property identifier.
     *
     * @return offending feature or property identifier
     */
    public String getIdentifier() {
        return identifier_;
    }
}
