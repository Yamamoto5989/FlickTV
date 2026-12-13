package jp.yamamoto5989.flicktv;

import android.content.Context;
import android.content.SharedPreferences;
import android.view.KeyEvent;

/** リモコンのキーコード → 論理キー。メーカー差はキー設定画面で上書きする */
final class KeyMap {
    static final int NONE = 0;
    // 1〜9, 10(=10/0), 11, 12 は数字のまま
    static final int YELLOW = 13, BLUE = 14, RED = 15, GREEN = 16;
    static final String[] NAMES = {
        "", "1", "2", "3", "4", "5", "6", "7", "8", "9", "10/0", "11", "12", "黄", "青", "赤", "緑"
    };

    private final SharedPreferences prefs;

    KeyMap(Context c) {
        prefs = c.getSharedPreferences("keys", Context.MODE_PRIVATE);
    }

    static int id(KeyEvent e) {
        return e.getKeyCode() != KeyEvent.KEYCODE_UNKNOWN ? e.getKeyCode() : -e.getScanCode();
    }

    int get(KeyEvent e) {
        int custom = prefs.getInt("k" + id(e), -1);
        if (custom >= 0) return custom;
        int k = e.getKeyCode();
        int def = defaultKey(k);
        // 別のキーに割り当て直した論理キーは、既定の割り当てを無効にする
        return def != NONE && prefs.getBoolean("moved" + def, false) ? NONE : def;
    }

    private static int defaultKey(int k) {
        if (k >= KeyEvent.KEYCODE_1 && k <= KeyEvent.KEYCODE_9) return k - KeyEvent.KEYCODE_0;
        if (k >= KeyEvent.KEYCODE_NUMPAD_1 && k <= KeyEvent.KEYCODE_NUMPAD_9)
            return k - KeyEvent.KEYCODE_NUMPAD_0;
        switch (k) {
            case KeyEvent.KEYCODE_0:
            case KeyEvent.KEYCODE_NUMPAD_0: return 10;
            case KeyEvent.KEYCODE_11: return 11;
            case KeyEvent.KEYCODE_12: return 12;
            case KeyEvent.KEYCODE_PROG_YELLOW: return YELLOW;
            case KeyEvent.KEYCODE_PROG_BLUE: return BLUE;
            case KeyEvent.KEYCODE_PROG_RED: return RED;
            case KeyEvent.KEYCODE_PROG_GREEN: return GREEN;
            default: return NONE;
        }
    }

    void set(int logical, KeyEvent e) {
        prefs.edit().putInt("k" + id(e), logical).putBoolean("moved" + logical, true).apply();
    }

    void reset() {
        prefs.edit().clear().apply();
    }
}
