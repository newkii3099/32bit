package com.glory.launcher.activities;

import android.os.Bundle;
import android.view.KeyEvent;
import android.view.inputmethod.EditorInfo;
import android.widget.EditText;
import android.widget.Toast;

import androidx.appcompat.app.AppCompatActivity;

import com.glory.game.R;
import com.glory.launcher.util.GameLaunchHelper;
import com.glory.launcher.util.NicknameHelper;

import es.dmoral.toasty.Toasty;

public class StartActivity extends AppCompatActivity {
    @Override
    public void onCreate(Bundle bundle) {
        super.onCreate(bundle);
        setContentView(R.layout.activity_start);
        EditText nickname = findViewById(R.id.editTextTextPersonName);
        nickname.setText(NicknameHelper.getNickname(this));

        nickname.setOnEditorActionListener((view, actionId, event) -> {
            boolean submit = actionId == EditorInfo.IME_ACTION_SEARCH
                    || actionId == EditorInfo.IME_ACTION_DONE
                    || (event != null && event.getAction() == KeyEvent.ACTION_DOWN
                    && event.getKeyCode() == KeyEvent.KEYCODE_ENTER);
            if (submit) startGame(nickname);
            return submit;
        });
        findViewById(R.id.button_update).setOnClickListener(view -> startGame(nickname));
    }

    private void startGame(EditText input) {
        String nickname = input.getText().toString().trim();
        NicknameHelper.ValidationResult result = NicknameHelper.validateNickname(this, nickname);
        if (!result.isValid) {
            Toasty.warning(this, result.errorMessage, Toast.LENGTH_LONG).show();
            return;
        }

        NicknameHelper.saveNickname(this, nickname);
        GameLaunchHelper.executePlayFlow(this, input::setText);
    }
}
