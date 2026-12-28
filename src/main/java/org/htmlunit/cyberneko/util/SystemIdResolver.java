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
package org.htmlunit.cyberneko.util;

import java.net.MalformedURLException;
import java.net.URI;
import java.net.URISyntaxException;
import java.net.URL;
import java.nio.charset.StandardCharsets;

/**
 * RFC 3986 system identifier resolution and safe {@link URL} conversion without calling deprecated
 * {@code new URL(String)} constructors.
 */
public final class SystemIdResolver {

    private static final char[] HEX = "0123456789ABCDEF".toCharArray();
    private static final String DEFAULT_USER_DIR = computeUserDir();

    private SystemIdResolver() {
        // utility class
    }

    /**
     * Expands a possibly relative {@code systemId} against {@code baseSystemId} (or the current
     * working directory when no base is supplied). Returns the input unchanged if it is invalid.
     *
     * @param systemId system identifier to expand
     * @param baseSystemId optional base URI or path
     * @return expanded system identifier, or {@code systemId} if null/empty/unparseable
     */
    public static String expandSystemId(final String systemId, final String baseSystemId) {
        if (systemId == null || systemId.isEmpty()) {
            return systemId;
        }
        try {
            // Check whether systemId already has a URI scheme before applying file-path fixups.
            final URI direct = new URI(systemId);
            if (direct.isAbsolute()) {
                return systemId;
            }
        }
        catch (final URISyntaxException ignored) {
            // fall through to fixURI handling
        }

        final String fixedSystem = fixURI(systemId);
        URI base = null;
        try {
            if (baseSystemId == null || baseSystemId.isEmpty()) {
                base = new URI(DEFAULT_USER_DIR);
            }
            else {
                final String fixedBase = fixURI(baseSystemId);
                try {
                    base = new URI(fixedBase);
                    if (!base.isAbsolute()) {
                        base = new URI(DEFAULT_USER_DIR).resolve(base);
                    }
                }
                catch (final URISyntaxException ignored) {
                    return systemId;
                }
            }

            final URI ref = new URI(fixedSystem);
            if (ref.isAbsolute()) {
                return fixedSystem;
            }
            final String resolved = resolve(base, ref).toString();
            final String baseStr = base.toString();
            if (resolved.startsWith("file:/") && !resolved.startsWith("file:///")
                    && (baseSystemId == null || baseSystemId.isEmpty()
                            || baseSystemId.startsWith("file:///")
                            || baseSystemId.startsWith("/")
                            || !baseSystemId.startsWith("file:/"))) {
                return "file:///" + resolved.substring(6);
            }
            if (baseStr.startsWith("file:///") && resolved.startsWith("file:/")
                    && !resolved.startsWith("file:///")) {
                return "file:///" + resolved.substring(6);
            }
            return resolved;
        }
        catch (final URISyntaxException ignored) {
            return systemId;
        }
    }

    /**
     * Normalizes platform file paths (Windows drive prefixes, backslashes, UNC paths) into URI syntax.
     *
     * @param str path or URI string
     * @return normalized URI string
     */
    public static String fixURI(final String str) {
        if (str == null || str.isEmpty()) {
            return str;
        }
        String result = str.indexOf('\\') >= 0 ? str.replace('\\', '/') : str;
        if (result.length() >= 2 && result.charAt(1) == ':' && isAsciiLetter(result.charAt(0))) {
            result = "/" + result;
        }
        else if (result.startsWith("//") && !result.startsWith("///")) {
            result = "file:" + result;
        }
        return result;
    }

    /**
     * Resolves {@code reference} against {@code base} following RFC 3986 section 5.2/5.4 rules,
     * including strict handling of empty paths and dot-segment removal.
     *
     * @param base base URI string
     * @param reference relative or absolute URI reference
     * @return resolved URI string
     */
    public static String resolve(final String base, final String reference) {
        if (base == null || base.isEmpty()) {
            return reference;
        }
        if (reference == null) {
            return null;
        }
        try {
            return resolve(new URI(base), new URI(reference)).toString();
        }
        catch (final URISyntaxException ignored) {
            return reference;
        }
    }

