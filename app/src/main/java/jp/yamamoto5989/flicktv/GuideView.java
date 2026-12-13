package jp.yamamoto5989.flicktv;

import android.content.Context;
import android.graphics.Canvas;
import android.graphics.Paint;
import android.graphics.RectF;
import android.text.TextPaint;
import android.text.TextUtils;
import android.view.View;

import java.util.Collections;
import java.util.List;

/** 変換候補(2行)と12キーの入力ガイド */
final class GuideView extends View {
    static final int HIRAGANA = 0, ALPHABET = 1, NUMBER = 2;
    static final int COLUMNS = 6;
    private static final String[] MODES = {"ひらがな", "アルファベット", "数字"};

    private final Paint paint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final TextPaint text = new TextPaint(Paint.ANTI_ALIAS_FLAG);
    private final RectF rect = new RectF();

    private int mode, pending, selected;
    private String input = "";
    private List<Converter.Candidate> candidates = Collections.emptyList();

    GuideView(Context c) {
        super(c);
    }

    void update(int mode, int pending, String input, List<Converter.Candidate> candidates, int selected) {
        this.mode = mode;
        this.pending = pending;
        this.input = input;
        this.candidates = candidates;
        this.selected = selected;
        invalidate();
    }

    @Override
    protected void onMeasure(int w, int h) {
        setMeasuredDimension(MeasureSpec.getSize(w),
                (int) (getResources().getDisplayMetrics().heightPixels * 0.5f));
    }

    private void box(Canvas c, float l, float t, float r, float b, int color) {
        paint.setColor(color);
        rect.set(l, t, r, b);
        float radius = getHeight() * 0.012f;
        c.drawRoundRect(rect, radius, radius, paint);
    }

    private void label(Canvas c, String s, float cx, float cy, float size, float maxWidth, int color) {
        text.setTextSize(size);
        text.setColor(color);
        text.setTextAlign(Paint.Align.CENTER);
        String t = TextUtils.ellipsize(s, text, maxWidth, TextUtils.TruncateAt.END).toString();
        c.drawText(t, cx, cy - (text.ascent() + text.descent()) / 2, text);
    }

    @Override
    protected void onDraw(Canvas c) {
        float w = getWidth(), h = getHeight();
        c.drawColor(0xF0161A22);

        // 入力中の文字(| はカーソル位置)
        float line = h * 0.08f;
        label(c, input, w / 2, line / 2, line * 0.7f, w * 0.9f, 0xFF9FB4D9);

        // 候補 2行 × 6列
        float rowH = h * 0.11f, colW = w * 0.94f / COLUMNS, left = w * 0.03f;
        int perPage = COLUMNS * 2;
        int page = selected / perPage;
        for (int i = 0; i < perPage; i++) {
            int n = page * perPage + i;
            if (n >= candidates.size()) break;
            float x = left + (i % COLUMNS) * colW, y = line + (i / COLUMNS) * rowH;
            boolean on = n == selected;
            box(c, x + 3, y + 3, x + colW - 3, y + rowH - 3, on ? 0xFFFFD54F : 0xFF2A3140);
            label(c, candidates.get(n).text, x + colW / 2, y + rowH / 2, rowH * 0.5f, colW - 16,
                    on ? 0xFF000000 : 0xFFFFFFFF);
        }
        if (candidates.size() > perPage) {
            label(c, (page + 1) + "/" + ((candidates.size() - 1) / perPage + 1),
                    w * 0.96f, line / 2, line * 0.5f, w * 0.08f, 0xFF9FB4D9);
        }

        // 12キー
        float top = line + rowH * 2 + h * 0.01f;
        float keyH = (h - top) / 4, keyW = Math.min(w * 0.14f, keyH * 1.9f);
        float gx = (w - keyW * 3) / 2;
        for (int k = 1; k <= 12; k++) {
            float x = gx + ((k - 1) % 3) * keyW, y = top + ((k - 1) / 3) * keyH;
            drawKey(c, k, x + 3, y + 3, keyW - 6, keyH - 6);
        }

        // 左: モードと2打目の位置 / 右: 色ボタン
        label(c, MODES[mode], gx / 2, top + keyH * 0.5f, keyH * 0.55f, gx * 0.9f, 0xFFFFFFFF);
        if (mode != NUMBER) {
            if (pending > 0) drawFlick(c, gx / 2, top + keyH * 2.45f, keyH * 0.9f);
            else label(c, "1打目: 行を選ぶ", gx / 2, top + keyH * 1.6f, keyH * 0.35f, gx * 0.9f, 0xFF9FB4D9);
        }
        String[] names = {"赤  ← カーソル", "緑  カーソル →", "黄  1文字削除", "青  モード切替"};
        int[] colors = {0xFFE53935, 0xFF43A047, 0xFFFDD835, 0xFF1E88E5};
        float rx = gx + keyW * 3 + w * 0.03f;
        for (int i = 0; i < 4; i++) {
            float y = top + i * keyH + keyH / 2;
            box(c, rx, y - keyH * 0.2f, rx + keyH * 0.4f, y + keyH * 0.2f, colors[i]);
            float room = w - rx - keyH * 0.5f;
            label(c, names[i], rx + keyH * 0.5f + room / 2, y, keyH * 0.34f, room, 0xFFFFFFFF);
        }
    }

