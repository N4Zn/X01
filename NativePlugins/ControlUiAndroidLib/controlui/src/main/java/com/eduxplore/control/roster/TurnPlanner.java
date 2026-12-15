package com.eduxplore.control.roster;

import java.util.ArrayList;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;

/**
 * Điều phối lượt gọi tên theo tổ (thay CallNames cho kiểu 3 người).
 * Lượt = mỗi tổ ra 1 bạn. Mỗi tổ có 1 con trỏ riêng; tổ ít người thì quay vòng; bạn vắng bị bỏ qua;
 * bạn đi muộn được thêm lại. Luôn trả được lượt hiện tại và lượt sau (để màn hình hiện mờ).
 * Java thuần, không phụ thuộc Android. Trạng thái xuất/nạp bằng chuỗi (lưu vào DB ở nơi gọi).
 */
public final class TurnPlanner {

    /** Một chỗ trong lượt: tổ + học sinh (id). */
    public static final class Slot {
        public final int group;
        public final String studentId;
        Slot(int group, String studentId) { this.group = group; this.studentId = studentId; }
        @Override public String toString() { return group + ":" + studentId; }
    }

    public static final class Turn {
        public final List<Slot> slots;
        public final int number; // lượt thứ mấy từ đầu buổi, bắt đầu 1
        Turn(List<Slot> slots, int number) { this.slots = slots; this.number = number; }
        public boolean isEmpty() { return slots.isEmpty(); }
        public String idOf(int group) {
            for (Slot s : slots) if (s.group == group) return s.studentId;
            return null;
        }
    }

    private final Map<Integer, List<String>> order = new LinkedHashMap<>(); // tổ -> thứ tự id
    private final Map<Integer, Integer> cursor = new LinkedHashMap<>();     // tổ -> bạn kế tiếp
    private final Set<String> absent = new HashSet<>();
    private int turnNo = 0;

    /** Đặt danh sách một tổ (theo thứ tự). Giữ con trỏ nếu bạn đang đứng vẫn còn trong tổ. */
    public void setGroup(int group, List<String> ids) {
        List<String> old = order.get(group);
        int cur = cursor.containsKey(group) ? cursor.get(group) : 0;
        String keep = old != null && !old.isEmpty() ? old.get(cur % old.size()) : null;
        order.put(group, new ArrayList<>(ids));
        int idx = keep == null ? -1 : ids.indexOf(keep);
        cursor.put(group, idx >= 0 ? idx : 0);
    }

    public void markAbsent(String id) { absent.add(id); }

    /** Bạn đi muộn / cô bỏ đánh dấu vắng. */
    public void markPresent(String id) { absent.remove(id); }

    public boolean isAbsent(String id) { return absent.contains(id); }

    /** Cô xếp tay thứ tự một tổ cho 1 game: id đứng đầu danh sách ra trước. */
    public void setManualOrder(int group, List<String> ids) {
        order.put(group, new ArrayList<>(ids));
        cursor.put(group, 0);
    }

    private List<String> present(int group) {
        List<String> out = new ArrayList<>();
        List<String> all = order.get(group);
        if (all != null) for (String id : all) if (!absent.contains(id)) out.add(id);
        return out;
    }

    /** Bạn kế tiếp của tổ sau {@code skip} bước, không đổi trạng thái; null nếu tổ không còn ai. */
    private String peek(int group, int skip) {
        List<String> all = order.get(group);
        if (all == null || all.isEmpty()) return null;
        int n = all.size();
        int c = cursor.containsKey(group) ? cursor.get(group) : 0;
        int seen = 0;
        for (int i = 0; i < n; i++) {
            String id = all.get((c + i) % n);
            if (absent.contains(id)) continue;
            if (seen == skip) return id;
            seen++;
        }
        // ít người hơn skip: quay vòng trong số bạn có mặt
        List<String> p = present(group);
        return p.isEmpty() ? null : p.get(skip % p.size());
    }

    private Turn build(int skip) {
        List<Slot> slots = new ArrayList<>();
        for (Integer g : order.keySet()) {
            String id = peek(g, skip);
            if (id != null) slots.add(new Slot(g, id));
        }
        return new Turn(slots, turnNo + 1 + skip);
    }

    /** Lượt đang cần gọi (rỗng nếu cả lớp vắng). */
    public Turn current() { return build(0); }

    /** Lượt sau (để hiện mờ). */
    public Turn next() { return build(1); }

    /** Gọi xong lượt hiện tại: mỗi tổ có người chuyển sang bạn kế (bỏ qua bạn vắng). */
    public void advance() {
        for (Integer g : order.keySet()) {
            List<String> all = order.get(g);
            if (all == null || all.isEmpty() || present(g).isEmpty()) continue;
            int n = all.size();
            int c = cursor.containsKey(g) ? cursor.get(g) : 0;
            for (int i = 1; i <= n; i++) {
                if (!absent.contains(all.get((c + i) % n))) { cursor.put(g, (c + i) % n); break; }
            }
        }
        turnNo++;
    }

    /** Cô bấm "Bỏ qua" cho 1 bạn: coi như vắng chỉ lượt này, tổ đó chuyển sang bạn kế. */
    public void skip(int group) {
        List<String> all = order.get(group);
        if (all == null || all.isEmpty()) return;
        int n = all.size();
        int c = cursor.containsKey(group) ? cursor.get(group) : 0;
        for (int i = 1; i <= n; i++) {
            if (!absent.contains(all.get((c + i) % n))) { cursor.put(group, (c + i) % n); return; }
        }
    }

    /** Số lượt để mọi bạn có mặt của tổ đông nhất đều ra 1 lần (hết 1 vòng). */
    public int turnsPerRound() {
        int m = 0;
        for (Integer g : order.keySet()) m = Math.max(m, present(g).size());
        return m;
    }

    public int turnNumber() { return turnNo; }

    // ---- lưu / nạp: "turn|g=con trỏ,g=con trỏ|id,id" (id không chứa | , =) ----
    public String saveState() {
        StringBuilder sb = new StringBuilder().append(turnNo).append('|');
        boolean first = true;
        for (Map.Entry<Integer, Integer> e : cursor.entrySet()) {
            if (!first) sb.append(',');
            sb.append(e.getKey()).append('=').append(e.getValue());
            first = false;
        }
        sb.append('|');
        first = true;
        for (String id : absent) { if (!first) sb.append(','); sb.append(id); first = false; }
        return sb.toString();
    }

    /** Nạp lại sau khi đã gọi setGroup cho các tổ. Chuỗi hỏng thì bỏ qua. */
    public void loadState(String s) {
        if (s == null) return;
        String[] p = s.split("\\|", -1);
        if (p.length != 3) return;
        try {
            int t = Integer.parseInt(p[0]);
            Map<Integer, Integer> cur = new LinkedHashMap<>();
            if (!p[1].isEmpty()) for (String kv : p[1].split(",")) {
                String[] a = kv.split("=");
                cur.put(Integer.parseInt(a[0]), Integer.parseInt(a[1]));
            }
            turnNo = t;
            for (Map.Entry<Integer, Integer> e : cur.entrySet()) {
                List<String> all = order.get(e.getKey());
                if (all != null && !all.isEmpty()) cursor.put(e.getKey(), e.getValue() % all.size());
            }
            absent.clear();
            if (!p[2].isEmpty()) for (String id : p[2].split(",")) absent.add(id);
        } catch (RuntimeException ignored) { }
    }
}
