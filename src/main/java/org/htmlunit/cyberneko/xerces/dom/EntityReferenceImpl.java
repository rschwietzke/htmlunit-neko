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

import org.w3c.dom.DocumentType;
import org.w3c.dom.Entity;
import org.w3c.dom.EntityReference;
import org.w3c.dom.NamedNodeMap;
import org.w3c.dom.Node;

/**
 * DOM {@link EntityReference} node implementation.
 */
public class EntityReferenceImpl extends ParentNode implements EntityReference {

    protected final String name;

    public EntityReferenceImpl(final CoreDocumentImpl ownerDocument, final String name) {
        super(ownerDocument);
        this.name = name;
    }

    @Override
    public short getNodeType() {
        return ENTITY_REFERENCE_NODE;
    }

    @Override
    public String getNodeName() {
        return name;
    }

    @Override
    public Node cloneNode(final boolean deep) {
        return super.cloneNode(deep);
    }

    @Override
    public String getBaseURI() {
        final DocumentType doctype = ownerDocument != null ? ownerDocument.getDoctype() : null;
        if (doctype != null) {
            final NamedNodeMap entities = doctype.getEntities();
            if (entities != null) {
                final Entity ent = (Entity) entities.getNamedItem(name);
                if (ent != null) {
                    return ent.getBaseURI();
                }
            }
        }
        final Node parent = getParentNode();
        return parent != null ? parent.getBaseURI() : null;
    }

    protected String getEntityRefValue() {
        return null;
    }

    @Override
    protected void synchronizeChildren() {
        needsSyncChildren(false);
    }
}
