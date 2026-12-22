package com.qtsurfer.api.sdk.internal;

import com.qtsurfer.api.client.model.NoticeDataValue;

import java.math.BigDecimal;
import java.util.LinkedHashMap;
import java.util.Map;

/** Converts notice data without changing the existing text-valued request accessors. */
public final class AttachContexts {
    private AttachContexts() {}

    /** Normalize a supported request scalar to the plain text read by a strategy. */
    public static String text(Object value) {
        if (value instanceof String text) return text;
        if (value instanceof Boolean flag) return flag.toString();
        if (value instanceof Number number) {
            try {
                return new BigDecimal(number.toString()).stripTrailingZeros().toPlainString();
            } catch (NumberFormatException e) {
                throw new IllegalArgumentException("attachContext numbers must be finite", e);
            }
        }
        throw new IllegalArgumentException("attachContext values must be text, numbers, or booleans");
    }

    /** Wrap normalized text for the generated request union, or omit an empty map. */
    public static Map<String, NoticeDataValue> wire(Map<String, String> context) {
        if (context.isEmpty()) return null;
        var result = new LinkedHashMap<String, NoticeDataValue>();
        context.forEach((key, value) -> result.put(key, new NoticeDataValue(value)));
        return result;
    }
}
