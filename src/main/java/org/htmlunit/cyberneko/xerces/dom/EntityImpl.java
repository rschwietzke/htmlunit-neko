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

import org.w3c.dom.Entity;
import org.w3c.dom.Node;

/**
 * DOM {@link Entity} node implementation.
 */
public class EntityImpl extends ParentNode implements Entity {

    private final String name_;
    private String publicId_;
    private String systemId_;
    private String encoding_;
    private String inputEncoding_;
    private String version_;
    private String notationName_;
    private String baseURI_;

    public EntityImpl(final CoreDocumentImpl ownerDocument, final String name) {
        super(ownerDocument);
        name_ = name;
    }

    @Override
    public short getNodeType() {
        return ENTITY_NODE;
    }

    @Override
    public String getNodeName() {
        return name_;
    }

    @Override
    public Node cloneNode(final boolean deep) {
        return super.cloneNode(deep);
    }

    @Override
    public String getPublicId() {
        return publicId_;
    }

    @Override
    public String getSystemId() {
        return systemId_;
    }

    @Override
    public String getXmlVersion() {
        return version_;
    }

    @Override
    public String getXmlEncoding() {
        return encoding_;
    }

    @Override
    public String getNotationName() {
        return notationName_;
    }

    public void setPublicId(final String id) {
        publicId_ = id;
    }

    public void setXmlEncoding(final String value) {
        encoding_ = value;
    }

    @Override
    public String getInputEncoding() {
        return inputEncoding_;
    }

    public void setInputEncoding(final String inputEncoding) {
        inputEncoding_ = inputEncoding;
    }

    public void setXmlVersion(final String value) {
        version_ = value;
    }

    public void setSystemId(final String id) {
        systemId_ = id;
    }

    public void setNotationName(final String name) {
        notationName_ = name;
    }

    @Override
    public String getBaseURI() {
        return baseURI_;
    }

    public void setBaseURI(final String uri) {
        baseURI_ = uri;
    }
}
