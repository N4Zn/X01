package com.eduxplore.control.voice;

import java.text.Normalizer;
import java.util.ArrayList;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;

/**
 * Hiểu lệnh giọng nói của cô từ chữ do STT trả về: từ đánh thức + lệnh cố định, khớp mờ không dấu.
 * Java thuần (không phụ thuộc Android); chưa nơi nào gọi.
 * Bản song song để thử nghiệm: Tools/voice_bench/voice_cmd.py, đối chiếu bằng Tools/voice_bench/parity.py.
 *
 * "<tên> ơi, tạm dừng" trong một hơi: ra lệnh ngay. Chỉ gọi tên rồi nghỉ: chờ lệnh ARM_SEC giây.
 * Lệnh không có từ đánh thức và ngoài cửa sổ chờ: bỏ qua.
 */
public final class VoiceCommandMatcher {

    public enum Event { ARMED, PAUSE, RESUME, STOP, START }

    private static final double ARM_SEC = 6.0;
    private static final double WAKE_THRESHOLD = 0.80;
    private static final double CMD_THRESHOLD = 0.84;
    private static final int CMD_MAX_WORDS = 5;

    private static final Map<Event, String[]> COMMANDS = new LinkedHashMap<>();
    static {
        COMMANDS.put(Event.PAUSE, new String[]{"tam dung", "dung lai", "dung", "tam ngung", "tam nghi"});
        COMMANDS.put(Event.RESUME, new String[]{"chay tiep di", "chay tiep", "tiep tuc", "choi tiep", "tiep di"});
        COMMANDS.put(Event.STOP, new String[]{"ket thuc", "dung han", "thoat game", "ket thuc game", "dung han game"});
        COMMANDS.put(Event.START, new String[]{"bat dau", "vao choi", "bat dau di"});
    }

    private final List<String> wakes = new ArrayList<>();
    private double armedUntil = -1;

    /** @param wakePhrases các cách viết của từ đánh thức, ví dụ "Trợ lý ơi" (có dấu hay không đều được). */
    public VoiceCommandMatcher(List<String> wakePhrases) {
        for (String p : wakePhrases) wakes.add(String.join(" ", words(p)));
    }

    /**
     * @param endSec giây lúc đoạn tiếng nói kết thúc (đồng hồ tăng đều, ví dụ elapsedRealtime/1000)
     * @param text   chữ STT của đoạn đó
     * @return sự kiện theo thứ tự xuất hiện; rỗng = bỏ qua
     */
    public List<Event> feed(double endSec, String text) {
        List<String> tokens = words(text);
        List<Event> events = new ArrayList<>();
        if (tokens.isEmpty()) return events;
        List<int[]> found = findWakes(tokens);
        if (!found.isEmpty()) {
            for (int n = 0; n < found.size(); n++) {
                int from = found.get(n)[0] + found.get(n)[1];
                int to = n + 1 < found.size() ? found.get(n + 1)[0] : tokens.size();
                Event cmd = from < to ? findCommand(tokens.subList(from, to)) : null;
                if (cmd != null) {
                    armedUntil = -1;
                    events.add(cmd);
                } else {
                    armedUntil = endSec + ARM_SEC;
                    events.add(Event.ARMED);
                }
            }
        } else if (endSec <= armedUntil) {
            Event cmd = findCommand(tokens);
            if (cmd != null) {
                armedUntil = -1;
                events.add(cmd);
            }
        }
        return events;
    }

    static List<String> words(String s) {
        String t = Normalizer.normalize(s.toLowerCase(Locale.ROOT).replace('đ', 'd'), Normalizer.Form.NFD)
                .replaceAll("\\p{Mn}+", "")
                .replaceAll("[^a-z0-9 ]+", " ")
                .trim();
        List<String> out = new ArrayList<>();
        if (!t.isEmpty()) Collections.addAll(out, t.split(" +"));
        return out;
    }

    /** Các vị trí có từ đánh thức, không chồng nhau, trái sang phải: {vị trí đầu, số chữ}. */
    private List<int[]> findWakes(List<String> tokens) {
        List<double[]> candidates = new ArrayList<>();   // {điểm, vị trí, số chữ}
        for (String wake : wakes) {
            int n = wake.split(" ").length;
            for (int k = Math.max(1, n - 1); k <= n + 1; k++) {
                for (int i = 0; i + k <= tokens.size(); i++) {
                    double r = ratio(String.join(" ", tokens.subList(i, i + k)), wake);
                    if (r >= WAKE_THRESHOLD) candidates.add(new double[]{r, i, k});
                }
            }
        }
        candidates.sort((a, b) -> a[0] != b[0] ? Double.compare(b[0], a[0]) : Double.compare(a[1], b[1]));
        boolean[] taken = new boolean[tokens.size()];
        List<int[]> out = new ArrayList<>();
        for (double[] c : candidates) {
            int i = (int) c[1], k = (int) c[2];
            boolean free = true;
            for (int j = i; j < i + k; j++) free &= !taken[j];
            if (!free) continue;
            for (int j = i; j < i + k; j++) taken[j] = true;
            out.add(new int[]{i, k});
        }
        out.sort((a, b) -> Integer.compare(a[0], b[0]));
        return out;
    }

    /** Lệnh phải chiếm trọn phần còn lại (tối đa 5 chữ). */
    private static Event findCommand(List<String> tokens) {
        if (tokens.size() > CMD_MAX_WORDS) return null;
        String text = String.join(" ", tokens);
        Event best = null;
        double bestScore = 0;
        int bestLength = 0;
        for (Map.Entry<Event, String[]> e : COMMANDS.entrySet()) {
            for (String phrase : e.getValue()) {
                double r = ratio(text, phrase);
                if (r > bestScore + 1e-9 || (Math.abs(r - bestScore) < 1e-9 && phrase.length() > bestLength)) {
                    best = e.getKey();
                    bestScore = r;
                    bestLength = phrase.length();
                }
            }
        }
        return bestScore >= CMD_THRESHOLD ? best : null;
    }

    /** Độ giống Ratcliff/Obershelp (như difflib của Python), bỏ qua dấu cách. */
    static double ratio(String a, String b) {
        String x = a.replace(" ", ""), y = b.replace(" ", "");
        int total = x.length() + y.length();
        return total == 0 ? 1 : 2.0 * matching(x, 0, x.length(), y, 0, y.length()) / total;
    }

    private static int matching(String a, int aLo, int aHi, String b, int bLo, int bHi) {
        int bestI = aLo, bestJ = bLo, size = 0;
        int[] previous = new int[bHi - bLo + 1];
        for (int i = aLo; i < aHi; i++) {
            int[] current = new int[bHi - bLo + 1];
            for (int j = bLo; j < bHi; j++) {
                if (a.charAt(i) != b.charAt(j)) continue;
                int k = previous[j - bLo] + 1;
                current[j - bLo + 1] = k;
                if (k > size) {
                    size = k;
                    bestI = i - k + 1;
                    bestJ = j - k + 1;
                }
            }
            previous = current;
        }
        if (size == 0) return 0;
        return size
                + matching(a, aLo, bestI, b, bLo, bestJ)
                + matching(a, bestI + size, aHi, b, bestJ + size, bHi);
    }
}
