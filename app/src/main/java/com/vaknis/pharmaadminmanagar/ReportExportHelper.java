package com.vaknis.pharmaadminmanagar;

import android.app.DownloadManager;
import android.content.Context;
import android.net.Uri;
import android.os.Environment;
import android.widget.Toast;

import java.util.Locale;

public class ReportExportHelper {

    private static final String EXPORT_URL = "http://192.168.0.193:8888/api/pharma/export_report.php";

    public static void downloadCsvReport(Context context, int officerId, String officerLabel,
                                         String startDate, String endDate) {
        Uri uri = Uri.parse(EXPORT_URL).buildUpon()
                .appendQueryParameter("role", "admin")
                .appendQueryParameter("officer_id", String.valueOf(officerId))
                .appendQueryParameter("start_date", startDate)
                .appendQueryParameter("end_date", endDate)
                .build();

        String safeOfficer = officerLabel.toLowerCase(Locale.US).replaceAll("[^a-z0-9]+", "_");
        String fileName = String.format(Locale.US, "pharma_report_%s_%s_to_%s.csv",
                safeOfficer, startDate, endDate);

        DownloadManager.Request request = new DownloadManager.Request(uri)
                .setTitle(fileName)
                .setDescription("Downloading CSV report")
                .setMimeType("text/csv")
                .setNotificationVisibility(DownloadManager.Request.VISIBILITY_VISIBLE_NOTIFY_COMPLETED)
                .setDestinationInExternalPublicDir(Environment.DIRECTORY_DOWNLOADS, fileName);

        DownloadManager dm = (DownloadManager) context.getSystemService(Context.DOWNLOAD_SERVICE);
        if (dm != null) {
            dm.enqueue(request);
            Toast.makeText(context, "Downloading " + fileName, Toast.LENGTH_SHORT).show();
        }
    }
}