package jp.yamamoto5989.flicktv;

import android.app.Activity;
import android.content.Context;
import android.content.Intent;
import android.os.Bundle;
import android.provider.Settings;
import android.view.Gravity;
import android.view.KeyEvent;
import android.view.View;
import android.view.inputmethod.InputMethodManager;
import android.widget.Button;
import android.widget.EditText;
import android.widget.LinearLayout;
import android.widget.TextView;
import android.widget.Toast;

/** 有効化・入力テスト・リモコンのキー設定 */
public class SetupActivity extends Activity {
    private KeyMap keyMap;
    private TextView status;
    private int learning;      // 設定中の論理キー。0なら通常
    private int swallowUp;

    @Override
    protected void onCreate(Bundle state) {
        super.onCreate(state);
        keyMap = new KeyMap(this);
        LinearLayout root = new LinearLayout(this);
        root.setOrientation(LinearLayout.VERTICAL);
        root.setGravity(Gravity.CENTER_HORIZONTAL);
        int pad = (int) (24 * getResources().getDisplayMetrics().density);
        root.setPadding(pad * 2, pad, pad * 2, pad);

        button(root, "1. キーボードを有効にする", new View.OnClickListener() {
            public void onClick(View v) {
                try {
                    startActivity(new Intent(Settings.ACTION_INPUT_METHOD_SETTINGS));
                } catch (Exception e) {
                    Toast.makeText(SetupActivity.this, "設定画面を開けません。READMEのadb手順を使ってください",
                            Toast.LENGTH_LONG).show();
                }
            }
        });
        button(root, "2. 使うキーボードを選ぶ", new View.OnClickListener() {
            public void onClick(View v) {
                ((InputMethodManager) getSystemService(Context.INPUT_METHOD_SERVICE)).showInputMethodPicker();
            }
        });
        button(root, "リモコンのキーを設定する", new View.OnClickListener() {
            public void onClick(View v) {
                learning = 1;
                prompt("");
            }
        });
        button(root, "キー設定を初期化", new View.OnClickListener() {
            public void onClick(View v) {
                keyMap.reset();
                status.setText("初期化しました");
            }
        });
        EditText test = new EditText(this);
        test.setHint("入力テスト");
        root.addView(test, new LinearLayout.LayoutParams(-1, -2));
        status = new TextView(this);
        status.setTextSize(18);
        status.setText("ここで何かキーを押すとキーコードを表示します");
        root.addView(status);
        setContentView(root);
    }

    private void button(LinearLayout root, String label, View.OnClickListener l) {
        Button b = new Button(this);
        b.setText(label);
        b.setOnClickListener(l);
        root.addView(b, new LinearLayout.LayoutParams(-1, -2));
    }

    private void prompt(String previous) {
        status.setText(previous + "「" + KeyMap.NAMES[learning] + "」のキーを押してください\n"
                + "(決定: このキーは変えない / 戻る: 中止)");
    }

    private void advance(String message) {
        if (++learning >= KeyMap.NAMES.length) {
            learning = 0;
            status.setText(message + "設定が終わりました");
        } else {
            prompt(message);
        }
    }

    @Override
    public boolean dispatchKeyEvent(KeyEvent e) {
        int code = e.getKeyCode();
        if (e.getAction() == KeyEvent.ACTION_UP && swallowUp != 0 && KeyMap.id(e) == swallowUp) {
            swallowUp = 0;
            return true;
        }
        if (e.getAction() == KeyEvent.ACTION_DOWN) {
            String info = "keyCode=" + code + " " + KeyEvent.keyCodeToString(code) + " scanCode=" + e.getScanCode();
            if (learning > 0) {
                swallowUp = KeyMap.id(e);
                if (e.getRepeatCount() > 0) return true;
                if (code == KeyEvent.KEYCODE_BACK) {
                    learning = 0;
                    status.setText("中止しました");
                } else if (code == KeyEvent.KEYCODE_DPAD_CENTER || code == KeyEvent.KEYCODE_ENTER) {
                    advance("");
                } else if (code >= KeyEvent.KEYCODE_DPAD_UP && code <= KeyEvent.KEYCODE_DPAD_RIGHT) {
                    prompt("十字キーは割り当てできません\n");
                } else {
                    keyMap.set(learning, e);
                    advance(info + "\n");
                }
                return true;
            }
            status.setText(info);
        }
        return super.dispatchKeyEvent(e);
    }
}
