// ===============================
// FILE: SpreadsheetImportUtil.java
// PURPOSE: Bulk student import from a teacher-picked file — supports both
//          real Excel (.xlsx) workbooks and plain .csv files, with NO
//          external library dependency (no Apache POI, which is notoriously
//          heavy/unreliable on Android — huge method count, relies on
//          javax.xml APIs that are incomplete on the Android runtime).
//
// EXPECTED FORMAT (matches what the user asked for): column A = student ID,
// column B = student name, one student per row. A header row (e.g.
// "Student ID" / "Student Name" in row 1) is auto-detected and skipped.
//
// HOW THE XLSX READING WORKS: an .xlsx file IS a zip archive containing XML
// parts. We don't need a full spreadsheet engine — we only need the first
// sheet's cell values, so this reads just two parts out of the zip:
//   - xl/sharedStrings.xml  → the string table (Excel de-duplicates every
//     text cell into this table and sheet cells store an index into it)
//   - xl/worksheets/sheet1.xml → the actual rows/cells, where a text cell
//     either stores t="s" (an index into sharedStrings) or t="inlineStr"
//     (the text is right there in the cell, no shared-string lookup needed
//     — this is what tools like openpyxl/Google Sheets sometimes emit).
// java.util.zip and org.xmlpull's XmlPullParser are both already part of
// the Android platform — zero new Gradle dependencies required.
// ===============================
package com.Unicheck.attendance.tracker.utils;

import android.content.ContentResolver;
import android.content.Context;
import android.net.Uri;
import android.util.Xml;

import org.xmlpull.v1.XmlPullParser;

import java.io.BufferedReader;
import java.io.IOException;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.zip.ZipEntry;
import java.util.zip.ZipInputStream;

public class SpreadsheetImportUtil {

    /** One row successfully parsed AND validated out of the picked file — studentId is already normalized to ###-##-###. */
    public static class ImportedRow {
        public final String studentId;
        public final String name;
        public ImportedRow(String studentId, String name) { this.studentId = studentId; this.name = name; }
    }

    /** Thrown for anything that stops parsing entirely (unreadable/unsupported file). Row-level problems are NOT exceptions — see ImportResult.skipped. */
    public static class ImportException extends Exception {
        public ImportException(String message) { super(message); }
        public ImportException(String message, Throwable cause) { super(message, cause); }
    }

    public static class SkippedRow {
        public final int rowNumber; public final String reason;
        public SkippedRow(int rowNumber, String reason) { this.rowNumber = rowNumber; this.reason = reason; }
    }

    public static class ImportResult {
        public final List<ImportedRow> rows = new ArrayList<>();
        public final List<SkippedRow> skipped = new ArrayList<>();
    }

    /**
     * Entry point: figures out CSV vs XLSX from the picked file's actual
     * bytes (not its extension/display name, which the OS or a renamed
     * file can't be trusted to report correctly), then delegates.
     */
    public static ImportResult importFromUri(Context ctx, Uri uri) throws ImportException {
        ContentResolver cr = ctx.getContentResolver();

        // Peek the first 4 bytes to detect a ZIP (xlsx) vs plain text (csv).
        // ZIP files always start with the signature 0x50 0x4B 0x03 0x04 ("PK\x03\x04").
        byte[] header = new byte[4];
        try (InputStream peek = cr.openInputStream(uri)) {
            if (peek == null) throw new ImportException("Couldn't open the selected file.");
            int read = peek.read(header);
            if (read < 4) throw new ImportException("The selected file is empty or unreadable.");
        } catch (IOException e) {
            throw new ImportException("Couldn't open the selected file.", e);
        }

        boolean isZip = header[0] == 0x50 && header[1] == 0x4B && header[2] == 0x03 && header[3] == 0x04;

        try (InputStream in = cr.openInputStream(uri)) {
            if (in == null) throw new ImportException("Couldn't open the selected file.");
            if (isZip) {
                return parseXlsx(in);
            } else {
                return parseCsv(in);
            }
        } catch (IOException e) {
            throw new ImportException("Couldn't read the selected file: " + e.getMessage(), e);
        }
    }

    // ══════════════════════════════════════════════════════════════
    // CSV
    // ══════════════════════════════════════════════════════════════

