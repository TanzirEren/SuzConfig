package com.tenix.suzconfig;

import android.Manifest;
import android.app.Activity;
import android.content.ClipData;
import android.content.ClipboardManager;
import android.content.ContentValues;
import android.content.Context;
import android.content.Intent;
import android.content.SharedPreferences;
import android.content.pm.PackageManager;
import android.net.Uri;
import android.os.Build;
import android.os.Bundle;
import android.os.Environment;
import android.provider.MediaStore;
import android.text.TextUtils;
import android.view.View;
import android.widget.Button;
import android.widget.EditText;
import android.widget.TextView;
import android.widget.Toast;

import androidx.annotation.NonNull;
import androidx.appcompat.app.AppCompatActivity;
import androidx.core.app.ActivityCompat;
import androidx.core.content.ContextCompat;
import androidx.core.content.FileProvider;

import com.google.android.material.snackbar.Snackbar;

import java.io.File;
import java.io.FileInputStream;
import java.io.FileOutputStream;
import java.io.IOException;
import java.io.OutputStream;
import java.text.SimpleDateFormat;
import java.util.Date;
import java.util.Locale;

public class MainActivity extends AppCompatActivity {

    private static final int PERMISSION_REQUEST_CODE = 100;
    private static final String PREFS_NAME = "SuzConfigPrefs";
    private static final String KEY_BOT_TOKEN = "bot_token";
    private static final String KEY_CHANNEL_ID = "channel_id";
    private static final String KEY_ADMIN_ID = "admin_id";
    private static final String KEY_LAST_SAVED = "last_saved";

    private EditText etBotToken, etChannelId, etAdminId;
    private TextView tvStatus, tvLastSaved;
    private Button btnGenerate, btnDownload, btnShare, btnDecode, btnClear;
    private Button btnCopyToken, btnCopyChannel, btnCopyAdmin;

    private File savedFile = null;
    private SharedPreferences prefs;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        setContentView(R.layout.activity_main);

