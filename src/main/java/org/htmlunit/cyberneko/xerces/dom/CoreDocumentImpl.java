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

import java.net.URI;
import java.net.URISyntaxException;
import java.util.HashMap;
import java.util.Map;
import java.util.WeakHashMap;

import org.htmlunit.cyberneko.xerces.util.DOMMessageFormatter;
import org.htmlunit.cyberneko.xerces.util.XML11Char;
import org.htmlunit.cyberneko.xerces.util.XMLChar;
import org.w3c.dom.Attr;
import org.w3c.dom.CDATASection;
import org.w3c.dom.Comment;
import org.w3c.dom.DOMConfiguration;
import org.w3c.dom.DOMException;
import org.w3c.dom.DOMImplementation;
import org.w3c.dom.Document;
import org.w3c.dom.DocumentFragment;
import org.w3c.dom.DocumentType;
import org.w3c.dom.Element;
import org.w3c.dom.Entity;
import org.w3c.dom.EntityReference;
import org.w3c.dom.NamedNodeMap;
import org.w3c.dom.Node;
import org.w3c.dom.NodeList;
import org.w3c.dom.ProcessingInstruction;
import org.w3c.dom.Text;
import org.w3c.dom.events.EventListener;

/**
 * Core W3C DOM Level 3 {@link Document} implementation. Lazily allocates identifier and node-number
 * maps so empty or small documents keep minimal memory overhead.
 */
public class CoreDocumentImpl extends ParentNode implements Document {

    /** Monotonically incremented change counter for live list invalidation. */
    protected int changes;

    /** Whether strict DOM hierarchy/name checking is enabled. */
    protected boolean errorChecking = true;

    private DocumentTypeImpl docType_;
    private ElementImpl docElement_;
    private String inputEncoding_;
    private String actualEncoding_;
    private String xmlVersion_ = "1.0";
    private boolean standalone_;
    private String documentURI_;
    private int documentNumber_;
    private int nodeCounter_;
    private Map<Node, Integer> nodeTable_;
    private Map<Node, Map<String, Object>> userData_;
    private Map<String, Element> identifiers_;
    private NodeListCache freeCache_;
    private boolean xml11Version_;

    public CoreDocumentImpl() {
        super(null);
        ownerDocument = this;
        ownerNode_ = this;
    }

    public CoreDocumentImpl(final DocumentType doctype) {
        this();
        if (doctype != null) {
            if (doctype.getOwnerDocument() != null) {
                throw new DOMException(DOMException.WRONG_DOCUMENT_ERR,
                        DOMMessageFormatter.formatMessage("WRONG_DOCUMENT_ERR", null));
            }
            ((DocumentTypeImpl) doctype).setOwnerDocument(this);
            appendChild(doctype);
        }
    }

    @Override
    public final Document getOwnerDocument() {
        return null;
    }

    @Override
    public short getNodeType() {
        return DOCUMENT_NODE;
    }

    @Override
    public String getNodeName() {
        return "#document";
    }

    @Override
    public Node cloneNode(final boolean deep) {
        final CoreDocumentImpl copy = new CoreDocumentImpl();
        cloneNode(copy, deep);
        return copy;
    }

    protected void cloneNode(final CoreDocumentImpl newdoc, final boolean deep) {
        newdoc.errorChecking = errorChecking;
        newdoc.inputEncoding_ = inputEncoding_;
        newdoc.actualEncoding_ = actualEncoding_;
        newdoc.xmlVersion_ = xmlVersion_;
        newdoc.xml11Version_ = xml11Version_;
        newdoc.standalone_ = standalone_;
        newdoc.documentURI_ = documentURI_;
        if (deep) {
            for (ChildNode kid = firstChild; kid != null; kid = kid.nextSibling_) {
                newdoc.appendChild(newdoc.importNode(kid, true));
            }
        }
    }

