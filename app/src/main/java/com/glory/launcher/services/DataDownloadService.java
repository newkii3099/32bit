package com.glory.launcher.services;

import android.app.Notification;
import android.app.NotificationChannel;
import android.app.NotificationManager;
import android.app.PendingIntent;
import android.app.Service;
import android.content.Context;
import android.content.Intent;
import android.content.pm.ServiceInfo;
import android.opengl.EGL14;
import android.opengl.EGLConfig;
import android.opengl.EGLContext;
import android.opengl.EGLDisplay;
import android.opengl.EGLSurface;
import android.opengl.GLES20;
import android.os.Build;
import android.os.Handler;
import android.os.IBinder;
import android.os.Looper;
import android.util.Log;

import androidx.annotation.Nullable;
import androidx.core.app.NotificationCompat;

import com.glory.game.R;
import com.glory.launcher.activities.DataDownloadActivity;
import com.glory.launcher.activities.MainActivity;
import com.glory.launcher.util.FastGameDownloader;

import java.io.File;
import java.io.IOException;
import java.io.InterruptedIOException;
import java.nio.file.Files;
import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

public class DataDownloadService extends Service {
    private static final String TAG = "DataDownloadService";
    private static final String CHANNEL_ID = "glory_data_sync_channel";
    private static final int NOTIFICATION_ID = 2026;

    private static final String ACTION_START = "com.glory.action.START_DOWNLOAD";
    private static final String ACTION_PAUSE = "com.glory.action.PAUSE_DOWNLOAD";
    private static final String ACTION_RESUME = "com.glory.action.RESUME_DOWNLOAD";
    private static final String ACTION_CANCEL = "com.glory.action.CANCEL_DOWNLOAD";

    public enum DownloadStep {
        IDLE, CHECKING_SPACE, DOWNLOADING, VERIFYING, COMPLETED, PAUSED, ERROR
    }

    public static class ProgressInfo {
        public final DownloadStep step;
        public final long bytesDownloaded;
        public final long totalBytes;
        public final int percent;
        public final double speedBytesPerSec;
        public final long etaSeconds;
        public final String statusText;

        ProgressInfo(DownloadStep step, long downloaded, long total, double speed, String text) {
            this.step = step;
            bytesDownloaded = downloaded;
            totalBytes = total;
            percent = step == DownloadStep.COMPLETED ? 100
                    : total > 0 ? (int) Math.min(100, downloaded * 100.0 / total) : 0;
            speedBytesPerSec = speed;
            etaSeconds = speed > 0 ? (long) ((total - downloaded) / speed) : 0;
            statusText = text;
        }
    }

    public interface DownloadListener {
        void onProgress(ProgressInfo info);
        void onComplete();
        void onError(String message);
    }

    // Service commands, progress state and listener callbacks run on the main thread.
    private static final List<DownloadListener> listeners = new ArrayList<>();
    private static ProgressInfo currentProgress = new ProgressInfo(DownloadStep.IDLE, 0, 0, 0, "");
    private static final ExecutorService downloadExecutor = Executors.newSingleThreadExecutor();

    private final Handler mainHandler = new Handler(Looper.getMainLooper());
    private DownloadJob currentJob;
    private NotificationManager notificationManager;

    public static void addListener(DownloadListener listener) {
        if (listeners.contains(listener)) return;
        listeners.add(listener);
        notifyListener(listener, currentProgress);
    }

    public static void removeListener(DownloadListener listener) {
        listeners.remove(listener);
    }

    public static boolean isIdle() {
        return currentProgress.step == DownloadStep.IDLE;
    }

    public static void start(Context context) {
        if (currentProgress.step == DownloadStep.ERROR || currentProgress.step == DownloadStep.COMPLETED) {
            currentProgress = new ProgressInfo(DownloadStep.IDLE, 0, 0, 0, "");
        }
        context.startForegroundService(new Intent(context, DataDownloadService.class).setAction(ACTION_START));
    }

