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
package org.htmlunit.cyberneko.xerces.util;

import java.util.Arrays;

import org.htmlunit.cyberneko.xerces.xni.NamespaceContext;

/**
 * Flat array-backed {@link NamespaceContext} stack with zero steady-state object allocation.
 */
public class NamespaceSupport implements NamespaceContext {

    private static final int INITIAL_BINDING_CAPACITY = 16;
    private static final int INITIAL_CONTEXT_CAPACITY = 16;

    private String[] bindings_ = new String[INITIAL_BINDING_CAPACITY * 2];
    private int bindingCount_;
    private int[] contextStarts_ = new int[INITIAL_CONTEXT_CAPACITY];
    private int currentContext_;

    /**
     * Creates a new namespace context initialized with the default {@code xml} and {@code xmlns} bindings.
     */
    public NamespaceSupport() {
        reset();
    }

    @Override
    public void reset() {
        if (bindingCount_ > 0) {
            Arrays.fill(bindings_, 0, bindingCount_, null);
        }
        bindingCount_ = 0;
        currentContext_ = 0;
        contextStarts_[0] = 0;
        declarePrefix("xml", XML_URI);
        declarePrefix("xmlns", XMLNS_URI);
        pushContext();
    }

    @Override
    public void pushContext() {
        final int next = currentContext_ + 1;
        if (next == contextStarts_.length) {
            contextStarts_ = Arrays.copyOf(contextStarts_, contextStarts_.length << 1);
        }
        contextStarts_[next] = bindingCount_;
        currentContext_ = next;
    }

    @Override
    public void popContext() {
        if (currentContext_ > 1) {
            final int newCount = contextStarts_[currentContext_--];
            if (bindingCount_ > newCount) {
                Arrays.fill(bindings_, newCount, bindingCount_, null);
                bindingCount_ = newCount;
            }
        }
    }

    @Override
    public boolean declarePrefix(final String prefix, final String uri) {
        if ("xml".equals(prefix) && !XML_URI.equals(uri)) {
            return false;
        }
        if ("xmlns".equals(prefix) && !XMLNS_URI.equals(uri)) {
            return false;
        }
        final int start = contextStarts_[currentContext_];
        for (int i = bindingCount_ - 2; i >= start; i -= 2) {
            if (prefix.equals(bindings_[i])) {
                bindings_[i + 1] = uri;
                return true;
            }
        }
        if (bindingCount_ + 2 > bindings_.length) {
            bindings_ = Arrays.copyOf(bindings_, bindings_.length << 1);
        }
        bindings_[bindingCount_++] = prefix;
        bindings_[bindingCount_++] = uri;
        return true;
    }

    @Override
    public String getURI(final String prefix) {
        for (int i = bindingCount_ - 2; i >= 0; i -= 2) {
            if (prefix.equals(bindings_[i])) {
                return bindings_[i + 1];
            }
        }
        return null;
    }

    @Override
    public int getDeclaredPrefixCount() {
        return (bindingCount_ - contextStarts_[currentContext_]) >> 1;
    }

    @Override
    public String getDeclaredPrefixAt(final int index) {
        return bindings_[contextStarts_[currentContext_] + (index << 1)];
    }
}
