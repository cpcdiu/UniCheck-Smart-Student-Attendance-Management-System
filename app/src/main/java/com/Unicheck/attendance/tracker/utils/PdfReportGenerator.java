// ===============================
// FILE: PdfReportGenerator.java
// PURPOSE: Generates the two attendance PDF reports (whole-class summary,
//          single-student history) using Android's built-in
//          android.graphics.pdf.PdfDocument — no third-party PDF library
//          dependency needed, works fully offline, and is available on
//          every Android version this app supports (API 19+, well below
//          our minSdk 29).
//
// DESIGN: both reports share the same low-level page/column/pagination
// machinery (see PageCursor + drawTableHeader/drawRow), just with different
// column sets and header content, so a layout or spacing fix made once
// benefits both reports identically instead of drifting apart over time.
//
// OUTPUT LOCATION: PDFs are written to context.getCacheDir()/reports/, then
// exposed via the app's FileProvider (see AndroidManifest.xml + file_paths.xml)
// so they can be opened with any installed PDF viewer via ACTION_VIEW — this
// is what "the PDF should download automatically" means on Android, since
// there is no browser-style Downloads folder push on-device without asking
// for broad storage permissions this app doesn't otherwise need.
// ===============================
package com.Unicheck.attendance.tracker.utils;

import android.content.Context;
import android.graphics.Canvas;
import android.graphics.Color;
import android.graphics.Paint;
import android.graphics.pdf.PdfDocument;

import com.Unicheck.attendance.tracker.models.AttendanceRecord;
import com.Unicheck.attendance.tracker.models.StudentAttendanceSummary;

import java.io.File;
import java.io.FileOutputStream;
import java.io.IOException;
import java.text.SimpleDateFormat;
import java.util.List;
import java.util.Locale;

public class PdfReportGenerator {

    // ── Page geometry (points; 72pt = 1 inch) ───────────────────────────
    // Landscape Letter — chosen over portrait because Feature 2's four
    // columns (ID / Name / Attended / Percentage) plus generous padding
    // read more comfortably wide than tall, and it matches the "landscape
    // if necessary" requirement. Feature 3 only has three narrower columns
    // and reads fine in portrait, so it uses portrait instead.
    private static final int LANDSCAPE_WIDTH  = 792;
    private static final int LANDSCAPE_HEIGHT = 612;
    private static final int PORTRAIT_WIDTH   = 612;
    private static final int PORTRAIT_HEIGHT  = 792;

    private static final float MARGIN = 36f; // 0.5"
    private static final float ROW_HEIGHT = 26f;
    private static final float HEADER_ROW_HEIGHT = 28f;
    private static final float TITLE_BLOCK_HEIGHT = 110f; // header info block, first page only

    // Brand-ish colors matching the app's palette (colors.xml), expressed as
    // raw ARGB since PdfDocument's Canvas has no access to Android resources.
    private static final int COLOR_PRIMARY      = Color.parseColor("#2A3EB1");
    private static final int COLOR_TEXT_PRIMARY = Color.parseColor("#171A2B");
    private static final int COLOR_TEXT_SECONDARY = Color.parseColor("#6C7189");
    private static final int COLOR_DIVIDER      = Color.parseColor("#EAECF5");
    private static final int COLOR_HEADER_BG    = Color.parseColor("#2A3EB1");
    private static final int COLOR_ROW_ALT_BG   = Color.parseColor("#F9FAFE");
    private static final int COLOR_PRESENT      = Color.parseColor("#0F9D7C");
    private static final int COLOR_AMBER        = Color.parseColor("#DC8A0E");
    private static final int COLOR_ABSENT       = Color.parseColor("#E5484D");
    private static final int COLOR_WHITE        = Color.WHITE;

    private final Context context;

    public PdfReportGenerator(Context context) {
        this.context = context.getApplicationContext();
    }

    // ════════════════════════════════════════════════════════════════
    // FEATURE 2 — Whole-class attendance report
    // ════════════════════════════════════════════════════════════════

    public static class ClassReportInput {
        public String className;
        public String section;          // may be null/empty
        public String teacherName;
        public int totalSessions;
        public List<StudentAttendanceSummary> students; // MUST already be sorted by student ID ascending
    }

