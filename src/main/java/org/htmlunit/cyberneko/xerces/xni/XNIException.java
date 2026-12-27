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
 * Unchecked base exception for errors reported through the XNI parser pipeline.
 */
public class XNIException extends RuntimeException {

    private final Exception exception_;

    /**
     * Creates an exception with the given detail message.
     *
     * @param message detail message
     */
    public XNIException(final String message) {
        super(message);
        exception_ = this;
    }

    /**
     * Wraps a {@link Throwable} cause.
     *
     * @param exception wrapped cause
     */
    public XNIException(final Throwable exception) {
        super(exception.getMessage(), exception);
        exception_ = exception instanceof Exception ex ? ex : null;
    }

    /**
     * Creates an exception with a message and wrapped cause.
     *
     * @param message detail message
     * @param exception wrapped cause
     */
    public XNIException(final String message, final Throwable exception) {
        super(message, exception);
        exception_ = exception instanceof Exception ex ? ex : null;
    }

    /**
     * Returns the wrapped {@link Exception}, or {@code this} if constructed with a message only.
     *
     * @return wrapped exception
     */
    public Exception getException() {
        return exception_ != this ? exception_ : this;
    }
}
