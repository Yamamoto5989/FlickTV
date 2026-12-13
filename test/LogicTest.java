import jp.yamamoto5989.flicktv.*;
import java.io.RandomAccessFile;
import java.nio.ByteBuffer;
import java.nio.channels.FileChannel;

public class LogicTest {
    static ByteBuffer map(String p) throws Exception {
        try (RandomAccessFile f = new RandomAccessFile(p, "r")) {
            return f.getChannel().map(FileChannel.MapMode.READ_ONLY, 0, f.length());
        }
    }
    static void check(boolean ok, String name) {
        if (!ok) throw new AssertionError(name);
    }
    public static void main(String[] args) throws Exception {
        String[][] flick = {{"あ","1","5"},{"い","1","4"},{"う","1","2"},{"え","1","6"},{"お","1","8"},
            {"き","2","4"},{"れ","9","6"},{"わ","11","5"},{"を","11","4"},{"ん","11","2"},{"、","12","5"},
            {"。","12","4"},{"？","12","2"},{"！","12","6"},{"…","12","8"},{"（","8","4"},{"）","8","6"}};
        for (String[] t : flick)
            check(KanaTable.flick(false, Integer.parseInt(t[1]), Integer.parseInt(t[2])) == t[0].charAt(0), t[0]);
        check(KanaTable.flick(true, 2, 5) == 'A' && KanaTable.flick(true, 2, 4) == 'B'
                && KanaTable.flick(true, 2, 2) == 'C' && KanaTable.flick(true, 7, 6) == 'S'
                && KanaTable.flick(true, 9, 6) == 'Z', "alpha");
        check(KanaTable.nextAttribute('か') == 'が' && KanaTable.nextAttribute('が') == 'か', "ga");
        check(KanaTable.nextAttribute(KanaTable.nextAttribute('ひ')) == 'ぴ', "pi");
        check(KanaTable.nextAttribute('つ') == 'っ' && KanaTable.nextAttribute('っ') == 'づ', "tsu");

        Converter c = new Converter(map("app/src/main/assets/dict.bin"), map("app/src/main/assets/matrix.bin"));
        for (String r : new String[]{"きょうはいいてんきです", "にほんごにゅうりょく", "わたしのなまえはなかのです",
                "てれび", "ゆーちゅーぶ", "ん", "（）…", "とうきょうとっきょきょかきょくきょうはきょうとにいきます"}) {
            long t = System.nanoTime();
            java.util.List<Converter.Candidate> list = c.convert(r);
            StringBuilder sb = new StringBuilder(r + " ->");
            for (int i = 0; i < Math.min(5, list.size()); i++) sb.append(' ').append(list.get(i).text);
            System.out.println(sb + "  (" + list.size() + "件 " + (System.nanoTime() - t) / 1000000 + "ms)");
        }
        System.out.println("OK");
    }
}