    @Override
    public Node insertBefore(final Node newChild, final Node refChild) throws DOMException {
        final short type = newChild.getNodeType();
        if (errorChecking) {
            if (type == ELEMENT_NODE && docElement_ != null) {
                throw new DOMException(DOMException.HIERARCHY_REQUEST_ERR,
                        DOMMessageFormatter.formatMessage("HIERARCHY_REQUEST_ERR", null));
            }
            if (type == DOCUMENT_TYPE_NODE && docType_ != null) {
                throw new DOMException(DOMException.HIERARCHY_REQUEST_ERR,
                        DOMMessageFormatter.formatMessage("HIERARCHY_REQUEST_ERR", null));
            }
        }
        final Node inserted = super.insertBefore(newChild, refChild);
        if (type == ELEMENT_NODE) {
            docElement_ = (ElementImpl) inserted;
        }
        else if (type == DOCUMENT_TYPE_NODE) {
            docType_ = (DocumentTypeImpl) inserted;
        }
        return inserted;
    }

    @Override
    public Node removeChild(final Node oldChild) throws DOMException {
        final Node removed = super.removeChild(oldChild);
        if (removed == docElement_) {
            docElement_ = null;
        }
        else if (removed == docType_) {
            docType_ = null;
        }
        return removed;
    }

    @Override
    public Node replaceChild(final Node newChild, final Node oldChild) throws DOMException {
        if (newChild == oldChild) {
            return oldChild;
        }
        final short newType = newChild.getNodeType();
        if (errorChecking) {
            if (newType == ELEMENT_NODE && docElement_ != null && oldChild != docElement_) {
                throw new DOMException(DOMException.HIERARCHY_REQUEST_ERR,
                        DOMMessageFormatter.formatMessage("HIERARCHY_REQUEST_ERR", null));
            }
            if (newType == DOCUMENT_TYPE_NODE && docType_ != null && oldChild != docType_) {
                throw new DOMException(DOMException.HIERARCHY_REQUEST_ERR,
                        DOMMessageFormatter.formatMessage("HIERARCHY_REQUEST_ERR", null));
            }
        }
        final Node removed = super.replaceChild(newChild, oldChild);
        if (oldChild == docElement_) {
            docElement_ = null;
        }
        else if (oldChild == docType_) {
            docType_ = null;
        }
        if (newType == ELEMENT_NODE) {
            docElement_ = (ElementImpl) newChild;
        }
        else if (newType == DOCUMENT_TYPE_NODE) {
            docType_ = (DocumentTypeImpl) newChild;
        }
        return removed;
    }

    @Override
    public String getTextContent() throws DOMException {
        return null;
    }

    @Override
    public void setTextContent(final String textContent) throws DOMException {
        // no-op per DOM spec
    }

    @Override
    public Attr createAttribute(final String name) throws DOMException {
        if (errorChecking && !isXMLName(name, xml11Version_)) {
            throw new DOMException(DOMException.INVALID_CHARACTER_ERR,
                    DOMMessageFormatter.formatMessage("INVALID_CHARACTER_ERR", null));
        }
        return new AttrImpl(this, name);
    }

    @Override
    public CDATASection createCDATASection(final String data) throws DOMException {
        return new CDATASectionImpl(this, data);
    }

    @Override
    public Comment createComment(final String data) {
        return new CommentImpl(this, data);
    }

    @Override
    public DocumentFragment createDocumentFragment() {
        return new DocumentFragmentImpl(this);
    }

    @Override
    public Element createElement(final String tagName) throws DOMException {
        if (errorChecking && !isXMLName(tagName, xml11Version_)) {
            throw new DOMException(DOMException.INVALID_CHARACTER_ERR,
                    DOMMessageFormatter.formatMessage("INVALID_CHARACTER_ERR", null));
        }
        return new ElementImpl(this, tagName);
    }