    private static ImportResult parseCsv(InputStream in) throws ImportException {
        ImportResult result = new ImportResult();
        try (BufferedReader reader = new BufferedReader(new InputStreamReader(in, "UTF-8"))) {
            String line;
            int rowNum = 0;
            boolean headerChecked = false;
            while ((line = reader.readLine()) != null) {
                rowNum++;
                if (line.trim().isEmpty()) continue;
                List<String> cells = splitCsvLine(line);

                if (!headerChecked) {
                    headerChecked = true;
                    if (looksLikeHeader(cells)) continue; // skip header row, don't count as skipped/invalid
                }

                addCellsAsRow(result, cells, rowNum);
            }
        } catch (IOException e) {
            throw new ImportException("Couldn't read the CSV file: " + e.getMessage(), e);
        }
        return result;
    }

    /** Minimal RFC-4180-ish CSV split: handles quoted fields and escaped quotes ("") but not embedded newlines inside a quoted field (rare for a 2-column ID/name sheet). */
    private static List<String> splitCsvLine(String line) {
        List<String> out = new ArrayList<>();
        StringBuilder cur = new StringBuilder();
        boolean inQuotes = false;
        for (int i = 0; i < line.length(); i++) {
            char c = line.charAt(i);
            if (inQuotes) {
                if (c == '"') {
                    if (i + 1 < line.length() && line.charAt(i + 1) == '"') { cur.append('"'); i++; }
                    else inQuotes = false;
                } else cur.append(c);
            } else {
                if (c == '"') inQuotes = true;
                else if (c == ',') { out.add(cur.toString()); cur.setLength(0); }
                else cur.append(c);
            }
        }
        out.add(cur.toString());
        return out;
    }

    // ══════════════════════════════════════════════════════════════
    // XLSX
    // ══════════════════════════════════════════════════════════════

    private static ImportResult parseXlsx(InputStream in) throws ImportException {
        List<String> sharedStrings = null;
        List<List<String>> sheetRows = null;

        try (ZipInputStream zis = new ZipInputStream(in)) {
            // Buffer both target parts fully in memory first — .xlsx parts
            // for a student roster are tiny (KB, not MB), and ZipInputStream
            // can only be walked forward once, so we can't "seek back" for
            // sharedStrings.xml if we hit sheet1.xml first.
            ZipEntry entry;
            byte[] sharedStringsXml = null;
            byte[] sheetXml;

            // Pass 1: find which worksheet part is actually the first sheet
            // (usually xl/worksheets/sheet1.xml, but not guaranteed if the
            // workbook has hidden/reordered sheets), plus grab both parts'
            // bytes as we stream past them.
            List<byte[]> bufferedWorksheets = new ArrayList<>();
            List<String> bufferedWorksheetNames = new ArrayList<>();

            while ((entry = zis.getNextEntry()) != null) {
                String name = entry.getName();
                if (name.equals("xl/sharedStrings.xml")) {
                    sharedStringsXml = readAll(zis);
                } else if (name.matches("xl/worksheets/sheet\\d+\\.xml")) {
                    bufferedWorksheets.add(readAll(zis));
                    bufferedWorksheetNames.add(name);
                }
                zis.closeEntry();
            }

            if (bufferedWorksheets.isEmpty()) {
                throw new ImportException("This .xlsx file doesn't contain any readable sheet.");
            }

            // Pick sheet1.xml if present, else the lowest-numbered sheet found.
            int chosen = 0;
            for (int i = 0; i < bufferedWorksheetNames.size(); i++) {
                if (bufferedWorksheetNames.get(i).equals("xl/worksheets/sheet1.xml")) { chosen = i; break; }
            }
            sheetXml = bufferedWorksheets.get(chosen);

            if (sharedStringsXml != null) {
                sharedStrings = parseSharedStrings(sharedStringsXml);
            } else {
                sharedStrings = new ArrayList<>();
            }
            sheetRows = parseSheetRows(sheetXml, sharedStrings);

        } catch (IOException e) {
            throw new ImportException("Couldn't read the .xlsx file — it may be corrupted.", e);
        } catch (org.xmlpull.v1.XmlPullParserException e) {
            throw new ImportException("Couldn't parse the .xlsx file's contents.", e);
        }

        ImportResult result = new ImportResult();
        boolean headerChecked = false;
        int rowNum = 0;
        for (List<String> cells : sheetRows) {
            rowNum++;
            if (cells.isEmpty()) continue;
            boolean allBlank = true;
            for (String c : cells) if (c != null && !c.trim().isEmpty()) { allBlank = false; break; }
            if (allBlank) continue;

            if (!headerChecked) {
                headerChecked = true;
                if (looksLikeHeader(cells)) continue;
            }
            addCellsAsRow(result, cells, rowNum);
        }
        return result;
    }

