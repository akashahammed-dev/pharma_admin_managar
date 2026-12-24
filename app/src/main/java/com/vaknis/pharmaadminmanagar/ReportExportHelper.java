package com.vaknis.pharmaadminmanagar;

import android.app.Activity;
import android.content.ContentValues;
import android.content.Intent;
import android.net.Uri;
import android.os.Build;
import android.os.Environment;
import android.os.Handler;
import android.os.Looper;
import android.provider.MediaStore;
import android.widget.Toast;

import androidx.appcompat.app.AlertDialog;

import java.io.ByteArrayOutputStream;
import java.io.File;
import java.io.FileOutputStream;
import java.io.InputStream;
import java.io.OutputStream;
import java.net.HttpURLConnection;
import java.net.URL;
import java.util.Locale;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

public class ReportExportHelper {

    private static final String EXPORT_REPORT_URL = "http://192.168.0.193:8888/api/pharma/export_report.php";
    private static final ExecutorService IO_EXECUTOR = Executors.newSingleThreadExecutor();
    private static final Handler MAIN_HANDLER = new Handler(Looper.getMainLooper());

    public static void downloadCsvReport(Activity activity,
                                         int officerId,
                                         String officerLabel,
                                         String startDate,
                                         String endDate) {
        if (activity == null) return;

        Toast.makeText(activity, "Downloading CSV report...", Toast.LENGTH_SHORT).show();

        String safeOfficer = (officerLabel == null ? "all" : officerLabel)
                .toLowerCase(Locale.US)
                .replaceAll("[^a-z0-9]+", "_");
        String fileName = "report_" + safeOfficer + "_" + startDate + "_to_" + endDate + ".csv";

        Uri builtUri = Uri.parse(EXPORT_REPORT_URL).buildUpon()
                .appendQueryParameter("officer_id", String.valueOf(officerId))
                .appendQueryParameter("start_date", startDate)
                .appendQueryParameter("end_date", endDate)
                .build();

        IO_EXECUTOR.execute(() -> {
            HttpURLConnection conn = null;
            try {
                URL url = new URL(builtUri.toString());
                conn = (HttpURLConnection) url.openConnection();
                conn.setRequestMethod("GET");
                conn.setConnectTimeout(15000);
                conn.setReadTimeout(30000);

                int code = conn.getResponseCode();
                InputStream in = (code >= 200 && code < 300) ? conn.getInputStream() : conn.getErrorStream();
                if (in == null) {
                    postToast(activity, "Failed to download report (HTTP " + code + ")");
                    return;
                }

                ByteArrayOutputStream buffer = new ByteArrayOutputStream();
                byte[] chunk = new byte[4096];
                int read;
                while ((read = in.read(chunk)) != -1) {
                    buffer.write(chunk, 0, read);
                }
                in.close();

                byte[] bytes = buffer.toByteArray();
                if (code < 200 || code >= 300 || bytes.length == 0) {
                    postToast(activity, "Report export failed (HTTP " + code + ")");
                    return;
                }

                Uri savedUri = saveCsvToDownloads(activity, fileName, bytes);
                if (savedUri == null) {
                    postToast(activity, "Could not save CSV file");
                    return;
                }

                MAIN_HANDLER.post(() -> {
                    if (activity.isFinishing() || activity.isDestroyed()) return;
                    Toast.makeText(activity, "Saved: " + fileName, Toast.LENGTH_LONG).show();
                    showOpenOrShareDialog(activity, savedUri, fileName);
                });

            } catch (Exception e) {
                postToast(activity, "Download error: " + e.getMessage());
            } finally {
                if (conn != null) conn.disconnect();
            }
        });
    }

    private static Uri saveCsvToDownloads(Activity activity, String fileName, byte[] data) {
        try {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                ContentValues values = new ContentValues();
                values.put(MediaStore.Downloads.DISPLAY_NAME, fileName);
                values.put(MediaStore.Downloads.MIME_TYPE, "text/csv");
                values.put(MediaStore.Downloads.RELATIVE_PATH, Environment.DIRECTORY_DOWNLOADS);
                values.put(MediaStore.Downloads.IS_PENDING, 1);

                Uri collection = MediaStore.Downloads.getContentUri(MediaStore.VOLUME_EXTERNAL_PRIMARY);
                Uri itemUri = activity.getContentResolver().insert(collection, values);
                if (itemUri == null) return null;

                try (OutputStream out = activity.getContentResolver().openOutputStream(itemUri)) {
                    if (out == null) return null;
                    out.write(data);
                    out.flush();
                }

                ContentValues doneValues = new ContentValues();
                doneValues.put(MediaStore.Downloads.IS_PENDING, 0);
                activity.getContentResolver().update(itemUri, doneValues, null, null);
                return itemUri;
            } else {
                File dir = Environment.getExternalStoragePublicDirectory(Environment.DIRECTORY_DOWNLOADS);
                if (!dir.exists() && !dir.mkdirs()) return null;
                File file = new File(dir, fileName);
                try (FileOutputStream fos = new FileOutputStream(file)) {
                    fos.write(data);
                    fos.flush();
                }
                return Uri.fromFile(file);
            }
        } catch (Exception e) {
            return null;
        }
    }

    private static void showOpenOrShareDialog(Activity activity, Uri fileUri, String fileName) {
        new AlertDialog.Builder(activity)
                .setTitle("CSV Report Ready")
                .setMessage("Saved to Downloads:\n" + fileName)
                .setPositiveButton("Open", (d, w) -> {
                    Intent viewIntent = new Intent(Intent.ACTION_VIEW);
                    viewIntent.setDataAndType(fileUri, "text/csv");
                    viewIntent.addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION);
                    try {
                        activity.startActivity(Intent.createChooser(viewIntent, "Open CSV with"));
                    } catch (Exception ex) {
                        Toast.makeText(activity, "No app found to open CSV", Toast.LENGTH_SHORT).show();
                    }
                })
                .setNeutralButton("Share", (d, w) -> {
                    Intent shareIntent = new Intent(Intent.ACTION_SEND);
                    shareIntent.setType("text/csv");
                    shareIntent.putExtra(Intent.EXTRA_STREAM, fileUri);
                    shareIntent.addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION);
                    activity.startActivity(Intent.createChooser(shareIntent, "Share CSV Report"));
                })
                .setNegativeButton("Close", null)
                .show();
    }

    private static void postToast(Activity activity, String msg) {
        MAIN_HANDLER.post(() -> {
            if (!activity.isFinishing() && !activity.isDestroyed()) {
                Toast.makeText(activity, msg, Toast.LENGTH_LONG).show();
            }
        });
    }
}