    @Override
    public EntityReference createEntityReference(final String name) throws DOMException {
        if (errorChecking && !isXMLName(name, xml11Version_)) {
            throw new DOMException(DOMException.INVALID_CHARACTER_ERR,
                    DOMMessageFormatter.formatMessage("INVALID_CHARACTER_ERR", null));
        }
        return new EntityReferenceImpl(this, name);
    }

    @Override
    public ProcessingInstruction createProcessingInstruction(final String target, final String data)
            throws DOMException {
        if (errorChecking && !isXMLName(target, xml11Version_)) {
            throw new DOMException(DOMException.INVALID_CHARACTER_ERR,
                    DOMMessageFormatter.formatMessage("INVALID_CHARACTER_ERR", null));
        }
        return new ProcessingInstructionImpl(this, target, data);
    }

    @Override
    public Text createTextNode(final String data) {
        return new TextImpl(this, data);
    }

    @Override
    public DocumentType getDoctype() {
        return docType_;
    }

    @Override
    public Element getDocumentElement() {
        return docElement_;
    }

    @Override
    public NodeList getElementsByTagName(final String tagname) {
        return new DeepNodeListImpl(this, tagname);
    }

    @Override
    public DOMImplementation getImplementation() {
        return DOMImplementationImpl.getDOMImplementation();
    }

    public void setErrorChecking(final boolean check) {
        errorChecking = check;
    }

    @Override
    public void setStrictErrorChecking(final boolean check) {
        errorChecking = check;
    }

    public boolean getErrorChecking() {
        return errorChecking;
    }

    @Override
    public boolean getStrictErrorChecking() {
        return errorChecking;
    }

    @Override
    public String getInputEncoding() {
        return inputEncoding_;
    }

    public void setInputEncoding(final String value) {
        inputEncoding_ = value;
    }

    public void setXmlEncoding(final String value) {
        actualEncoding_ = value;
    }

    @Override
    public String getXmlEncoding() {
        return actualEncoding_;
    }

    @Override
    public void setXmlVersion(final String value) {
        if ("1.0".equals(value) || "1.1".equals(value)) {
            xmlVersion_ = value;
            xml11Version_ = "1.1".equals(value);
        }
        else {
            throw new DOMException(DOMException.NOT_SUPPORTED_ERR,
                    DOMMessageFormatter.formatMessage("NOT_SUPPORTED_ERR", null));
        }
    }

    @Override
    public String getXmlVersion() {
        return xmlVersion_;
    }

    @Override
    public void setXmlStandalone(final boolean value) throws DOMException {
        standalone_ = value;
    }

    @Override
    public boolean getXmlStandalone() {
        return standalone_;
    }

    @Override
    public String getDocumentURI() {
        return documentURI_;
    }

    protected boolean canRenameElements(final String newNamespaceURI, final String newName, final ElementImpl el) {
        return true;
    }

    @Override
    public Node renameNode(final Node n, final String namespaceURI, final String qualifiedName) throws DOMException {
        if (errorChecking && n.getOwnerDocument() != this && n != this) {
            throw new DOMException(DOMException.WRONG_DOCUMENT_ERR,
                    DOMMessageFormatter.formatMessage("WRONG_DOCUMENT_ERR", null));
        }
        final String ns = (namespaceURI != null && namespaceURI.isEmpty()) ? null : namespaceURI;
        return switch (n.getNodeType()) {
            case ELEMENT_NODE -> renameElement((ElementImpl) n, ns, qualifiedName);
            case ATTRIBUTE_NODE -> renameAttribute((AttrImpl) n, ns, qualifiedName);
            default -> throw new DOMException(DOMException.NOT_SUPPORTED_ERR,
                    DOMMessageFormatter.formatMessage("NOT_SUPPORTED_ERR", null));
        };
    }

