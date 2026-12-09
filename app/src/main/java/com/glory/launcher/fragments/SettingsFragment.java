package com.glory.launcher.fragments;


import android.content.Intent;
import android.net.Uri;
import android.os.Bundle;
import android.text.Html;
import android.view.KeyEvent;
import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;
import android.view.inputmethod.EditorInfo;
import android.widget.Button;
import android.widget.EditText;
import android.widget.ImageView;
import android.widget.TextView;
import android.widget.Toast;
import android.widget.ToggleButton;

import androidx.fragment.app.Fragment;
import androidx.fragment.app.FragmentTransaction;

import com.glory.App;
import com.glory.game.R;
import com.glory.launcher.Preferences;
import com.glory.launcher.activities.DataDownloadActivity;
import com.glory.launcher.network.Links;
import com.glory.launcher.util.NicknameHelper;
import com.glory.launcher.activities.MainActivity;



import es.dmoral.toasty.Toasty;

public class SettingsFragment extends Fragment
{
	private EditText nickName;
	private EditText nickIp;

	private EditText nickport;
	private Button repairGame, btnVK, btnYT, btnDiscord;
	private ToggleButton btnNotifications;
	private TextView whoDeveloped;
	@Override
	public View onCreateView(LayoutInflater inflater, ViewGroup container, Bundle savedInstanceState) {
		View view;
		view = inflater.inflate(R.layout.fragment_settings, container, false);
		nickName = view.findViewById(R.id.editTextTextNickName);
		nickIp = view.findViewById(R.id.editTextTextIP);
		nickport = view.findViewById(R.id.editTextTextPort);
		repairGame = view.findViewById(R.id.repairGame);
		btnNotifications = view.findViewById(R.id.switch1);
	//	btnFpsCounter = view.findViewById(R.id.switch2);
		btnVK = view.findViewById(R.id.button_vk);
		btnYT = view.findViewById(R.id.button_yt);
		btnDiscord = view.findViewById(R.id.button_discord);
		whoDeveloped = view.findViewById(R.id.textView18);
		((ImageView) view.findViewById(R.id.back))
				.setOnClickListener(
						new View.OnClickListener() {
							public void onClick(View v) {

								startActivity(new Intent(getActivity(), MainActivity.class));
							}
						});
		// Ð²Ð²Ð¾Ð´ Ð½Ð¸ÐºÐ°
        nickName.setText(NicknameHelper.getNickname(requireContext()));
        nickName.setOnEditorActionListener((v, actionId, event) -> {
            boolean submit = actionId == EditorInfo.IME_ACTION_SEARCH
                    || actionId == EditorInfo.IME_ACTION_DONE
                    || (event != null && event.getAction() == KeyEvent.ACTION_DOWN
                    && event.getKeyCode() == KeyEvent.KEYCODE_ENTER);
            if (!submit) return false;
            String nickname = nickName.getText().toString().trim();
            NicknameHelper.ValidationResult result = NicknameHelper.validateNickname(requireContext(), nickname);
            if (!result.isValid) {
                Toasty.warning(requireContext(), result.errorMessage, Toast.LENGTH_LONG).show();
                return true;
            }
            NicknameHelper.saveNickname(requireContext(), nickname);
            Toasty.success(requireContext(), "บันทึกชื่อตัวละครแล้ว: " + nickname).show();
            return true;
        });

        nickIp.setText(Links.SERVER_HOST);
        nickIp.setEnabled(false);
        nickport.setText(Integer.toString(Links.SERVER_PORT));
        nickport.setEnabled(false);
        repairGame.setOnClickListener(v -> startActivity(new Intent(requireContext(), DataDownloadActivity.class)));

		btnNotifications.setChecked(Preferences.getBoolean(getActivity(), Preferences.NOTIFICATION, true));
		btnNotifications.setOnCheckedChangeListener((compoundButton, b) -> Preferences.putBoolean(getActivity(), Preferences.NOTIFICATION, b));
		//
		/*	btnFpsCounter.setChecked(false);
		File f = new File(GAME_PATH+"SAMP/settings.ini");
		if(f.exists()) {
			Wini w = null;
			try {
				w = new Wini(f);
				Integer fps = new Integer(w.get("gui", "fpscounter"));
				if(fps == 1) {
					btnFpsCounter.setChecked(true);
				}
				w.store();
			} catch (IOException e) {
                    Utils.writeLog(getActivity(), 'e', "ข้อผิดพลาด: " + e.getMessage());
			}
		}

		btnFpsCounter.setOnCheckedChangeListener(new CompoundButton.OnCheckedChangeListener() {
			@Override
			public void onCheckedChanged(CompoundButton compoundButton, boolean b) {
				Wini w = null;
				try {
					w = new Wini(f);
					if(b) {
						w.put("gui", "fpscounter", 1);
					} else w.put("gui", "fpscounter", 0);
					w.store();
				} catch (IOException e) {
                    Utils.writeLog(getActivity(), 'e', "ข้อผิดพลาด: " + e.getMessage());
				}
			}
		});*/
		// ÐºÑ‚Ð¾ Ñ€Ð°Ð·Ñ€Ð°Ð±Ð¾Ñ‚Ð°Ð»
		whoDeveloped.setOnClickListener(view15 -> startActivity(new Intent(Intent.ACTION_VIEW, Uri.parse("https://discord.gg/9t8wgbAzM8"))));
		whoDeveloped.setText(Html.fromHtml("<font color=\"#6A7BA7\">  </font><font color=\"#6A7BA7\"><a href=\"\"></a></font><font color=\"#6A7BA7\"></font>"), TextView.BufferType.SPANNABLE);
		// ÐºÐ½Ð¾Ð¿ÐºÐ¸ ÑÐ¾Ñ† ÑÐµÑ‚ÐµÐ¹
		btnVK.setOnClickListener(view14 -> startActivity(new Intent(Intent.ACTION_VIEW, Uri.parse(App.getInstance().URL_VK))));
		btnYT.setOnClickListener(view13 -> startActivity(new Intent(Intent.ACTION_VIEW, Uri.parse(App.getInstance().URL_YOUTUBE))));
		btnDiscord.setOnClickListener(view12 -> startActivity(new Intent(Intent.ACTION_VIEW, Uri.parse(App.getInstance().URL_DISCORD))));
		return view;
	}
	@Override
	public void onViewCreated(View view, Bundle savedInstanceState) {
		super.onViewCreated(view, savedInstanceState);
	}

	private void loadFragment(Fragment fragment) {
		FragmentTransaction transaction = getActivity().getSupportFragmentManager().beginTransaction();
		transaction.replace(R.id.fragment_place, fragment);
		transaction.addToBackStack(null);
		transaction.commit();
	}
}
