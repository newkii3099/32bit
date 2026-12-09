package com.glory.launcher.util;

import android.app.Activity;
import android.app.Dialog;
import android.content.Context;
import android.graphics.Color;
import android.graphics.drawable.ColorDrawable;
import android.view.Gravity;
import android.view.ViewGroup;
import android.view.Window;
import android.widget.Button;
import android.widget.EditText;
import android.widget.LinearLayout;
import android.widget.TextView;
import android.widget.Toast;

import com.glory.game.R;
import com.glory.launcher.Preferences;



import java.nio.charset.StandardCharsets;

import es.dmoral.toasty.Toasty;

/**
 * Stores and edits the launcher nickname. The game settings are written at launch.
 */
public class NicknameHelper {

    public interface OnNicknameSavedListener {
        void onNicknameSaved(String newNickname);
    }

    public static class ValidationResult {
        public final boolean isValid;
        public final String errorMessage;

        public ValidationResult(boolean isValid, String errorMessage) {
            this.isValid = isValid;
            this.errorMessage = errorMessage;
        }
    }

    /**
     * Get currently saved nickname.
     */
    public static String getNickname(Context context) {
        if (context == null) return "";
        return Preferences.getString(context, Preferences.NICKNAME, "");
    }

    public static ValidationResult validateNickname(Context context, String nickname) {
        String trimmed = nickname == null ? "" : nickname.trim();
        if (trimmed.isEmpty()) {
            return new ValidationResult(false, context.getString(R.string.enterNik));
        }
        if (trimmed.codePointCount(0, trimmed.length()) < 3
                || trimmed.getBytes(StandardCharsets.UTF_8).length > 24) {
            return new ValidationResult(false, "ชื่อต้องมีอย่างน้อย 3 ตัวอักษรและไม่เกิน 24 ไบต์");
        }
        for (int i = 0; i < trimmed.length(); i++) {
            if (Character.isISOControl(trimmed.charAt(i))) {
                return new ValidationResult(false, "ชื่อตัวละครมีอักขระที่ใช้ไม่ได้");
            }
        }
        return new ValidationResult(true, null);
    }

    public static void saveNickname(Context context, String nickname) {
        Preferences.putString(context, Preferences.NICKNAME, nickname.trim());
    }

    /**
     * Show a clean dialog for editing the nickname.
     */
    public static void showEditNicknameDialog(Activity activity, OnNicknameSavedListener listener) {
        if (activity == null || activity.isFinishing()) return;

        Dialog dialog = new Dialog(activity);
        dialog.requestWindowFeature(Window.FEATURE_NO_TITLE);

        LinearLayout layout = new LinearLayout(activity);
        layout.setOrientation(LinearLayout.VERTICAL);
        layout.setPadding(48, 40, 48, 40);
        layout.setGravity(Gravity.CENTER_HORIZONTAL);
        layout.setBackgroundResource(R.drawable.card_translucent_bg);

        TextView title = new TextView(activity);
        title.setText("เปลี่ยนชื่อตัวละคร");
        title.setTextSize(18);
        title.setTextColor(Color.WHITE);
        title.setGravity(Gravity.CENTER);
        layout.addView(title);

        TextView subtitle = new TextView(activity);
        subtitle.setText("กรอกชื่อตัวละครที่จะใช้เข้าเกม");
        subtitle.setTextSize(13);
        subtitle.setTextColor(Color.parseColor("#B3B0C8"));
        subtitle.setGravity(Gravity.CENTER);
        subtitle.setPadding(0, 12, 0, 24);
        layout.addView(subtitle);

        EditText input = new EditText(activity);
        input.setText(getNickname(activity));
        input.setHint("ชื่อตัวละคร");
        input.setHintTextColor(Color.parseColor("#7A7395"));
        input.setTextColor(Color.WHITE);
        input.setTextSize(15);
        input.setBackgroundResource(R.drawable.edit_text_bg);
        input.setPadding(32, 24, 32, 24);
        input.setSingleLine(true);
        input.setGravity(Gravity.CENTER);
        layout.addView(input);

        LinearLayout btnLayout = new LinearLayout(activity);
        btnLayout.setOrientation(LinearLayout.HORIZONTAL);
        btnLayout.setGravity(Gravity.CENTER);
        btnLayout.setPadding(0, 32, 0, 0);

        Button btnCancel = new Button(activity);
        btnCancel.setText("ยกเลิก");
        btnCancel.setTextColor(Color.parseColor("#B3B0C8"));
        btnCancel.setBackgroundColor(Color.TRANSPARENT);
        btnCancel.setOnClickListener(v -> dialog.dismiss());
        btnLayout.addView(btnCancel);

        Button btnSave = new Button(activity);
        btnSave.setText("บันทึก");
        btnSave.setTextColor(Color.parseColor("#14091f"));
        btnSave.setBackgroundResource(R.drawable.btn_amber_selector);
        LinearLayout.LayoutParams saveParams = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.WRAP_CONTENT,
                ViewGroup.LayoutParams.WRAP_CONTENT
        );
        saveParams.setMarginStart(24);
        btnSave.setLayoutParams(saveParams);

        btnSave.setOnClickListener(v -> {
            String newNick = input.getText().toString().trim();
            ValidationResult result = validateNickname(activity, newNick);
            if (!result.isValid) {
                Toasty.warning(activity, result.errorMessage, Toast.LENGTH_SHORT).show();
                return;
            }

            saveNickname(activity, newNick);
            Toasty.success(activity, "บันทึกชื่อตัวละครเรียบร้อยแล้ว", Toast.LENGTH_SHORT).show();
            dialog.dismiss();

            if (listener != null) {
                listener.onNicknameSaved(newNick);
            }
        });

        btnLayout.addView(btnSave);
        layout.addView(btnLayout);

        dialog.setContentView(layout);
        if (dialog.getWindow() != null) {
            dialog.getWindow().setBackgroundDrawable(new ColorDrawable(Color.TRANSPARENT));
            dialog.getWindow().setLayout(
                    (int) (activity.getResources().getDisplayMetrics().widthPixels * 0.85),
                    ViewGroup.LayoutParams.WRAP_CONTENT
            );
        }
        dialog.show();
    }
}