    private Element renameElement(final ElementImpl el, final String ns, final String qualifiedName) {
        final boolean isNS = el instanceof ElementNSImpl;
        final boolean wantNS = ns != null;
        if (isNS == wantNS && canRenameElements(ns, qualifiedName, el)) {
            if (isNS) {
                ((ElementNSImpl) el).rename(ns, qualifiedName);
            }
            else {
                el.rename(qualifiedName);
            }
            return el;
        }
        final ElementImpl replacement = (ElementImpl) (wantNS
                ? createElementNS(ns, qualifiedName)
                : createElement(qualifiedName));
        // Move attributes and children to the replacement element.
        if (el.attributes_ != null) {
            replacement.moveSpecifiedAttributes(el);
        }
        while (el.hasChildNodes()) {
            replacement.appendChild(el.getFirstChild());
        }
        final Node parent = el.getParentNode();
        if (parent != null) {
            parent.replaceChild(replacement, el);
        }
        renamedElement(el, replacement);
        return replacement;
    }

    private Attr renameAttribute(final AttrImpl attr, final String ns, final String qualifiedName) {
        final ElementImpl owner = (ElementImpl) attr.getOwnerElement();
        final boolean wasId = attr.isIdAttribute();
        final boolean isNS = attr instanceof AttrNSImpl;
        final boolean wantNS = ns != null;
        if (isNS == wantNS) {
            if (owner != null && owner.attributes_ != null) {
                owner.attributes_.removeItem(attr);
            }
            if (isNS) {
                ((AttrNSImpl) attr).rename(ns, qualifiedName);
            }
            else {
                if (errorChecking && !isXMLName(qualifiedName, xml11Version_)) {
                    if (owner != null && owner.attributes_ != null) {
                        owner.attributes_.setNamedItem(attr);
                    }
                    throw new DOMException(DOMException.INVALID_CHARACTER_ERR,
                            DOMMessageFormatter.formatMessage("INVALID_CHARACTER_ERR", null));
                }
                attr.rename(qualifiedName);
            }
            attr.isIdAttribute(wasId);
            if (owner != null && owner.attributes_ != null) {
                if (wantNS) {
                    owner.attributes_.setNamedItemNS(attr);
                }
                else {
                    owner.attributes_.setNamedItem(attr);
                }
            }
            return attr;
        }
        final AttrImpl replacement = (AttrImpl) (wantNS
                ? createAttributeNS(ns, qualifiedName)
                : createAttribute(qualifiedName));
        replacement.setValue(attr.getValue());
        replacement.isIdAttribute(wasId);
        if (owner != null) {
            owner.removeAttributeNode(attr);
            if (wantNS) {
                owner.setAttributeNodeNS(replacement);
            }
            else {
                owner.setAttributeNode(replacement);
            }
        }
        renamedAttrNode(attr, replacement);
        return replacement;
    }

    @Override
    public void normalizeDocument() {
        normalize();
    }

    @Override
    public DOMConfiguration getDomConfig() {
        return null;
    }

    @Override
    public String getBaseURI() {
        if (documentURI_ == null || documentURI_.isEmpty()) {
            return null;
        }
        try {
            final URI uri = new URI(documentURI_);
            return uri.isAbsolute() ? documentURI_ : null;
        }
        catch (final URISyntaxException ignored) {
            return null;
        }
    }

    @Override
    public void setDocumentURI(final String documentURI) {
        documentURI_ = documentURI;
    }

    public DocumentType createDocumentType(final String qualifiedName, final String publicId, final String systemId)
            throws DOMException {
        return new DocumentTypeImpl(this, qualifiedName, publicId, systemId);
    }

    public Entity createEntity(final String name) throws DOMException {
        return new EntityImpl(this, name);
    }

    int documentNumber() {
        if (documentNumber_ == 0) {
            documentNumber_ = ((DOMImplementationImpl) DOMImplementationImpl.getDOMImplementation())
                    .assignDocumentNumber();
        }
        return documentNumber_;
    }

    @Override
    protected int getNodeNumber() {
        return getNodeNumber(this);
    }

