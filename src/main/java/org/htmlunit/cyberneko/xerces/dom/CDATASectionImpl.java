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

import org.w3c.dom.CDATASection;

/**
 * DOM {@link CDATASection} node implementation.
 */
public class CDATASectionImpl extends TextImpl implements CDATASection {

    public CDATASectionImpl(final CoreDocumentImpl ownerDocument, final String data) {
        super(ownerDocument, data);
    }

    @Override
    public short getNodeType() {
        return CDATA_SECTION_NODE;
    }

    @Override
    public String getNodeName() {
        return "#cdata-section";
    }
}
