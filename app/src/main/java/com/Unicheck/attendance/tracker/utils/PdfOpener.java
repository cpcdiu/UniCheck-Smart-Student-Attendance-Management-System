// ===============================
// FILE: PdfOpener.java
// PURPOSE: Hands a freshly-generated PDF (see PdfReportGenerator) to
//          whatever PDF viewer / share target the user has installed, via a
//          FileProvider content:// URI. Never exposes a raw file:// path —
//          doing so throws FileUriExposedException on API 24+ and is
//          disallowed by scoped storage in general.
// ===============================
package com.Unicheck.attendance.tracker.utils;

import android.content.ActivityNotFoundException;
import android.content.Context;
import android.content.Intent;
import android.net.Uri;
import android.widget.Toast;

import androidx.core.content.FileProvider;

import java.io.File;

public final class PdfOpener {
    private PdfOpener() {}

    /**
     * Opens the given PDF file with the device's default PDF viewer (or lets
     * the user pick one via the system chooser if there's more than one
     * candidate / none set as default). Falls back to a friendly toast if no
     * app on the device can open a PDF at all, rather than crashing.
     */
    public static void openPdf(Context context, File pdfFile) {
        try {
            Uri uri = FileProvider.getUriForFile(
                    context, context.getPackageName() + ".fileprovider", pdfFile);

            Intent intent = new Intent(Intent.ACTION_VIEW);
            intent.setDataAndType(uri, "application/pdf");
            intent.addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION);
            intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK);

            context.startActivity(intent);
        } catch (ActivityNotFoundException e) {
            Toast.makeText(context,
                    "PDF saved, but no app is installed to open it. Install a PDF viewer to view it.",
                    Toast.LENGTH_LONG).show();
        } catch (Exception e) {
            Toast.makeText(context,
                    "The report was created but couldn't be opened: " + e.getMessage(),
                    Toast.LENGTH_LONG).show();
        }
    }
}
