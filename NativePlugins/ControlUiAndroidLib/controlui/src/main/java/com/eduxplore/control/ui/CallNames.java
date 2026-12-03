package com.eduxplore.control.ui;

import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Set;

/** Hàng đợi "máy gọi tên vào vị trí". Mỗi lượt = 2 tổ đấu nhau, mỗi ván mỗi tổ ra 1 bạn theo thứ tự:
 *  lượt 1 = tổ 1 vs tổ 2, lượt 2 = tổ 3 vs tổ 4 (cùng sàn, nối tiếp). Bạn vắng bị bỏ qua (cô bấm "Vắng"). Tổ ít bạn hơn
 *  thì quay vòng lại đầu để đủ cặp tới hết tổ đông hơn. Hết lượt cuối thì quay về lượt 1.
 *  Chỉ giữ trạng thái trong bộ nhớ (theo lớp đang dùng); đổi lớp / đặt lại = bắt đầu lại từ ván 1. */
public final class CallNames {
    public static final int ROUNDS = 2; // lượt 1: tổ 1-2, lượt 2: tổ 3-4

    public static final class Pair {
        public final ClassRepo.Student left;  // đội xanh (tổ lẻ: 1, 3)
        public final ClassRepo.Student right; // đội đỏ   (tổ chẵn: 2, 4)
        public final int round;               // 0-based
        public final int index;               // ván thứ mấy trong lượt (0-based)
        public final int total;               // số ván của lượt
        Pair(ClassRepo.Student l, ClassRepo.Student r, int round, int index, int total) {
            left = l; right = r; this.round = round; this.index = index; this.total = total;
        }
        public int leftGroup() { return 2 * round + 1; }
        public int rightGroup() { return 2 * round + 2; }
    }

    private final List<ClassRepo.Student> students = new ArrayList<>();
    private final Set<String> absent = new HashSet<>();
    private int round = 0;
    private int played = 0; // số ván đã gọi xong trong lượt hiện tại
    private String forClass;

    /** Nạp lại danh sách lớp; đổi lớp thì đặt lại tiến trình. */
    public void setClass(String className, List<ClassRepo.Student> inClass) {
        if (className == null ? forClass != null : !className.equals(forClass)) { reset(); forClass = className; }
        students.clear();
        students.addAll(inClass);
    }

    public void reset() { round = 0; played = 0; absent.clear(); }

    public void markAbsent(ClassRepo.Student s) { if (s != null) absent.add(s.name); }

    private List<ClassRepo.Student> team(int group) {
        List<ClassRepo.Student> out = new ArrayList<>();
        for (ClassRepo.Student s : students) if (s.group == group && !absent.contains(s.name)) out.add(s);
        return out;
    }

    /** Có ít nhất 1 bạn đã chia tổ (không thì bỏ qua gọi tên, chơi như cũ). */
    public boolean hasGroups() {
        for (ClassRepo.Student s : students) if (s.group >= 1 && s.group <= 4) return true;
        return false;
    }

    /** Cặp kế tiếp cần gọi (không đổi tiến trình); null nếu không còn ai để gọi. Lượt rỗng (cả 2 tổ trống) bị bỏ qua. */
    public Pair current() {
        for (int tries = 0; tries <= ROUNDS; tries++) {
            List<ClassRepo.Student> a = team(2 * round + 1), b = team(2 * round + 2);
            int total = Math.max(a.size(), b.size());
            if ((a.isEmpty() && b.isEmpty()) || played >= total) { round = (round + 1) % ROUNDS; played = 0; continue; }
            // 1 tổ trống hẳn: chỉ gọi tổ còn lại (bên kia để trống, Unity quay về nhận diện mặt)
            ClassRepo.Student l = a.isEmpty() ? null : a.get(played % a.size());
            ClassRepo.Student r = b.isEmpty() ? null : b.get(played % b.size());
            return new Pair(l, r, round, played, total);
        }
        return null;
    }

    /** Gọi xong 1 cặp (cô bấm "Vào chơi"): sang cặp kế tiếp. */
    public void advance() { played++; }

    /** Câu máy đọc cho 1 cặp (dùng tên thường gọi). */
    public static String sentence(Pair p) {
        StringBuilder sb = new StringBuilder();
        if (p.left != null) sb.append("Đội xanh, ").append(p.left.display).append(". ");
        if (p.right != null) sb.append("Đội đỏ, ").append(p.right.display).append(". ");
        sb.append(p.left != null && p.right != null ? "Mời hai bạn vào vị trí xuất phát." : "Mời bạn vào vị trí xuất phát.");
        return sb.toString();
    }

    /** JSON gửi Unity (GameControlBridge.OnPlayersAssigned): tên thật (khoá) của 2 bạn; thiếu bên nào thì để rỗng. */
    public static String playersJson(Pair p) {
        try {
            org.json.JSONObject o = new org.json.JSONObject();
            o.put("left", p != null && p.left != null ? p.left.name : "");
            o.put("right", p != null && p.right != null ? p.right.name : "");
            return o.toString();
        } catch (org.json.JSONException e) {
            return "";
        }
    }
}
