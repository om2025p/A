package com.taha.installer;

import android.os.Environment;

import java.io.File;
import java.util.ArrayList;
import java.util.List;

/** Finds the game's data folder and explains every place it looked. */
final class Storage {
    static final String[] PACKAGES = {
            "com.mojang.minecraftpe",
            "com.mojang.minecraftpreview",
            "com.mojang.minecraftedu",
    };

    private Storage() {
    }

    static File externalRoot() {
        return Environment.getExternalStorageDirectory();
    }

    static List<File> candidates() {
        List<File> paths = new ArrayList<File>();
        for (String gamePackage : PACKAGES) {
            paths.add(new File(externalRoot(), "Android/data/" + gamePackage + "/files/games/com.mojang"));
        }
        File discovered = discover();
        if (discovered != null) {
            paths.add(discovered);
        }
        paths.add(new File(externalRoot(), "Android/data/com.mojang.minecraftpe/files/games"));
        paths.add(new File(externalRoot(), "games/com.mojang"));
        return paths;
    }

    static File findGameDir() {
        for (File path : candidates()) {
            if (path.isDirectory()) {
                return path;
            }
        }
        return null;
    }

    /** Looks through Android/data for any Minecraft folder, which covers renamed or preview installs. */
    private static File discover() {
        File data = new File(externalRoot(), "Android/data");
        File[] children = data.listFiles();
        if (children == null) {
            return null;
        }
        for (File child : children) {
            if (!child.getName().toLowerCase().contains("mojang")) {
                continue;
            }
            File gameDir = new File(child, "files/games/com.mojang");
            if (gameDir.isDirectory()) {
                return gameDir;
            }
        }
        return null;
    }

    static String report() {
        StringBuilder text = new StringBuilder();
        File data = new File(externalRoot(), "Android/data");
        String[] entries = data.list();
        if (entries == null) {
            text.append("خواندن Android/data ممکن نشد (مجوز «همهٔ فایل‌ها» داده نشده یا مسدود است)\n");
        } else {
            text.append("Android/data قابل خواندن است (").append(entries.length).append(" پوشه)\n");
            for (String entry : entries) {
                if (entry.toLowerCase().contains("mojang") || entry.toLowerCase().contains("minecraft")) {
                    text.append("   • ").append(entry).append('\n');
                }
            }
        }
        for (File path : candidates()) {
            text.append(path.isDirectory() ? "✔ " : "✘ ").append(path.getAbsolutePath()).append('\n');
        }
        return text.toString().trim();
    }
}
