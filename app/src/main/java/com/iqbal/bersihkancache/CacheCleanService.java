package com.iqbal.bersihkancache;

import android.accessibilityservice.AccessibilityService;
import android.content.Intent;
import android.net.Uri;
import android.os.Handler;
import android.os.Looper;
import android.provider.Settings;
import android.view.accessibility.AccessibilityEvent;
import android.view.accessibility.AccessibilityNodeInfo;

import java.util.List;

public class CacheCleanService extends AccessibilityService {

    public static boolean isCleaning = false;
    public static List<String> packageQueue;
    public static int currentIndex = 0;

    private final Handler handler = new Handler(Looper.getMainLooper());
    private boolean clickedStorage = false;
    private int attempts = 0;

    private static CacheCleanService instance;

    private final Runnable checkScreenRunnable = new Runnable() {
        @Override
        public void run() {
            if (!isCleaning) return;
            processCurrentScreen();
            if (isCleaning) {
                handler.postDelayed(this, 500);
            }
        }
    };

    public static void startCleaning(List<String> packages) {
        packageQueue = packages;
        currentIndex = 0;
        isCleaning = true;
        if (instance != null) {
            instance.openNextApp();
        }
    }

    @Override
    protected void onServiceConnected() {
        super.onServiceConnected();
        instance = this;
    }

    @Override
    public void onDestroy() {
        super.onDestroy();
        handler.removeCallbacks(checkScreenRunnable);
        instance = null;
    }

    private void openNextApp() {
        handler.removeCallbacks(checkScreenRunnable);

        if (!isCleaning || packageQueue == null || currentIndex >= packageQueue.size()) {
            isCleaning = false;
            Intent intent = new Intent(this, MainActivity.class);
            intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK | Intent.FLAG_ACTIVITY_CLEAR_TOP);
            intent.putExtra("finished", true);
            startActivity(intent);
            return;
        }

        clickedStorage = false;
        attempts = 0;

        String pkg = packageQueue.get(currentIndex);
        Intent intent = new Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS);
        intent.setData(Uri.parse("package:" + pkg));
        intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK | Intent.FLAG_ACTIVITY_NO_HISTORY);
        startActivity(intent);

        handler.postDelayed(checkScreenRunnable, 600);
    }

    @Override
    public void onAccessibilityEvent(AccessibilityEvent event) {
        // Pengecekan sudah ditangani secara berkala oleh checkScreenRunnable
    }

    private void processCurrentScreen() {
        attempts++;
        // Jika lebih dari 8 kali cek (4 detik) tetap macet, lewati ke aplikasi berikutnya
        if (attempts > 8) {
            goToNextApp();
            return;
        }

        AccessibilityNodeInfo rootNode = getRootInActiveWindow();
        if (rootNode == null) return;

        if (!clickedStorage) {
            // Coba klik menu Penyimpanan / Storage
            if (findAndClick(rootNode, "Penyimpanan") || findAndClick(rootNode, "Storage")) {
                clickedStorage = true;
                attempts = 0;
            }
        } else {
            // Coba klik tombol Hapus tembolok / Hapus cache dengan variasi teks EMUI Huawei
            boolean clickedClear =
                    findAndClick(rootNode, "Hapus tembolok") ||
                    findAndClick(rootNode, "Hapus memori cache") ||
                    findAndClick(rootNode, "Hapus cache") ||
                    findAndClick(rootNode, "Bersihkan cache") ||
                    findAndClick(rootNode, "Clear cache");

            if (clickedClear) {
                goToNextApp();
            } else if (attempts >= 3 && (hasText(rootNode, "Hapus data") || hasText(rootNode, "Clear data") || hasText(rootNode, "Hapus penyimpanan"))) {
                // Tombol hapus cache ada di layar tapi nonaktif (0 B), langsung lanjut
                goToNextApp();
            }
        }
    }

    private void goToNextApp() {
        handler.removeCallbacks(checkScreenRunnable);
        currentIndex++;
        handler.postDelayed(this::openNextApp, 500);
    }

    private boolean findAndClick(AccessibilityNodeInfo root, String text) {
        List<AccessibilityNodeInfo> nodes = root.findAccessibilityNodeInfosByText(text);
        if (nodes != null) {
            for (AccessibilityNodeInfo node : nodes) {
                // Cek apakah tombolnya sendiri bisa diklik dan aktif (enabled)
                if (node.isClickable() && node.isEnabled()) {
                    return node.performAction(AccessibilityNodeInfo.ACTION_CLICK);
                }
                // Jika teks di dalam wadah/baris, cari parent yang bisa diklik
                AccessibilityNodeInfo parent = node.getParent();
                while (parent != null) {
                    if (parent.isClickable() && parent.isEnabled()) {
                        return parent.performAction(AccessibilityNodeInfo.ACTION_CLICK);
                    }
                    parent = parent.getParent();
                }
            }
        }
        return false;
    }

    private boolean hasText(AccessibilityNodeInfo root, String text) {
        List<AccessibilityNodeInfo> nodes = root.findAccessibilityNodeInfosByText(text);
        return nodes != null && !nodes.isEmpty();
    }

    @Override
    public void onInterrupt() {
        isCleaning = false;
        handler.removeCallbacks(checkScreenRunnable);
    }
}
