package com.taha.installer;


import java.io.File;
import java.io.FileOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;
import java.util.ArrayList;
import java.util.Collections;
import java.util.Comparator;
import java.util.List;
import java.util.Map;
import java.util.zip.ZipEntry;
import java.util.zip.ZipFile;

/** Copies packs out of an archive and into the folders Minecraft reads. */
public final class PackInstaller {

    private PackInstaller() {
    }

    public static List<File> candidates() {
        return Storage.candidates();
    }

    public static File minecraftDir() throws IOException {
        File found = Storage.findGameDir();
        if (found != null) {
            return found;
        }
        throw new IOException("پوشهٔ ماین‌کرافت پیدا نشد.\n\n" + Storage.report()
                + "\n\nراه‌حل: مجوز «دسترسی به همهٔ فایل‌ها» را بده، یا با دکمهٔ «انتخاب دستی پوشه» مسیر را خودت مشخص کن.");
    }

    public static String install(File archive) throws IOException {
        File mojang = minecraftDir();
        List<PackReader.Pack> packs = PackReader.read(archive);
        StringBuilder report = new StringBuilder();

        for (PackReader.Pack pack : packs) {
            File base = new File(mojang,
                    pack.kind == PackReader.Kind.BEHAVIOR ? "behavior_packs" : "resource_packs");
            if (!base.isDirectory() && !base.mkdirs()) {
                throw new IOException("ساخت پوشه ممکن نشد: " + base.getAbsolutePath());
            }
            File target = new File(base, pack.folder);
            deleteTree(target);
            if (!target.mkdirs()) {
                throw new IOException("ساخت پوشه ممکن نشد: " + target.getAbsolutePath());
            }
            writeFiles(pack, target);
            report.append("✔ ").append(pack.describe()).append('\n')
                    .append("   → ").append(base.getName()).append('/').append(target.getName()).append('\n');
        }
        return report.toString().trim();
    }

    public static List<PackReader.Pack> installed() {
        List<PackReader.Pack> packs = new ArrayList<PackReader.Pack>();
        try {
            File mojang = minecraftDir();
            for (String folderName : new String[] {"behavior_packs", "resource_packs"}) {
                File base = new File(mojang, folderName);
                File[] children = base.listFiles();
                if (children == null) {
                    continue;
                }
                for (File child : children) {
                    if (!child.isDirectory()) {
                        continue;
                    }
                    try {
                        packs.add(PackReader.readInstalled(child));
                    } catch (Exception ignored) {
                        // folders without a readable manifest are not packs
                    }
                }
            }
        } catch (IOException ignored) {
            // no game folder yet
        }
        Collections.sort(packs, new Comparator<PackReader.Pack>() {
            @Override
            public int compare(PackReader.Pack left, PackReader.Pack right) {
                return left.name.compareToIgnoreCase(right.name);
            }
        });
        return packs;
    }

    public static void uninstall(File folder) throws IOException {
        File mojang = minecraftDir();
        for (String folderName : new String[] {"behavior_packs", "resource_packs"}) {
            File candidate = new File(new File(mojang, folderName), folder.getName());
            if (candidate.isDirectory()) {
                deleteTree(candidate);
            }
        }
    }

    private static void writeFiles(PackReader.Pack pack, File target) throws IOException {
        ZipFile zip = new ZipFile(pack.archive);
        try {
            for (Map.Entry<String, String> file : pack.files.entrySet()) {
                ZipEntry entry = zip.getEntry(file.getValue());
                if (entry == null) {
                    continue;
                }
                File out = new File(target, file.getKey());
                File parent = out.getParentFile();
                if (parent != null && !parent.isDirectory() && !parent.mkdirs()) {
                    throw new IOException("ساخت پوشه ممکن نشد: " + parent.getAbsolutePath());
                }
                InputStream in = zip.getInputStream(entry);
                OutputStream stream = new FileOutputStream(out);
                try {
                    byte[] chunk = new byte[8192];
                    int read;
                    while ((read = in.read(chunk)) > 0) {
                        stream.write(chunk, 0, read);
                    }
                } finally {
                    in.close();
                    stream.close();
                }
            }
        } finally {
            zip.close();
        }
    }

    private static void deleteTree(File file) {
        if (file.isDirectory()) {
            File[] children = file.listFiles();
            if (children != null) {
                for (File child : children) {
                    deleteTree(child);
                }
            }
        }
        file.delete();
    }
}
