package com.taha.installer;

import android.content.ContentResolver;
import android.content.Context;
import android.database.Cursor;
import android.net.Uri;
import android.provider.DocumentsContract;

import java.io.File;
import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.zip.ZipFile;

/**
 * Writes packs through a folder the user picked (SAF), which works on Android versions where the
 * raw /Android/data path is blocked even with "all files access".
 */
final class SafInstaller {
    private static final String MIME_DIR = "vnd.android.document/directory";
    private static final String MIME_FILE = "application/octet-stream";

    private SafInstaller() {
    }

    static Uri root(Uri tree) {
        return DocumentsContract.buildDocumentUriUsingTree(tree, DocumentsContract.getTreeDocumentId(tree));
    }

    static String install(Context context, Uri tree, File archive) throws IOException {
        List<PackReader.Pack> packs = PackReader.read(archive);
        StringBuilder report = new StringBuilder();
        Uri root = root(tree);

        for (PackReader.Pack pack : packs) {
            String kindName = pack.kind == PackReader.Kind.BEHAVIOR ? "behavior_packs" : "resource_packs";
            Uri base = ensureDir(context, root, kindName);
            Uri existing = child(context, base, pack.folder);
            if (existing != null) {
                DocumentsContract.deleteDocument(context.getContentResolver(), existing);
            }
            Uri packDir = ensureDir(context, base, pack.folder);
            writePack(context, pack, packDir);
            report.append("✔ ").append(pack.describe()).append('\n')
                    .append("   → ").append(kindName).append('/').append(pack.folder).append('\n');
        }
        return report.toString().trim();
    }

    static List<String> listPacks(Context context, Uri tree) {
        List<String> names = new ArrayList<String>();
        Uri root = root(tree);
        for (String kind : new String[] {"behavior_packs", "resource_packs"}) {
            Uri base = child(context, root, kind);
            if (base == null) {
                continue;
            }
            for (String name : childrenNames(context, base)) {
                Uri folder = child(context, base, name);
                if (folder != null && child(context, folder, "manifest.json") != null) {
                    names.add(kind + "/" + name);
                }
            }
        }
        return names;
    }

    static void uninstall(Context context, Uri tree, String path) throws IOException {
        Uri root = root(tree);
        Uri base = child(context, root, path.split("/")[0]);
        if (base == null) {
            return;
        }
        Uri folder = child(context, base, path.substring(path.indexOf('/') + 1));
        if (folder != null) {
            DocumentsContract.deleteDocument(context.getContentResolver(), folder);
        }
    }

    private static void writePack(Context context, PackReader.Pack pack, Uri packDir) throws IOException {
        ZipFile zip = new ZipFile(pack.archive);
        try {
            for (Map.Entry<String, String> file : pack.files.entrySet()) {
                Uri parent = packDir;
                String[] parts = file.getKey().split("/");
                for (int i = 0; i < parts.length - 1; i++) {
                    parent = ensureDir(context, parent, parts[i]);
                }
                InputStream in = zip.getInputStream(zip.getEntry(file.getValue()));
                try {
                    writeFile(context, parent, parts[parts.length - 1], in);
                } finally {
                    in.close();
                }
            }
        } finally {
            zip.close();
        }
    }

    private static void writeFile(Context context, Uri parent, String name, InputStream in) throws IOException {
        ContentResolver resolver = context.getContentResolver();
        Uri existing = child(context, parent, name);
        if (existing != null) {
            DocumentsContract.deleteDocument(resolver, existing);
        }
        Uri file = DocumentsContract.createDocument(resolver, parent, MIME_FILE, name);
        if (file == null) {
            throw new IOException("نوشتن فایل ممکن نشد: " + name);
        }
        OutputStream out = resolver.openOutputStream(file);
        if (out == null) {
            throw new IOException("باز کردن فایل برای نوشتن ممکن نشد: " + name);
        }
        try {
            byte[] chunk = new byte[16384];
            int read;
            while ((read = in.read(chunk)) > 0) {
                out.write(chunk, 0, read);
            }
        } finally {
            out.close();
        }
    }

    private static Uri ensureDir(Context context, Uri parent, String name) throws IOException {
        Uri existing = child(context, parent, name);
        if (existing != null) {
            return existing;
        }
        Uri created = DocumentsContract.createDocument(context.getContentResolver(), parent, MIME_DIR, name);
        if (created == null) {
            throw new IOException("ساخت پوشه ممکن نشد: " + name);
        }
        return created;
    }

    private static Uri child(Context context, Uri parent, String name) {
        Uri children = DocumentsContract.buildChildDocumentsUriUsingTree(parent,
                DocumentsContract.getDocumentId(parent));
        String[] projection = {
                DocumentsContract.Document.COLUMN_DOCUMENT_ID,
                DocumentsContract.Document.COLUMN_DISPLAY_NAME,
        };
        Cursor cursor = context.getContentResolver().query(children, projection, null, null, null);
        if (cursor == null) {
            return null;
        }
        try {
            while (cursor.moveToNext()) {
                if (name.equals(cursor.getString(1))) {
                    return DocumentsContract.buildDocumentUriUsingTree(parent, cursor.getString(0));
                }
            }
        } finally {
            cursor.close();
        }
        return null;
    }

    private static List<String> childrenNames(Context context, Uri parent) {
        List<String> names = new ArrayList<String>();
        Uri children = DocumentsContract.buildChildDocumentsUriUsingTree(parent,
                DocumentsContract.getDocumentId(parent));
        String[] projection = {DocumentsContract.Document.COLUMN_DISPLAY_NAME};
        Cursor cursor = context.getContentResolver().query(children, projection, null, null, null);
        if (cursor == null) {
            return names;
        }
        try {
            while (cursor.moveToNext()) {
                names.add(cursor.getString(0));
            }
        } finally {
            cursor.close();
        }
        return names;
    }
}
