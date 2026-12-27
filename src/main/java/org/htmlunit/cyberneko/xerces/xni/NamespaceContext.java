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

/**
 * Stack-based namespace prefix binding table used during XNI event dispatch.
 */
public interface NamespaceContext {

    /** Standard XML namespace URI. */
    String XML_URI = "http://www.w3.org/XML/1998/namespace";

    /** Standard XMLNS namespace URI. */
    String XMLNS_URI = "http://www.w3.org/2000/xmlns/";

    /**
     * Pushes a new nested namespace scope.
     */
    void pushContext();

    /**
     * Pops the current namespace scope and discards its prefix declarations.
     */
    void popContext();

    /**
     * Binds {@code prefix} to {@code uri} in the current scope.
     *
     * @param prefix namespace prefix (empty string for default namespace)
     * @param uri namespace URI (or {@code null} to unbind)
     * @return {@code true} if the binding is legal and recorded
     */
    boolean declarePrefix(String prefix, String uri);

    /**
     * Returns the URI bound to {@code prefix}, or {@code null} if unbound.
     *
     * @param prefix namespace prefix
     * @return bound namespace URI or {@code null}
     */
    String getURI(String prefix);

    /**
     * Returns the number of prefixes declared in the current scope.
     *
     * @return declared prefix count
     */
    int getDeclaredPrefixCount();

    /**
     * Returns the prefix declared at {@code index} in the current scope.
     *
     * @param index 0-based index
     * @return declared prefix string
     */
    String getDeclaredPrefixAt(int index);

    /**
     * Resets all scopes and restores the built-in {@code xml} and {@code xmlns} bindings.
     */
    void reset();
}
