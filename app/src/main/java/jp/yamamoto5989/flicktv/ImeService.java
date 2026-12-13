package jp.yamamoto5989.flicktv;

import android.content.res.AssetFileDescriptor;
import android.inputmethodservice.InputMethodService;
import android.text.InputType;
import android.util.Log;
import android.view.KeyEvent;
import android.view.View;
import android.view.inputmethod.EditorInfo;
import android.view.inputmethod.ExtractedText;
import android.view.inputmethod.ExtractedTextRequest;
import android.view.inputmethod.InputConnection;

import java.io.FileInputStream;
import java.io.IOException;
import java.nio.ByteBuffer;
import java.nio.channels.FileChannel;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;

public class ImeService extends InputMethodService {
    private final StringBuilder buffer = new StringBuilder();  // 未確定文字列
    private int cursor;          // buffer内のカーソル位置
    private int composeStart = -1;
    private boolean composeSeen;
    private int mode = GuideView.HIRAGANA;
    private int pending;         // 1打目のキー。0なら未入力
    private int selected;
    private List<Converter.Candidate> candidates = new ArrayList<>();
    private boolean password;

    private final HashSet<Integer> consumed = new HashSet<>();
    private KeyMap keyMap;
    private Converter converter;
    private GuideView guide;

    @Override
    public void onCreate() {
        super.onCreate();
        keyMap = new KeyMap(this);
        try {
            converter = new Converter(map("dict.bin"), map("matrix.bin"));
        } catch (IOException e) {
            Log.e("FlickTV", "辞書を読み込めません", e);
        }
    }

    private ByteBuffer map(String name) throws IOException {
        try (AssetFileDescriptor fd = getAssets().openFd(name);
             FileInputStream in = new FileInputStream(fd.getFileDescriptor())) {
            return in.getChannel().map(FileChannel.MapMode.READ_ONLY, fd.getStartOffset(), fd.getLength());
        }
    }

    @Override
    public View onCreateInputView() {
        guide = new GuideView(this);
        refresh();
        return guide;
    }

    // リモコンはハードキーボード扱いになることがあるので、常にガイドを出せるようにする
    @Override
    public boolean onEvaluateInputViewShown() {
        super.onEvaluateInputViewShown();
        return true;
    }

    @Override
    public boolean onShowInputRequested(int flags, boolean configChange) {
        return true;
    }

    @Override
    public boolean onEvaluateFullscreenMode() {
        return false;
    }

    @Override
    public void onStartInput(EditorInfo info, boolean restarting) {
        super.onStartInput(info, restarting);
        reset();
        keyMap = new KeyMap(this);
        int cls = info.inputType & InputType.TYPE_MASK_CLASS;
        int var = info.inputType & InputType.TYPE_MASK_VARIATION;
        password = (cls == InputType.TYPE_CLASS_TEXT
                && (var == InputType.TYPE_TEXT_VARIATION_PASSWORD
                || var == InputType.TYPE_TEXT_VARIATION_VISIBLE_PASSWORD
                || var == InputType.TYPE_TEXT_VARIATION_WEB_PASSWORD))
                || (cls == InputType.TYPE_CLASS_NUMBER && var == InputType.TYPE_NUMBER_VARIATION_PASSWORD);
        if (restarting) {
            refresh();
            return;
        }
        if (cls == InputType.TYPE_CLASS_NUMBER || cls == InputType.TYPE_CLASS_PHONE
                || cls == InputType.TYPE_CLASS_DATETIME) {
            mode = GuideView.NUMBER;
        } else if (password || (cls == InputType.TYPE_CLASS_TEXT
                && (var == InputType.TYPE_TEXT_VARIATION_URI
                || var == InputType.TYPE_TEXT_VARIATION_EMAIL_ADDRESS
                || var == InputType.TYPE_TEXT_VARIATION_WEB_EMAIL_ADDRESS))) {
            mode = GuideView.ALPHABET;
        } else {
            mode = GuideView.HIRAGANA;
        }
        refresh();
    }

    @Override
    public void onFinishInputView(boolean finishingInput) {
        commitAsIs();
        pending = 0;
        consumed.clear();
        super.onFinishInputView(finishingInput);
    }

    @Override
    public void onFinishInput() {
        reset();
        super.onFinishInput();
    }

    @Override
    public void onUpdateSelection(int oldStart, int oldEnd, int newStart, int newEnd, int candStart, int candEnd) {
        super.onUpdateSelection(oldStart, oldEnd, newStart, newEnd, candStart, candEnd);
        if (buffer.length() == 0) return;
        if (candStart >= 0) {
            composeStart = candStart;
            composeSeen = true;
        } else if (composeSeen) {
            // アプリ側で未確定状態が解除された(入力欄の消去など)
            InputConnection ic = getCurrentInputConnection();
            if (ic != null) ic.finishComposingText();
            reset();
            refresh();
        }
    }

