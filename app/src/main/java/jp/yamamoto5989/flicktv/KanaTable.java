package jp.yamamoto5989.flicktv;

/** 文字テーブル(Android非依存) */
public final class KanaTable {
    private KanaTable() {}

    // 並びは2打目のキー1〜9の順。'　'は割り当てなし
    private static final String[] KANA = new String[13];
    private static final String[] ALPHA = new String[13];
    static {
        //          123456789
        KANA[1]  = "　う　いあえ　お　";
        KANA[2]  = "　く　きかけ　こ　";
        KANA[3]  = "　す　しさせ　そ　";
        KANA[4]  = "　つ　ちたて　と　";
        KANA[5]  = "　ぬ　になね　の　";
        KANA[6]  = "　ふ　ひはへ　ほ　";
        KANA[7]  = "　む　みまめ　も　";
        KANA[8]  = "　ゆ　（や）　よ　";
        KANA[9]  = "　る　りられ　ろ　";
        KANA[11] = "　ん　をわー　〜　";
        KANA[12] = "　？　。、！　…　";
        String[] groups = {"ABC", "DEF", "GHI", "JKL", "MNO", "PQRS", "TUV", "WXYZ"};
        for (int i = 0; i < groups.length; i++) {
            String g = groups[i];
            char fourth = g.length() > 3 ? g.charAt(3) : '　';
            ALPHA[i + 2] = "　" + g.charAt(2) + "　" + g.charAt(1) + g.charAt(0) + fourth + "　　　";
        }
    }

    /** 1打目のキー(1〜12)に割り当てがあるか */
    public static boolean hasGroup(boolean alpha, int key) {
        return key >= 1 && key <= 12 && (alpha ? ALPHA : KANA)[key] != null;
    }

    /** 割り当てがなければ0 */
    public static char flick(boolean alpha, int first, int second) {
        if (!hasGroup(alpha, first) || second < 1 || second > 9) return 0;
        char c = (alpha ? ALPHA : KANA)[first].charAt(second - 1);
        return c == '　' ? 0 : c;
    }

    // {元, 小文字, 濁点, 半濁点}
    private static final String[] ATTR = {
        "あぁ　　", "いぃ　　", "うぅゔ　", "えぇ　　", "おぉ　　",
        "か　が　", "き　ぎ　", "く　ぐ　", "け　げ　", "こ　ご　",
        "さ　ざ　", "し　じ　", "す　ず　", "せ　ぜ　", "そ　ぞ　",
        "た　だ　", "ち　ぢ　", "つっづ　", "て　で　", "と　ど　",
        "は　ばぱ", "ひ　びぴ", "ふ　ぶぷ", "へ　べぺ", "ほ　ぼぽ",
        "やゃ　　", "ゆゅ　　", "よょ　　", "わゎ　　",
    };

    /** 小→濁→半濁→元 の順。使えない属性は飛ばす。対象外の文字はそのまま */
    public static char nextAttribute(char c) {
        if (c == '　') return c;
        for (String row : ATTR) {
            int at = row.indexOf(c);
            if (at < 0) continue;
            for (int i = 1; i <= 4; i++) {
                char n = row.charAt((at + i) % 4);
                if (n != '　') return n;
            }
        }
        return c;
    }

    public static char toggleCase(char c) {
        if (c >= 'a' && c <= 'z') return (char) (c - 32);
        if (c >= 'A' && c <= 'Z') return (char) (c + 32);
        return c;
    }

    public static String toKatakana(String s) {
        char[] a = s.toCharArray();
        for (int i = 0; i < a.length; i++) if (a[i] >= 'ぁ' && a[i] <= 'ゖ') a[i] += 0x60;
        return new String(a);
    }
}