    protected int getNodeNumber(final Node node) {
        if (nodeTable_ == null) {
            nodeTable_ = new WeakHashMap<>(16);
        }
        return nodeTable_.computeIfAbsent(node, ignored -> ++nodeCounter_);
    }

    Object setNodeUserData(final NodeImpl node, final String key, final Object data) {
        if (data == null) {
            if (userData_ == null) {
                return null;
            }
            final Map<String, Object> map = userData_.get(node);
            if (map == null) {
                return null;
            }
            final Object prev = map.remove(key);
            if (map.isEmpty()) {
                userData_.remove(node);
                node.clearHasUserDataFlag();
            }
            return prev;
        }
        if (userData_ == null) {
            userData_ = new WeakHashMap<>(8);
        }
        return userData_.computeIfAbsent(node, ignored -> new HashMap<>(4)).put(key, data);
    }

    Object getNodeUserData(final Node node, final String key) {
        if (userData_ == null) {
            return null;
        }
        final Map<String, Object> map = userData_.get(node);
        return map != null ? map.get(key) : null;
    }

    Map<String, Object> removeNodeUserDataMap(final Node node) {
        return userData_ != null ? userData_.remove(node) : null;
    }

    void putNodeUserDataMap(final Node node, final Map<String, Object> map) {
        if (userData_ == null) {
            userData_ = new WeakHashMap<>(8);
        }
        userData_.put(node, map);
    }

    @Override
    public Node importNode(final Node source, final boolean deep) throws DOMException {
        if (source == null) {
            return null;
        }
        final short type = source.getNodeType();
        return switch (type) {
            case ELEMENT_NODE -> {
                final Element src = (Element) source;
                final Element dst = src.getLocalName() != null
                        ? createElementNS(src.getNamespaceURI(), src.getTagName())
                        : createElement(src.getTagName());
                if (src.hasAttributes()) {
                    final NamedNodeMap attrs = src.getAttributes();
                    for (int i = 0; i < attrs.getLength(); i++) {
                        final Attr attr = (Attr) attrs.item(i);
                        if (attr.getSpecified()) {
                            final Attr imported = (Attr) importNode(attr, true);
                            if (attr.getLocalName() != null) {
                                dst.setAttributeNodeNS(imported);
                            }
                            else {
                                dst.setAttributeNode(imported);
                            }
                        }
                    }
                }
                if (deep) {
                    for (Node child = src.getFirstChild(); child != null; child = child.getNextSibling()) {
                        dst.appendChild(importNode(child, true));
                    }
                }
                yield dst;
            }
            case ATTRIBUTE_NODE -> {
                final Attr src = (Attr) source;
                final Attr dst = src.getLocalName() != null
                        ? createAttributeNS(src.getNamespaceURI(), src.getName())
                        : createAttribute(src.getName());
                if (src.hasChildNodes() && deep) {
                    for (Node child = src.getFirstChild(); child != null; child = child.getNextSibling()) {
                        dst.appendChild(importNode(child, true));
                    }
                }
                else {
                    dst.setValue(src.getValue());
                }
                yield dst;
            }
            case TEXT_NODE -> createTextNode(source.getNodeValue());
            case CDATA_SECTION_NODE -> createCDATASection(source.getNodeValue());
            case COMMENT_NODE -> createComment(source.getNodeValue());
            case PROCESSING_INSTRUCTION_NODE ->
                createProcessingInstruction(((ProcessingInstruction) source).getTarget(), source.getNodeValue());
            case ENTITY_REFERENCE_NODE -> createEntityReference(source.getNodeName());
            case DOCUMENT_FRAGMENT_NODE -> {
                final DocumentFragment dst = createDocumentFragment();
                if (deep) {
                    for (Node child = source.getFirstChild(); child != null; child = child.getNextSibling()) {
                        dst.appendChild(importNode(child, true));
                    }
                }
                yield dst;
            }
            default -> throw new DOMException(DOMException.NOT_SUPPORTED_ERR,
                    DOMMessageFormatter.formatMessage("NOT_SUPPORTED_ERR", null));
        };
    }

