package com.healthfit100.app;

import android.os.Bundle;
import android.app.Activity;
import android.content.Intent;
import android.util.Base64;
import android.webkit.JavascriptInterface;
import androidx.activity.result.ActivityResultLauncher;
import androidx.activity.result.contract.ActivityResultContracts;
import java.io.OutputStream;
import java.io.File;
import java.io.FileOutputStream;
import android.os.Handler;
import android.os.Looper;
import android.view.View;
import android.widget.Toast;
import androidx.activity.OnBackPressedCallback;
import androidx.core.graphics.Insets;
import androidx.core.view.ViewCompat;
import androidx.core.view.WindowCompat;
import androidx.core.view.WindowInsetsCompat;
import com.getcapacitor.BridgeActivity;

public class MainActivity extends BridgeActivity {
    private boolean doubleBackToExitPressedOnce = false;
    private byte[] pendingExport;
    private ActivityResultLauncher<Intent> exportLauncher;

    @Override
    public void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        exportLauncher = registerForActivityResult(new ActivityResultContracts.StartActivityForResult(), result -> {
            final byte[] bytes = pendingExport;
            pendingExport = null;
            if (result.getResultCode() != Activity.RESULT_OK || bytes == null || result.getData() == null || result.getData().getData() == null) return;
            final android.net.Uri uri = result.getData().getData();
            new Thread(() -> {
                try (OutputStream stream = getContentResolver().openOutputStream(uri)) {
                    if (stream == null) throw new java.io.IOException("No output stream");
                    stream.write(bytes);
                    runOnUiThread(() -> Toast.makeText(this, "파일을 저장했습니다.", Toast.LENGTH_SHORT).show());
                } catch (Exception error) {
                    runOnUiThread(() -> Toast.makeText(this, "파일을 저장하지 못했습니다. 다시 시도해주세요.", Toast.LENGTH_LONG).show());
                }
            }).start();
        });
        if (getBridge() != null && getBridge().getWebView() != null) {
            getBridge().getWebView().addJavascriptInterface(new FileExportBridge(), "HealthNoteExport");
        }
        // Android 16 enforces edge-to-edge: keep controls outside system bars.
        WindowCompat.setDecorFitsSystemWindows(getWindow(), false);
        View content = findViewById(android.R.id.content);
        ViewCompat.setOnApplyWindowInsetsListener(content, (view, windowInsets) -> {
            Insets safe = windowInsets.getInsets(
                WindowInsetsCompat.Type.systemBars()
                    | WindowInsetsCompat.Type.displayCutout()
                    | WindowInsetsCompat.Type.ime());
            view.setPadding(safe.left, safe.top, safe.right, safe.bottom);
            return WindowInsetsCompat.CONSUMED;
        });
        ViewCompat.requestApplyInsets(content);

