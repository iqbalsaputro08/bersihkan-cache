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
    private boolean isTransitioning = false;

    private static CacheCleanService instance;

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
        instance = null;
    }

    private void openNextApp() {
        if (!isCleaning || packageQueue == null || currentIndex >= packageQueue.size()) {
            isCleaning = false;
            Intent intent = new Intent(this, MainActivity.class);
            intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK | Intent.FLAG_ACTIVITY_CLEAR_TOP);
            intent.putExtra("finished", true);
            startActivity(intent);
            return;
        }

        clickedStorage = false;
        isTransitioning = false;
        String pkg = packageQueue.get(currentIndex);
        Intent intent = new Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS);
        intent.setData(Uri.parse("package:" + pkg));
        intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK | Intent.FLAG_ACTIVITY_NO_HISTORY);
        startActivity(intent);
    }

    @Override
    public void onAccessibilityEvent(AccessibilityEvent event) {
        if (!isCleaning || isTransitioning) return;

        AccessibilityNodeInfo rootNode = getRootInActiveWindow();
        if (rootNode == null) return;

        if (!clickedStorage) {
            if (findAndClick(rootNode, "Penyimpanan") || findAndClick(rootNode, "Storage")) {
                clickedStorage = true;
            }
        } else {
            if (findAndClick(rootNode, "Hapus cache") || findAndClick(rootNode, "Clear cache")) {
                isTransitioning = true;
                currentIndex++;
                handler.postDelayed(this::openNextApp, 600);
            } else if (hasText(rootNode, "Hapus data") || hasText(rootNode, "Clear data")) {
                // Jika tombol hapus cache sudah tidak bisa diklik (0 B), langsung lanjut
                isTransitioning = true;
                currentIndex++;
                handler.postDelayed(this::openNextApp, 400);
            }
        }
    }

    private boolean findAndClick(AccessibilityNodeInfo root, String text) {
        List<AccessibilityNodeInfo> nodes = root.findAccessibilityNodeInfosByText(text);
        if (nodes != null) {
            for (AccessibilityNodeInfo node : nodes) {
                if (node.isClickable() && node.isEnabled()) {
                    node.performAction(AccessibilityNodeInfo.ACTION_CLICK);
                    return true;
                }
                AccessibilityNodeInfo parent = node.getParent();
                while (parent != null) {
                    if (parent.isClickable() && parent.isEnabled()) {
                        parent.performAction(AccessibilityNodeInfo.ACTION_CLICK);
                        return true;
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
    }
}
