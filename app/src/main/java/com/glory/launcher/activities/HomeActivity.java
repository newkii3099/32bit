package com.glory.launcher.activities;

import android.app.Activity;
import android.content.Context;
import android.content.Intent;
import android.content.SharedPreferences;
import android.os.Build;
import android.os.Bundle;
import android.os.Environment;
import android.os.Handler;
import android.os.Looper;
import android.util.Log;
import android.view.View;
import android.view.Window;
import android.view.WindowManager;
import android.view.inputmethod.InputMethodManager;
import android.widget.EditText;
import android.widget.ImageView;
import android.widget.Toast;
import android.net.Uri;
import androidx.core.content.FileProvider;

import androidx.appcompat.app.AppCompatActivity;
import androidx.constraintlayout.widget.ConstraintLayout;

import com.glory.game.R;
import com.glory.game.SAMP;
import com.glory.game.ui.LoadingScreen;
import com.glory.launcher.api.API;
import com.glory.launcher.util.GameLaunchHelper;
import com.glory.launcher.util.NicknameHelper;
import com.google.firebase.analytics.FirebaseAnalytics;

import org.ini4j.Wini;

import java.io.File;
import java.io.IOException;

public class HomeActivity extends AppCompatActivity {
    private static final String TAG = "HomeActivity";
    private Handler handler = new Handler(Looper.getMainLooper());
    private FirebaseAnalytics mFirebaseAnalytics;

    private EditText nicknameEditText;
    private ConstraintLayout donateButton, logButton, playButton;
    private ImageView telegramButton, vkButton, webButton;

    private LoadingScreen loadingScreen;

