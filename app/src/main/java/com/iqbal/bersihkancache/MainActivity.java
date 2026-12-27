package com.iqbal.bersihkancache;

import android.content.Intent;
import android.content.pm.ApplicationInfo;
import android.content.pm.PackageManager;
import android.os.Bundle;
import android.provider.Settings;
import android.widget.Button;
import android.widget.TextView;
import android.widget.Toast;

import androidx.appcompat.app.AppCompatActivity;

import java.util.ArrayList;
import java.util.List;

public class MainActivity extends AppCompatActivity {

    private TextView tvStatus;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        setContentView(R.layout.activity_main);

        tvStatus = findViewById(R.id.tvStatus);
        Button btnAccessibility = findViewById(R.id.btnAccessibility);
        Button btnStartClean = findViewById(R.id.btnStartClean);

        btnAccessibility.setOnClickListener(v -> {
            Intent intent = new Intent(Settings.ACTION_ACCESSIBILITY_SETTINGS);
            startActivity(intent);
        });

        btnStartClean.setOnClickListener(v -> startCleanProcess());

        if (getIntent().getBooleanExtra("finished", false)) {
            tvStatus.setText("Selesai! Jangan lupa matikan Aksesibilitas sebelum buka m-banking.");
        }
    }

    @Override
    protected void onNewIntent(Intent intent) {
        super.onNewIntent(intent);
        if (intent.getBooleanExtra("finished", false)) {
            tvStatus.setText("Selesai! Jangan lupa matikan Aksesibilitas sebelum buka m-banking.");
        }
    }

    private void startCleanProcess() {
        PackageManager pm = getPackageManager();
        List<ApplicationInfo> apps = pm.getInstalledApplications(PackageManager.GET_META_DATA);
        List<String> targetPackages = new ArrayList<>();

        for (ApplicationInfo app : apps) {
            // Hanya ambil aplikasi pengguna (bukan aplikasi sistem) dan bukan aplikasi ini sendiri
            if ((app.flags & ApplicationInfo.FLAG_SYSTEM) == 0 && !app.packageName.equals(getPackageName())) {
                targetPackages.add(app.packageName);
            }
        }

        if (targetPackages.isEmpty()) {
            Toast.makeText(this, "Tidak ada aplikasi ditemukan", Toast.LENGTH_SHORT).show();
            return;
        }

        tvStatus.setText("Membersihkan " + targetPackages.size() + " aplikasi...");
        CacheCleanService.startCleaning(targetPackages);
    }
}