    // ---- キー入力 ----

    @Override
    public boolean onKeyDown(int keyCode, KeyEvent event) {
        // ガイドが出ていないときは何も奪わない。戻るキーはOS標準の処理に任せる
        if (!isInputViewShown() || keyCode == KeyEvent.KEYCODE_BACK || getCurrentInputConnection() == null) {
            return super.onKeyDown(keyCode, event);
        }
        if (handle(keyCode, event)) {
            consumed.add(KeyMap.id(event));
            return true;
        }
        return super.onKeyDown(keyCode, event);
    }

    @Override
    public boolean onKeyUp(int keyCode, KeyEvent event) {
        if (consumed.remove(KeyMap.id(event))) return true;
        return super.onKeyUp(keyCode, event);
    }

    private boolean handle(int keyCode, KeyEvent event) {
        int key = keyMap.get(event);
        boolean repeat = event.getRepeatCount() > 0;
        if (key != KeyMap.NONE) {
            // 長押しのリピートは削除とカーソル移動だけ有効
            if (repeat && key != KeyMap.YELLOW && key != KeyMap.RED && key != KeyMap.GREEN) return true;
            switch (key) {
                case KeyMap.YELLOW: backspace(); break;
                case KeyMap.BLUE: switchMode(); break;
                case KeyMap.RED: moveCursor(-1); break;
                case KeyMap.GREEN: moveCursor(1); break;
                default: number(key);
            }
            refresh();
            return true;
        }

        boolean composing = buffer.length() > 0;
        switch (keyCode) {
            case KeyEvent.KEYCODE_DPAD_LEFT:
            case KeyEvent.KEYCODE_DPAD_RIGHT:
            case KeyEvent.KEYCODE_DPAD_UP:
            case KeyEvent.KEYCODE_DPAD_DOWN:
                pending = 0;
                if (composing && !candidates.isEmpty()) {
                    int step = keyCode == KeyEvent.KEYCODE_DPAD_LEFT ? -1
                            : keyCode == KeyEvent.KEYCODE_DPAD_RIGHT ? 1
                            : keyCode == KeyEvent.KEYCODE_DPAD_UP ? -GuideView.COLUMNS : GuideView.COLUMNS;
                    int next = selected + step;
                    if (next >= 0) selected = Math.min(next, candidates.size() - 1);
                }
                refresh();
                return composing;
            case KeyEvent.KEYCODE_DPAD_CENTER:
            case KeyEvent.KEYCODE_ENTER:
            case KeyEvent.KEYCODE_NUMPAD_ENTER:
                if (repeat) return composing;
                pending = 0;
                if (composing) {
                    commitSelected();
                    refresh();
                    return true;
                }
                refresh();
                // 検索・完了などのアクションがあれば実行し、なければアプリに渡す
                return sendDefaultEditorAction(true);
            default:
                return false;
        }
    }

    private void number(int key) {
        InputConnection ic = getCurrentInputConnection();
        if (mode == GuideView.NUMBER) {
            String s = key <= 9 ? String.valueOf(key) : key == 10 ? "0" : key == 11 ? "." : "@";
            ic.commitText(s, 1);
            return;
        }
        boolean alpha = mode == GuideView.ALPHABET;
        if (pending == 0) {
            if (key == 10) changeAttribute();
            else if (KanaTable.hasGroup(alpha, key)) pending = key;
            return;
        }
        // 2打目が10/0・11・12なら1打目を取り消す
        if (key > 9) {
            pending = 0;
            return;
        }
        char c = KanaTable.flick(alpha, pending, key);
        if (c == 0) return;  // 割り当てのない方向は無視して2打目を待つ
        pending = 0;
        if (alpha || password || converter == null) {
            ic.commitText(String.valueOf(c), 1);
            return;
        }
        if (buffer.length() == 0) startComposing(ic);
        buffer.insert(cursor++, c);
        updateComposing();
    }

    private void changeAttribute() {
        InputConnection ic = getCurrentInputConnection();
        boolean alpha = mode == GuideView.ALPHABET;
        if (buffer.length() > 0) {
            if (cursor == 0) return;
            char c = buffer.charAt(cursor - 1);
            buffer.setCharAt(cursor - 1, alpha ? KanaTable.toggleCase(c) : KanaTable.nextAttribute(c));
            updateComposing();
            return;
        }
        CharSequence before = ic.getTextBeforeCursor(1, 0);
        if (before == null || before.length() == 0) return;
        char c = before.charAt(before.length() - 1);
        char n = alpha ? KanaTable.toggleCase(c) : KanaTable.nextAttribute(c);
        if (n == c) return;
        ic.beginBatchEdit();
        ic.deleteSurroundingText(1, 0);
        ic.commitText(String.valueOf(n), 1);
        ic.endBatchEdit();
    }

