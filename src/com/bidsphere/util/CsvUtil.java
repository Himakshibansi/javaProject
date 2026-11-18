package com.bidsphere.util;

import com.bidsphere.exception.ValidationException;
import java.io.BufferedWriter;
import java.io.File;
import java.io.FileReader;
import java.io.FileWriter;
import java.io.IOException;
import java.io.StreamTokenizer;
import java.util.ArrayList;
import java.util.List;
import java.util.function.Function;

/** CSV reading and writing (File handling). */
public final class CsvUtil {
    private CsvUtil() { }

    /** GENERIC export: works for any list type; the lambda 'toRow' says how to turn one item into columns. */
    public static <T> int export(String fileName, String[] header, List<? extends T> items,
                                 Function<? super T, String[]> toRow) {
        File file = new File(fileName);
        if (file.getParentFile() != null) file.getParentFile().mkdirs();
        try (BufferedWriter out = new BufferedWriter(new FileWriter(file))) {   // closed automatically, even on error
            out.write(join(header));
            out.newLine();
            for (T item : items) {
                out.write(join(toRow.apply(item)));
                out.newLine();
            }
        } catch (IOException e) {
            throw new ValidationException("Could not write " + fileName + ": " + e.getMessage());
        }
        return items.size();
    }

    private static String join(String[] columns) {
        StringBuilder sb = new StringBuilder();
        for (int i = 0; i < columns.length; i++) {
            if (i > 0) sb.append(',');
            String value = columns[i] == null ? "" : columns[i];
            if (value.contains(",") || value.contains("\"")) {
                value = "\"" + value.replace("\"", "\"\"") + "\"";    // CSV escaping
            }
            sb.append(value);
        }
        return sb.toString();
    }

    /**
     * Reads names from a simple CSV/text file using StreamTokenizer (commas or new lines separate names).
     * Example file:   Electronics, Toys, Garden Tools
     */
    public static List<String> readNames(String fileName) {
        List<String> names = new ArrayList<>();
        try (FileReader reader = new FileReader(fileName)) {
            StreamTokenizer st = new StreamTokenizer(reader);
            st.resetSyntax();                       // start from a clean slate
            st.wordChars(32, 255);                  // letters, digits, spaces... belong to a word
            st.ordinaryChar(',');                   // a comma is a separator, not part of a word
            st.whitespaceChars(0, 31);              // control chars (tab, \n, \r) are whitespace
            while (st.nextToken() != StreamTokenizer.TT_EOF) {
                if (st.ttype == StreamTokenizer.TT_WORD) {
                    String name = st.sval.trim();
                    if (!name.isEmpty()) names.add(name);
                }
            }
        } catch (IOException e) {
            throw new ValidationException("Could not read " + fileName + ": " + e.getMessage());
        }
        return names;
    }
}