    public static void pause(Context context) {
        context.startService(new Intent(context, DataDownloadService.class).setAction(ACTION_PAUSE));
    }

    public static void resume(Context context) {
        context.startService(new Intent(context, DataDownloadService.class).setAction(ACTION_RESUME));
    }

    public static void cancel(Context context) {
        context.startService(new Intent(context, DataDownloadService.class).setAction(ACTION_CANCEL));
    }

    @Override
    public void onCreate() {
        super.onCreate();
        notificationManager = (NotificationManager) getSystemService(NOTIFICATION_SERVICE);
        createNotificationChannel();
    }

    @Override
    public int onStartCommand(Intent intent, int flags, int startId) {
        if (intent == null) return START_NOT_STICKY;
        String action = intent.getAction();
        if (ACTION_START.equals(action)) {
            startForegroundNotification("กำลังเตรียมดาวน์โหลด...", 0);
            if (currentJob == null) {
                DownloadJob job = new DownloadJob(startId);
                currentJob = job;
                publish(job.progress);
                downloadExecutor.execute(() -> runDownload(job));
            } else {
                currentJob.startId = startId;
                updateNotification(currentProgress.statusText, currentProgress.percent);
            }
        } else if (currentJob == null) {
            stopSelf(startId);
        } else if (ACTION_CANCEL.equals(action)) {
            currentJob.cancel();
            currentJob = null;
            currentProgress = new ProgressInfo(DownloadStep.IDLE, 0, 0, 0, "");
            stopForeground(true);
            stopSelf(startId);
        } else {
            currentJob.startId = startId;
            if (ACTION_PAUSE.equals(action)) {
                currentJob.setPaused(true);
                publish(new ProgressInfo(DownloadStep.PAUSED, currentProgress.bytesDownloaded,
                        currentProgress.totalBytes, 0, "หยุดดาวน์โหลดชั่วคราว"));
            } else if (ACTION_RESUME.equals(action)) {
                currentJob.setPaused(false);
                publish(currentJob.progress);
            }
        }
        return START_NOT_STICKY;
    }

    private void runDownload(DownloadJob job) {
        try {
            File root = MainActivity.resolveGameDataDirectory(this);
            if (!root.isDirectory() && !root.mkdirs() && !root.isDirectory()) {
                throw new IOException("Could not create game data directory");
            }

            job.awaitRunning();
            File pending = new File(root, FastGameDownloader.INSTALL_PENDING);
            pending.createNewFile();
            List<FastGameDownloader.GameFile> manifest = FastGameDownloader.fetchManifest(this, root);
            manifest = FastGameDownloader.selectTextureFiles(manifest, detectTextureFormat());
            updateJob(job, DownloadStep.VERIFYING, "กำลังตรวจสอบไฟล์เกม...");
            List<FastGameDownloader.GameFile> missing = FastGameDownloader.verifyFiles(manifest, job);
            for (FastGameDownloader.GameFile file : missing) job.total += file.size;
            if (root.getUsableSpace() < job.total) {
                finishJob(job, DownloadStep.ERROR, "พื้นที่จัดเก็บข้อมูลไม่เพียงพอ");
                return;
            }

            updateJob(job, DownloadStep.DOWNLOADING, "กำลังดาวน์โหลดและตรวจสอบไฟล์เกม...");
            FastGameDownloader.downloadFilesParallel(missing, job);
            job.awaitRunning();
            if (!FastGameDownloader.areCriticalFilesPresent(root)) {
                finishJob(job, DownloadStep.ERROR, "ไฟล์หลักของเกมยังไม่ครบ");
                return;
            }
            Files.deleteIfExists(pending.toPath());
            finishJob(job, DownloadStep.COMPLETED, "ติดตั้งข้อมูลเกมเสร็จสมบูรณ์แล้ว");
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
            finishJob(job, DownloadStep.ERROR, "การดาวน์โหลดหยุดลง กรุณาลองใหม่");
        } catch (IOException | RuntimeException e) {
            if (!job.cancelled) {
                Log.e(TAG, "Game data download failed", e);
                finishJob(job, DownloadStep.ERROR, "ดาวน์โหลดหรือตรวจสอบไฟล์ไม่สำเร็จ กรุณาลองใหม่");
            }
        }
    }