    private static byte[] readAll(InputStream in) throws IOException {
        java.io.ByteArrayOutputStream bos = new java.io.ByteArrayOutputStream();
        byte[] buf = new byte[8192];
        int n;
        while ((n = in.read(buf)) != -1) bos.write(buf, 0, n);
        return bos.toByteArray();
    }

    /** xl/sharedStrings.xml → ordered list of strings, indexed exactly as Excel's <si> entries are ordered. */
    private static List<String> parseSharedStrings(byte[] xml) throws IOException, org.xmlpull.v1.XmlPullParserException {
        List<String> strings = new ArrayList<>();
        XmlPullParser parser = Xml.newPullParser();
        parser.setInput(new java.io.ByteArrayInputStream(xml), "UTF-8");

        int eventType = parser.getEventType();
        StringBuilder currentSi = null;
        boolean inSi = false;
        while (eventType != XmlPullParser.END_DOCUMENT) {
            if (eventType == XmlPullParser.START_TAG) {
                if ("si".equals(parser.getName())) { inSi = true; currentSi = new StringBuilder(); }
            } else if (eventType == XmlPullParser.TEXT) {
                if (inSi && currentSi != null) currentSi.append(parser.getText());
            } else if (eventType == XmlPullParser.END_TAG) {
                if ("si".equals(parser.getName()) && inSi) {
                    strings.add(currentSi.toString());
                    inSi = false; currentSi = null;
                }
            }
            eventType = parser.next();
        }
        return strings;
    }

    /**
     * xl/worksheets/sheetN.xml → list of rows, each a list of cell strings
     * for columns A, B, C... (empty string for a blank/missing cell so
     * column position is preserved — critical since we read col A = id,
     * col B = name by position, not by header name).
     */
    private static List<List<String>> parseSheetRows(byte[] xml, List<String> sharedStrings) throws IOException, org.xmlpull.v1.XmlPullParserException {
        List<List<String>> rows = new ArrayList<>();
        XmlPullParser parser = Xml.newPullParser();
        parser.setInput(new java.io.ByteArrayInputStream(xml), "UTF-8");

        List<String> currentRow = null;
        String currentCellType = null;   // "s" = shared string, "inlineStr", "n"/null = number/plain
        int currentCellCol = -1;         // 0-based column index parsed from the cell ref, e.g. "B7" -> 1
        StringBuilder currentCellText = null;
        boolean inValueOrText = false;

        int eventType = parser.getEventType();
        while (eventType != XmlPullParser.END_DOCUMENT) {
            if (eventType == XmlPullParser.START_TAG) {
                String tag = parser.getName();
                switch (tag == null ? "" : tag) {
                    case "row":
                        currentRow = new ArrayList<>();
                        break;
                    case "c": {
                        String ref = parser.getAttributeValue(null, "r");   // e.g. "B7"
                        currentCellCol = columnIndexFromRef(ref);
                        currentCellType = parser.getAttributeValue(null, "t");
                        currentCellText = new StringBuilder();
                        break;
                    }
                    case "v":
                    case "t": // <t> inside <is> for inlineStr
                        inValueOrText = true;
                        break;
                    default:
                        break;
                }
            } else if (eventType == XmlPullParser.TEXT) {
                if (inValueOrText && currentCellText != null) {
                    currentCellText.append(parser.getText());
                }
            } else if (eventType == XmlPullParser.END_TAG) {
                String tag = parser.getName();
                switch (tag == null ? "" : tag) {
                    case "v":
                    case "t":
                        inValueOrText = false;
                        break;
                    case "c": {
                        if (currentRow != null && currentCellCol >= 0) {
                            String resolved = resolveCellValue(currentCellType, currentCellText == null ? "" : currentCellText.toString(), sharedStrings);
                            while (currentRow.size() <= currentCellCol) currentRow.add("");
                            currentRow.set(currentCellCol, resolved);
                        }
                        currentCellType = null; currentCellCol = -1; currentCellText = null;
                        break;
                    }
                    case "row":
                        if (currentRow != null) rows.add(currentRow);
                        currentRow = null;
                        break;
                    default:
                        break;
                }
            }
            eventType = parser.next();
        }
        return rows;
    }