    /**
     * Converts a string to a {@link URL} via {@link URI#toURL()}, percent-encoding characters that
     * {@link URI} rejects (spaces, illegal punctuation, bare {@code %}, extra {@code #}).
     *
     * @param spec URL string
     * @return corresponding {@link URL}
     * @throws MalformedURLException if {@code spec} cannot be parsed as a valid URL
     */
    public static URL toURL(final String spec) throws MalformedURLException {
        if (spec == null || spec.isEmpty()) {
            throw new MalformedURLException("Empty URL specification");
        }
        try {
            return new URI(spec).toURL();
        }
        catch (final URISyntaxException ignored) {
            final String encoded = encodeIllegalUriChars(spec);
            try {
                return new URI(encoded).toURL();
            }
            catch (final URISyntaxException | IllegalArgumentException ex) {
                final MalformedURLException mue = new MalformedURLException(ex.getMessage());
                mue.initCause(ex);
                throw mue;
            }
        }
        catch (final IllegalArgumentException ex) {
            final MalformedURLException mue = new MalformedURLException(ex.getMessage());
            mue.initCause(ex);
            throw mue;
        }
    }

    private static URI resolve(final URI base, final URI ref) throws URISyntaxException {
        if (ref.getScheme() != null) {
            return new URI(ref.getScheme(), ref.getRawAuthority(),
                    removeDotSegments(ref.getRawPath()), ref.getRawQuery(), ref.getRawFragment());
        }
        final String refRaw = ref.toString();
        if (refRaw.isEmpty()) {
            return base;
        }
        // Preserve empty-path resolution semantics (e.g. resolve("http://example.com", "?q=1")).
        final String basePath = base.getRawPath();
        final String refPath = ref.getRawPath();
        final String baseAuth = base.getRawAuthority();
        if (ref.getRawAuthority() != null) {
            return new URI(base.getScheme(), ref.getRawAuthority(),
                    removeDotSegments(refPath), ref.getRawQuery(), ref.getRawFragment());
        }
        if (refPath == null || refPath.isEmpty()) {
            final String query = ref.getRawQuery() != null ? ref.getRawQuery() : base.getRawQuery();
            return new URI(base.getScheme(), baseAuth, basePath, query, ref.getRawFragment());
        }
        final String merged;
        if (refPath.charAt(0) == '/') {
            merged = removeDotSegments(refPath);
        }
        else if (baseAuth != null && (basePath == null || basePath.isEmpty())) {
            merged = removeDotSegments("/" + refPath);
        }
        else {
            final int slash = basePath == null ? -1 : basePath.lastIndexOf('/');
            final String prefix = slash >= 0 ? basePath.substring(0, slash + 1) : "";
            merged = removeDotSegments(prefix + refPath);
        }
        return new URI(base.getScheme(), baseAuth, merged, ref.getRawQuery(), ref.getRawFragment());
    }

    private static String removeDotSegments(final String path) {
        if (path == null || path.isEmpty() || !path.contains(".")) {
            return path == null ? "" : path;
        }
        final StringBuilder in = new StringBuilder(path);
        final StringBuilder out = new StringBuilder(path.length());
        while (in.length() > 0) {
            if (startsWith(in, "../")) {
                in.delete(0, 3);
            }
            else if (startsWith(in, "./")) {
                in.delete(0, 2);
            }
            else if (startsWith(in, "/./")) {
                in.delete(0, 2);
            }
            else if (in.length() == 2 && in.charAt(0) == '/' && in.charAt(1) == '.') {
                in.setCharAt(1, '/');
                in.setLength(1);
            }
            else if (startsWith(in, "/../")) {
                in.delete(0, 3);
                removeLastSegment(out);
            }
            else if (in.length() == 3 && in.charAt(0) == '/' && in.charAt(1) == '.' && in.charAt(2) == '.') {
                in.setLength(1);
                removeLastSegment(out);
            }
            else if ((in.length() == 1 && in.charAt(0) == '.')
                    || (in.length() == 2 && in.charAt(0) == '.' && in.charAt(1) == '.')) {
                in.setLength(0);
            }
            else {
                final int searchFrom = in.charAt(0) == '/' ? 1 : 0;
                final int nextSlash = in.indexOf("/", searchFrom);
                if (nextSlash < 0) {
                    out.append(in);
                    in.setLength(0);
                }
                else {
                    out.append(in, 0, nextSlash);
                    in.delete(0, nextSlash);
                }
            }
        }
        return out.toString();
    }

