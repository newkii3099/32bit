package com.glory.launcher.util;

import android.content.Context;
import android.util.Log;

import com.glory.launcher.network.Links;

import org.json.JSONArray;
import org.json.JSONException;
import org.json.JSONObject;

import java.io.ByteArrayOutputStream;
import java.io.File;
import java.io.FileInputStream;
import java.io.FileOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.io.InterruptedIOException;
import java.net.HttpURLConnection;
import java.net.URL;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.StandardCopyOption;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Set;
import java.util.concurrent.Callable;
import java.util.concurrent.ExecutionException;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;

public final class FastGameDownloader {
    private static final String TAG = "FastGameDownloader";
    private static final int BUFFER_SIZE = 65536;
    private static final int WORKERS = Math.max(4, Math.min(8, Runtime.getRuntime().availableProcessors() * 2));
    private static final int RETRIES = 3;
    public static final String INSTALL_PENDING = ".glory-download-pending";

    private static final String[] CRITICAL_FILES = {
            "SAMP/main.scm", "SAMP/script.img", "SAMP/peds.ide", "texdb/gta3.img", "anim/anim.img"
    };

    private FastGameDownloader() {}

    public interface Transfer {
        void awaitRunning() throws InterruptedIOException;
        void onBytesChanged(long delta);
    }

    public static final class GameFile {
        final File target;
        final URL url;
        public final long size;
        final String md5;

        GameFile(File target, URL url, long size, String md5) {
            this.target = target;
            this.url = url;
            this.size = size;
            this.md5 = md5;
        }
    }

    public static boolean isReadyToPlay(File root) {
        return !new File(root, INSTALL_PENDING).exists() && areCriticalFilesPresent(root);
    }

    public static boolean areCriticalFilesPresent(File root) {
        for (String path : CRITICAL_FILES) {
            File file = new File(root, path);
            if (!file.isFile() || file.length() == 0) return false;
        }
        return true;
    }

    public static List<GameFile> fetchManifest(Context context, File root) throws IOException {
        URL manifestUrl = new URL(Links.GAME_FILES_MANIFEST_URL);
        try {
            HttpURLConnection connection = openConnection(manifestUrl);
            try (InputStream input = responseBody(connection)) {
                return parseManifest(input, manifestUrl, root);
            } finally {
                connection.disconnect();
            }
        } catch (IOException | JSONException e) {
            Log.w(TAG, "Could not load remote files.json, using bundled manifest", e);
        }
        try (InputStream input = context.getAssets().open("files.json")) {
            return parseManifest(input, manifestUrl, root);
        } catch (JSONException e) {
            throw new IOException("Invalid bundled files.json", e);
        }
    }

    private static List<GameFile> parseManifest(InputStream input, URL base, File root)
            throws IOException, JSONException {
        ByteArrayOutputStream json = new ByteArrayOutputStream();
        byte[] buffer = new byte[8192];
        int count;
        while ((count = input.read(buffer)) != -1) {
            if (json.size() + count > 2 * 1024 * 1024) throw new IOException("Manifest too large");
            json.write(buffer, 0, count);
        }

        JSONArray entries = new JSONObject(new String(json.toByteArray(), StandardCharsets.UTF_8))
                .getJSONArray("files");
        List<GameFile> files = new ArrayList<>();
        Set<File> targets = new HashSet<>();
        String rootPath = root.getCanonicalPath() + File.separator;
        for (int i = 0; i < entries.length(); i++) {
            JSONObject item = entries.getJSONObject(i);
            String path = item.getString("path");
            // The 32-bit client opens this file with lowercase spelling.
            String localPath = path.equals("SAMP/WEAPON.dat") ? "SAMP/weapon.dat" : path;
            File target = new File(root, localPath).getCanonicalFile();
            if (!target.getPath().startsWith(rootPath)) throw new IOException("Invalid game file path");
            String name = target.getName().toLowerCase(Locale.ROOT);
            if (name.endsWith(".log") || name.equals("settings.ini") || name.equals("settings.json")
                    || name.equals("gtasatelem.set") || name.equals("gta_sa.set")
                    || name.equals("gtasamp10.b") || name.equals("gtasasf10.b") || name.equals(".htaccess")) {
                continue;
            }

            URL url = new URL(base, item.optString("url", path));
            long size = item.getLong("size");
            String md5 = item.optString("md5").toLowerCase(Locale.ROOT);
            if (size < 0 || (!md5.isEmpty() && !md5.matches("[0-9a-f]{32}"))
                    || !"https".equals(url.getProtocol()) || !targets.add(target)) {
                throw new IOException("Invalid manifest entry: " + path);
            }
            files.add(new GameFile(target, url, size, md5));
        }
        if (files.isEmpty()) throw new IOException("Empty game file manifest");
        return files;
    }

