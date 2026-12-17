package com.nta.chattranslator

import android.Manifest
import android.app.Activity
import android.content.Intent
import android.content.pm.PackageManager
import android.media.projection.MediaProjectionManager
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.provider.Settings
import android.widget.ArrayAdapter
import android.widget.Button
import android.widget.EditText
import android.widget.Spinner
import android.widget.TextView
import android.widget.Toast
import androidx.activity.result.contract.ActivityResultContracts
import androidx.appcompat.app.AlertDialog
import androidx.appcompat.app.AppCompatActivity
import androidx.core.content.ContextCompat
import java.util.concurrent.Executors

class MainActivity : AppCompatActivity() {

    private lateinit var etApiKey: EditText
    private lateinit var etModelId: EditText
    private lateinit var spLanguage: Spinner
    private lateinit var spTone: Spinner
    private lateinit var tvStatus: TextView
    private lateinit var btnOverlayPerm: Button
    private lateinit var btnAccessPerm: Button
    private lateinit var btnCheckUpdate: Button

    private val updateExecutor = Executors.newSingleThreadExecutor()

    private val notifPermLauncher =
        registerForActivityResult(ActivityResultContracts.RequestPermission()) {
            requestScreenCapture()
        }

    private val screenCaptureLauncher =
        registerForActivityResult(ActivityResultContracts.StartActivityForResult()) { result ->
            if (result.resultCode == Activity.RESULT_OK && result.data != null) {
                val svcIntent = Intent(this, OverlayTranslateService::class.java).apply {
                    putExtra(OverlayTranslateService.EXTRA_RESULT_CODE, result.resultCode)
                    putExtra(OverlayTranslateService.EXTRA_RESULT_DATA, result.data)
                }
                ContextCompat.startForegroundService(this, svcIntent)
                Toast.makeText(this, "Đã bật nút nổi NTA Chat AI!", Toast.LENGTH_SHORT).show()
                updateStatus()
            } else {
                Toast.makeText(
                    this,
                    "Bạn cần cấp quyền quay màn hình để app đọc ngữ cảnh chat.",
                    Toast.LENGTH_LONG
                ).show()
            }
        }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContentView(R.layout.activity_main)

        etApiKey = findViewById(R.id.etApiKey)
        etModelId = findViewById(R.id.etModelId)
        spLanguage = findViewById(R.id.spLanguage)
        spTone = findViewById(R.id.spTone)
        tvStatus = findViewById(R.id.tvStatus)
        btnOverlayPerm = findViewById(R.id.btnOverlayPerm)
        btnAccessPerm = findViewById(R.id.btnAccessPerm)
        btnCheckUpdate = findViewById(R.id.btnCheckUpdate)

        setupSpinners()
        loadPrefs()

        findViewById<Button>(R.id.btnSave).setOnClickListener {
            savePrefs()
            Toast.makeText(this, "Đã lưu cài đặt.", Toast.LENGTH_SHORT).show()
        }

        btnOverlayPerm.setOnClickListener {
            val intent = Intent(
                Settings.ACTION_MANAGE_OVERLAY_PERMISSION,
                Uri.parse("package:$packageName")
            )
            startActivity(intent)
        }

        btnAccessPerm.setOnClickListener {
            startActivity(Intent(Settings.ACTION_ACCESSIBILITY_SETTINGS))
        }