    private void backspace() {
        if (pending != 0) {
            pending = 0;  // 1打目の取り消し
            return;
        }
        InputConnection ic = getCurrentInputConnection();
        if (buffer.length() > 0) {
            if (cursor == 0) return;
            buffer.deleteCharAt(--cursor);
            updateComposing();
            return;
        }
        CharSequence sel = ic.getSelectedText(0);
        if (sel != null && sel.length() > 0) {
            ic.commitText("", 1);
            return;
        }
        CharSequence before = ic.getTextBeforeCursor(2, 0);
        if (before == null) {
            sendDownUpKeyEvents(KeyEvent.KEYCODE_DEL);
            return;
        }
        int n = before.length();
        if (n == 0) return;
        boolean pair = n >= 2 && Character.isSurrogatePair(before.charAt(n - 2), before.charAt(n - 1));
        ic.deleteSurroundingText(pair ? 2 : 1, 0);
    }

    private void moveCursor(int step) {
        pending = 0;
        InputConnection ic = getCurrentInputConnection();
        if (buffer.length() > 0) {
            cursor = Math.max(0, Math.min(buffer.length(), cursor + step));
            updateComposing();
            return;
        }
        ExtractedText et = ic.getExtractedText(new ExtractedTextRequest(), 0);
        if (et == null || et.text == null) {
            sendDownUpKeyEvents(step < 0 ? KeyEvent.KEYCODE_DPAD_LEFT : KeyEvent.KEYCODE_DPAD_RIGHT);
            return;
        }
        int pos = step < 0 ? Math.min(et.selectionStart, et.selectionEnd)
                : Math.max(et.selectionStart, et.selectionEnd);
        int next = pos + step;
        if (next < 0 || next > et.text.length()) return;
        if (next > 0 && next < et.text.length()
                && Character.isSurrogatePair(et.text.charAt(next - 1), et.text.charAt(next))) next += step;
        ic.setSelection(et.startOffset + next, et.startOffset + next);
    }

    private void switchMode() {
        pending = 0;
        commitAsIs();
        mode = (mode + 1) % 3;
    }

    // ---- 未確定文字列 ----

    private void startComposing(InputConnection ic) {
        ExtractedText et = ic.getExtractedText(new ExtractedTextRequest(), 0);
        composeStart = et == null ? -1 : et.startOffset + Math.min(et.selectionStart, et.selectionEnd);
        composeSeen = false;
        cursor = 0;
    }

    private void showComposing(InputConnection ic) {
        ic.setComposingText(buffer.toString(), 1);
        if (cursor < buffer.length() && composeStart >= 0) {
            ic.setSelection(composeStart + cursor, composeStart + cursor);
        }
    }

    private void updateComposing() {
        InputConnection ic = getCurrentInputConnection();
        selected = 0;
        ic.beginBatchEdit();
        if (buffer.length() == 0) {
            ic.commitText("", 1);
            reset();
        } else {
            showComposing(ic);
            candidates = converter.convert(buffer.toString());
        }
        ic.endBatchEdit();
    }

    private void commitSelected() {
        InputConnection ic = getCurrentInputConnection();
        if (candidates.isEmpty()) {
            commitAsIs();
            return;
        }
        Converter.Candidate c = candidates.get(selected);
        ic.beginBatchEdit();
        ic.commitText(c.text, 1);
        String rest = buffer.substring(c.length);
        reset();
        if (!rest.isEmpty()) {  // 文節確定: 残りは未確定のまま
            startComposing(ic);
            buffer.append(rest);
            cursor = buffer.length();
            showComposing(ic);
            candidates = converter.convert(rest);
        }
        ic.endBatchEdit();
    }

    /** 変換せずに確定 */
    private void commitAsIs() {
        InputConnection ic = getCurrentInputConnection();
        if (ic != null && buffer.length() > 0) ic.finishComposingText();
        reset();
    }

    private void reset() {
        buffer.setLength(0);
        cursor = 0;
        pending = 0;
        selected = 0;
        composeStart = -1;
        composeSeen = false;
        candidates = new ArrayList<>();
    }

    private void refresh() {
        if (guide == null) return;
        String input = buffer.length() == 0 ? ""
                : buffer.substring(0, cursor) + "|" + buffer.substring(cursor);
        guide.update(mode, pending, input, candidates, selected);
    }
}