    @Override
    public Node adoptNode(final Node source) {
        if (source == null) {
            return null;
        }
        if (!(source instanceof NodeImpl node)) {
            return null;
        }
        switch (node.getNodeType()) {
            case DOCUMENT_NODE, DOCUMENT_TYPE_NODE, ENTITY_NODE, NOTATION_NODE ->
                throw new DOMException(DOMException.NOT_SUPPORTED_ERR,
                        DOMMessageFormatter.formatMessage("NOT_SUPPORTED_ERR", null));
            case ATTRIBUTE_NODE -> {
                final AttrImpl attr = (AttrImpl) node;
                final Element owner = attr.getOwnerElement();
                if (owner != null) {
                    owner.removeAttributeNode(attr);
                }
                attr.isSpecified(true);
                attr.setOwnerDocument(this);
                return attr;
            }
            default -> {
                final Node parent = node.getParentNode();
                if (parent != null) {
                    parent.removeChild(node);
                }
                else {
                    final CoreDocumentImpl oldDoc = node.ownerDocument();
                    if (oldDoc != null && oldDoc != this) {
                        oldDoc.purgeSubtreeIdentifiers(node);
                    }
                }
                node.setOwnerDocument(this);
                return node;
            }
        }
    }

    @Override
    public Element getElementById(final String elementId) {
        if (identifiers_ == null || elementId == null) {
            return null;
        }
        final Element elem = identifiers_.get(elementId);
        if (elem == null) {
            return null;
        }
        if (isConnectedToDocument(elem)) {
            return elem;
        }
        identifiers_.remove(elementId, elem);
        return null;
    }

    private boolean isConnectedToDocument(final Node node) {
        for (Node cur = node; cur != null; cur = cur.getParentNode()) {
            if (cur == this) {
                return true;
            }
        }
        return false;
    }

    boolean hasIdentifiers() {
        return identifiers_ != null;
    }

    void registerSubtreeIdentifiers(final Node subtree) {
        if (identifiers_ == null || subtree == null || !isConnectedToDocument(subtree)) {
            return;
        }
        registerNodeIdentifiers(subtree);
    }

    private void registerNodeIdentifiers(final Node node) {
        if (node instanceof ElementImpl el && el.attributes_ != null) {
            final int len = el.attributes_.getLength();
            for (int i = 0; i < len; i++) {
                final AttrImpl attr = (AttrImpl) el.attributes_.item(i);
                if (attr.isIdAttribute()) {
                    final String val = attr.getValue();
                    if (val != null && !val.isEmpty()) {
                        identifiers_.putIfAbsent(val, el);
                    }
                }
            }
        }
        if (node instanceof ParentNode parent && parent.firstChild != null) {
            for (ChildNode child = parent.firstChild; child != null; child = child.nextSibling_) {
                registerNodeIdentifiers(child);
            }
        }
    }

    void purgeSubtreeIdentifiers(final Node subtree) {
        if (identifiers_ == null || identifiers_.isEmpty() || subtree == null) {
            return;
        }
        purgeNodeIdentifiers(subtree);
    }

    private void purgeNodeIdentifiers(final Node node) {
        if (node instanceof ElementImpl el && el.attributes_ != null) {
            final int len = el.attributes_.getLength();
            for (int i = 0; i < len; i++) {
                final AttrImpl attr = (AttrImpl) el.attributes_.item(i);
                if (attr.isIdAttribute()) {
                    identifiers_.remove(attr.getValue(), el);
                }
            }
        }
        if (node instanceof ParentNode parent && parent.firstChild != null) {
            for (ChildNode child = parent.firstChild; child != null; child = child.nextSibling_) {
                purgeNodeIdentifiers(child);
            }
        }
    }

    protected final void clearIdentifiers() {
        if (identifiers_ != null) {
            identifiers_.clear();
        }
    }

