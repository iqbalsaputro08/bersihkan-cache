package com.iqbal.bersihkancache;

import android.app.AlertDialog;
import android.app.AppOpsManager;
import android.app.usage.StorageStats;
import android.app.usage.StorageStatsManager;
import android.content.Context;
import android.content.Intent;
import android.content.SharedPreferences;
import android.content.pm.ApplicationInfo;
import android.content.pm.PackageManager;
import android.os.Build;
import android.os.Bundle;
import android.os.Process;
import android.os.storage.StorageManager;
import android.provider.Settings;
import android.widget.Button;
import android.widget.TextView;
import android.widget.Toast;

import androidx.appcompat.app.AppCompatActivity;

import java.util.ArrayList;
import java.util.Collections;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Set;

public class MainActivity extends AppCompatActivity {

    private static final String PREFS_NAME = "CacheCleanerPrefs";
    private static final String KEY_EXCLUDED = "excluded_apps";

    private TextView tvCacheInfo;
    private TextView tvStatus;
    private Button btnExclude;

    private SharedPreferences prefs;
    private Set<String> excludedPackages;
    private long cacheBeforeBytes = 0;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        setContentView(R.layout.activity_main);

        prefs = getSharedPreferences(PREFS_NAME, MODE_PRIVATE);
        excludedPackages = new HashSet<>(prefs.getStringSet(KEY_EXCLUDED, new HashSet<>()));

        tvCacheInfo = findViewById(R.id.tvCacheInfo);
        tvStatus = findViewById(R.id.tvStatus);
        Button btnUsageAccess = findViewById(R.id.btnUsageAccess);
        Button btnAccessibility = findViewById(R.id.btnAccessibility);
        btnExclude = findViewById(R.id.btnExclude);
        Button btnStartClean = findViewById(R.id.btnStartClean);

        updateExcludeButtonText();

        btnUsageAccess.setOnClickListener(v -> {
            Intent intent = new Intent(Settings.ACTION_USAGE_ACCESS_SETTINGS);
            startActivity(intent);
        });

        btnAccessibility.setOnClickListener(v -> {
            Intent intent = new Intent(Settings.ACTION_ACCESSIBILITY_SETTINGS);
            startActivity(intent);
        });

        btnExclude.setOnClickListener(v -> showExcludeDialog());

        btnStartClean.setOnClickListener(v -> startCleanProcess());

