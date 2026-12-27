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
package org.htmlunit.cyberneko.html.dom;

import org.w3c.dom.html.HTMLTextAreaElement;

/**
 * HTML DOM element implementation for {@code HTMLTextAreaElementImpl}.
 */
public class HTMLTextAreaElementImpl extends HTMLElementImpl implements HTMLTextAreaElement, HTMLFormControl {

    public HTMLTextAreaElementImpl(final HTMLDocumentImpl owner, final String name) {
        super(owner, name);
    }

    @Override
    public String getDefaultValue() {
        return getAttribute("value");
    }

    @Override
    public void setDefaultValue(final String defaultValue) {
        setAttribute("value", defaultValue);
    }

    @Override
    public String getAccessKey() {
        return getAttribute("accesskey");
    }

    @Override
    public void setAccessKey(final String accessKey) {
        setAttribute("accesskey", accessKey);
    }

    @Override
    public int getCols() {
        return getInteger("cols");
    }

    @Override
    public void setCols(final int cols) {
        setAttribute("cols", String.valueOf(cols));
    }

    @Override
    public boolean getDisabled() {
        return getBinary("disabled");
    }

    @Override
    public void setDisabled(final boolean disabled) {
        setAttribute("disabled", disabled);
    }

    @Override
    public String getName() {
        return getAttribute("name");
    }

    @Override
    public void setName(final String name) {
        setAttribute("name", name);
    }

    @Override
    public boolean getReadOnly() {
        return getBinary("readonly");
    }

    @Override
    public void setReadOnly(final boolean readOnly) {
        setAttribute("readonly", readOnly);
    }

    @Override
    public int getRows() {
        return getInteger("rows");
    }

    @Override
    public void setRows(final int rows) {
        setAttribute("rows", String.valueOf(rows));
    }

    @Override
    public int getTabIndex() {
        return getInteger("tabindex");
    }

    @Override
    public void setTabIndex(final int tabIndex) {
        setAttribute("tabindex", String.valueOf(tabIndex));
    }

    @Override
    public String getType() {
        return getAttribute("type");
    }

    @Override
    public String getValue() {
        return getAttribute("value");
    }

    @Override
    public void setValue(final String value) {
        setAttribute("value", value);
    }

    @Override
    public void blur() {
        // no-op in standalone DOM
    }

    @Override
    public void focus() {
        // no-op in standalone DOM
    }

    @Override
    public void select() {
        // no-op in standalone DOM
    }
}
