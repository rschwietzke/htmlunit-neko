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

import org.w3c.dom.html.HTMLInputElement;

/**
 * HTML DOM element implementation for {@code HTMLInputElementImpl}.
 */
public class HTMLInputElementImpl extends HTMLElementImpl implements HTMLInputElement, HTMLFormControl {

    public HTMLInputElementImpl(final HTMLDocumentImpl owner, final String name) {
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
    public boolean getDefaultChecked() {
        return getBinary("checked");
    }

    @Override
    public void setDefaultChecked(final boolean defaultChecked) {
        setAttribute("checked", defaultChecked);
    }

    @Override
    public String getAccept() {
        return getAttribute("accept");
    }

    @Override
    public void setAccept(final String accept) {
        setAttribute("accept", accept);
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
    public String getAlign() {
        return getCapitalized("align");
    }

    @Override
    public void setAlign(final String align) {
        setAttribute("align", align);
    }

    @Override
    public String getAlt() {
        return getAttribute("alt");
    }

    @Override
    public void setAlt(final String alt) {
        setAttribute("alt", alt);
    }

    @Override
    public boolean getChecked() {
        return getBinary("checked");
    }

    @Override
    public void setChecked(final boolean checked) {
        setAttribute("checked", checked);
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
    public int getMaxLength() {
        return getInteger("maxlength");
    }

    @Override
    public void setMaxLength(final int maxLength) {
        setAttribute("maxlength", String.valueOf(maxLength));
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
    public String getSize() {
        return getAttribute("size");
    }

    @Override
    public void setSize(final String size) {
        setAttribute("size", size);
    }

    @Override
    public String getSrc() {
        return getAttribute("src");
    }

    @Override
    public void setSrc(final String src) {
        setAttribute("src", src);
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
    public String getUseMap() {
        return getAttribute("usemap");
    }

    @Override
    public void setUseMap(final String useMap) {
        setAttribute("usemap", useMap);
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

    @Override
    public void click() {
        // no-op in standalone DOM
    }
}
