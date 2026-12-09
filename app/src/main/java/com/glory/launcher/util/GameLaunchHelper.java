package com.glory.launcher.util;

import android.app.Activity;
import android.content.Intent;
import android.util.Log;
import android.widget.Toast;

import java.io.File;
import java.io.IOException;

import com.glory.Utils;
import com.glory.game.BuildConfig;
import com.glory.launcher.activities.DataDownloadActivity;
import com.glory.launcher.activities.ForceUpdateActivity;
import com.glory.launcher.activities.MainActivity;
import com.glory.launcher.network.ManifestManager;
import com.glory.launcher.network.model.LauncherManifest;

import es.dmoral.toasty.Toasty;

public class GameLaunchHelper {

    private static final String TAG = "GameLaunchHelper";

    public interface OnNicknameUpdatedListener {
        void onNicknameUpdated(String newNickname);
    }

    public static void executePlayFlow(Activity activity, OnNicknameUpdatedListener nickListener) {
        if (activity == null || activity.isFinishing()) return;

        LauncherManifest manifest = ManifestManager.getInstance().getManifest(activity);
        if (manifest != null && manifest.getLauncher() != null) {
            int remoteVerCode = manifest.getLauncher().getVersionCode();
            int currentVerCode = BuildConfig.VERSION_CODE;
            if (remoteVerCode > 0 && remoteVerCode != currentVerCode) {
                if (BuildConfig.DEBUG) {
                    Log.i(TAG, "Forced update check (DEBUG build, not blocking): " + remoteVerCode + " vs " + currentVerCode);
                } else {
                    Intent updateIntent = new Intent(activity, ForceUpdateActivity.class);
                    updateIntent.putExtra(ForceUpdateActivity.EXTRA_APK_URL, manifest.getLauncher().getApkUrl());
                    updateIntent.putExtra(ForceUpdateActivity.EXTRA_REMOTE_VERSION_NAME, manifest.getLauncher().getVersionName());
                    updateIntent.putExtra(ForceUpdateActivity.EXTRA_REMOTE_VERSION_CODE, remoteVerCode);
                    updateIntent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK | Intent.FLAG_ACTIVITY_CLEAR_TASK);
                    activity.startActivity(updateIntent);
                    activity.finish();
                    return;
                }
            }
        }

        String nickname = NicknameHelper.getNickname(activity);
        if (!NicknameHelper.validateNickname(activity, nickname).isValid) {
            NicknameHelper.showEditNicknameDialog(activity, newNickname -> {
                if (nickListener != null) nickListener.onNicknameUpdated(newNickname);
                executePlayFlow(activity, nickListener);
            });
            return;
        }

        File gameDir = MainActivity.resolveGameDataDirectory(activity);
        if (!FastGameDownloader.isReadyToPlay(gameDir)) {
            Intent download = new Intent(activity, DataDownloadActivity.class);
            download.putExtra(DataDownloadActivity.EXTRA_LAUNCH_AFTER_DOWNLOAD, true);
            activity.startActivity(download);
            return;
        }

        try {
            Utils.launchGame(activity, gameDir, nickname.trim());
            if (activity instanceof DataDownloadActivity) activity.finish();
        } catch (IOException e) {
            Log.e(TAG, "Could not save player settings", e);
            Toasty.error(activity, "บันทึกการตั้งค่าเกมไม่ได้ กรุณาตรวจสอบสิทธิ์พื้นที่จัดเก็บ",
                    Toast.LENGTH_LONG).show();
        }
    }
}
