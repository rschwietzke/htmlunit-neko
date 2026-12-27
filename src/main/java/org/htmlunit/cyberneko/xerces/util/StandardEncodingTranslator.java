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

import java.util.Collections;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.Locale;
import java.util.Map;

/**
 * WHATWG Encoding Standard label translator mapping HTML charset labels to Java charset names.
 */
public final class StandardEncodingTranslator implements EncodingTranslator {

    /** Shared singleton instance. */
    public static final StandardEncodingTranslator INSTANCE = new StandardEncodingTranslator();

    /** Special WHATWG replacement encoding name. */
    public static final String REPLACEMENT = "replacement";

    /** Mapping from normalized WHATWG encoding labels to canonical WHATWG encoding names. */
    public static final Map<String, String> ENCODING_FROM_LABEL;

    /** Mapping from WHATWG encoding names to IANA encoding names. */
    public static final Map<String, String> ENCODING_TO_IANA_ENCODING;

    /** Mapping from lowercase IANA encoding names to Java charset names. */
    public static final Map<String, String> IANA_TO_JAVA_ENCODINGS;

    static {
        final Map<String, String> labels = new LinkedHashMap<>(256);
        // UTF-8
        register(labels, "utf-8", "unicode-1-1-utf-8", "unicode11utf8", "unicode20utf8", "utf-8", "utf8",
                "x-unicode20utf8");
        // Legacy single-byte encodings
        register(labels, "ibm866", "866", "cp866", "csibm866", "ibm866");
        register(labels, "iso-8859-2", "csisolatin2", "iso-8859-2", "iso-ir-101", "iso8859-2", "iso88592",
                "iso_8859-2", "iso_8859-2:1987", "l2", "latin2");
        register(labels, "iso-8859-3", "csisolatin3", "iso-8859-3", "iso-ir-109", "iso8859-3", "iso88593",
                "iso_8859-3", "iso_8859-3:1988", "l3", "latin3");
        register(labels, "iso-8859-4", "csisolatin4", "iso-8859-4", "iso-ir-110", "iso8859-4", "iso88594",
                "iso_8859-4", "iso_8859-4:1988", "l4", "latin4");
        register(labels, "iso-8859-5", "csisolatincyrillic", "cyrillic", "iso-8859-5", "iso-ir-144", "iso8859-5",
                "iso88595", "iso_8859-5", "iso_8859-5:1988");
        register(labels, "iso-8859-6", "arabic", "asmo-708", "csiso88596e", "csiso88596i", "csisolatinarabic",
                "ecma-114", "iso-8859-6", "iso-8859-6-e", "iso-8859-6-i", "iso-ir-127", "iso8859-6", "iso88596",
                "iso_8859-6", "iso_8859-6:1987");
        register(labels, "iso-8859-7", "csisolatingreek", "ecma-118", "elot_928", "greek", "greek8", "iso-8859-7",
                "iso-ir-126", "iso8859-7", "iso88597", "iso_8859-7", "iso_8859-7:1987", "sun_eu_greek");
        register(labels, "iso-8859-8", "csiso88598e", "csisolatinhebrew", "hebrew", "iso-8859-8", "iso-8859-8-e",
                "iso-ir-138", "iso8859-8", "iso88598", "iso_8859-8", "iso_8859-8:1988", "visual");
        register(labels, "iso-8859-8-i", "csiso88598i", "iso-8859-8-i", "logical");
        register(labels, "iso-8859-13", "iso-8859-13", "iso8859-13", "iso885913");
        register(labels, "iso-8859-14", "iso-8859-14", "iso8859-14", "iso885914");
        register(labels, "iso-8859-10", "csisolatin6", "iso-8859-10", "iso-ir-157", "iso8859-10", "iso885910",
                "l6", "latin6");
        register(labels, "iso-8859-15", "csisolatin9", "iso-8859-15", "iso8859-15", "iso885915", "iso_8859-15",
                "l9");
        register(labels, "iso-8859-16", "iso-8859-16");
        register(labels, "koi8-r", "cskoi8r", "koi", "koi8", "koi8-r", "koi8_r");
        register(labels, "koi8-u", "koi8-ru", "koi8-u");
        register(labels, "macintosh", "csmacintosh", "mac", "macintosh", "x-mac-roman");
        register(labels, "windows-874", "dos-874", "iso-8859-11", "iso8859-11", "iso885911", "tis-620",
                "windows-874");
        register(labels, "windows-1250", "cp1250", "windows-1250", "x-cp1250");
        register(labels, "windows-1251", "cp1251", "windows-1251", "x-cp1251");
        register(labels, "windows-1252", "ansi_x3.4-1968", "ascii", "cp1252", "cp819", "csisolatin1",
                "ibm819", "iso-8859-1", "iso-ir-100", "iso8859-1", "iso88591", "iso_8859-1",
                "iso_8859-1:1987", "l1", "latin1", "us-ascii", "windows-1252", "x-cp1252");
        register(labels, "windows-1253", "cp1253", "windows-1253", "x-cp1253");
        register(labels, "windows-1254", "cp1254", "csisolatin5", "iso-8859-9", "iso-ir-148", "iso8859-9",
                "iso88599", "iso_8859-9", "iso_8859-9:1989", "l5", "latin5", "windows-1254", "x-cp1254");
        register(labels, "windows-1255", "cp1255", "windows-1255", "x-cp1255");
        register(labels, "windows-1256", "cp1256", "windows-1256", "x-cp1256");
        register(labels, "windows-1257", "cp1257", "windows-1257", "x-cp1257");
        register(labels, "windows-1258", "cp1258", "windows-1258", "x-cp1258");
        register(labels, "x-mac-cyrillic", "x-mac-cyrillic", "x-mac-ukrainian");
        // Legacy multi-byte Chinese, Japanese, Korean
        register(labels, "gbk", "chinese", "csgb2312", "csiso58gb231280", "gb2312", "gb_2312", "gb_2312-80",
                "gbk", "iso-ir-58", "x-gbk");
        register(labels, "gb18030", "gb18030");
        register(labels, "big5", "big5", "big5-hkscs", "cn-big5", "csbig5", "x-x-big5");
        register(labels, "euc-jp", "cseucpkdfmtjapanese", "euc-jp", "x-euc-jp");
        register(labels, "iso-2022-jp", "csiso2022jp", "iso-2022-jp");
        register(labels, "shift_jis", "csshiftjis", "ms932", "ms_kanji", "shift-jis", "shift_jis", "sjis",
                "windows-31j", "x-sjis");
        register(labels, "euc-kr", "cseuckr", "csksc56011987", "euc-kr", "iso-ir-149", "korean", "ks_c_5601-1987",
                "ks_c_5601-1989", "ksc5601", "ksc_5601", "windows-949");
        // Miscellaneous
        register(labels, REPLACEMENT, "csiso2022kr", "hz-gb-2312", "iso-2022-cn", "iso-2022-cn-ext",
                "iso-2022-kr", REPLACEMENT);
        register(labels, "utf-16be", "unicodefffe", "utf-16be");
        register(labels, "utf-16le", "csunicode", "iso-10646-ucs-2", "ucs-2", "unicode", "unicodefeff",
                "utf-16", "utf-16le");
        register(labels, "x-user-defined", "x-user-defined");
        ENCODING_FROM_LABEL = Collections.unmodifiableMap(labels);

        final Map<String, String> toIana = new HashMap<>(16);
        toIana.put("iso-8859-8-i", "iso-8859-8");
        toIana.put("big5", "big5-hkscs");
        toIana.put("shift_jis", "windows-31j");
        toIana.put("euc-kr", "windows-949");
        toIana.put("macintosh", "x-MacRoman");
        toIana.put("x-mac-cyrillic", "x-MacUkraine");
        toIana.put("x-user-defined", "windows-1252");
        ENCODING_TO_IANA_ENCODING = Map.copyOf(toIana);

        final Map<String, String> ianaToJava = new HashMap<>(16);
        ianaToJava.put("utf-8", "UTF8");
        ianaToJava.put("x-macroman", "MacRoman");
        ianaToJava.put("x-macukraine", "MacUkraine");
        ianaToJava.put("windows-31j", "MS932");
        ianaToJava.put("windows-949", "MS949");
        ianaToJava.put("iso-8859-1", "ISO8859_1");
        ianaToJava.put("windows-1252", "Cp1252");
        IANA_TO_JAVA_ENCODINGS = Map.copyOf(ianaToJava);
    }

    private StandardEncodingTranslator() {
        // singleton
    }

    private static void register(final Map<String, String> map, final String canonical, final String... aliases) {
        for (final String alias : aliases) {
            map.put(alias, canonical);
        }
    }

    @Override
    public String encodingNameFromLabel(final String label) {
        if (label == null) {
            return null;
        }
        final String trimmed = label.trim().toLowerCase(Locale.ROOT);
        if (trimmed.isEmpty()) {
            return null;
        }
        final String encoding = ENCODING_FROM_LABEL.get(trimmed);
        if (encoding == null) {
            return null;
        }
        final String iana = ENCODING_TO_IANA_ENCODING.get(encoding);
        return iana != null ? iana : encoding;
    }
}
