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
package org.htmlunit.cyberneko.xerces.xni;

import java.util.Objects;

/**
 * Mutable qualified XML/HTML name holding prefix, localpart, rawname, and namespace URI.
 * Reused across XNI callbacks to minimize object allocation.
 */
public class QName implements Cloneable {

    private String prefix_;
    private String localpart_;
    private String rawname_;
    private String uri_;

    /**
     * Creates an empty {@code QName} with all fields {@code null}.
     */
    public QName() {
        // default empty name
    }

    /**
     * Creates a {@code QName} initialized with the supplied components.
     *
     * @param prefix namespace prefix (may be {@code null})
     * @param localpart local name (may be {@code null})
     * @param rawname raw prefixed name (may be {@code null})
     * @param uri namespace URI (may be {@code null})
     */
    public QName(final String prefix, final String localpart, final String rawname, final String uri) {
        prefix_ = prefix;
        localpart_ = localpart;
        rawname_ = rawname;
        uri_ = uri;
    }

    /**
     * Copy constructor creating an independent instance with the same field values.
     *
     * @param qname source qualified name
     */
    public QName(final QName qname) {
        prefix_ = qname.prefix_;
        localpart_ = qname.localpart_;
        rawname_ = qname.rawname_;
        uri_ = qname.uri_;
    }

    /**
     * Returns the namespace prefix, or {@code null}.
     *
     * @return the namespace prefix, or {@code null}
     */
    public String getPrefix() {
        return prefix_;
    }

    /**
     * Sets the namespace prefix.
     *
     * @param prefix new prefix
     */
    public void setPrefix(final String prefix) {
        prefix_ = prefix;
    }

    /**
     * Returns the local name, or {@code null}.
     *
     * @return the local name, or {@code null}
     */
    public String getLocalpart() {
        return localpart_;
    }

    /**
     * Returns the raw qualified name, or {@code null}.
     *
     * @return the raw qualified name, or {@code null}
     */
    public String getRawname() {
        return rawname_;
    }

    /**
     * Sets the raw qualified name.
     *
     * @param rawname new raw name
     */
    public void setRawname(final String rawname) {
        rawname_ = rawname;
    }

    /**
     * Returns the namespace URI, or {@code null}.
     *
     * @return the namespace URI, or {@code null}
     */
    public String getUri() {
        return uri_;
    }

    /**
     * Sets the namespace URI.
     *
     * @param uri new namespace URI
     */
    public void setUri(final String uri) {
        uri_ = uri;
    }

    /**
     * Copies all four components from {@code qname}.
     *
     * @param qname source name
     */
    public void setValues(final QName qname) {
        prefix_ = qname.prefix_;
        localpart_ = qname.localpart_;
        rawname_ = qname.rawname_;
        uri_ = qname.uri_;
    }

    /**
     * Assigns all four components directly.
     *
     * @param prefix namespace prefix
     * @param localpart local name
     * @param rawname raw qualified name
     * @param uri namespace URI
     */
    public void setValues(final String prefix, final String localpart, final String rawname, final String uri) {
        prefix_ = prefix;
        localpart_ = localpart;
        rawname_ = rawname;
        uri_ = uri;
    }

    /**
     * If {@link #rawname_} contains a colon, splits it in place into {@link #prefix_} and
     * {@link #localpart_}; otherwise leaves both unchanged.
     *
     * @return {@code this}
     */
    public QName splitQName() {
        if (rawname_ != null) {
            final int colon = rawname_.indexOf(':');
            if (colon != -1) {
                prefix_ = rawname_.substring(0, colon);
                localpart_ = rawname_.substring(colon + 1);
            }
        }
        return this;
    }

    @Override
    public Object clone() {
        return new QName(this);
    }

    @Override
    public int hashCode() {
        if (uri_ != null) {
            return uri_.hashCode() * 31 + Objects.hashCode(localpart_);
        }
        return Objects.hashCode(rawname_);
    }

    @Override
    public boolean equals(final Object obj) {
        if (this == obj) {
            return true;
        }
        if (!(obj instanceof QName other)) {
            return false;
        }
        if (uri_ != null || other.uri_ != null) {
            return Objects.equals(uri_, other.uri_) && Objects.equals(localpart_, other.localpart_);
        }
        return Objects.equals(rawname_, other.rawname_);
    }

    @Override
    public String toString() {
        final StringBuilder sb = new StringBuilder();
        boolean comma = false;
        if (prefix_ != null) {
            sb.append("prefix=\"").append(prefix_).append('"');
            comma = true;
        }
        if (localpart_ != null) {
            if (comma) {
                sb.append(',');
            }
            sb.append("localpart=\"").append(localpart_).append('"');
            comma = true;
        }
        if (rawname_ != null) {
            if (comma) {
                sb.append(',');
            }
            sb.append("rawname=\"").append(rawname_).append('"');
            comma = true;
        }
        if (uri_ != null) {
            if (comma) {
                sb.append(',');
            }
            sb.append("uri=\"").append(uri_).append('"');
        }
        return sb.toString();
    }
}
