package io.github.muszkarol.recanta.ingestion.upload;

import java.nio.charset.StandardCharsets;
import java.util.HashSet;
import java.util.Set;

/** Reads entry names from a zip's central directory without inflating anything. */
final class ZipDirectory {

    private static final int END_RECORD = 0x06054b50;
    private static final int ENTRY_RECORD = 0x02014b50;
    private static final int END_RECORD_SIZE = 22;
    private static final int MAX_COMMENT = 0xFFFF;
    private static final int MAX_ENTRIES = 10_000;

    private ZipDirectory() {
    }

    /** Returns the entry names, or an empty set when the bytes are not a readable zip. */
    static Set<String> entryNames(byte[] zip) {
        int end = findEndRecord(zip);
        if (end < 0) {
            return Set.of();
        }
        int count = u16(zip, end + 10);
        long offset = u32(zip, end + 16);
        Set<String> names = new HashSet<>();
        int at = (int) Math.min(offset, Integer.MAX_VALUE);
        for (int i = 0; i < Math.min(count, MAX_ENTRIES); i++) {
            if (at < 0 || at + 46 > zip.length || i32(zip, at) != ENTRY_RECORD) {
                return Set.of();
            }
            int nameLength = u16(zip, at + 28);
            int next = at + 46 + nameLength + u16(zip, at + 30) + u16(zip, at + 32);
            if (at + 46 + nameLength > zip.length) {
                return Set.of();
            }
            names.add(new String(zip, at + 46, nameLength, StandardCharsets.UTF_8));
            at = next;
        }
        return names;
    }

    private static int findEndRecord(byte[] zip) {
        int last = zip.length - END_RECORD_SIZE;
        for (int at = last; at >= 0 && at >= last - MAX_COMMENT; at--) {
            if (i32(zip, at) == END_RECORD) {
                return at;
            }
        }
        return -1;
    }

    private static int u16(byte[] b, int at) {
        return (b[at] & 0xFF) | (b[at + 1] & 0xFF) << 8;
    }

    private static long u32(byte[] b, int at) {
        return i32(b, at) & 0xFFFFFFFFL;
    }

    private static int i32(byte[] b, int at) {
        return u16(b, at) | u16(b, at + 2) << 16;
    }
}