    public void putIdentifier(final String idName, final Element element) {
        if (element == null) {
            removeIdentifier(idName);
            return;
        }
        if (idName == null || idName.isEmpty()) {
            return;
        }
        if (identifiers_ == null) {
            identifiers_ = new HashMap<>(16);
        }
        final Element existing = identifiers_.get(idName);
        if (existing != null && existing != element && isConnectedToDocument(existing)
                && !isConnectedToDocument(element)) {
            return;
        }
        identifiers_.put(idName, element);
    }

    public Element getIdentifier(final String idName) {
        return getElementById(idName);
    }

    public void removeIdentifier(final String idName) {
        if (identifiers_ != null && idName != null) {
            identifiers_.remove(idName);
        }
    }

    void removeIdentifier(final String idName, final Node expectedOwner) {
        if (identifiers_ != null && idName != null) {
            if (expectedOwner == null) {
                identifiers_.remove(idName);
            }
            else {
                identifiers_.remove(idName, expectedOwner);
            }
        }
    }

    @Override
    public Element createElementNS(final String namespaceURI, final String qualifiedName) throws DOMException {
        return new ElementNSImpl(this, namespaceURI, qualifiedName);
    }

    public Element createElementNS(final String namespaceURI, final String qualifiedName, final String localpart)
            throws DOMException {
        return new ElementNSImpl(this, namespaceURI, qualifiedName, localpart);
    }

    @Override
    public Attr createAttributeNS(final String namespaceURI, final String qualifiedName) throws DOMException {
        return new AttrNSImpl(this, namespaceURI, qualifiedName);
    }

    public Attr createAttributeNS(final String namespaceURI, final String qualifiedName, final String localpart)
            throws DOMException {
        return new AttrNSImpl(this, namespaceURI, qualifiedName, localpart);
    }

    @Override
    public NodeList getElementsByTagNameNS(final String namespaceURI, final String localName) {
        return new DeepNodeListImpl(this, namespaceURI, localName);
    }

    @Override
    public Object clone() throws CloneNotSupportedException {
        final CoreDocumentImpl copy = (CoreDocumentImpl) super.clone();
        copy.docType_ = null;
        copy.docElement_ = null;
        copy.documentNumber_ = 0;
        copy.identifiers_ = null;
        copy.nodeTable_ = null;
        copy.freeCache_ = null;
        return copy;
    }

    public static boolean isXMLName(final String s, final boolean xml11Version) {
        if (s == null || s.isEmpty()) {
            return false;
        }
        return xml11Version ? XML11Char.isXML11ValidName(s) : XMLChar.isValidName(s);
    }

    public static boolean isValidQName(final String prefix, final String local, final boolean xml11Version) {
        if (local == null) {
            return false;
        }
        if (xml11Version) {
            return (prefix == null || XML11Char.isXML11ValidNCName(prefix)) && XML11Char.isXML11ValidNCName(local);
        }
        return (prefix == null || XMLChar.isValidNCName(prefix)) && XMLChar.isValidNCName(local);
    }

    protected boolean isKidOK(final Node parent, final Node child) {
        final short pType = parent.getNodeType();
        final short cType = child.getNodeType();
        return switch (pType) {
            case DOCUMENT_NODE -> cType == ELEMENT_NODE || cType == PROCESSING_INSTRUCTION_NODE
                    || cType == COMMENT_NODE || cType == DOCUMENT_TYPE_NODE;
            case DOCUMENT_FRAGMENT_NODE, ELEMENT_NODE, ENTITY_NODE, ENTITY_REFERENCE_NODE ->
                cType == ELEMENT_NODE || cType == TEXT_NODE || cType == CDATA_SECTION_NODE
                    || cType == ENTITY_REFERENCE_NODE || cType == PROCESSING_INSTRUCTION_NODE
                    || cType == COMMENT_NODE;
            case ATTRIBUTE_NODE -> cType == TEXT_NODE || cType == ENTITY_REFERENCE_NODE;
            default -> false;
        };
    }

