import com.eduxplore.control.roster.TurnPlanner;

import java.util.Arrays;
import java.util.List;

/** Chạy: sh Tools/roster_test/run.sh  (javac + java thuần, không cần Android). */
public class TurnPlannerTest {
    static int fails = 0;

    static void eq(String what, Object got, Object want) {
        if (!String.valueOf(got).equals(String.valueOf(want))) {
            fails++;
            System.out.println("SAI  " + what + ": được " + got + ", cần " + want);
        } else System.out.println("ok   " + what);
    }

    static String ids(TurnPlanner.Turn t) {
        StringBuilder sb = new StringBuilder();
        for (TurnPlanner.Slot s : t.slots) sb.append(s.studentId).append(' ');
        return sb.toString().trim();
    }

    static TurnPlanner make() {
        TurnPlanner p = new TurnPlanner();
        p.setGroup(1, Arrays.asList("A1", "B1", "C1"));
        p.setGroup(2, Arrays.asList("A2", "B2", "C2"));
        p.setGroup(3, Arrays.asList("A3", "B3", "C3"));
        return p;
    }

    public static void main(String[] args) {
        // đều người
        TurnPlanner p = make();
        eq("lượt 1", ids(p.current()), "A1 A2 A3");
        eq("lượt 1 sau", ids(p.next()), "B1 B2 B3");
        p.advance();
        eq("lượt 2", ids(p.current()), "B1 B2 B3");
        p.advance(); p.advance();
        eq("quay về đầu", ids(p.current()), "A1 A2 A3");
        eq("số lượt 1 vòng", p.turnsPerRound(), 3);

        // lệch người: tổ 2 chỉ có 2 bạn
        p = new TurnPlanner();
        p.setGroup(1, Arrays.asList("A1", "B1", "C1"));
        p.setGroup(2, Arrays.asList("A2", "B2"));
        p.setGroup(3, Arrays.asList("A3", "B3", "C3"));
        p.advance(); p.advance();
        eq("tổ ít người quay vòng", ids(p.current()), "C1 A2 C3");
        eq("lượt sau tổ ít người", ids(p.next()), "A1 B2 A3");

        // vắng giữa lượt
        p = make();
        p.markAbsent("B1");
        p.advance();
        eq("bỏ bạn vắng", ids(p.current()), "C1 B2 B3");
        p.markPresent("B1");
        eq("bạn muộn thêm lại (đứng sau con trỏ)", ids(p.next()), "A1 C2 C3");

        // đang đứng mà vắng ngay
        p = make();
        p.markAbsent("A2");
        eq("vắng đúng bạn đang tới", ids(p.current()), "A1 B2 A3");

        // tổ rỗng / cả tổ vắng
        p = make();
        p.markAbsent("A2"); p.markAbsent("B2"); p.markAbsent("C2");
        eq("cả tổ vắng: còn 2 người", ids(p.current()), "A1 A3");
        p.advance();
        eq("cả tổ vắng: lượt sau", ids(p.current()), "B1 B3");
        p = new TurnPlanner();
        eq("không có tổ", p.current().isEmpty(), true);
        p = make();
        for (String s : new String[]{"A1","B1","C1","A2","B2","C2","A3","B3","C3"}) p.markAbsent(s);
        eq("cả lớp vắng", p.current().isEmpty(), true);
        p.advance(); // không được lỗi
        eq("advance khi cả lớp vắng", p.current().isEmpty(), true);

        // bỏ qua 1 bạn
        p = make();
        p.skip(2);
        eq("bỏ qua tổ 2", ids(p.current()), "A1 B2 A3");

        // xếp tay
        p = make();
        p.setManualOrder(1, Arrays.asList("C1", "A1", "B1"));
        eq("xếp tay", ids(p.current()), "C1 A2 A3");

        // đổi danh sách giữa chừng giữ con trỏ
        p = make();
        p.advance();
        p.setGroup(1, Arrays.asList("X1", "B1", "C1"));
        eq("đổi tổ giữ người đang đứng", ids(p.current()), "B1 B2 B3");

        // lưu / nạp (khởi động lại)
        p = make();
        p.advance(); p.markAbsent("C3");
        String s = p.saveState();
        TurnPlanner q = make();
        q.loadState(s);
        eq("nạp lại lượt", ids(q.current()), ids(p.current()));
        eq("nạp lại số lượt", q.turnNumber(), 1);
        eq("nạp lại vắng", q.isAbsent("C3"), true);
        q = make();
        q.loadState("rác|||");
        eq("chuỗi hỏng bỏ qua", ids(q.current()), "A1 A2 A3");

        System.out.println(fails == 0 ? "TẤT CẢ ĐẠT" : fails + " LỖI");
        System.exit(fails == 0 ? 0 : 1);
    }
}