    /**
     * Builds the full-class report PDF and returns the written File. Throws
     * IOException on any disk-level failure (caller shows a friendly error).
     */
    public File generateClassReport(ClassReportInput input) throws IOException {
        PdfDocument doc = new PdfDocument();
        String[] columns = {"Student ID", "Student Name", "Classes Attended", "Attendance %"};
        // Widths as fractions of the printable width — Name gets the most
        // room since it's the only variable-length free-text column.
        float[] weights = {0.18f, 0.42f, 0.20f, 0.20f};
        Paint.Align[] aligns = {Paint.Align.LEFT, Paint.Align.LEFT, Paint.Align.CENTER, Paint.Align.CENTER};

        PageCursor cursor = new PageCursor(doc, LANDSCAPE_WIDTH, LANDSCAPE_HEIGHT, columns, weights, aligns);

        cursor.startPage();
        drawClassReportHeader(cursor, input);
        cursor.drawTableHeader();

        if (input.students.isEmpty()) {
            cursor.drawEmptyStateRow("No students are enrolled in this class yet.");
        } else {
            for (StudentAttendanceSummary s : input.students) {
                String pct = String.format(Locale.getDefault(), "%.1f%%", s.getPercentage());
                String attended = s.getPresentDays() + " / " + s.getTotalDays();
                int pctColor = s.getPercentage() >= 75 ? COLOR_PRESENT
                             : s.getPercentage() >= 50 ? COLOR_AMBER
                             : COLOR_ABSENT;
                cursor.drawRow(
                        new String[]{s.getRollNumber(), s.getStudentName(), attended, pct},
                        new Integer[]{null, null, null, pctColor});
            }
        }
        cursor.finishPage();

        String safeClassName = sanitizeFilename(input.className);
        File outFile = writeToCache(doc, "class_report_" + safeClassName + "_" + fileTimestamp() + ".pdf");
        doc.close();
        return outFile;
    }

    private void drawClassReportHeader(PageCursor cursor, ClassReportInput input) {
        Canvas c = cursor.canvas;
        float x = MARGIN;
        float y = MARGIN;

        Paint title = textPaint(20, COLOR_PRIMARY, Paint.Align.LEFT, true);
        String classTitle = input.className + (isNotEmpty(input.section) ? " — " + input.section : "");
        c.drawText(classTitle, x, y + 20, title);

        Paint label = textPaint(11, COLOR_TEXT_SECONDARY, Paint.Align.LEFT, false);
        Paint value = textPaint(11, COLOR_TEXT_PRIMARY, Paint.Align.LEFT, true);

        float lineY = y + 44;
        float lineGap = 18;
        float col2X = cursor.pageWidth / 2f;

        c.drawText("Teacher:", x, lineY, label);
        c.drawText(input.teacherName, x + 70, lineY, value);
        c.drawText("Report generated:", col2X, lineY, label);
        c.drawText(nowDisplay(), col2X + 120, lineY, value);

        lineY += lineGap;
        c.drawText("Total sessions conducted:", x, lineY, label);
        c.drawText(String.valueOf(input.totalSessions), x + 170, lineY, value);
        c.drawText("Total students:", col2X, lineY, label);
        c.drawText(String.valueOf(input.students.size()), col2X + 120, lineY, value);

        // Divider under the header block
        Paint divider = new Paint();
        divider.setColor(COLOR_DIVIDER);
        divider.setStrokeWidth(1f);
        c.drawLine(x, TITLE_BLOCK_HEIGHT - 6, cursor.pageWidth - MARGIN, TITLE_BLOCK_HEIGHT - 6, divider);

        cursor.cursorY = TITLE_BLOCK_HEIGHT + 10;
    }

    // ════════════════════════════════════════════════════════════════
    // FEATURE 3 — Individual student attendance history report
    // ════════════════════════════════════════════════════════════════

    public static class StudentHistoryInput {
        public String studentIdNumber;
        public String studentName;
        public String className;
        public int totalSessions;   // sessions conducted for the whole class
        public int attendedCount;   // this student's present count
        public List<AttendanceRecord> records; // MUST already be chronological (oldest first)
    }