    private void drawKey(Canvas c, int k, float x, float y, float w, float h) {
        boolean on = k == pending;
        box(c, x, y, x + w, y + h, on ? 0xFF3D5A99 : 0xFF2A3140);
        label(c, k == 10 ? "10/0" : String.valueOf(k), x + w * 0.11f, y + h * 0.2f, h * 0.24f, w * 0.22f, 0xFF9FB4D9);
        float cx = x + w / 2, cy = y + h / 2;
        if (mode == NUMBER) {
            String s = k <= 9 ? String.valueOf(k) : k == 10 ? "0" : k == 11 ? "." : "@";
            label(c, s, cx, cy, h * 0.6f, w, 0xFFFFFFFF);
            return;
        }
        if (k == 10) {
            label(c, mode == HIRAGANA ? "小 ゛ ゜" : "a ⇔ A", cx, cy, h * 0.36f, w * 0.6f, 0xFFFFFFFF);
            return;
        }
        boolean alpha = mode == ALPHABET;
        // 中央・左・上・右・下
        int[] pos = {5, 4, 2, 6, 8};
        float[] dx = {0, -0.25f, 0, 0.25f, 0}, dy = {0, 0, -0.32f, 0, 0.32f};
        for (int i = 0; i < pos.length; i++) {
            char ch = KanaTable.flick(alpha, k, pos[i]);
            if (ch != 0) label(c, String.valueOf(ch), cx + dx[i] * w, cy + dy[i] * h,
                    h * (i == 0 ? 0.42f : 0.28f), w * 0.3f, 0xFFFFFFFF);
        }
    }

    /** 1打目の後に、2打目のキーと文字の対応を大きく表示 */
    private void drawFlick(Canvas c, float cx, float cy, float size) {
        for (int n = 1; n <= 9; n++) {
            char ch = KanaTable.flick(mode == ALPHABET, pending, n);
            if (ch == 0) continue;
            float x = cx + ((n - 1) % 3 - 1) * size, y = cy + ((n - 1) / 3 - 1) * size;
            box(c, x - size / 2 + 2, y - size / 2 + 2, x + size / 2 - 2, y + size / 2 - 2, 0xFF3D5A99);
            label(c, String.valueOf(ch), x, y + size * 0.08f, size * 0.55f, size, 0xFFFFFFFF);
            label(c, String.valueOf(n), x - size * 0.32f, y - size * 0.3f, size * 0.22f, size, 0xFFBBD0FF);
        }
    }
}