        prefs = getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE);

        initViews();
        setupClickListeners();
        restoreSavedValues();
        updateLastSavedLabel();
    }

    private void initViews() {
        etBotToken   = findViewById(R.id.et_bot_token);
        etChannelId  = findViewById(R.id.et_channel_id);
        etAdminId    = findViewById(R.id.et_admin_id);
        tvStatus     = findViewById(R.id.tv_status);
        tvLastSaved  = findViewById(R.id.tv_last_saved);
        btnGenerate  = findViewById(R.id.btn_generate);
        btnDownload  = findViewById(R.id.btn_download);
        btnShare     = findViewById(R.id.btn_share);
        btnDecode    = findViewById(R.id.btn_decode);
        btnClear     = findViewById(R.id.btn_clear);
        btnCopyToken   = findViewById(R.id.btn_copy_token);
        btnCopyChannel = findViewById(R.id.btn_copy_channel);
        btnCopyAdmin   = findViewById(R.id.btn_copy_admin);

        btnDownload.setEnabled(false);
        btnShare.setEnabled(false);
    }

    private void setupClickListeners() {
        btnGenerate.setOnClickListener(v -> generateConfig());

        btnDownload.setOnClickListener(v -> {
            if (savedFile != null && savedFile.exists()) {
                showSnackbar("ফাইল ইতোমধ্যে সেভ হয়েছে: " + savedFile.getAbsolutePath());
            } else {
                generateConfig();
            }
        });

        btnShare.setOnClickListener(v -> shareFile());
        btnDecode.setOnClickListener(v -> decodeFile());
        btnClear.setOnClickListener(v -> clearAllFields());

        btnCopyToken.setOnClickListener(v -> copyToClipboard("Bot Token", etBotToken.getText().toString()));
        btnCopyChannel.setOnClickListener(v -> copyToClipboard("Channel ID", etChannelId.getText().toString()));
        btnCopyAdmin.setOnClickListener(v -> copyToClipboard("Admin ID", etAdminId.getText().toString()));

        // Long press to paste from clipboard
        etBotToken.setOnLongClickListener(v -> { pasteFromClipboard(etBotToken); return true; });
        etChannelId.setOnLongClickListener(v -> { pasteFromClipboard(etChannelId); return true; });
        etAdminId.setOnLongClickListener(v -> { pasteFromClipboard(etAdminId); return true; });
    }

    private void generateConfig() {
        String botToken  = etBotToken.getText().toString().trim();
        String channelId = etChannelId.getText().toString().trim();
        String adminId   = etAdminId.getText().toString().trim();

        // Validation
        if (TextUtils.isEmpty(botToken) || TextUtils.isEmpty(channelId) || TextUtils.isEmpty(adminId)) {
            setStatus("❌ সব ফিল্ড পূরণ করুন!", true);
            return;
        }
        if (!ConfigGenerator.isValidBotToken(botToken)) {
            setStatus("❌ Bot Token ফরম্যাট ভুল! (123456:ABC...)", true);
            return;
        }
        if (!ConfigGenerator.isValidChannelId(channelId)) {
            setStatus("❌ Channel ID -100 বা @ দিয়ে শুরু হতে হবে", true);
            return;
        }
        if (!ConfigGenerator.isValidAdminId(adminId)) {
            setStatus("❌ Admin ID শুধু সংখ্যা হতে হবে", true);
            return;
        }

        // Check permission for older Android
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.Q) {
            if (ContextCompat.checkSelfPermission(this, Manifest.permission.WRITE_EXTERNAL_STORAGE)
                    != PackageManager.PERMISSION_GRANTED) {
                ActivityCompat.requestPermissions(this,
                        new String[]{Manifest.permission.WRITE_EXTERNAL_STORAGE},
                        PERMISSION_REQUEST_CODE);
                return;
            }
        }

        // Build JSON and encrypt
        String json = ConfigGenerator.buildJson(botToken, channelId, adminId);
        byte[] encrypted = ConfigGenerator.encrypt(json);

        // Save file
        boolean saved = saveFile(encrypted);
        if (saved) {
            // Save to SharedPreferences
            prefs.edit()
                .putString(KEY_BOT_TOKEN, botToken)
                .putString(KEY_CHANNEL_ID, channelId)
                .putString(KEY_ADMIN_ID, adminId)
                .putString(KEY_LAST_SAVED, new SimpleDateFormat("yyyy-MM-dd HH:mm:ss", Locale.getDefault()).format(new Date()))
                .apply();

            updateLastSavedLabel();
            setStatus("✅ app.dat তৈরি হয়েছে!", false);
            btnDownload.setEnabled(true);
            btnShare.setEnabled(true);

            if (savedFile != null) {
                showSnackbar("সেভ হয়েছে: " + savedFile.getAbsolutePath());
            }
        } else {
            setStatus("❌ ফাইল সেভ করতে ব্যর্থ!", true);
        }
    }

    private boolean saveFile(byte[] data) {
        try {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                // MediaStore API for Android 10+
                ContentValues values = new ContentValues();
                values.put(MediaStore.Downloads.DISPLAY_NAME, "app.dat");
                values.put(MediaStore.Downloads.MIME_TYPE, "application/octet-stream");
                values.put(MediaStore.Downloads.RELATIVE_PATH, "Download/SuzConfig");

                Uri uri = getContentResolver().insert(MediaStore.Downloads.EXTERNAL_CONTENT_URI, values);
                if (uri == null) return false;

                try (OutputStream os = getContentResolver().openOutputStream(uri)) {
                    if (os == null) return false;
                    os.write(data);
                    os.flush();
                }

                // Also save to app's cache for sharing
                savedFile = new File(getCacheDir(), "app.dat");
                try (FileOutputStream fos = new FileOutputStream(savedFile)) {
                    fos.write(data);
                }

            } else {
                // Legacy path
                File dir = new File(Environment.getExternalStoragePublicDirectory(
                        Environment.DIRECTORY_DOWNLOADS), "SuzConfig");
                if (!dir.exists()) dir.mkdirs();

                savedFile = new File(dir, "app.dat");
                try (FileOutputStream fos = new FileOutputStream(savedFile)) {
                    fos.write(data);
                }
            }
            return true;
        } catch (IOException e) {
            e.printStackTrace();
            return false;
        }
    }

    private void shareFile() {
        if (savedFile == null || !savedFile.exists()) {
            setStatus("❌ আগে Generate করুন!", true);
            return;
        }

        Uri fileUri = FileProvider.getUriForFile(
                this,
                "com.tenix.suzconfig.fileprovider",
                savedFile
        );

        Intent shareIntent = new Intent(Intent.ACTION_SEND);
        shareIntent.setType("application/octet-stream");
        shareIntent.putExtra(Intent.EXTRA_STREAM, fileUri);
        shareIntent.putExtra(Intent.EXTRA_SUBJECT, "app.dat — SuzConfig");
        shareIntent.addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION);

        startActivity(Intent.createChooser(shareIntent, "app.dat শেয়ার করুন"));
    }

    private void decodeFile() {
        // Pick file via intent
        Intent intent = new Intent(Intent.ACTION_GET_CONTENT);
        intent.setType("*/*");
        intent.addCategory(Intent.CATEGORY_OPENABLE);
        startActivityForResult(Intent.createChooser(intent, "app.dat সিলেক্ট করুন"), 200);
    }

    @Override
    protected void onActivityResult(int requestCode, int resultCode, Intent data) {
        super.onActivityResult(requestCode, resultCode, data);
        if (requestCode == 200 && resultCode == Activity.RESULT_OK && data != null) {
            Uri uri = data.getData();
            if (uri == null) return;
            try {
                byte[] bytes = readUriBytes(uri);
                String decrypted = ConfigGenerator.decrypt(bytes);
                String[] fields = ConfigGenerator.parseJson(decrypted);

                etBotToken.setText(fields[0]);
                etChannelId.setText(fields[1]);
                etAdminId.setText(fields[2]);

                setStatus("✅ ডিকোড সফল!", false);
            } catch (Exception e) {
                setStatus("❌ ডিকোড ব্যর্থ! সঠিক app.dat নয়", true);
            }
        }
    }

    private byte[] readUriBytes(Uri uri) throws IOException {
        try (java.io.InputStream is = getContentResolver().openInputStream(uri)) {
            if (is == null) throw new IOException("Cannot open stream");
            byte[] buffer = new byte[4096];
            java.io.ByteArrayOutputStream baos = new java.io.ByteArrayOutputStream();
            int read;
            while ((read = is.read(buffer)) != -1) {
                baos.write(buffer, 0, read);
            }
            return baos.toByteArray();
        }
    }

    private void clearAllFields() {
        etBotToken.setText("");
        etChannelId.setText("");
        etAdminId.setText("");
        tvStatus.setText("");
        btnDownload.setEnabled(false);
        btnShare.setEnabled(false);
        savedFile = null;
        Toast.makeText(this, "সব ফিল্ড মুছে গেছে", Toast.LENGTH_SHORT).show();
    }

    private void restoreSavedValues() {
        String token   = prefs.getString(KEY_BOT_TOKEN, "");
        String channel = prefs.getString(KEY_CHANNEL_ID, "");
        String admin   = prefs.getString(KEY_ADMIN_ID, "");

        if (!TextUtils.isEmpty(token))   etBotToken.setText(token);
        if (!TextUtils.isEmpty(channel)) etChannelId.setText(channel);
        if (!TextUtils.isEmpty(admin))   etAdminId.setText(admin);
    }

    private void updateLastSavedLabel() {
        String lastSaved = prefs.getString(KEY_LAST_SAVED, "");
        if (!TextUtils.isEmpty(lastSaved)) {
            tvLastSaved.setText("শেষ সেভ: " + lastSaved);
            tvLastSaved.setVisibility(View.VISIBLE);
        } else {
            tvLastSaved.setVisibility(View.GONE);
        }
    }

    private void setStatus(String msg, boolean isError) {
        tvStatus.setText(msg);
        tvStatus.setTextColor(isError
                ? getResources().getColor(R.color.error_red, getTheme())
                : getResources().getColor(R.color.success_green, getTheme()));
    }

    private void copyToClipboard(String label, String text) {
        if (TextUtils.isEmpty(text)) {
            Toast.makeText(this, "কিছু নেই কপি করার", Toast.LENGTH_SHORT).show();
            return;
        }
        ClipboardManager cm = (ClipboardManager) getSystemService(Context.CLIPBOARD_SERVICE);
        cm.setPrimaryClip(ClipData.newPlainText(label, text));
        Toast.makeText(this, label + " কপি হয়েছে", Toast.LENGTH_SHORT).show();
    }

    private void pasteFromClipboard(EditText editText) {
        ClipboardManager cm = (ClipboardManager) getSystemService(Context.CLIPBOARD_SERVICE);
        if (cm.hasPrimaryClip() && cm.getPrimaryClip() != null) {
            ClipData.Item item = cm.getPrimaryClip().getItemAt(0);
            if (item != null && item.getText() != null) {
                editText.setText(item.getText().toString());
                Toast.makeText(this, "পেস্ট হয়েছে", Toast.LENGTH_SHORT).show();
            }
        }
    }

    private void showSnackbar(String msg) {
        View rootView = findViewById(android.R.id.content);
        Snackbar.make(rootView, msg, Snackbar.LENGTH_LONG).show();
    }

    @Override
    public void onRequestPermissionsResult(int requestCode, @NonNull String[] permissions,
                                           @NonNull int[] grantResults) {
        super.onRequestPermissionsResult(requestCode, permissions, grantResults);
        if (requestCode == PERMISSION_REQUEST_CODE) {
            if (grantResults.length > 0 && grantResults[0] == PackageManager.PERMISSION_GRANTED) {
                generateConfig();
            } else {
                setStatus("❌ স্টোরেজ পারমিশন দরকার!", true);
            }
        }
    }
}