    public File generateStudentHistoryReport(StudentHistoryInput input) throws IOException {
        PdfDocument doc = new PdfDocument();
        String[] columns = {"Date", "Time Recorded", "Status"};
        float[] weights = {0.4f, 0.35f, 0.25f};
        Paint.Align[] aligns = {Paint.Align.LEFT, Paint.Align.LEFT, Paint.Align.CENTER};

        PageCursor cursor = new PageCursor(doc, PORTRAIT_WIDTH, PORTRAIT_HEIGHT, columns, weights, aligns);

        cursor.startPage();
        drawStudentHistoryHeader(cursor, input);
        cursor.drawTableHeader();

        if (input.records.isEmpty()) {
            cursor.drawEmptyStateRow("No attendance has been recorded for this student yet.");
        } else {
            for (AttendanceRecord r : input.records) {
                String displayDate = DateUtils.toDisplayDate(r.getDate());
                String timeRecorded = formatRecordedTime(r.getCreatedAt());
                boolean present = "present".equalsIgnoreCase(r.getStatus());
                String status = present ? "Present" : "Absent";
                int statusColor = present ? COLOR_PRESENT : COLOR_ABSENT;
                cursor.drawRow(
                        new String[]{displayDate, timeRecorded, status},
                        new Integer[]{null, null, statusColor});
            }
        }
        cursor.finishPage();

        String safeName = sanitizeFilename(input.studentName);
        File outFile = writeToCache(doc, "student_history_" + safeName + "_" + fileTimestamp() + ".pdf");
        doc.close();
        return outFile;
    }

    private void drawStudentHistoryHeader(PageCursor cursor, StudentHistoryInput input) {
        Canvas c = cursor.canvas;
        float x = MARGIN;
        float y = MARGIN;

        Paint title = textPaint(20, COLOR_PRIMARY, Paint.Align.LEFT, true);
        c.drawText(input.studentName, x, y + 20, title);

        Paint label = textPaint(11, COLOR_TEXT_SECONDARY, Paint.Align.LEFT, false);
        Paint value = textPaint(11, COLOR_TEXT_PRIMARY, Paint.Align.LEFT, true);

        float lineY = y + 44;
        float lineGap = 18;

        c.drawText("Student ID:", x, lineY, label);
        c.drawText(input.studentIdNumber, x + 90, lineY, value);
        c.drawText("Class:", x + 260, lineY, label);
        c.drawText(input.className, x + 300, lineY, value);

        lineY += lineGap;
        float pct = input.totalSessions > 0 ? (input.attendedCount * 100f / input.totalSessions) : 0f;
        c.drawText("Sessions conducted:", x, lineY, label);
        c.drawText(String.valueOf(input.totalSessions), x + 130, lineY, value);
        c.drawText("Classes attended:", x + 260, lineY, label);
        c.drawText(String.valueOf(input.attendedCount), x + 380, lineY, value);

        lineY += lineGap;
        c.drawText("Attendance percentage:", x, lineY, label);
        c.drawText(String.format(Locale.getDefault(), "%.1f%%", pct), x + 150, lineY, value);
        c.drawText("Report generated:", x + 260, lineY, label);
        c.drawText(nowDisplay(), x + 380, lineY, value);

        Paint divider = new Paint();
        divider.setColor(COLOR_DIVIDER);
        divider.setStrokeWidth(1f);
        c.drawLine(x, TITLE_BLOCK_HEIGHT - 6, cursor.pageWidth - MARGIN, TITLE_BLOCK_HEIGHT - 6, divider);

        cursor.cursorY = TITLE_BLOCK_HEIGHT + 10;
    }

    // ════════════════════════════════════════════════════════════════
    // Shared low-level page/table drawing engine
    // ════════════════════════════════════════════════════════════════

    /**
     * Tracks the current PdfDocument page + vertical cursor position, and
     * knows how to start a new page (with a repeated table header) whenever
     * the next row wouldn't fit. This is what satisfies "automatic page
     * breaks" and "repeating table headers on new pages."
     */
    private class PageCursor {
        final PdfDocument doc;
        final int pageWidth, pageHeight;
        final String[] columns;
        final float[] colWeights;
        final Paint.Align[] colAligns;
        PdfDocument.Page page;
        Canvas canvas;
        float cursorY;
        int pageNumber = 0;
        boolean firstPage = true;
        boolean zebra = false;