    public static List<GameFile> selectTextureFiles(List<GameFile> manifest, String format) {
        if (format == null) return manifest;
        Set<String> paths = new HashSet<>();
        for (GameFile file : manifest) paths.add(file.target.getPath());

        List<GameFile> selected = new ArrayList<>();
        for (GameFile file : manifest) {
            String path = file.target.getPath();
            String name = file.target.getName();
            if (!name.contains("player") && !name.contains("menu") && !name.contains("samp")) {
                String selectedPath = path.replace(".dxt.", format).replace(".etc.", format)
                        .replace(".pvr.", format);
                if (!path.equals(selectedPath) && paths.contains(selectedPath)) continue;
            }
            selected.add(file);
        }
        return selected;
    }

    public static List<GameFile> verifyFiles(List<GameFile> manifest, Transfer transfer) throws IOException {
        List<GameFile> missing = new ArrayList<>();
        byte[] buffer = new byte[BUFFER_SIZE];
        for (GameFile file : manifest) {
            transfer.awaitRunning();
            if (!file.target.isFile() || file.target.length() != file.size) {
                missing.add(file);
            } else if (!file.md5.isEmpty()) {
                MessageDigest digest = newMd5();
                try (InputStream input = new FileInputStream(file.target)) {
                    int count;
                    while ((count = input.read(buffer)) != -1) {
                        transfer.awaitRunning();
                        digest.update(buffer, 0, count);
                    }
                }
                if (!file.md5.equals(hexDigest(digest))) missing.add(file);
            }
        }
        return missing;
    }

    public static void downloadFilesParallel(List<GameFile> files, Transfer transfer)
            throws IOException, InterruptedException {
        if (files.isEmpty()) return;
        ExecutorService workers = Executors.newFixedThreadPool(Math.min(WORKERS, files.size()));
        List<Callable<Void>> jobs = new ArrayList<>();
        for (GameFile file : files) {
            jobs.add(() -> {
                for (int attempt = 1; ; attempt++) {
                    try {
                        downloadFile(file, transfer);
                        return null;
                    } catch (IOException e) {
                        transfer.awaitRunning();
                        if (attempt == RETRIES) throw e;
                    }
                    Thread.sleep(1000L * attempt);
                }
            });
        }
        try {
            for (Future<Void> result : workers.invokeAll(jobs)) {
                try {
                    result.get();
                } catch (ExecutionException e) {
                    throw new IOException("Could not download game files", e.getCause());
                }
            }
        } finally {
            workers.shutdown();
        }
    }

    private static void downloadFile(GameFile file, Transfer transfer) throws IOException {
        transfer.awaitRunning();
        File parent = file.target.getParentFile();
        if (!parent.isDirectory() && !parent.mkdirs() && !parent.isDirectory()) {
            throw new IOException("Could not create " + parent);
        }

        File part = File.createTempFile(".glory-download-", ".part", parent);
        HttpURLConnection connection = null;
        long written = 0;
        boolean installed = false;
        try {
            connection = openConnection(file.url);
            MessageDigest digest = newMd5();
            try (InputStream input = responseBody(connection);
                 FileOutputStream output = new FileOutputStream(part)) {
                byte[] buffer = new byte[BUFFER_SIZE];
                int count;
                while ((count = input.read(buffer)) != -1) {
                    transfer.awaitRunning();
                    if (written + count > file.size) throw new IOException("File exceeds manifest size");
                    output.write(buffer, 0, count);
                    digest.update(buffer, 0, count);
                    written += count;
                    transfer.onBytesChanged(count);
                }
            }

            if (written != file.size || (!file.md5.isEmpty() && !file.md5.equals(hexDigest(digest)))) {
                throw new IOException("File verification failed: " + file.target.getName());
            }

            transfer.awaitRunning();
            Files.move(part.toPath(), file.target.toPath(), StandardCopyOption.ATOMIC_MOVE,
                    StandardCopyOption.REPLACE_EXISTING);
            installed = true;
        } finally {
            if (connection != null) connection.disconnect();
            if (!installed) {
                part.delete();
                transfer.onBytesChanged(-written);
            }
        }
    }

    private static HttpURLConnection openConnection(URL url) throws IOException {
        HttpURLConnection connection = (HttpURLConnection) url.openConnection();
        connection.setConnectTimeout(15000);
        connection.setReadTimeout(30000);
        connection.setRequestProperty("User-Agent", "GloryLauncher-GameDownloader");
        return connection;
    }

    private static InputStream responseBody(HttpURLConnection connection) throws IOException {
        int status = connection.getResponseCode();
        if (status != HttpURLConnection.HTTP_OK || !"https".equals(connection.getURL().getProtocol())) {
            throw new IOException("HTTP " + status + " for " + connection.getURL());
        }
        return connection.getInputStream();
    }

    private static MessageDigest newMd5() {
        try {
            return MessageDigest.getInstance("MD5");
        } catch (NoSuchAlgorithmException e) {
            throw new IllegalStateException(e);
        }
    }

    private static String hexDigest(MessageDigest digest) {
        StringBuilder hex = new StringBuilder(32);
        for (byte value : digest.digest()) {
            hex.append(Character.forDigit((value & 0xff) >>> 4, 16));
            hex.append(Character.forDigit(value & 0xf, 16));
        }
        return hex.toString();
    }
}