    private boolean isHudShown = false;
    private boolean isGameLaunched = false;
    private boolean isLoadingScreenShown = false;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);

        Log.d(TAG, "onCreate started");

        try {
            setTheme(R.style.Theme_AppCompat_Light_NoActionBar_FullScreen);

            setFullScreenMode();

            setContentView(R.layout.launcher_home_activity);

            Log.d(TAG, "ContentView set");

            initFirebaseAnalytics();

            initLoadingScreen();

            initViews();

            setupClickListeners();

            loadNickname();

            if (isFromGameReturn()) {
                checkHudStatus();
            }


            Log.d(TAG, "onCreate completed successfully");

        } catch (Exception e) {
            Log.e(TAG, "Critical error in onCreate: " + e.getMessage(), e);
            Toast.makeText(this, "ไม่สามารถเปิดแอปได้", Toast.LENGTH_LONG).show();
            finishAffinity();
        }
    }

    private boolean isFromGameReturn() {
        SharedPreferences prefs = getSharedPreferences("game_prefs", Context.MODE_PRIVATE);
        boolean fromGame = prefs.getBoolean("from_game_return", false);
        if (fromGame) {
            prefs.edit().remove("from_game_return").apply();
        }
        return fromGame;
    }

    private void initFirebaseAnalytics() {
        try {
            mFirebaseAnalytics = FirebaseAnalytics.getInstance(this);
            if (mFirebaseAnalytics != null) {
                trackAppOpen();
            } else {
                Log.w(TAG, "FirebaseAnalytics is null");
            }
        } catch (Exception e) {
            Log.e(TAG, "Error getting FirebaseAnalytics: " + e.getMessage());
            mFirebaseAnalytics = null;
        }
    }

    private void initLoadingScreen() {
        try {
            loadingScreen = new LoadingScreen(this);
        } catch (Exception e) {
            Log.e(TAG, "Error creating LoadingScreen: " + e.getMessage());
            loadingScreen = null;
        }
    }

    private void setFullScreenMode() {
        try {
            Window window = getWindow();

            if (getSupportActionBar() != null) {
                getSupportActionBar().hide();
            }

            window.setFlags(
                    WindowManager.LayoutParams.FLAG_FULLSCREEN,
                    WindowManager.LayoutParams.FLAG_FULLSCREEN
            );

            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
                window.setDecorFitsSystemWindows(false);

                window.setStatusBarColor(android.graphics.Color.TRANSPARENT);
                window.setNavigationBarColor(android.graphics.Color.TRANSPARENT);

                window.getInsetsController().hide(
                        android.view.WindowInsets.Type.statusBars() |
                                android.view.WindowInsets.Type.navigationBars()
                );

                window.getInsetsController().setSystemBarsBehavior(
                        android.view.WindowInsetsController.BEHAVIOR_SHOW_TRANSIENT_BARS_BY_SWIPE
                );

            } else {
                View decorView = window.getDecorView();
                int uiOptions = View.SYSTEM_UI_FLAG_LAYOUT_STABLE
                        | View.SYSTEM_UI_FLAG_LAYOUT_HIDE_NAVIGATION
                        | View.SYSTEM_UI_FLAG_LAYOUT_FULLSCREEN
                        | View.SYSTEM_UI_FLAG_HIDE_NAVIGATION
                        | View.SYSTEM_UI_FLAG_FULLSCREEN
                        | View.SYSTEM_UI_FLAG_IMMERSIVE_STICKY;

                decorView.setSystemUiVisibility(uiOptions);

                window.setStatusBarColor(android.graphics.Color.TRANSPARENT);
                window.setNavigationBarColor(android.graphics.Color.TRANSPARENT);

                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
                    WindowManager.LayoutParams params = window.getAttributes();
                    params.layoutInDisplayCutoutMode = WindowManager.LayoutParams.LAYOUT_IN_DISPLAY_CUTOUT_MODE_SHORT_EDGES;
                    window.setAttributes(params);
                }
            }

            window.addFlags(WindowManager.LayoutParams.FLAG_LAYOUT_NO_LIMITS);

        } catch (Exception e) {
            Log.e(TAG, "Error in setFullScreenMode: " + e.getMessage());
        }
    }

    @Override
    public void onWindowFocusChanged(boolean hasFocus) {
        super.onWindowFocusChanged(hasFocus);
        if (hasFocus) {
            try {
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
                    getWindow().getInsetsController().hide(
                            android.view.WindowInsets.Type.statusBars() |
                                    android.view.WindowInsets.Type.navigationBars()
                    );
                } else {
                    View decorView = getWindow().getDecorView();
                    int uiOptions = View.SYSTEM_UI_FLAG_LAYOUT_STABLE
                            | View.SYSTEM_UI_FLAG_LAYOUT_HIDE_NAVIGATION
                            | View.SYSTEM_UI_FLAG_LAYOUT_FULLSCREEN
                            | View.SYSTEM_UI_FLAG_HIDE_NAVIGATION
                            | View.SYSTEM_UI_FLAG_FULLSCREEN
                            | View.SYSTEM_UI_FLAG_IMMERSIVE_STICKY;

                    decorView.setSystemUiVisibility(uiOptions);
                }
            } catch (Exception e) {
                Log.e(TAG, "Error in onWindowFocusChanged: " + e.getMessage());
            }
        }
    }

    public void onHudShown() {
        Log.d(TAG, "HUD shown callback received");
        isHudShown = true;

        try {
            if (loadingScreen != null && loadingScreen.isVisible()) {
                handler.postDelayed(new Runnable() {
                    @Override
                    public void run() {
                        try {
                            loadingScreen.hide();
                        } catch (Exception e) {
                            Log.e(TAG, "Error hiding loading screen: " + e.getMessage());
                        }
                    }
                }, 500);
            } else {
                handler.postDelayed(new Runnable() {
                    @Override
                    public void run() {
                        finish();
                    }
                }, 1000);
            }
        } catch (Exception e) {
            Log.e(TAG, "Error in onHudShown: " + e.getMessage());
        }
    }

    private void checkHudStatus() {
        try {
            SharedPreferences prefs = getSharedPreferences("game_prefs", Context.MODE_PRIVATE);
            if (prefs.getBoolean("hud_shown", false)) {
                Log.d(TAG, "HUD status checked - HUD was shown");
                prefs.edit().remove("hud_shown").apply();
                onHudShown();
            }
        } catch (Exception e) {
            Log.e(TAG, "Error in checkHudStatus: " + e.getMessage());
        }
    }

    private void trackAppOpen() {
        if (mFirebaseAnalytics == null) {
            Log.w(TAG, "FirebaseAnalytics is null, skipping app open event");
            return;
        }

        try {
            Bundle bundle = new Bundle();
            bundle.putString(FirebaseAnalytics.Param.SCREEN_NAME, "HomeActivity");
            bundle.putString(FirebaseAnalytics.Param.SCREEN_CLASS, "HomeActivity");
            mFirebaseAnalytics.logEvent(FirebaseAnalytics.Event.APP_OPEN, bundle);
            Log.d(TAG, "App open event logged");
        } catch (Exception e) {
            Log.e(TAG, "Error logging app open: " + e.getMessage());
        }
    }

    private void trackButtonClick(String buttonName) {
        if (mFirebaseAnalytics == null) {
            Log.w(TAG, "FirebaseAnalytics is null, skipping button click event");
            return;
        }

        try {
            Bundle bundle = new Bundle();
            bundle.putString("button_name", buttonName);
            bundle.putString("screen", "HomeActivity");
            mFirebaseAnalytics.logEvent("button_click", bundle);
            Log.d(TAG, "Button click: " + buttonName);
        } catch (Exception e) {
            Log.e(TAG, "Error logging button click: " + e.getMessage());
        }
    }

    private void trackGameLaunch() {
        if (mFirebaseAnalytics == null) {
            Log.w(TAG, "FirebaseAnalytics is null, skipping game launch event");
            return;
        }

        try {
            Bundle bundle = new Bundle();
            bundle.putBoolean("cache_installed", isCacheInstalled());
            mFirebaseAnalytics.logEvent("game_launch", bundle);
            Log.d(TAG, "Game launch event logged");
        } catch (Exception e) {
            Log.e(TAG, "Error logging game launch: " + e.getMessage());
        }
    }

    private void initViews() {
        try {
            nicknameEditText = findViewById(R.id.name);
            donateButton = findViewById(R.id.donate_btn);
            logButton = findViewById(R.id.log_btn);
            playButton = findViewById(R.id.play_btn);
            telegramButton = findViewById(R.id.tg_btn);
            vkButton = findViewById(R.id.vk_btn);
            webButton = findViewById(R.id.web_btn);

            if (nicknameEditText == null) Log.w(TAG, "nicknameEditText not found");
            if (donateButton == null) Log.w(TAG, "donateButton not found");
            if (logButton == null) Log.w(TAG, "logButton not found");
            if (playButton == null) Log.w(TAG, "playButton not found");
            if (telegramButton == null) Log.w(TAG, "telegramButton not found");
            if (vkButton == null) Log.w(TAG, "vkButton not found");
            if (webButton == null) Log.w(TAG, "webButton not found");

        } catch (Exception e) {
            Log.e(TAG, "Error in initViews: " + e.getMessage());
            Toast.makeText(this, "ไม่สามารถโหลดหน้าจออินเทอร์เฟซได้", Toast.LENGTH_SHORT).show();
        }
    }

    private void loadNickname() {
        String nickname = NicknameHelper.getNickname(this);
        if (nickname.isEmpty()) {
            File settings = new File(MainActivity.resolveGameDataDirectory(this), "SAMP/settings.ini");
            if (settings.isFile()) {
                try {
                    nickname = new Wini(settings).get("client", "name");
                } catch (IOException e) {
                    Log.w(TAG, "Could not load saved nickname", e);
                }
            }
        }
        nicknameEditText.setText(nickname);
    }

    private boolean isCacheInstalled() {
        return MainActivity.evaluateGameDataStatus(this) == MainActivity.GameDataStatus.COMPLETE;
    }

    private void setupClickListeners() {
        try {
            if (playButton != null) {
                playButton.setOnClickListener(new View.OnClickListener() {
                    @Override
                    public void onClick(View v) {
                        handlePlayButtonClick();
                    }
                });
            }

            if (donateButton != null) {
                donateButton.setOnClickListener(new View.OnClickListener() {
                    @Override
                    public void onClick(View v) {
                        handleDonateButtonClick(v);
                    }
                });
            }

            if (logButton != null) {
                logButton.setOnClickListener(new View.OnClickListener() {
                    @Override
                    public void onClick(View v) {
                        handleLogButtonClick(v);
                    }
                });
            }

            if (telegramButton != null) {
                telegramButton.setOnClickListener(new View.OnClickListener() {
                    @Override
                    public void onClick(View v) {
                        handleSocialButtonClick(v, API.Social.TELEGRAM, "telegram_button");
                    }
                });
            }

            if (vkButton != null) {
                vkButton.setOnClickListener(new View.OnClickListener() {
                    @Override
                    public void onClick(View v) {
                        handleSocialButtonClick(v, API.Social.VK, "vk_button");
                    }
                });
            }

            if (webButton != null) {
                webButton.setOnClickListener(new View.OnClickListener() {
                    @Override
                    public void onClick(View v) {
                        handleSocialButtonClick(v, API.Social.WEBSITE, "web_button");
                    }
                });
            }
        } catch (Exception e) {
            Log.e(TAG, "Error setting up click listeners: " + e.getMessage());
        }
    }

    private void handlePlayButtonClick() {
        try {
            trackButtonClick("play_button");

            String nickname = nicknameEditText.getText().toString().trim();
            NicknameHelper.saveNickname(this, nickname);
            hideKeyboard(this);
            trackGameLaunch();
            GameLaunchHelper.executePlayFlow(this, nicknameEditText::setText);
        } catch (Exception e) {
            Log.e(TAG, "Error in play button click: " + e.getMessage());
            Toast.makeText(this, "เกิดข้อผิดพลาดในการเปิดเกม", Toast.LENGTH_SHORT).show();
        }
    }

    private void handleDonateButtonClick(View v) {
        try {
            trackButtonClick("donate_button");
            animateButtonClick(v);

            Intent browserIntent = new Intent(Intent.ACTION_VIEW, Uri.parse(API.Social.DONATE_URL));
            if (browserIntent.resolveActivity(getPackageManager()) != null) {
                startActivity(browserIntent);
            } else {
                Toast.makeText(this, "ไม่พบเบราว์เซอร์สำหรับเปิดลิงก์", Toast.LENGTH_SHORT).show();
            }
        } catch (Exception e) {
            Log.e(TAG, "Error in donate button click: " + e.getMessage());
        }
    }

    private void handleLogButtonClick(View v) {
        try {
            trackButtonClick("log_button");
            animateButtonClick(v);
            sendLogFile();
        } catch (Exception e) {
            Log.e(TAG, "Error in log button click: " + e.getMessage());
        }
    }

    private void handleSocialButtonClick(View v, String url, String buttonName) {
        try {
            trackButtonClick(buttonName);
            animateButtonClick(v);

            Intent link = new Intent(Intent.ACTION_VIEW, Uri.parse(url));
            if (link.resolveActivity(getPackageManager()) != null) {
                startActivity(link);
            } else {
                Toast.makeText(this, "ไม่พบแอปสำหรับเปิดลิงก์", Toast.LENGTH_SHORT).show();
            }
        } catch (Exception e) {
            Log.e(TAG, "Error in social button click: " + e.getMessage());
        }
    }

    private void animateButtonClick(View v) {
        v.animate()
                .scaleX(0.9f)
                .scaleY(0.9f)
                .setDuration(100)
                .withEndAction(new Runnable() {
                    @Override
                    public void run() {
                        v.animate()
                                .scaleX(1f)
                                .scaleY(1f)
                                .setDuration(100)
                                .start();
                    }
                })
                .start();
    }

    private void sendLogFile() {
        try {
            File externalDir = getExternalFilesDir(null);
            if (externalDir == null) {
                Toast.makeText(this, "ไม่สามารถเข้าถึงพื้นที่จัดเก็บภายนอกได้", Toast.LENGTH_SHORT).show();
                return;
            }

            File logFile = new File(externalDir, "logcat.txt");

            if (!logFile.exists()) {
                Toast.makeText(this, "ไม่พบไฟล์ logcat.txt", Toast.LENGTH_SHORT).show();
                return;
            }

            if (logFile.length() == 0) {
                Toast.makeText(this, "ไฟล์ logcat.txt ว่างเปล่า", Toast.LENGTH_SHORT).show();
                return;
            }

            Uri fileUri = FileProvider.getUriForFile(
                    this,
                    getPackageName() + ".fileprovider",
                    logFile
            );

            Intent shareIntent = new Intent(Intent.ACTION_SEND);
            shareIntent.setType("text/plain");
            shareIntent.putExtra(Intent.EXTRA_STREAM, fileUri);
            shareIntent.putExtra(Intent.EXTRA_SUBJECT, "SAMP Log File");
            shareIntent.putExtra(Intent.EXTRA_TEXT, "ไฟล์บันทึกการทำงานของเกม (log)");
            shareIntent.addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION);

            Intent chooserIntent = Intent.createChooser(shareIntent, "ส่งไฟล์ logcat.txt ผ่าน:");

            if (chooserIntent.resolveActivity(getPackageManager()) != null) {
                startActivity(chooserIntent);
            } else {
            Toast.makeText(this, "ไม่พบแอปสำหรับส่งไฟล์", Toast.LENGTH_SHORT).show();
            }

        } catch (Exception e) {
            Log.e(TAG, "Error sending log file: " + e.getMessage());
            Toast.makeText(this, "เกิดข้อผิดพลาดในการส่งไฟล์บันทึก", Toast.LENGTH_SHORT).show();
        }
    }

    public static void hideKeyboard(Activity activity) {
        try {
            InputMethodManager inputManager = (InputMethodManager) activity
                    .getSystemService(Context.INPUT_METHOD_SERVICE);

            View currentFocusedView = activity.getCurrentFocus();
            if (currentFocusedView != null) {
                inputManager.hideSoftInputFromWindow(currentFocusedView.getWindowToken(),
                        InputMethodManager.HIDE_NOT_ALWAYS);
            }
        } catch (Exception e) {
            Log.e(TAG, "Error hiding keyboard: " + e.getMessage());
        }
    }

    @Override
    protected void onDestroy() {
        super.onDestroy();
        try {
            handler.removeCallbacksAndMessages(null);
            if (loadingScreen != null) {
                loadingScreen.destroy();
            }
        } catch (Exception e) {
            Log.e(TAG, "Error in onDestroy: " + e.getMessage());
        }
    }
}
