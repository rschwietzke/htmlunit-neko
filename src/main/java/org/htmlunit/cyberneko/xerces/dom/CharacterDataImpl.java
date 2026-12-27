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
package org.htmlunit.cyberneko.xerces.dom;

import org.htmlunit.cyberneko.xerces.util.DOMMessageFormatter;
import org.w3c.dom.DOMException;
import org.w3c.dom.Node;
import org.w3c.dom.NodeList;

/**
 * Shared base class for text, comment, CDATA section, and processing instruction nodes.
 */
public abstract class CharacterDataImpl extends ChildNode {

    private static final NodeList EMPTY_LIST = new NodeList() {
        @Override
        public Node item(final int index) {
            return null;
        }

        @Override
        public int getLength() {
            return 0;
        }
    };

    /** Character payload. */
    protected String data_;

    protected CharacterDataImpl(final CoreDocumentImpl ownerDocument, final String data) {
        super(ownerDocument);
        data_ = data != null ? data : "";
    }

    @Override
    public NodeList getChildNodes() {
        return EMPTY_LIST;
    }

    @Override
    public String getNodeValue() {
        return data_;
    }

    protected void setNodeValueInternal(final String value) {
        setNodeValueInternal(value, false);
    }

    protected void setNodeValueInternal(final String value, final boolean replace) {
        data_ = value != null ? value : "";
        changed();
    }

    @Override
    public void setNodeValue(final String value) {
        setNodeValueInternal(value);
    }

    public String getData() {
        return data_;
    }

    @Override
    public int getLength() {
        return data_.length();
    }

    public void appendData(final String data) {
        if (data != null && !data.isEmpty()) {
            setNodeValueInternal(data_ + data);
        }
    }

    public void deleteData(final int offset, final int count) throws DOMException {
        internalDeleteData(offset, count, false);
    }

    void internalDeleteData(final int offset, final int count, final boolean replace) throws DOMException {
        if (count < 0 || offset < 0 || offset > data_.length()) {
            throw new DOMException(DOMException.INDEX_SIZE_ERR,
                    DOMMessageFormatter.formatMessage("INDEX_SIZE_ERR", null));
        }
        final int end = Math.min(data_.length(), offset + count);
        setNodeValueInternal(data_.substring(0, offset) + data_.substring(end), replace);
    }

    public void insertData(final int offset, final String data) throws DOMException {
        internalInsertData(offset, data, false);
    }

    void internalInsertData(final int offset, final String data, final boolean replace) throws DOMException {
        if (offset < 0 || offset > data_.length()) {
            throw new DOMException(DOMException.INDEX_SIZE_ERR,
                    DOMMessageFormatter.formatMessage("INDEX_SIZE_ERR", null));
        }
        if (data != null && !data.isEmpty()) {
            setNodeValueInternal(data_.substring(0, offset) + data + data_.substring(offset), replace);
        }
    }

    public void replaceData(final int offset, final int count, final String data) throws DOMException {
        if (count < 0 || offset < 0 || offset > data_.length()) {
            throw new DOMException(DOMException.INDEX_SIZE_ERR,
                    DOMMessageFormatter.formatMessage("INDEX_SIZE_ERR", null));
        }
        final int end = Math.min(data_.length(), offset + count);
        final String replacement = data != null ? data : "";
        setNodeValueInternal(data_.substring(0, offset) + replacement + data_.substring(end), true);
    }

    public void setData(final String value) throws DOMException {
        setNodeValue(value);
    }

    public String substringData(final int offset, final int count) throws DOMException {
        if (count < 0 || offset < 0 || offset > data_.length()) {
            throw new DOMException(DOMException.INDEX_SIZE_ERR,
                    DOMMessageFormatter.formatMessage("INDEX_SIZE_ERR", null));
        }
        final int end = Math.min(data_.length(), offset + count);
        return data_.substring(offset, end);
    }
}
