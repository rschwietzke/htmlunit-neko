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

import java.io.InputStream;
import java.io.Reader;

/**
 * Encapsulates an input stream, reader, or system/public identifiers supplied to an XNI parser.
 */
public class XMLInputSource {

    private String publicId_;
    private String systemId_;
    private String baseSystemId_;
    private InputStream byteStream_;
    private Reader charStream_;
    private String encoding_;

    /**
     * Creates an input source identified by public/system/base IDs.
     *
     * @param publicId public identifier
     * @param systemId system identifier
     * @param baseSystemId base system identifier
     */
    public XMLInputSource(final String publicId, final String systemId, final String baseSystemId) {
        publicId_ = publicId;
        systemId_ = systemId;
        baseSystemId_ = baseSystemId;
    }

    /**
     * Creates an input source backed by a byte stream.
     *
     * @param publicId public identifier
     * @param systemId system identifier
     * @param baseSystemId base system identifier
     * @param byteStream raw byte stream
     * @param encoding optional character encoding name
     */
    public XMLInputSource(final String publicId, final String systemId, final String baseSystemId,
            final InputStream byteStream, final String encoding) {
        publicId_ = publicId;
        systemId_ = systemId;
        baseSystemId_ = baseSystemId;
        byteStream_ = byteStream;
        encoding_ = encoding;
    }

    /**
     * Creates an input source backed by a character reader.
     *
     * @param publicId public identifier
     * @param systemId system identifier
     * @param baseSystemId base system identifier
     * @param charStream character reader
     * @param encoding optional character encoding name
     */
    public XMLInputSource(final String publicId, final String systemId, final String baseSystemId,
            final Reader charStream, final String encoding) {
        publicId_ = publicId;
        systemId_ = systemId;
        baseSystemId_ = baseSystemId;
        charStream_ = charStream;
        encoding_ = encoding;
    }

    /**
     * Updates the value.
     *
     * @param publicId new public identifier
     */
    public void setPublicId(final String publicId) {
        publicId_ = publicId;
    }

    /**
     * Returns public identifier.
     *
     * @return public identifier
     */
    public String getPublicId() {
        return publicId_;
    }

    /**
     * Updates the value.
     *
     * @param systemId new system identifier
     */
    public void setSystemId(final String systemId) {
        systemId_ = systemId;
    }

    /**
     * Returns system identifier.
     *
     * @return system identifier
     */
    public String getSystemId() {
        return systemId_;
    }

    /**
     * Updates the value.
     *
     * @param baseSystemId new base system identifier
     */
    public void setBaseSystemId(final String baseSystemId) {
        baseSystemId_ = baseSystemId;
    }

    /**
     * Returns base system identifier.
     *
     * @return base system identifier
     */
    public String getBaseSystemId() {
        return baseSystemId_;
    }

    /**
     * Updates the value.
     *
     * @param byteStream new byte stream
     */
    public void setByteStream(final InputStream byteStream) {
        byteStream_ = byteStream;
    }

    /**
     * Returns byte stream or {@code null}.
     *
     * @return byte stream or {@code null}
     */
    public InputStream getByteStream() {
        return byteStream_;
    }

    /**
     * Updates the value.
     *
     * @param charStream new character stream
     */
    public void setCharacterStream(final Reader charStream) {
        charStream_ = charStream;
    }

    /**
     * Returns character stream or {@code null}.
     *
     * @return character stream or {@code null}
     */
    public Reader getCharacterStream() {
        return charStream_;
    }

    /**
     * Updates the value.
     *
     * @param encoding character encoding name
     */
    public void setEncoding(final String encoding) {
        encoding_ = encoding;
    }

    /**
     * Returns character encoding name or {@code null}.
     *
     * @return character encoding name or {@code null}
     */
    public String getEncoding() {
        return encoding_;
    }
}