        /** First column is always left-aligned (it's the row's identifying label); every other column takes its alignment from colAligns. */
        PageCursor(PdfDocument doc, int pageWidth, int pageHeight, String[] columns, float[] colWeights, Paint.Align[] colAligns) {
            this.doc = doc; this.pageWidth = pageWidth; this.pageHeight = pageHeight;
            this.columns = columns; this.colWeights = colWeights; this.colAligns = colAligns;
        }

        void startPage() {
            pageNumber++;
            PdfDocument.PageInfo info = new PdfDocument.PageInfo.Builder(pageWidth, pageHeight, pageNumber).create();
            page = doc.startPage(info);
            canvas = page.getCanvas();
            cursorY = firstPage ? TITLE_BLOCK_HEIGHT + 10 : MARGIN;
            drawFooter();
        }

        void finishPage() {
            doc.finishPage(page);
        }

        void drawFooter() {
            Paint footer = textPaint(8, COLOR_TEXT_SECONDARY, Paint.Align.CENTER, false);
            canvas.drawText("Generated by UniCheck — Page " + pageNumber,
                    pageWidth / 2f, pageHeight - 16, footer);
        }

        /** Ensures there's room for one more row; if not, closes this page and opens a fresh one with the header repeated. */
        void ensureRoom(float neededHeight) {
            if (cursorY + neededHeight > pageHeight - MARGIN - 20) {
                finishPage();
                firstPage = false;
                startPage();
                drawTableHeader();
            }
        }

        void drawTableHeader() {
            float x = MARGIN;
            float tableWidth = pageWidth - 2 * MARGIN;
            Paint bg = new Paint(); bg.setColor(COLOR_HEADER_BG);
            canvas.drawRect(x, cursorY, x + tableWidth, cursorY + HEADER_ROW_HEIGHT, bg);

            float colX = x;
            for (int i = 0; i < columns.length; i++) {
                float colWidth = tableWidth * colWeights[i];
                Paint.Align align = colAligns[i];
                Paint headerPaint = textPaint(11, COLOR_WHITE, align, true);
                float textX = cellTextX(align, colX, colWidth);
                canvas.drawText(columns[i], textX, cursorY + HEADER_ROW_HEIGHT / 2f + 4, headerPaint);
                colX += colWidth;
            }
            cursorY += HEADER_ROW_HEIGHT;
            zebra = false;
        }

        /**
         * Draws one data row. overrideColors is parallel to values; a
         * non-null entry paints that cell's text in that color (used for
         * percentage/status color-coding), null falls back to normal text.
         */
        void drawRow(String[] values, Integer[] overrideColors) {
            ensureRoom(ROW_HEIGHT);

            float x = MARGIN;
            float tableWidth = pageWidth - 2 * MARGIN;

            if (zebra) {
                Paint bg = new Paint(); bg.setColor(COLOR_ROW_ALT_BG);
                canvas.drawRect(x, cursorY, x + tableWidth, cursorY + ROW_HEIGHT, bg);
            }
            zebra = !zebra;

            float colX = x;
            for (int i = 0; i < values.length; i++) {
                float colWidth = tableWidth * colWeights[i];
                Paint.Align align = colAligns[i];
                int color = overrideColors[i] != null ? overrideColors[i] : COLOR_TEXT_PRIMARY;
                Paint cellPaint = textPaint(11, color, align, overrideColors[i] != null);
                float textX = cellTextX(align, colX, colWidth);
                canvas.drawText(truncateToFit(values[i], colWidth - 12, cellPaint), textX, cursorY + ROW_HEIGHT / 2f + 4, cellPaint);
                colX += colWidth;
            }

            Paint divider = new Paint();
            divider.setColor(COLOR_DIVIDER);
            divider.setStrokeWidth(0.5f);
            canvas.drawLine(x, cursorY + ROW_HEIGHT, x + tableWidth, cursorY + ROW_HEIGHT, divider);

            cursorY += ROW_HEIGHT;
        }

        void drawEmptyStateRow(String message) {
            Paint p = textPaint(12, COLOR_TEXT_SECONDARY, Paint.Align.CENTER, false);
            canvas.drawText(message, pageWidth / 2f, cursorY + 40, p);
            cursorY += 60;
        }

