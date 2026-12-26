package com.taha.installer;

import android.app.Activity;
import android.app.AlertDialog;
import android.content.DialogInterface;
import android.content.Intent;
import android.content.SharedPreferences;
import android.graphics.Typeface;
import android.net.Uri;
import android.os.Build;
import android.os.Bundle;
import android.os.Environment;
import android.provider.DocumentsContract;
import android.provider.Settings;
import android.view.View;
import android.widget.Button;
import android.widget.EditText;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;
import android.widget.Toast;

import java.io.File;
import java.io.FileOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;
import java.net.HttpURLConnection;
import java.net.URL;
import java.util.List;

public final class MainActivity extends Activity {
    private static final int PICK_FILE = 1001;
    private static final int PICK_TREE = 1002;
    private static final String PREFS = "taha";
    private static final String KEY_TREE = "tree";
    private static final String DEFAULT_URL =
            "https://work-2-uqeumyxvkwxmqurp.prod-runtime.all-hands.dev/TahaWand.mcaddon";

    private TextView status;
    private LinearLayout list;

    @Override
    protected void onCreate(Bundle state) {
        super.onCreate(state);

        LinearLayout root = new LinearLayout(this);
        root.setOrientation(LinearLayout.VERTICAL);
        root.setLayoutDirection(View.LAYOUT_DIRECTION_RTL);
        int pad = dp(16);
        root.setPadding(pad, pad, pad, pad);

        TextView title = new TextView(this);
        title.setText("نصب‌کنندهٔ ماد ماین‌کرافت ۱.۱");
        title.setTextSize(20);
        title.setTypeface(Typeface.DEFAULT_BOLD);
        root.addView(title);

        status = new TextView(this);
        status.setTextSize(12);
        status.setPadding(0, dp(10), 0, dp(10));
        root.addView(status);

        root.addView(makeButton("۱) نصب فایل ماد (.mcaddon / .mcpack)", new View.OnClickListener() {
            @Override
            public void onClick(View view) {
                pickFile();
            }
        }));
        root.addView(makeButton("۲) نصب از لینک اینترنتی", new View.OnClickListener() {
            @Override
            public void onClick(View view) {
                askUrl();
            }
        }));
        root.addView(makeButton("۳) پک‌های نصب‌شده", new View.OnClickListener() {
            @Override
            public void onClick(View view) {
                showInstalled();
            }
        }));
        root.addView(makeButton("۴) انتخاب دستی پوشهٔ بازی (اگر خودکار نشد)", new View.OnClickListener() {
            @Override
            public void onClick(View view) {
                pickTree();
            }
        }));
        root.addView(makeButton("۵) عیب‌یابی مسیرها", new View.OnClickListener() {
            @Override
            public void onClick(View view) {
                showDiagnostics();
            }
        }));
        root.addView(makeButton("۶) مجوز دسترسی به همهٔ فایل‌ها", new View.OnClickListener() {
            @Override
            public void onClick(View view) {
                requestAllFiles();
            }
        }));

        list = new LinearLayout(this);
        list.setOrientation(LinearLayout.VERTICAL);
        list.setPadding(0, dp(12), 0, 0);
        root.addView(list);

        ScrollView scroll = new ScrollView(this);
        scroll.addView(root);
        setContentView(scroll);

        if (Build.VERSION.SDK_INT >= 30 && !Environment.isExternalStorageManager()) {
            toast("اول مجوز «دسترسی به همهٔ فایل‌ها» را بده");
        }
        refreshStatus();
    }

    @Override
    protected void onResume() {
        super.onResume();
        refreshStatus();
    }

    private void pickFile() {
        Intent intent = new Intent(Intent.ACTION_OPEN_DOCUMENT);
        intent.addCategory(Intent.CATEGORY_OPENABLE);
        intent.setType("*/*");
        startActivityForResult(intent, PICK_FILE);
    }