        // Hardware Back Button Handler
        getOnBackPressedDispatcher().addCallback(this, new OnBackPressedCallback(true) {
            @Override
            public void handleOnBackPressed() {
                if (getBridge() != null && getBridge().getWebView() != null) {
                    getBridge().getWebView().evaluateJavascript(
                        "(function() { return (window.handleAndroidBack && window.handleAndroidBack()) ? 'HANDLED' : 'NOT_HANDLED'; })()",
                        result -> {
                            if (!"\"HANDLED\"".equals(result)) {
                                handleNativeExit();
                            }
                        }
                    );
                } else {
                    handleNativeExit();
                }
            }
        });
    }

    // Exports are user-selected documents; no broad storage permission or file reading is exposed.
    public class FileExportBridge {
        @JavascriptInterface
        public void shareImage(String encoded, String suggestedName) {
            runOnUiThread(() -> {
                if (getBridge() == null || getBridge().getWebView() == null) return;
                String current = getBridge().getWebView().getUrl();
                android.net.Uri origin = current == null ? null : android.net.Uri.parse(current);
                if (origin == null || !"localhost".equals(origin.getHost()) || !("https".equals(origin.getScheme()) || "http".equals(origin.getScheme()))) return;
                if (encoded == null || encoded.length() > 9 * 1024 * 1024) return;
                try {
                    byte[] bytes = Base64.decode(encoded, Base64.DEFAULT);
                    if (bytes.length == 0 || bytes.length > 6 * 1024 * 1024) throw new IllegalArgumentException("Share image too large");
                    String name = suggestedName == null ? "healthnote-meal.png" : suggestedName.replaceAll("[^\\p{L}\\p{N}._-]", "_");
                    if (!name.toLowerCase(java.util.Locale.ROOT).endsWith(".png")) name = "healthnote-meal.png";
                    File file = new File(getCacheDir(), name);
                    try (FileOutputStream stream = new FileOutputStream(file)) { stream.write(bytes); }
                    android.net.Uri uri = androidx.core.content.FileProvider.getUriForFile(MainActivity.this, getPackageName() + ".fileprovider", file);
                    Intent send = new Intent(Intent.ACTION_SEND);
                    send.setType("image/png");
                    send.putExtra(Intent.EXTRA_STREAM, uri);
                    send.putExtra(Intent.EXTRA_TEXT, "오늘의 식단을 건강노트에 기록했어요.");
                    send.addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION);
                    startActivity(Intent.createChooser(send, "오늘 식단 공유"));
                } catch (Exception error) {
                    Toast.makeText(MainActivity.this, "공유 화면을 열지 못했습니다. 다시 시도해주세요.", Toast.LENGTH_LONG).show();
                }
            });
        }

        @JavascriptInterface
        public void saveFile(String encoded, String mime, String suggestedName) {
            runOnUiThread(() -> {
                if (getBridge() == null || getBridge().getWebView() == null) return;
                String current = getBridge().getWebView().getUrl();
                android.net.Uri origin = current == null ? null : android.net.Uri.parse(current);
                if (origin == null || !"localhost".equals(origin.getHost()) || !("https".equals(origin.getScheme()) || "http".equals(origin.getScheme()))) return;
                if (pendingExport != null) { Toast.makeText(MainActivity.this, "열려 있는 파일 저장을 먼저 완료해주세요.", Toast.LENGTH_SHORT).show(); return; }
                if (!("image/png".equals(mime) || "application/json".equals(mime) || "text/plain;charset=utf-8".equals(mime) || "text/plain".equals(mime))) return;
                if (encoded == null || encoded.length() > 9 * 1024 * 1024 || suggestedName == null || suggestedName.length() > 150) return;
                try {
                    byte[] bytes = Base64.decode(encoded, Base64.DEFAULT);
                    if (bytes.length > 6 * 1024 * 1024) throw new IllegalArgumentException("Export too large");
                    String name = suggestedName.replaceAll("[^\\p{L}\\p{N}._-]", "_");
                    if (name.isEmpty()) name = "healthnote-export";
                    Intent intent = new Intent(Intent.ACTION_CREATE_DOCUMENT);
                    intent.addCategory(Intent.CATEGORY_OPENABLE);
                    intent.setType(mime.startsWith("text/plain") ? "text/plain" : mime);
                    intent.putExtra(Intent.EXTRA_TITLE, name);
                    pendingExport = bytes;
                    exportLauncher.launch(intent);
                } catch (Exception error) {
                    pendingExport = null;
                    Toast.makeText(MainActivity.this, "파일 저장을 열지 못했습니다. 다시 시도해주세요.", Toast.LENGTH_LONG).show();
                }
            });
        }
    }

    private void handleNativeExit() {
        if (doubleBackToExitPressedOnce) {
            finish();
            return;
        }
        this.doubleBackToExitPressedOnce = true;
        Toast.makeText(this, "'뒤로' 버튼을 한 번 더 누르면 종료됩니다.", Toast.LENGTH_SHORT).show();
        new Handler(Looper.getMainLooper()).postDelayed(() -> doubleBackToExitPressedOnce = false, 2000);
    }
}
