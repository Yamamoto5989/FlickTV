package jp.yamamoto5989.flicktv;

import java.nio.ByteBuffer;
import java.util.ArrayList;
import java.util.Collections;
import java.util.HashSet;
import java.util.List;

/** 辞書と連接コストによる簡易かな漢字変換(Android非依存) */
public final class Converter {
    public static final class Candidate {
        public final String text;
        /** この候補が消費する読みの文字数 */
        public final int length;
        Candidate(String text, int length) { this.text = text; this.length = length; }
    }

    private static final class Entry {
        String value; int lid, rid, cost;
    }

    private static final class Node {
        Entry e;
        // 上位K個の経路
        final long[] cost = new long[K];
        final Node[] prev = new Node[K];
        final int[] prevRank = new int[K];
        int count;
    }

    private static final int K = 4;
    private static final int LATTICE_LIMIT = 32;
    private static final int MAX_KEY = 24;
    private static final int UNKNOWN_ID = 1851;
    private static final int UNKNOWN_COST = 12000;

    private final ByteBuffer dict, matrix;
    private final int keys, matrixSize;

    public Converter(ByteBuffer dict, ByteBuffer matrix) {
        this.dict = dict;
        this.matrix = matrix;
        keys = dict.getInt(0);
        matrixSize = matrix.getShort(0) & 0xffff;
    }

    private int offset(int i) { return dict.getInt(4 + i * 4); }

    private int compare(int index, String key) {
        int p = offset(index);
        int len = dict.get(p++) & 0xff;
        for (int i = 0; i < Math.min(len, key.length()); i++) {
            int d = dict.getChar(p + i * 2) - key.charAt(i);
            if (d != 0) return d;
        }
        return len - key.length();
    }

    private int lowerBound(String key) {
        int lo = 0, hi = keys;
        while (lo < hi) {
            int mid = (lo + hi) >>> 1;
            if (compare(mid, key) < 0) lo = mid + 1; else hi = mid;
        }
        return lo;
    }

    private boolean startsWith(int index, String prefix) {
        if (index >= keys) return false;
        int p = offset(index);
        if ((dict.get(p++) & 0xff) < prefix.length()) return false;
        for (int i = 0; i < prefix.length(); i++)
            if (dict.getChar(p + i * 2) != prefix.charAt(i)) return false;
        return true;
    }

    private List<Entry> entries(int index, int limit) {
        int p = offset(index);
        p += 1 + (dict.get(p) & 0xff) * 2;
        int n = Math.min(dict.getShort(p), limit);
        p += 2;
        List<Entry> out = new ArrayList<>(n);
        for (int i = 0; i < n; i++) {
            Entry e = new Entry();
            e.lid = dict.getShort(p);
            e.rid = dict.getShort(p + 2);
            e.cost = dict.getShort(p + 4);
            int len = dict.get(p + 6) & 0xff;
            p += 7;
            char[] c = new char[len];
            for (int j = 0; j < len; j++, p += 2) c[j] = dict.getChar(p);
            e.value = new String(c);
            out.add(e);
        }
        return out;
    }

    private int connect(int rid, int lid) {
        return matrix.getShort(2 + (rid * matrixSize + lid) * 2);
    }

    private static void offer(Node n, long cost, Node prev, int rank) {
        if (n.count == K && cost >= n.cost[K - 1]) return;
        int i = n.count < K ? n.count++ : K - 1;
        for (; i > 0 && n.cost[i - 1] > cost; i--) {
            n.cost[i] = n.cost[i - 1];
            n.prev[i] = n.prev[i - 1];
            n.prevRank[i] = n.prevRank[i - 1];
        }
        n.cost[i] = cost;
        n.prev[i] = prev;
        n.prevRank[i] = rank;
    }

    private List<String> sentences(String reading) {
        int len = reading.length();
        List<List<Node>> ends = new ArrayList<>();
        for (int i = 0; i <= len; i++) ends.add(new ArrayList<Node>());
        Node bos = new Node();
        bos.e = new Entry();
        bos.e.value = "";
        bos.count = 1;
        ends.get(0).add(bos);

        for (int i = 0; i < len; i++) {
            if (ends.get(i).isEmpty()) continue;
            boolean single = false;
            for (int j = i + 1; j <= Math.min(len, i + MAX_KEY); j++) {
                String key = reading.substring(i, j);
                int at = lowerBound(key);
                if (!startsWith(at, key)) break;
                if (compare(at, key) != 0) continue;
                for (Entry e : entries(at, LATTICE_LIMIT)) addNode(ends, i, j, e);
                if (j == i + 1) single = true;
            }
            if (!single) {
                Entry e = new Entry();
                e.value = reading.substring(i, i + 1);
                e.lid = e.rid = UNKNOWN_ID;
                e.cost = UNKNOWN_COST;
                addNode(ends, i, i + 1, e);
            }
        }

        Node eos = new Node();
        for (Node p : ends.get(len))
            for (int r = 0; r < p.count; r++) offer(eos, p.cost[r] + connect(p.e.rid, 0), p, r);

        List<String> out = new ArrayList<>();
        for (int r = 0; r < eos.count; r++) {
            List<String> parts = new ArrayList<>();
            Node n = eos.prev[r];
            int rank = eos.prevRank[r];
            while (n != null && n != bos) {
                parts.add(n.e.value);
                Node p = n.prev[rank];
                rank = n.prevRank[rank];
                n = p;
            }
            Collections.reverse(parts);
            StringBuilder sb = new StringBuilder();
            for (String s : parts) sb.append(s);
            out.add(sb.toString());
        }
        return out;
    }

    private void addNode(List<List<Node>> ends, int from, int to, Entry e) {
        Node n = new Node();
        n.e = e;
        for (Node p : ends.get(from)) {
            int c = connect(p.e.rid, e.lid) + e.cost;
            for (int r = 0; r < p.count; r++) offer(n, p.cost[r] + c, p, r);
        }
        ends.get(to).add(n);
    }

    /** 先頭は必ず入力そのまま(ひらがな) */
    public List<Candidate> convert(String reading) {
        List<Candidate> out = new ArrayList<>();
        HashSet<String> seen = new HashSet<>();
        int len = reading.length();
        add(out, seen, reading, len);
        for (String s : sentences(reading)) add(out, seen, s, len);
        addExact(out, seen, reading, len);
        add(out, seen, KanaTable.toKatakana(reading), len);
        // 文節ごとに確定できるよう、前方の語も出す(長い順)
        for (int l = Math.min(len - 1, MAX_KEY); l > 0 && out.size() < 120; l--)
            addExact(out, seen, reading.substring(0, l), l);
        return out;
    }

    private void addExact(List<Candidate> out, HashSet<String> seen, String key, int length) {
        int at = lowerBound(key);
        if (at >= keys || compare(at, key) != 0) return;
        for (Entry e : entries(at, 60)) add(out, seen, e.value, length);
    }

    private static void add(List<Candidate> out, HashSet<String> seen, String text, int length) {
        if (seen.add(length + ":" + text)) out.add(new Candidate(text, length));
    }
}