    private void pickTree() {
        Intent intent = new Intent(Intent.ACTION_OPEN_DOCUMENT_TREE);
        intent.addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION
                | Intent.FLAG_GRANT_WRITE_URI_PERMISSION
                | Intent.FLAG_GRANT_PERSISTABLE_URI_PERMISSION
                | Intent.FLAG_GRANT_PREFIX_URI_PERMISSION);
        try {
            intent.putExtra(DocumentsContract.EXTRA_INITIAL_URI,
                    Uri.parse("content://com.android.externalstorage.documents/root/primary"));
        } catch (Throwable ignored) {
            // older pickers do not accept an initial location
        }
        startActivityForResult(intent, PICK_TREE);
    }

    @Override
    protected void onActivityResult(int requestCode, int resultCode, Intent data) {
        if (resultCode != RESULT_OK || data == null || data.getData() == null) {
            return;
        }
        if (requestCode == PICK_TREE) {
            Uri tree = data.getData();
            try {
                getContentResolver().takePersistableUriPermission(tree,
                        Intent.FLAG_GRANT_READ_URI_PERMISSION | Intent.FLAG_GRANT_WRITE_URI_PERMISSION);
            } catch (SecurityException ignored) {
                // some pickers grant access only for this session
            }
            prefs().edit().putString(KEY_TREE, tree.toString()).apply();
            toast("پوشه ثبت شد ✔");
            refreshStatus();
            return;
        }
        if (requestCode != PICK_FILE) {
            return;
        }
        final Uri uri = data.getData();
        setStatus("در حال خواندن فایل…");
        new Thread(new Runnable() {
            @Override
            public void run() {
                try {
                    File cached = new File(getCacheDir(), "picked-" + System.currentTimeMillis() + ".mcaddon");
                    InputStream in = getContentResolver().openInputStream(uri);
                    OutputStream out = new FileOutputStream(cached);
                    try {
                        pump(in, out);
                    } finally {
                        in.close();
                        out.close();
                    }
                    installNow(cached);
                } catch (final Throwable error) {
                    showError(error);
                }
            }
        }).start();
    }

    private void askUrl() {
        final EditText input = new EditText(this);
        input.setHint("https://example.com/addon.mcaddon");
        input.setText(DEFAULT_URL);

        new AlertDialog.Builder(this)
                .setTitle("لینک فایل ماد")
                .setView(input)
                .setPositiveButton("دانلود و نصب", new DialogInterface.OnClickListener() {
                    @Override
                    public void onClick(DialogInterface dialog, int which) {
                        downloadAndInstall(input.getText().toString().trim());
                    }
                })
                .setNegativeButton("لغو", null)
                .show();
    }

    private void downloadAndInstall(final String address) {
        if (address.length() == 0) {
            setStatus("لینک خالی است");
            return;
        }
        setStatus("در حال دانلود…\n" + address);
        new Thread(new Runnable() {
            @Override
            public void run() {
                try {
                    File cached = new File(getCacheDir(), "download-" + System.currentTimeMillis() + ".mcaddon");
                    HttpURLConnection connection = (HttpURLConnection) new URL(address).openConnection();
                    connection.setInstanceFollowRedirects(true);
                    connection.setConnectTimeout(20000);
                    connection.setReadTimeout(60000);
                    connection.setRequestProperty("User-Agent", "TahaAddonInstaller/1.1");
                    int code = connection.getResponseCode();
                    if (code != HttpURLConnection.HTTP_OK) {
                        throw new IOException("سرور کد " + code + " برگرداند");
                    }
                    InputStream in = connection.getInputStream();
                    OutputStream out = new FileOutputStream(cached);
                    try {
                        pump(in, out);
                    } finally {
                        in.close();
                        out.close();
                    }
                    if (cached.length() < 512) {
                        throw new IOException("فایل دانلودشده ناقص است (" + cached.length() + " بایت)");
                    }
                    installNow(cached);
                } catch (final Throwable error) {
                    showError(error);
                }
            }
        }).start();
    }

    private void installNow(File archive) {
        try {
            Uri tree = tree();
            final String report = tree != null
                    ? SafInstaller.install(this, tree, archive)
                    : PackInstaller.install(archive);
            runOnUiThread(new Runnable() {
                @Override
                public void run() {
                    setStatus("نصب شد:\n" + report
                            + "\n\nدر بازی: Edit World → Add-Ons → Activate"
                            + "\nو Experiments → Beta APIs را روشن کن.");
                    showInstalled();
                }
            });
        } catch (final Throwable error) {
            showError(error);
        }
    }

    private void showInstalled() {
        list.removeAllViews();
        Uri tree = tree();
        if (tree != null) {
            showSafPacks(tree);
            return;
        }
        List<PackReader.Pack> packs = PackInstaller.installed();
        if (packs.isEmpty()) {
            empty("هیچ پکی نصب نیست.");
            return;
        }
        header("پک‌های نصب‌شده (نگه‌داشتن = حذف):");
        for (final PackReader.Pack pack : packs) {
            TextView row = new TextView(this);
            row.setText("• " + pack.describe() + "\n   " + pack.folder);
            row.setTextSize(12);
            row.setPadding(0, dp(6), 0, dp(6));
            row.setOnLongClickListener(new View.OnLongClickListener() {
                @Override
                public boolean onLongClick(View view) {
                    confirmUninstall(pack);
                    return true;
                }
            });
            list.addView(row);
        }
    }

    private void showSafPacks(final Uri tree) {
        List<String> names = SafInstaller.listPacks(this, tree);
        if (names.isEmpty()) {
            empty("در پوشهٔ انتخاب‌شده پکی نیست.");
            return;
        }
        header("پک‌های پوشهٔ دستی (نگه‌داشتن = حذف):");
        for (final String name : names) {
            TextView row = new TextView(this);
            row.setText("• " + name);
            row.setTextSize(12);
            row.setPadding(0, dp(6), 0, dp(6));
            row.setOnLongClickListener(new View.OnLongClickListener() {
                @Override
                public boolean onLongClick(View view) {
                    new AlertDialog.Builder(MainActivity.this)
                            .setTitle("حذف پک؟")
                            .setMessage(name)
                            .setPositiveButton("حذف", new DialogInterface.OnClickListener() {
                                @Override
                                public void onClick(DialogInterface dialog, int which) {
                                    try {
                                        SafInstaller.uninstall(MainActivity.this, tree, name);
                                    } catch (IOException error) {
                                        showError(error);
                                        return;
                                    }
                                    showInstalled();
                                    refreshStatus();
                                }
                            })
                            .setNegativeButton("نه", null)
                            .show();
                    return true;
                }
            });
            list.addView(row);
        }
    }

    private void confirmUninstall(final PackReader.Pack pack) {
        new AlertDialog.Builder(this)
                .setTitle("حذف پک؟")
                .setMessage(pack.describe())
                .setPositiveButton("حذف", new DialogInterface.OnClickListener() {
                    @Override
                    public void onClick(DialogInterface dialog, int which) {
                        try {
                            PackInstaller.uninstall(new File(pack.folder));
                        } catch (IOException error) {
                            showError(error);
                            return;
                        }
                        showInstalled();
                        refreshStatus();
                    }
                })
                .setNegativeButton("نه", null)
                .show();
    }

    private void showDiagnostics() {
        StringBuilder text = new StringBuilder();
        text.append(Build.VERSION.SDK_INT >= 30
                ? (Environment.isExternalStorageManager() ? "مجوز همهٔ فایل‌ها: ✔\n" : "مجوز همهٔ فایل‌ها: ✘\n")
                : "مجوز همهٔ فایل‌ها: لازم نیست (اندروید < ۱۱)\n");
        text.append("اندروید: ").append(Build.VERSION.RELEASE).append('\n');
        Uri tree = tree();
        text.append("پوشهٔ دستی: ").append(tree == null ? "ثبت نشده" : tree.toString()).append("\n\n");
        text.append(Storage.report());
        new AlertDialog.Builder(this)
                .setTitle("عیب‌یابی")
                .setMessage(text.toString())
                .setPositiveButton("باشه", null)
                .show();
    }

    private void requestAllFiles() {
        if (Build.VERSION.SDK_INT < 30) {
            toast("اندروید تو به این مجوز نیاز ندارد");
            return;
        }
        if (Environment.isExternalStorageManager()) {
            toast("این مجوز از قبل داده شده ✔");
            refreshStatus();
            return;
        }
        Intent intent = new Intent(Settings.ACTION_MANAGE_APP_ALL_FILES_ACCESS_PERMISSION,
                Uri.parse("package:" + getPackageName()));
        try {
            startActivity(intent);
        } catch (Exception missing) {
            startActivity(new Intent(Settings.ACTION_MANAGE_ALL_FILES_ACCESS_PERMISSION));
        }
    }

    private void refreshStatus() {
        StringBuilder text = new StringBuilder();
        if (Build.VERSION.SDK_INT >= 30) {
            text.append(Environment.isExternalStorageManager()
                    ? "مجوز همهٔ فایل‌ها: ✔\n"
                    : "مجوز همهٔ فایل‌ها: ✘ (دکمهٔ ۶)\n");
        }
        File found = Storage.findGameDir();
        text.append("مسیر خودکار: ")
                .append(found == null ? "پیدا نشد ✘" : found.getAbsolutePath() + " ✔")
                .append('\n');
        Uri tree = tree();
        text.append("پوشهٔ دستی: ").append(tree == null ? "ثبت نشده (دکمهٔ ۴)" : "ثبت شده ✔").append('\n');
        text.append("پک‌های نصب‌شده: ").append(tree == null
                ? PackInstaller.installed().size()
                : SafInstaller.listPacks(this, tree).size());
        setStatus(text.toString());
    }

    private Uri tree() {
        String saved = prefs().getString(KEY_TREE, null);
        return saved == null ? null : Uri.parse(saved);
    }

    private SharedPreferences prefs() {
        return getSharedPreferences(PREFS, MODE_PRIVATE);
    }

    private void header(String text) {
        TextView view = new TextView(this);
        view.setText(text);
        view.setTextSize(13);
        view.setTypeface(Typeface.DEFAULT_BOLD);
        view.setPadding(0, 0, 0, dp(6));
        list.addView(view);
    }

    private void empty(String text) {
        TextView view = new TextView(this);
        view.setText(text);
        view.setTextSize(13);
        list.addView(view);
    }

    private void setStatus(final String text) {
        runOnUiThread(new Runnable() {
            @Override
            public void run() {
                status.setText(text);
            }
        });
    }

    private void showError(final Throwable error) {
        final String message = describe(error);
        runOnUiThread(new Runnable() {
            @Override
            public void run() {
                status.setText("خطا: " + message);
                new AlertDialog.Builder(MainActivity.this)
                        .setTitle("نصب نشد")
                        .setMessage(message)
                        .setPositiveButton("باشه", null)
                        .show();
            }
        });
    }

    private static String describe(Throwable error) {
        String message = error.getMessage();
        return message == null || message.length() == 0 ? error.getClass().getSimpleName() : message;
    }

    private static void pump(InputStream in, OutputStream out) throws IOException {
        byte[] chunk = new byte[16384];
        int read;
        while ((read = in.read(chunk)) > 0) {
            out.write(chunk, 0, read);
        }
        out.flush();
    }

    private Button makeButton(String label, View.OnClickListener listener) {
        Button button = new Button(this);
        button.setText(label);
        button.setTextSize(13);
        button.setAllCaps(false);
        button.setOnClickListener(listener);
        LinearLayout.LayoutParams params = new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT);
        params.topMargin = dp(6);
        button.setLayoutParams(params);
        return button;
    }

    private void toast(String message) {
        Toast.makeText(this, message, Toast.LENGTH_SHORT).show();
    }

    private int dp(int value) {
        return Math.round(value * getResources().getDisplayMetrics().density);
    }
}