        findViewById<Button>(R.id.btnStart).setOnClickListener {
            savePrefs()
            if (Prefs.getApiKey(this).isEmpty()) {
                Toast.makeText(this, "Vui lòng nhập Gemini API Key trước.", Toast.LENGTH_SHORT).show()
                return@setOnClickListener
            }
            if (!Settings.canDrawOverlays(this)) {
                Toast.makeText(this, "Cần bật Quyền hiển thị trên ứng dụng khác trước.", Toast.LENGTH_SHORT).show()
                return@setOnClickListener
            }
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU &&
                ContextCompat.checkSelfPermission(this, Manifest.permission.POST_NOTIFICATIONS)
                != PackageManager.PERMISSION_GRANTED
            ) {
                notifPermLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
            } else {
                requestScreenCapture()
            }
        }

        findViewById<Button>(R.id.btnStop).setOnClickListener {
            stopService(Intent(this, OverlayTranslateService::class.java))
            Toast.makeText(this, "Đã tắt hoàn toàn.", Toast.LENGTH_SHORT).show()
            updateStatus()
        }

        btnCheckUpdate.setOnClickListener {
            checkForUpdates()
        }
    }

    override fun onResume() {
        super.onResume()
        updateStatus()
    }

    override fun onDestroy() {
        super.onDestroy()
        updateExecutor.shutdownNow()
    }

    private fun checkForUpdates() {
        btnCheckUpdate.isEnabled = false
        btnCheckUpdate.text = "Đang kiểm tra cập nhật..."
        updateExecutor.execute {
            val res = UpdateManager.checkLatestRelease(this)
            runOnUiThread {
                btnCheckUpdate.isEnabled = true
                btnCheckUpdate.text = "Kiểm tra cập nhật (GitHub)"
                if (res.hasUpdate && !res.apkUrl.isNullOrBlank()) {
                    AlertDialog.Builder(this)
                        .setTitle("Có bản cập nhật v${res.latestVersion}")
                        .setMessage("${res.message}\n\nTải và cài đè ngay? (Giữ nguyên API Key & cài đặt)")
                        .setPositiveButton("Cập nhật") { _, _ ->
                            downloadAndInstall(res.apkUrl)
                        }
                        .setNegativeButton("Để sau", null)
                        .show()
                } else {
                    Toast.makeText(this, res.message, Toast.LENGTH_LONG).show()
                }
            }
        }
    }

    private fun downloadAndInstall(apkUrl: String) {
        btnCheckUpdate.isEnabled = false
        btnCheckUpdate.text = "Đang tải APK..."
        updateExecutor.execute {
            val file = UpdateManager.downloadApk(this, apkUrl)
            runOnUiThread {
                btnCheckUpdate.isEnabled = true
                btnCheckUpdate.text = "Kiểm tra cập nhật (GitHub)"
                if (file != null) {
                    val launched = UpdateManager.installApk(this, file)
                    if (!launched) {
                        Toast.makeText(
                            this,
                            "Hãy bật 'Cho phép từ nguồn này' cho NTA Chat AI rồi bấm Cập nhật lại.",
                            Toast.LENGTH_LONG
                        ).show()
                    }
                } else {
                    Toast.makeText(this, "Tải file APK thất bại.", Toast.LENGTH_LONG).show()
                }
            }
        }
    }

    private fun setupSpinners() {
        val langAdapter = ArrayAdapter(
            this,
            android.R.layout.simple_spinner_dropdown_item,
            Prefs.LANGUAGE_LABELS
        )
        spLanguage.adapter = langAdapter

        val toneAdapter = ArrayAdapter(
            this,
            android.R.layout.simple_spinner_dropdown_item,
            Prefs.TONE_LABELS
        )
        spTone.adapter = toneAdapter
    }

    private fun loadPrefs() {
        etApiKey.setText(Prefs.getApiKey(this))
        etModelId.setText(Prefs.getModelId(this))

        val langIdx = Prefs.LANGUAGES.indexOf(Prefs.getLang(this)).coerceAtLeast(0)
        spLanguage.setSelection(langIdx)

        val toneIdx = Prefs.TONES.indexOf(Prefs.getTone(this)).coerceAtLeast(0)
        spTone.setSelection(toneIdx)
    }

    private fun savePrefs() {
        Prefs.setApiKey(this, etApiKey.text.toString())
        Prefs.setModelId(this, etModelId.text.toString())
        Prefs.setLang(this, Prefs.LANGUAGES[spLanguage.selectedItemPosition])
        Prefs.setTone(this, Prefs.TONES[spTone.selectedItemPosition])
    }

    private fun requestScreenCapture() {
        val pm = getSystemService(MEDIA_PROJECTION_SERVICE) as MediaProjectionManager
        screenCaptureLauncher.launch(pm.createScreenCaptureIntent())
    }

    private fun updateStatus() {
        val overlayOk = Settings.canDrawOverlays(this)
        val accessOk = ChatAccessibilityService.isRunning()
        val svcOk = OverlayTranslateService.isRunning
        val ver = UpdateManager.getCurrentVersionName(this)

        btnOverlayPerm.text = if (overlayOk) {
            "1. Quyền hiển thị nổi: ĐÃ BẬT ✓"
        } else {
            "1. Quyền hiển thị trên ứng dụng khác (Chưa bật)"
        }

        btnAccessPerm.text = if (accessOk) {
            "2. Quyền Hỗ trợ (Đọc/Dán ô chat): ĐÃ BẬT ✓"
        } else {
            "2. Quyền Hỗ trợ (Đọc & Dán ô chat - Chưa bật)"
        }

        tvStatus.text = "v$ver | ${if (svcOk) "ĐANG CHẠY" else "Chưa chạy"} | Model: ${Prefs.getModelId(this)}"
    }
}