        private float cellTextX(Paint.Align align, float colX, float colWidth) {
            if (align == Paint.Align.CENTER) return colX + colWidth / 2f;
            if (align == Paint.Align.RIGHT)  return colX + colWidth - 8;
            return colX + 8; // LEFT
        }
    }

    // ── Small drawing/formatting helpers ─────────────────────────────────

    private static Paint textPaint(float sizeSp, int color, Paint.Align align, boolean bold) {
        Paint p = new Paint(Paint.ANTI_ALIAS_FLAG);
        p.setTextSize(sizeSp);
        p.setColor(color);
        p.setTextAlign(align);
        p.setFakeBoldText(bold);
        return p;
    }

    /** Clips overly long text (e.g. an unusually long student name) with an ellipsis so it never overruns into the next column. */
    private static String truncateToFit(String text, float maxWidth, Paint paint) {
        if (text == null) return "";
        if (paint.measureText(text) <= maxWidth) return text;
        String ellipsis = "…";
        StringBuilder sb = new StringBuilder();
        for (char ch : text.toCharArray()) {
            if (paint.measureText(sb.toString() + ch + ellipsis) > maxWidth) break;
            sb.append(ch);
        }
        return sb + ellipsis;
    }

    private static boolean isNotEmpty(String s) { return s != null && !s.trim().isEmpty(); }

    /**
     * created_at may be in one of two shapes depending on where the record
     * came from: locally-written rows use DateUtils.getCurrentDateTime()'s
     * "yyyy-MM-dd HH:mm:ss" (device local time), while rows synced down from
     * Supabase come back as Postgres's ISO-8601-with-offset timestamptz
     * (e.g. "2026-07-07T14:23:01.123456+00:00"). Both are tried in turn;
     * if neither parses (missing/corrupt value), "—" is shown rather than
     * letting one bad timestamp break report generation.
     */
    private static String formatRecordedTime(String createdAt) {
        if (createdAt == null || createdAt.trim().isEmpty()) return "—";
        SimpleDateFormat timeDisplay = new SimpleDateFormat("hh:mm a", Locale.getDefault());

        // Postgres/Supabase timestamps can carry up to 6 fractional-second
        // digits (microseconds), but Java's SimpleDateFormat "S" pattern
        // only understands milliseconds (3 digits) — feeding it 6 digits
        // doesn't throw, it just silently misparses the value. Normalize
        // any fractional-second run down to exactly 3 digits first so every
        // format below parses the same string correctly.
        String normalized = createdAt.replaceAll("(\\.\\d{3})\\d+", "$1");

        String[] knownFormats = {
                "yyyy-MM-dd HH:mm:ss",
                "yyyy-MM-dd'T'HH:mm:ss.SSSXXX",
                "yyyy-MM-dd'T'HH:mm:ssXXX",
        };
        for (String fmt : knownFormats) {
            try {
                java.util.Date d = new SimpleDateFormat(fmt, Locale.getDefault()).parse(normalized);
                if (d != null) return timeDisplay.format(d);
            } catch (Exception ignored) {
                // Try the next known shape.
            }
        }
        return "—";
    }

    private static String nowDisplay() {
        return new SimpleDateFormat("MMM dd, yyyy 'at' hh:mm a", Locale.getDefault()).format(new java.util.Date());
    }

    private static String fileTimestamp() {
        return new SimpleDateFormat("yyyyMMdd_HHmmss", Locale.getDefault()).format(new java.util.Date());
    }

    /** Strips characters that are unsafe/awkward in filenames across Android's various file systems. */
    private static String sanitizeFilename(String raw) {
        if (raw == null || raw.trim().isEmpty()) return "report";
        String cleaned = raw.trim().replaceAll("[^a-zA-Z0-9-_]+", "_");
        return cleaned.length() > 40 ? cleaned.substring(0, 40) : cleaned;
    }

    private File writeToCache(PdfDocument doc, String filename) throws IOException {
        File dir = new File(context.getCacheDir(), "reports");
        if (!dir.exists() && !dir.mkdirs()) {
            throw new IOException("Could not create reports directory.");
        }
        File outFile = new File(dir, filename);
        try (FileOutputStream fos = new FileOutputStream(outFile)) {
            doc.writeTo(fos);
        }
        return outFile;
    }
}
