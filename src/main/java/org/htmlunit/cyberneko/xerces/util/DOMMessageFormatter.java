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

import java.text.MessageFormat;
import java.util.MissingResourceException;
import java.util.ResourceBundle;

/**
 * Formats localized DOM exception and parser error messages from {@code DOMMessages.properties}.
 */
public final class DOMMessageFormatter {

    private static final String BUNDLE_NAME = "org.htmlunit.cyberneko.res.DOMMessages";
    private static final ResourceBundle RESOURCE_BUNDLE = ResourceBundle.getBundle(BUNDLE_NAME);

    private DOMMessageFormatter() {
        // utility class
    }

    /**
     * Formats the message identified by {@code key} with optional substitution arguments.
     *
     * @param key message key
     * @param arguments format arguments (may be {@code null})
     * @return formatted message string
     * @throws MissingResourceException if {@code key} is missing from the resource bundle
     */
    public static String formatMessage(final String key, final Object[] arguments) throws MissingResourceException {
        String msg;
        try {
            msg = RESOURCE_BUNDLE.getString(key);
            if (arguments != null) {
                msg = MessageFormat.format(msg, arguments);
            }
        }
        catch (final MissingResourceException e) {
            msg = RESOURCE_BUNDLE.getString("BadMessageKey");
            throw new MissingResourceException(key, msg, key);
        }
        if (msg == null) {
            msg = key;
            if (arguments != null && arguments.length > 0) {
                final StringBuilder sb = new StringBuilder(msg);
                sb.append('?');
                for (int i = 0; i < arguments.length; i++) {
                    if (i > 0) {
                        sb.append('&');
                    }
                    sb.append(arguments[i]);
                }
                msg = sb.toString();
            }
        }
        return msg;
    }
}