    @Override
    protected void changed() {
        changes++;
    }

    @Override
    protected int changes() {
        return changes;
    }

    NodeListCache getNodeListCache(final ParentNode owner) {
        if (freeCache_ != null) {
            final NodeListCache cache = freeCache_;
            freeCache_ = cache.next;
            cache.next = null;
            cache.fOwner = owner;
            cache.fLength = -1;
            cache.fChildIndex = -1;
            cache.fChild = null;
            return cache;
        }
        return new NodeListCache(owner);
    }

    void freeNodeListCache(final NodeListCache cache) {
        cache.next = freeCache_;
        freeCache_ = cache;
    }

    protected final void checkNamespaceWF(final String qname, final int colon1, final int colon2) {
        if (colon1 == 0 || colon1 == qname.length() - 1 || colon2 != colon1) {
            throw new DOMException(DOMException.NAMESPACE_ERR,
                    DOMMessageFormatter.formatMessage("NAMESPACE_ERR", null));
        }
    }

    protected final void checkDOMNSErr(final String prefix, final String namespace) {
        if (errorChecking && namespace == null) {
            throw new DOMException(DOMException.NAMESPACE_ERR,
                    DOMMessageFormatter.formatMessage("NAMESPACE_ERR", null));
        }
    }

    protected final void checkQName(final String prefix, final String local) {
        if (errorChecking && !isValidQName(prefix, local, xml11Version_)) {
            throw new DOMException(DOMException.INVALID_CHARACTER_ERR,
                    DOMMessageFormatter.formatMessage("INVALID_CHARACTER_ERR", null));
        }
    }

    boolean isXML11Version() {
        return xml11Version_;
    }

    protected void addEventListener(final NodeImpl node, final String type,
            final EventListener listener, final boolean useCapture) {
        // lightweight no-op hook
    }

    protected void removeEventListener(final NodeImpl node, final String type,
            final EventListener listener, final boolean useCapture) {
        // lightweight no-op hook
    }

    protected void copyEventListeners(final NodeImpl src, final NodeImpl target) {
        // lightweight no-op hook
    }

    void replacedText(final CharacterDataImpl node) {
        // hook
    }

    void deletedText(final CharacterDataImpl node, final int offset, final int count) {
        // hook
    }

    void insertedText(final CharacterDataImpl node, final int offset, final int count) {
        // hook
    }

    void modifyingCharacterData(final NodeImpl node, final boolean replace) {
        // hook
    }

    void modifiedCharacterData(final NodeImpl node, final String oldvalue, final String value, final boolean replace) {
        // hook
    }

    void insertingNode(final NodeImpl node, final boolean replace) {
        // hook
    }

    void insertedNode(final NodeImpl node, final NodeImpl newInternal, final boolean replace) {
        // hook
    }

    void removingNode(final NodeImpl node, final NodeImpl oldChild, final boolean replace) {
        // hook
    }

    void removedNode(final NodeImpl node, final boolean replace) {
        // hook
    }

    void replacingNode(final NodeImpl node) {
        // hook
    }

    void replacedNode(final NodeImpl node) {
        // hook
    }

    void replacingData(final NodeImpl node) {
        // hook
    }

    void replacedCharacterData(final NodeImpl node, final String oldvalue, final String value) {
        // hook
    }

    void modifiedAttrValue(final AttrImpl attr, final String oldvalue) {
        // hook
    }

    void setAttrNode(final AttrImpl attr, final AttrImpl previous) {
        // hook
    }

    void removedAttrNode(final AttrImpl attr, final NodeImpl oldOwner, final String name) {
        // hook
    }

    void renamedAttrNode(final Attr oldAt, final Attr newAt) {
        // hook
    }

    void renamedElement(final Element oldEl, final Element newEl) {
        // hook
    }
}
