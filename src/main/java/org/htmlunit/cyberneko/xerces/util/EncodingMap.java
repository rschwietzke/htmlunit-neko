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

import java.nio.charset.Charset;
import java.util.HashMap;
import java.util.Locale;
import java.util.Map;

/**
 * Legacy IANA-to-Java encoding name translator kept for compatibility with callers that explicitly
 * configure {@link #INSTANCE} instead of {@link StandardEncodingTranslator#INSTANCE}.
 */
public final class EncodingMap implements EncodingTranslator {

    /** Shared singleton instance. */
    public static final EncodingMap INSTANCE = new EncodingMap();

    private static final Map<String, String> IANA_TO_JAVA = new HashMap<>(128);

    static {
        IANA_TO_JAVA.put("UTF-8", "UTF8");
        IANA_TO_JAVA.put("UTF8", "UTF8");
        IANA_TO_JAVA.put("US-ASCII", "ASCII");
        IANA_TO_JAVA.put("ASCII", "ASCII");
        IANA_TO_JAVA.put("ISO-8859-1", "ISO8859_1");
        IANA_TO_JAVA.put("ISO_8859-1", "ISO8859_1");
        IANA_TO_JAVA.put("ISO8859-1", "ISO8859_1");
        IANA_TO_JAVA.put("LATIN1", "ISO8859_1");
        IANA_TO_JAVA.put("ISO-8859-2", "ISO8859_2");
        IANA_TO_JAVA.put("ISO-8859-3", "ISO8859_3");
        IANA_TO_JAVA.put("ISO-8859-4", "ISO8859_4");
        IANA_TO_JAVA.put("ISO-8859-5", "ISO8859_5");
        IANA_TO_JAVA.put("ISO-8859-6", "ISO8859_6");
        IANA_TO_JAVA.put("ISO-8859-7", "ISO8859_7");
        IANA_TO_JAVA.put("ISO-8859-8", "ISO8859_8");
        IANA_TO_JAVA.put("ISO-8859-8-I", "ISO8859_8");
        IANA_TO_JAVA.put("ISO-8859-9", "ISO8859_9");
        IANA_TO_JAVA.put("ISO-8859-13", "ISO8859_13");
        IANA_TO_JAVA.put("ISO-8859-15", "ISO8859_15");
        IANA_TO_JAVA.put("WINDOWS-1250", "Cp1250");
        IANA_TO_JAVA.put("WINDOWS-1251", "Cp1251");
        IANA_TO_JAVA.put("WINDOWS-1252", "Cp1252");
        IANA_TO_JAVA.put("WINDOWS-1253", "Cp1253");
        IANA_TO_JAVA.put("WINDOWS-1254", "Cp1254");
        IANA_TO_JAVA.put("WINDOWS-1255", "Cp1255");
        IANA_TO_JAVA.put("WINDOWS-1256", "Cp1256");
        IANA_TO_JAVA.put("WINDOWS-1257", "Cp1257");
        IANA_TO_JAVA.put("WINDOWS-1258", "Cp1258");
        IANA_TO_JAVA.put("CP1250", "Cp1250");
        IANA_TO_JAVA.put("CP1251", "Cp1251");
        IANA_TO_JAVA.put("CP1252", "Cp1252");
        IANA_TO_JAVA.put("CP1253", "Cp1253");
        IANA_TO_JAVA.put("CP1254", "Cp1254");
        IANA_TO_JAVA.put("CP1255", "Cp1255");
        IANA_TO_JAVA.put("CP1256", "Cp1256");
        IANA_TO_JAVA.put("CP1257", "Cp1257");
        IANA_TO_JAVA.put("CP1258", "Cp1258");
        IANA_TO_JAVA.put("KOI8-R", "KOI8_R");
        IANA_TO_JAVA.put("KOI8-U", "KOI8_U");
        IANA_TO_JAVA.put("IBM866", "Cp866");
        IANA_TO_JAVA.put("SHIFT_JIS", "SJIS");
        IANA_TO_JAVA.put("SJIS", "SJIS");
        IANA_TO_JAVA.put("WINDOWS-31J", "MS932");
        IANA_TO_JAVA.put("MS932", "MS932");
        IANA_TO_JAVA.put("EUC-JP", "EUC_JP");
        IANA_TO_JAVA.put("ISO-2022-JP", "ISO2022JP");
        IANA_TO_JAVA.put("EUC-KR", "EUC_KR");
        IANA_TO_JAVA.put("WINDOWS-949", "MS949");
        IANA_TO_JAVA.put("BIG5", "Big5");
        IANA_TO_JAVA.put("BIG5-HKSCS", "Big5_HKSCS");
        IANA_TO_JAVA.put("GB2312", "GB2312");
        IANA_TO_JAVA.put("GBK", "GBK");
        IANA_TO_JAVA.put("GB18030", "GB18030");
        IANA_TO_JAVA.put("TIS-620", "TIS620");
        IANA_TO_JAVA.put("WINDOWS-874", "MS874");
        IANA_TO_JAVA.put("UTF-16", "UTF-16");
        IANA_TO_JAVA.put("UTF-16BE", "UnicodeBigUnmarked");
        IANA_TO_JAVA.put("UTF-16LE", "UnicodeLittleUnmarked");
        IANA_TO_JAVA.put("MACINTOSH", "MacRoman");
        IANA_TO_JAVA.put("X-MAC-ROMAN", "MacRoman");
        IANA_TO_JAVA.put("X-MAC-CYRILLIC", "MacUkraine");
        IANA_TO_JAVA.put("X-MAC-UKRAINIAN", "MacUkraine");
    }

    private EncodingMap() {
        // singleton
    }

    @Override
    public String encodingNameFromLabel(final String label) {
        if (label == null) {
            return null;
        }
        final String key = label.trim().toUpperCase(Locale.ROOT);
        if (key.isEmpty()) {
            return null;
        }
        final String mapped = IANA_TO_JAVA.get(key);
        if (mapped != null) {
            return mapped;
        }
        try {
            return Charset.isSupported(key) ? Charset.forName(key).name() : null;
        }
        catch (final IllegalArgumentException ignored) {
            return null;
        }
    }
}
