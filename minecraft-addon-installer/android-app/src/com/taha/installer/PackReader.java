package com.taha.installer;

import java.io.ByteArrayOutputStream;
import java.io.File;
import java.io.FileOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;
import java.nio.charset.Charset;
import java.util.ArrayList;
import java.util.Collections;
import java.util.Comparator;
import java.util.Enumeration;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.zip.ZipEntry;
import java.util.zip.ZipFile;

/**
 * Finds the packs inside an .mcaddon / .mcpack archive.
 *
 * Handles both published layouts: folders holding manifest.json, and add-ons that merely bundle
 * other .mcpack files. Deliberately free of Android imports so it can be tested with a plain JVM
 * against real add-on files.
 */
public final class PackReader {
    public enum Kind { BEHAVIOR, RESOURCE }

    public static final class Pack {
        public final File archive;
        public final Kind kind;
        public final String folder;
        public final String name;
        public final String uuid;
        public final String version;
        public final Map<String, String> files;

        Pack(File archive, Kind kind, String folder, String name, String uuid, String version,
             Map<String, String> files) {
            this.archive = archive;
            this.kind = kind;
            this.folder = folder;
            this.name = name;
            this.uuid = uuid;
            this.version = version;
            this.files = files;
        }

        public String describe() {
            return name + " v" + version + " — " + (kind == Kind.BEHAVIOR ? "پک رفتار" : "پک منابع");
        }
    }

    private static final Charset UTF8 = Charset.forName("UTF-8");

    private PackReader() {
    }

    public static List<Pack> read(File archive) throws IOException {
        List<Pack> packs = new ArrayList<Pack>();
        List<ZipEntry> entries;
        List<ZipEntry> manifests = new ArrayList<ZipEntry>();
        int minDepth = Integer.MAX_VALUE;

        ZipFile zip = new ZipFile(archive);
        try {
            entries = new ArrayList<ZipEntry>();
            Enumeration<? extends ZipEntry> names = zip.entries();
            while (names.hasMoreElements()) {
                entries.add(names.nextElement());
            }
            for (ZipEntry entry : entries) {
                if (entry.isDirectory() || !isManifest(entry.getName())) {
                    continue;
                }
                int depth = depth(entry.getName());
                if (depth < minDepth) {
                    minDepth = depth;
                    manifests.clear();
                }
                if (depth == minDepth) {
                    manifests.add(entry);
                }
            }
            if (minDepth != Integer.MAX_VALUE) {
                for (ZipEntry manifest : manifests) {
                    String root = root(manifest.getName());
                    Map<String, String> files = new LinkedHashMap<String, String>();
                    for (ZipEntry entry : entries) {
                        String name = entry.getName();
                        if (entry.isDirectory()) {
                            continue;
                        }
                        if (root.isEmpty()) {
                            files.put(name, name);
                        } else if (name.startsWith(root + "/")) {
                            files.put(name.substring(root.length() + 1), name);
                        }
                    }
                    packs.add(build(archive, root, readAll(zip.getInputStream(manifest)), files));
                }
            }
        } finally {
            zip.close();
        }

        if (minDepth == Integer.MAX_VALUE) {
            packs = readNested(archive, entries);
        }
        if (packs.isEmpty()) {
            throw new IOException("در این فایل هیچ پکی پیدا نشد");
        }
        return packs;
    }

    /** Reads a pack folder that already lives on disk, e.g. to list what is installed. */
    public static Pack readInstalled(File folder) throws IOException {
        File manifest = new File(folder, "manifest.json");
        if (!manifest.isFile()) {
            throw new IOException(folder.getName() + ": manifest.json پیدا نشد");
        }
        InputStream in = new java.io.FileInputStream(manifest);
        String json;
        try {
            json = readAll(in);
        } finally {
            in.close();
        }
        return build(folder, folder.getName(), json, new LinkedHashMap<String, String>());
    }

    private static List<Pack> readNested(File archive, List<ZipEntry> entries) throws IOException {
        List<Pack> packs = new ArrayList<Pack>();
        ZipFile zip = new ZipFile(archive);
        try {
            for (ZipEntry entry : entries) {
                if (entry.isDirectory() || !entry.getName().toLowerCase(Locale.ROOT).endsWith(".mcpack")) {
                    continue;
                }
                File temp = File.createTempFile("taha-pack", ".mcpack");
                temp.deleteOnExit();
                InputStream in = zip.getInputStream(entry);
                OutputStream out = new FileOutputStream(temp);
                try {
                    copy(in, out);
                } finally {
                    in.close();
                    out.close();
                }
                packs.addAll(read(temp));
            }
        } finally {
            zip.close();
        }
        return packs;
    }

    private static Pack build(File archive, String root, String manifestJson, Map<String, String> files) {
        Map<String, Object> manifest = Json.asObject(Json.parse(manifestJson));
        Map<String, Object> header = Json.asObject(manifest.get("header"));
        Kind kind = Kind.RESOURCE;
        for (Object module : Json.asList(manifest.get("modules"))) {
            String type = Json.str(Json.asObject(module), "type", "");
            if (type.equals("data") || type.equals("script")) {
                kind = Kind.BEHAVIOR;
            }
        }
        String name = Json.str(header, "name", "بدون نام");
        String folder = root.isEmpty() ? safeFolder(name, kind) : root;
        return new Pack(archive, kind, folder, name, Json.str(header, "uuid", ""),
                Json.version(header, "version"), files);
    }

    private static String safeFolder(String name, Kind kind) {
        String cleaned = name.replaceAll("[^A-Za-z0-9 ._-]", "_").trim();
        if (cleaned.isEmpty()) {
            cleaned = "pack";
        }
        return cleaned + (kind == Kind.BEHAVIOR ? " BP" : " RP");
    }

    private static boolean isManifest(String name) {
        return name.equals("manifest.json") || name.endsWith("/manifest.json");
    }

    private static int depth(String name) {
        int depth = 0;
        for (int i = 0; i < name.length(); i++) {
            if (name.charAt(i) == '/') {
                depth++;
            }
        }
        return depth;
    }

    private static String root(String manifestName) {
        int slash = manifestName.lastIndexOf('/');
        return slash < 0 ? "" : manifestName.substring(0, slash);
    }

    private static String readAll(InputStream in) throws IOException {
        ByteArrayOutputStream buffer = new ByteArrayOutputStream();
        try {
            copy(in, buffer);
        } finally {
            in.close();
        }
        return new String(buffer.toByteArray(), UTF8);
    }

    private static void copy(InputStream in, OutputStream out) throws IOException {
        byte[] chunk = new byte[8192];
        int read;
        while ((read = in.read(chunk)) > 0) {
            out.write(chunk, 0, read);
        }
    }

    public static void sortByKind(List<Pack> packs) {
        Collections.sort(packs, new Comparator<Pack>() {
            @Override
            public int compare(Pack left, Pack right) {
                return left.kind.compareTo(right.kind);
            }
        });
    }
}