    private static String resolveCellValue(String type, String raw, List<String> sharedStrings) {
        if ("s".equals(type)) {
            try {
                int idx = Integer.parseInt(raw.trim());
                if (idx >= 0 && idx < sharedStrings.size()) return sharedStrings.get(idx);
            } catch (NumberFormatException ignored) { /* fall through */ }
            return "";
        }
        // inlineStr and plain numeric/boolean cells: raw text is already the value.
        return raw;
    }

    /** "B7" -> 1 (0-based). Strips trailing row-number digits, keeps only the leading column letters. */
    private static int columnIndexFromRef(String ref) {
        if (ref == null) return -1;
        int i = 0;
        while (i < ref.length() && Character.isLetter(ref.charAt(i))) i++;
        if (i == 0) return -1;
        String letters = ref.substring(0, i).toUpperCase(Locale.US);
        int col = 0;
        for (int j = 0; j < letters.length(); j++) {
            col = col * 26 + (letters.charAt(j) - 'A' + 1);
        }
        return col - 1;
    }

    // ══════════════════════════════════════════════════════════════
    // Shared row handling
    // ══════════════════════════════════════════════════════════════

    private static boolean looksLikeHeader(List<String> cells) {
        if (cells.isEmpty()) return false;
        String a = cells.get(0) == null ? "" : cells.get(0).trim().toLowerCase(Locale.US);
        String b = cells.size() > 1 && cells.get(1) != null ? cells.get(1).trim().toLowerCase(Locale.US) : "";
        boolean aLooksLikeHeader = a.contains("id") || a.contains("roll") || a.contains("number");
        boolean bLooksLikeHeader = b.contains("name");
        // A real ID cell is mostly digits/dashes — a header word like "Student ID" is not.
        boolean aHasNoDigits = !a.matches(".*\\d.*");
        return (aLooksLikeHeader || bLooksLikeHeader) && aHasNoDigits;
    }

    private static void addCellsAsRow(ImportResult result, List<String> cells, int rowNum) {
        String rawId = cells.size() > 0 && cells.get(0) != null ? cells.get(0).trim() : "";
        String name  = cells.size() > 1 && cells.get(1) != null ? cells.get(1).trim() : "";

        // A numeric xlsx cell like 24115998 comes through with no dashes and
        // (if Excel stored it as a true number) possibly a trailing ".0" —
        // strip that before formatting, same digit-only rule AddStudentActivity
        // already uses for manual typing.
        if (rawId.endsWith(".0")) rawId = rawId.substring(0, rawId.length() - 2);

        if (rawId.isEmpty() && name.isEmpty()) return; // fully blank row, not an error, just skip silently

        if (rawId.isEmpty()) {
            result.skipped.add(new SkippedRow(rowNum, "Missing student ID"));
            return;
        }
        if (name.isEmpty()) {
            result.skipped.add(new SkippedRow(rowNum, "Missing student name"));
            return;
        }

        String formattedId = formatStudentId(rawId);
        if (formattedId == null) {
            result.skipped.add(new SkippedRow(rowNum, "\"" + rawId + "\" isn't a valid ID (need 8 digits, e.g. 241-15-999)"));
            return;
        }

        result.rows.add(new ImportedRow(formattedId, name));
    }

    /**
     * Normalizes any of "24115999", "241-15-999", "241 15 999" into the
     * canonical "241-15-999" the rest of the app expects — mirrors the
     * live-typing auto-formatter in AddStudentActivity so a bulk-imported
     * roster and a manually-typed student are indistinguishable afterward.
     * Returns null if it can't be normalized to exactly 8 digits.
     */
    public static String formatStudentId(String raw) {
        String digits = raw.replaceAll("[^0-9]", "");
        if (digits.length() != 8) return null;
        return digits.substring(0, 3) + "-" + digits.substring(3, 5) + "-" + digits.substring(5, 8);
    }
}