        if (getIntent().getBooleanExtra("finished", false)) {
            showFinishReport();
        }
    }

    @Override
    protected void onResume() {
        super.onResume();
        if (!getIntent().getBooleanExtra("finished", false)) {
            updateCurrentCacheDisplay();
        }
    }

    @Override
    protected void onNewIntent(Intent intent) {
        super.onNewIntent(intent);
        setIntent(intent);
        if (intent.getBooleanExtra("finished", false)) {
            showFinishReport();
        }
    }

    private void updateExcludeButtonText() {
        btnExclude.setText("3. Pilih Aplikasi yang Dikecualikan (" + excludedPackages.size() + ")");
    }

    private List<ApplicationInfo> getTargetApps() {
        PackageManager pm = getPackageManager();
        List<ApplicationInfo> allApps = pm.getInstalledApplications(PackageManager.GET_META_DATA);
        List<ApplicationInfo> result = new ArrayList<>();

        for (ApplicationInfo app : allApps) {
            if (app.packageName.equals(getPackageName())) continue;

            // Sertakan aplikasi pengguna DAN aplikasi sistem yang punya ikon/tampilan (aman)
            boolean isUserApp = (app.flags & ApplicationInfo.FLAG_SYSTEM) == 0;
            boolean hasLauncherIcon = pm.getLaunchIntentForPackage(app.packageName) != null;

            if (isUserApp || hasLauncherIcon) {
                result.add(app);
            }
        }

        Collections.sort(result, (a, b) -> {
            String nameA = pm.getApplicationLabel(a).toString();
            String nameB = pm.getApplicationLabel(b).toString();
            return nameA.compareToIgnoreCase(nameB);
        });

        return result;
    }

    private void showExcludeDialog() {
        PackageManager pm = getPackageManager();
        List<ApplicationInfo> apps = getTargetApps();

        String[] appNames = new String[apps.size()];
        String[] packageNames = new String[apps.size()];
        boolean[] checkedItems = new boolean[apps.size()];

        for (int i = 0; i < apps.size(); i++) {
            ApplicationInfo app = apps.get(i);
            appNames[i] = pm.getApplicationLabel(app).toString();
            packageNames[i] = app.packageName;
            checkedItems[i] = excludedPackages.contains(app.packageName);
        }

        new AlertDialog.Builder(this)
                .setTitle("Pilih Aplikasi yang Dikecualikan")
                .setMultiChoiceItems(appNames, checkedItems, (dialog, which, isChecked) -> {
                    if (isChecked) {
                        excludedPackages.add(packageNames[which]);
                    } else {
                        excludedPackages.remove(packageNames[which]);
                    }
                })
                .setPositiveButton("Simpan", (dialog, which) -> {
                    prefs.edit().putStringSet(KEY_EXCLUDED, new HashSet<>(excludedPackages)).apply();
                    updateExcludeButtonText();
                    updateCurrentCacheDisplay();
                    Toast.makeText(this, "Daftar pengecualian disimpan", Toast.LENGTH_SHORT).show();
                })
                .setNegativeButton("Batal", null)
                .show();
    }

    private boolean hasUsageStatsPermission() {
        AppOpsManager appOps = (AppOpsManager) getSystemService(Context.APP_OPS_SERVICE);
        if (appOps == null) return false;
        int mode = appOps.checkOpNoThrow(AppOpsManager.OPSTR_GET_USAGE_STATS,
                Process.myUid(), getPackageName());
        return mode == AppOpsManager.MODE_ALLOWED;
    }

    private long calculateTotalCacheBytes(List<String> packages) {
        if (!hasUsageStatsPermission() || Build.VERSION.SDK_INT < Build.VERSION_CODES.O) {
            return -1;
        }
        StorageStatsManager statsManager = (StorageStatsManager) getSystemService(Context.STORAGE_STATS_SERVICE);
        if (statsManager == null) return -1;

        long totalCache = 0;
        for (String pkg : packages) {
            try {
                StorageStats stats = statsManager.queryStatsForPackage(
                        StorageManager.UUID_DEFAULT, pkg, Process.myUserHandle());
                totalCache += stats.getCacheBytes();
            } catch (Exception ignored) {
            }
        }
        return totalCache;
    }

    private String formatMB(long bytes) {
        if (bytes < 0) return "-";
        double mb = bytes / (1024.0 * 1024.0);
        return String.format(Locale.US, "%.1f MB", mb);
    }

    private void updateCurrentCacheDisplay() {
        if (!hasUsageStatsPermission()) {
            tvCacheInfo.setText("Total cache: (Aktifkan tombol 1 untuk cek MB)");
            return;
        }

        tvCacheInfo.setText("Menghitung ukuran cache...");
        new Thread(() -> {
            List<String> targetPkgs = new ArrayList<>();
            for (ApplicationInfo app : getTargetApps()) {
                if (!excludedPackages.contains(app.packageName)) {
                    targetPkgs.add(app.packageName);
                }
            }
            long totalBytes = calculateTotalCacheBytes(targetPkgs);
            runOnUiThread(() -> {
                cacheBeforeBytes = totalBytes;
                tvCacheInfo.setText("Total cache saat ini: " + formatMB(totalBytes));
            });
        }).start();
    }

    private void showFinishReport() {
        tvCacheInfo.setText("Menghitung laporan akhir...");
        new Thread(() -> {
            List<String> targetPkgs = new ArrayList<>();
            if (CacheCleanService.packageQueue != null) {
                targetPkgs.addAll(CacheCleanService.packageQueue);
            }
            long afterBytes = calculateTotalCacheBytes(targetPkgs);
            long cleanedBytes = (cacheBeforeBytes >= 0 && afterBytes >= 0)
                    ? Math.max(0, cacheBeforeBytes - afterBytes) : -1;

            runOnUiThread(() -> {
                if (afterBytes >= 0 && cacheBeforeBytes >= 0) {
                    tvCacheInfo.setText(
                            "Laporan Cache:\n" +
                            "• Awal: " + formatMB(cacheBeforeBytes) + "\n" +
                            "• Terhapus: " + formatMB(cleanedBytes) + "\n" +
                            "• Sisa/Gagal: " + formatMB(afterBytes)
                    );
                } else {
                    tvCacheInfo.setText("Pembersihan selesai!");
                }

                tvStatus.setText(
                        "Berhasil: " + CacheCleanService.successCount + " app | " +
                        "Gagal/Lewat: " + CacheCleanService.failCount + " app\n\n" +
                        "Jangan lupa matikan Aksesibilitas sebelum buka m-banking."
                );
                getIntent().removeExtra("finished");
            });
        }).start();
    }

    private void startCleanProcess() {
        List<ApplicationInfo> apps = getTargetApps();
        List<String> targetPackages = new ArrayList<>();

        for (ApplicationInfo app : apps) {
            if (!excludedPackages.contains(app.packageName)) {
                targetPackages.add(app.packageName);
            }
        }

        if (targetPackages.isEmpty()) {
            Toast.makeText(this, "Tidak ada aplikasi target (semua dikecualikan)", Toast.LENGTH_SHORT).show();
            return;
        }

        if (hasUsageStatsPermission()) {
            cacheBeforeBytes = calculateTotalCacheBytes(targetPackages);
        }

        tvStatus.setText("Membersihkan " + targetPackages.size() + " aplikasi...");
        CacheCleanService.startCleaning(targetPackages);
    }
}