    private static boolean startsWith(final StringBuilder sb, final String prefix) {
        final int len = prefix.length();
        if (sb.length() < len) {
            return false;
        }
        for (int i = 0; i < len; i++) {
            if (sb.charAt(i) != prefix.charAt(i)) {
                return false;
            }
        }
        return true;
    }

    private static void removeLastSegment(final StringBuilder out) {
        final int slash = out.lastIndexOf("/");
        if (slash >= 0) {
            out.setLength(slash);
        }
        else {
            out.setLength(0);
        }
    }

    private static String encodeIllegalUriChars(final String spec) {
        final int len = spec.length();
        final StringBuilder sb = new StringBuilder(len + 16);
        boolean inFragment = false;
        boolean inIPv6 = false;
        final int schemeEnd = spec.indexOf("://");
        final int authStart = schemeEnd >= 0 ? schemeEnd + 3 : -1;
        final int authEnd = authStart >= 0 ? findAuthorityEnd(spec, authStart) : -1;

        for (int i = 0; i < len;) {
            final int cp = spec.codePointAt(i);
            final int step = Character.charCount(cp);
            if (cp == '[') {
                if (i == authStart || (authStart >= 0 && i > authStart && i < authEnd
                        && spec.charAt(i - 1) == '@')) {
                    inIPv6 = true;
                    sb.append('[');
                    i += step;
                    continue;
                }
                appendEncoded(sb, cp);
            }
            else if (cp == ']' && inIPv6) {
                inIPv6 = false;
                sb.append(']');
            }
            else if (cp == '#') {
                if (inFragment) {
                    appendEncoded(sb, cp);
                }
                else {
                    inFragment = true;
                    sb.append('#');
                }
            }
            else if (cp == '%') {
                if (i + 2 < len && isHex(spec.charAt(i + 1)) && isHex(spec.charAt(i + 2))) {
                    sb.append('%');
                }
                else {
                    sb.append("%25");
                }
            }
            else if (needsEncoding(cp)) {
                appendEncoded(sb, cp);
            }
            else {
                sb.appendCodePoint(cp);
            }
            i += step;
        }
        return sb.toString();
    }

    private static int findAuthorityEnd(final String spec, final int start) {
        for (int i = start; i < spec.length(); i++) {
            final char c = spec.charAt(i);
            if (c == '/' || c == '?' || c == '#') {
                return i;
            }
        }
        return spec.length();
    }

    private static boolean needsEncoding(final int cp) {
        if (cp <= ' ' || (cp >= 0x7F && cp <= 0x9F)
                || cp == '"' || cp == '<' || cp == '>' || cp == '\\'
                || cp == '^' || cp == '`' || cp == '{' || cp == '|' || cp == '}'
                || cp == '[' || cp == ']') {
            return true;
        }
        if (cp > 0x9F) {
            final int type = Character.getType(cp);
            return type == Character.SPACE_SEPARATOR
                    || type == Character.LINE_SEPARATOR
                    || type == Character.PARAGRAPH_SEPARATOR;
        }
        return false;
    }

    private static void appendEncoded(final StringBuilder sb, final int cp) {
        final byte[] bytes = Character.toString(cp).getBytes(StandardCharsets.UTF_8);
        for (final byte b : bytes) {
            sb.append('%');
            sb.append(HEX[(b >>> 4) & 0x0F]);
            sb.append(HEX[b & 0x0F]);
        }
    }

    private static boolean isHex(final char c) {
        return (c >= '0' && c <= '9') || (c >= 'a' && c <= 'f') || (c >= 'A' && c <= 'F');
    }

    private static boolean isAsciiLetter(final char c) {
        return (c >= 'a' && c <= 'z') || (c >= 'A' && c <= 'Z');
    }

    private static String computeUserDir() {
        final String raw = fixURI(System.getProperty("user.dir", "/"));
        final StringBuilder sb = new StringBuilder(raw.length() + 16);
        if (!raw.startsWith("/")) {
            sb.append('/');
        }
        for (int i = 0; i < raw.length();) {
            final int cp = raw.codePointAt(i);
            if (cp == '#' || cp == '?' || cp == '%' || needsEncoding(cp)) {
                appendEncoded(sb, cp);
            }
            else {
                sb.appendCodePoint(cp);
            }
            i += Character.charCount(cp);
        }
        if (sb.charAt(sb.length() - 1) != '/') {
            sb.append('/');
        }
        return "file://" + sb;
    }
}