    private static String detectTextureFormat() {
        EGLDisplay display = EGL14.eglGetDisplay(EGL14.EGL_DEFAULT_DISPLAY);
        int[] version = new int[2];
        if (display == EGL14.EGL_NO_DISPLAY || !EGL14.eglInitialize(display, version, 0, version, 1)) {
            return null;
        }

        EGLContext context = EGL14.EGL_NO_CONTEXT;
        EGLSurface surface = EGL14.EGL_NO_SURFACE;
        try {
            int[] attributes = {EGL14.EGL_RENDERABLE_TYPE, EGL14.EGL_OPENGL_ES2_BIT,
                    EGL14.EGL_SURFACE_TYPE, EGL14.EGL_PBUFFER_BIT, EGL14.EGL_NONE};
            EGLConfig[] configs = new EGLConfig[1];
            int[] count = new int[1];
            if (!EGL14.eglChooseConfig(display, attributes, 0, configs, 0, 1, count, 0)
                    || count[0] == 0) return null;

            context = EGL14.eglCreateContext(display, configs[0], EGL14.EGL_NO_CONTEXT,
                    new int[] {EGL14.EGL_CONTEXT_CLIENT_VERSION, 2, EGL14.EGL_NONE}, 0);
            surface = EGL14.eglCreatePbufferSurface(display, configs[0],
                    new int[] {EGL14.EGL_WIDTH, 1, EGL14.EGL_HEIGHT, 1, EGL14.EGL_NONE}, 0);
            if (context == EGL14.EGL_NO_CONTEXT || surface == EGL14.EGL_NO_SURFACE
                    || !EGL14.eglMakeCurrent(display, surface, surface, context)) return null;

            String extensions = GLES20.glGetString(GLES20.GL_EXTENSIONS);
            if (extensions == null) return null;
            if (extensions.contains("GL_IMG_texture_compression_pvrtc")) return ".pvr.";
            if (extensions.contains("GL_EXT_texture_compression_dxt1")
                    || extensions.contains("GL_EXT_texture_compression_s3tc")
                    || extensions.contains("GL_AMD_compressed_ATC_texture")) return ".dxt.";
            return ".etc.";
        } finally {
            EGL14.eglMakeCurrent(display, EGL14.EGL_NO_SURFACE, EGL14.EGL_NO_SURFACE, EGL14.EGL_NO_CONTEXT);
            if (surface != EGL14.EGL_NO_SURFACE) EGL14.eglDestroySurface(display, surface);
            if (context != EGL14.EGL_NO_CONTEXT) EGL14.eglDestroyContext(display, context);
            EGL14.eglTerminate(display);
        }
    }

    private void updateJob(DownloadJob job, DownloadStep step, String status) {
        job.progress = new ProgressInfo(step, job.downloaded, job.total, 0, status);
        mainHandler.post(() -> {
            if (job == currentJob && !job.paused) publish(job.progress);
        });
    }

    private void finishJob(DownloadJob job, DownloadStep step, String status) {
        mainHandler.post(() -> {
            if (job != currentJob) return;
            publish(new ProgressInfo(step, job.downloaded, job.total, 0, status));
            currentJob = null;
            stopForeground(true);
            stopSelf(job.startId);
        });
    }

    private void publish(ProgressInfo info) {
        currentProgress = info;
        updateNotification(info.statusText, info.percent);
        for (DownloadListener listener : new ArrayList<>(listeners)) notifyListener(listener, info);
    }

    private static void notifyListener(DownloadListener listener, ProgressInfo progress) {
        listener.onProgress(progress);
        if (progress.step == DownloadStep.COMPLETED) listener.onComplete();
        if (progress.step == DownloadStep.ERROR) listener.onError(progress.statusText);
    }

    private final class DownloadJob implements FastGameDownloader.Transfer {
        int startId;
        volatile boolean paused;
        volatile boolean cancelled;
        volatile long downloaded;
        volatile long total;
        volatile ProgressInfo progress = new ProgressInfo(DownloadStep.CHECKING_SPACE, 0, 0, 0,
                "กำลังโหลดรายการไฟล์เกม...");
        private long lastUpdateMs = android.os.SystemClock.elapsedRealtime();
        private long bytesAtLastUpdate;

        DownloadJob(int startId) {
            this.startId = startId;
        }

        synchronized void setPaused(boolean value) {
            paused = value;
            lastUpdateMs = android.os.SystemClock.elapsedRealtime();
            bytesAtLastUpdate = downloaded;
            notifyAll();
        }

        synchronized void cancel() {
            cancelled = true;
            notifyAll();
        }

        @Override
        public synchronized void awaitRunning() throws InterruptedIOException {
            while (paused && !cancelled) {
                try {
                    wait();
                } catch (InterruptedException e) {
                    Thread.currentThread().interrupt();
                    throw new InterruptedIOException("Download interrupted");
                }
            }
            if (cancelled || Thread.currentThread().isInterrupted()) {
                throw new InterruptedIOException("Download cancelled");
            }
        }

        @Override
        public synchronized void onBytesChanged(long delta) {
            downloaded += delta;
            long now = android.os.SystemClock.elapsedRealtime();
            if (cancelled || paused || now - lastUpdateMs < 300) return;
            double speed = Math.max(0, 1000.0 * (downloaded - bytesAtLastUpdate) / (now - lastUpdateMs));
            bytesAtLastUpdate = downloaded;
            lastUpdateMs = now;
            progress = new ProgressInfo(DownloadStep.DOWNLOADING, downloaded, total, speed,
                    "กำลังดาวน์โหลดและตรวจสอบไฟล์เกม...");
            mainHandler.post(() -> {
                if (this == currentJob && !paused) publish(progress);
            });
        }
    }

    private void createNotificationChannel() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            NotificationChannel channel = new NotificationChannel(
                    CHANNEL_ID,
                    "ดาวน์โหลดข้อมูลเกม",
                    NotificationManager.IMPORTANCE_LOW
            );
            channel.setDescription("การแจ้งเตือนความคืบหน้าการดาวน์โหลดและติดตั้งข้อมูลเกม");
            if (notificationManager != null) {
                notificationManager.createNotificationChannel(channel);
            }
        }
    }

    private void startForegroundNotification(String text, int progress) {
        Notification notification = buildNotification(text, progress);
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            startForeground(NOTIFICATION_ID, notification, ServiceInfo.FOREGROUND_SERVICE_TYPE_DATA_SYNC);
        } else {
            startForeground(NOTIFICATION_ID, notification);
        }
    }

    private void updateNotification(String text, int progress) {
        if (notificationManager != null) {
            notificationManager.notify(NOTIFICATION_ID, buildNotification(text, progress));
        }
    }

    private Notification buildNotification(String text, int progress) {
        Intent intent = new Intent(this, DataDownloadActivity.class);
        PendingIntent pi = PendingIntent.getActivity(this, 0, intent,
                Build.VERSION.SDK_INT >= Build.VERSION_CODES.M ? PendingIntent.FLAG_IMMUTABLE : 0);

        return new NotificationCompat.Builder(this, CHANNEL_ID)
                .setContentTitle("ดาวน์โหลดข้อมูลเกม")
                .setContentText(text)
                .setSmallIcon(R.drawable.ic_baseline_notifications_24)
                .setProgress(100, progress, progress == 0)
                .setOngoing(true)
                .setContentIntent(pi)
                .build();
    }

    @Nullable
    @Override
    public IBinder onBind(Intent intent) {
        return null;
    }

    @Override
    public void onDestroy() {
        if (currentJob != null) {
            currentJob.cancel();
            currentProgress = new ProgressInfo(DownloadStep.IDLE, 0, 0, 0, "");
            currentJob = null;
        }
        super.onDestroy();
    }
}
