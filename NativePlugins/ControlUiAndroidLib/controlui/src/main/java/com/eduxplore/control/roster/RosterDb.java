package com.eduxplore.control.roster;

import android.content.ContentValues;
import android.content.Context;
import android.database.Cursor;
import android.database.sqlite.SQLiteDatabase;
import android.database.sqlite.SQLiteOpenHelper;

import com.eduxplore.control.ui.ClassRepo;

import java.io.File;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;

/**
 * Cơ sở dữ liệu lớp cả năm học (SQLite), khoá học sinh = MÃ (id), không còn dùng tên làm khoá.
 * Tệp: /sdcard/EduXplore/roster.db (chung 2 tiến trình; WAL để đọc/ghi đồng thời).
 * Bước đầu: chỉ ControlActivity dùng; :fa vẫn ghi enrolled.json, {@link #importLegacy} nạp bản cũ vào (chạy lại được, không nhân đôi).
 * Hồ sơ gốc cũ (enrolled.json, roster.json, classes.json) KHÔNG bị sửa hay xoá.
 */
public final class RosterDb extends SQLiteOpenHelper {
    private static final int VERSION = 1;
    private static final String FILE = "/sdcard/EduXplore/roster.db";

    public static final class Student {
        public final String id, name, alias, legacyKey;
        public final int group, order;
        Student(String id, String name, String alias, String legacyKey, int group, int order) {
            this.id = id; this.name = name; this.alias = alias; this.legacyKey = legacyKey; this.group = group; this.order = order;
        }
        /** Tên thường gọi; không có thì tên đầy đủ. */
        public String display() { return alias != null && !alias.trim().isEmpty() ? alias : name; }
    }

    private static RosterDb instance;

    public static synchronized RosterDb get(Context c) {
        if (instance == null) {
            new File("/sdcard/EduXplore").mkdirs();
            instance = new RosterDb(c.getApplicationContext());
        }
        return instance;
    }

    private RosterDb(Context c) { super(c, FILE, null, VERSION); setWriteAheadLoggingEnabled(true); }

    @Override public void onCreate(SQLiteDatabase db) {
        db.execSQL("CREATE TABLE class(id TEXT PRIMARY KEY, name TEXT NOT NULL, year TEXT NOT NULL, groups INTEGER NOT NULL DEFAULT 3, UNIQUE(name, year))");
        // legacy_key = khoá tên cũ (điểm, ảnh, log cũ theo tên) để đối chiếu; sau khi chuyển hết thì bỏ qua
        db.execSQL("CREATE TABLE student(id TEXT PRIMARY KEY, class_id TEXT NOT NULL, name TEXT NOT NULL, alias TEXT, legacy_key TEXT, grp INTEGER NOT NULL DEFAULT 0, ord INTEGER NOT NULL DEFAULT 0, active INTEGER NOT NULL DEFAULT 1)");
        db.execSQL("CREATE INDEX student_class ON student(class_id)");
        db.execSQL("CREATE UNIQUE INDEX student_legacy ON student(class_id, legacy_key)");
        db.execSQL("CREATE TABLE attendance(day TEXT NOT NULL, student_id TEXT NOT NULL, status TEXT NOT NULL, source TEXT, at INTEGER, PRIMARY KEY(day, student_id))");
        db.execSQL("CREATE TABLE note(id INTEGER PRIMARY KEY AUTOINCREMENT, day TEXT NOT NULL, student_id TEXT, kind TEXT NOT NULL, text TEXT, at INTEGER)");
        db.execSQL("CREATE TABLE kv(k TEXT PRIMARY KEY, v TEXT)");
    }

    @Override public void onUpgrade(SQLiteDatabase db, int o, int n) { /* chưa có bản 2 */ }

    public static String newId() { return "s" + UUID.randomUUID().toString().replace("-", "").substring(0, 12); }

    // ---------- lớp ----------
    public String classId(String name, String year, boolean create) {
        SQLiteDatabase db = getWritableDatabase();
        try (Cursor c = db.rawQuery("SELECT id FROM class WHERE name=? AND year=?", new String[]{name, year})) {
            if (c.moveToFirst()) return c.getString(0);
        }
        if (!create) return null;
        String id = "c" + UUID.randomUUID().toString().replace("-", "").substring(0, 10);
        ContentValues v = new ContentValues();
        v.put("id", id); v.put("name", name); v.put("year", year);
        db.insert("class", null, v);
        return id;
    }

    public int groupCount(String classId) {
        try (Cursor c = getReadableDatabase().rawQuery("SELECT groups FROM class WHERE id=?", new String[]{classId})) {
            return c.moveToFirst() ? c.getInt(0) : 3;
        }
    }

    /** Đổi số tổ (2–4). */
    public void setGroupCount(String classId, int n) {
        ContentValues v = new ContentValues();
        v.put("groups", Math.max(2, Math.min(4, n)));
        getWritableDatabase().update("class", v, "id=?", new String[]{classId});
    }

    // ---------- học sinh ----------
    public List<Student> students(String classId) {
        List<Student> out = new ArrayList<>();
        try (Cursor c = getReadableDatabase().rawQuery(
                "SELECT id,name,alias,legacy_key,grp,ord FROM student WHERE class_id=? AND active=1 ORDER BY grp,ord,name", new String[]{classId})) {
            while (c.moveToNext()) out.add(new Student(c.getString(0), c.getString(1), c.getString(2), c.getString(3), c.getInt(4), c.getInt(5)));
        }
        return out;
    }

    public String addStudent(String classId, String name, String alias) {
        String id = newId();
        ContentValues v = new ContentValues();
        v.put("id", id); v.put("class_id", classId); v.put("name", name.trim().replaceAll("\\s+", " "));
        if (alias != null) v.put("alias", alias);
        getWritableDatabase().insert("student", null, v);
        return id;
    }

    /** Chuyển bạn sang tổ khác (0 = chưa chia tổ); xếp cuối tổ mới. */
    public void setGroup(String studentId, int group) {
        SQLiteDatabase db = getWritableDatabase();
        db.beginTransaction();
        try {
            int ord = 0;
            try (Cursor c = db.rawQuery("SELECT COALESCE(MAX(ord),-1)+1 FROM student WHERE grp=? AND class_id=(SELECT class_id FROM student WHERE id=?)",
                    new String[]{String.valueOf(group), studentId})) {
                if (c.moveToFirst()) ord = c.getInt(0);
            }
            ContentValues v = new ContentValues();
            v.put("grp", group); v.put("ord", ord);
            db.update("student", v, "id=?", new String[]{studentId});
            db.setTransactionSuccessful();
        } finally { db.endTransaction(); }
    }

    /** Ghi thứ tự một tổ (cô xếp tay): danh sách id theo thứ tự mới. */
    public void setOrder(List<String> idsInOrder) {
        SQLiteDatabase db = getWritableDatabase();
        db.beginTransaction();
        try {
            for (int i = 0; i < idsInOrder.size(); i++) {
                ContentValues v = new ContentValues();
                v.put("ord", i);
                db.update("student", v, "id=?", new String[]{idsInOrder.get(i)});
            }
            db.setTransactionSuccessful();
        } finally { db.endTransaction(); }
    }

    public Student findByName(String classId, String name) {
        for (Student s : students(classId)) if (s.name.equalsIgnoreCase(name.trim()) || s.display().equalsIgnoreCase(name.trim())) return s;
        return null;
    }

    // ---------- điểm danh, sổ lớp ----------
    /** status: "present" | "absent" | "late". day: yyyy-MM-dd (giờ tin cậy do nơi gọi cấp). */
    public void setAttendance(String day, String studentId, String status, String source) {
        ContentValues v = new ContentValues();
        v.put("day", day); v.put("student_id", studentId); v.put("status", status);
        v.put("source", source); v.put("at", System.currentTimeMillis());
        getWritableDatabase().insertWithOnConflict("attendance", null, v, SQLiteDatabase.CONFLICT_REPLACE);
    }

    public String attendance(String day, String studentId) {
        try (Cursor c = getReadableDatabase().rawQuery("SELECT status FROM attendance WHERE day=? AND student_id=?", new String[]{day, studentId})) {
            return c.moveToFirst() ? c.getString(0) : null;
        }
    }

    /** Sổ lớp: chỉ ghi, không đọc ra loa/máy chiếu. kind: "homework" | "behavior" | "praise" | "other". */
    public void addNote(String day, String studentId, String kind, String text) {
        ContentValues v = new ContentValues();
        v.put("day", day); v.put("student_id", studentId); v.put("kind", kind); v.put("text", text);
        v.put("at", System.currentTimeMillis());
        getWritableDatabase().insert("note", null, v);
    }

    // ---------- trạng thái nhỏ (tiến trình lượt, ngày xác nhận giờ...) ----------
    public String getKv(String k) {
        try (Cursor c = getReadableDatabase().rawQuery("SELECT v FROM kv WHERE k=?", new String[]{k})) {
            return c.moveToFirst() ? c.getString(0) : null;
        }
    }

    public void putKv(String k, String v) {
        ContentValues cv = new ContentValues();
        cv.put("k", k); cv.put("v", v);
        getWritableDatabase().insertWithOnConflict("kv", null, cv, SQLiteDatabase.CONFLICT_REPLACE);
    }

    // ---------- chuyển dữ liệu cũ ----------
    /** Nạp lớp + học sinh từ enrolled.json / roster.json / classes.json (qua {@link ClassRepo}) vào DB. Chạy lại an toàn:
     *  bạn đã có (cùng lớp + khoá cũ) được cập nhật tổ/tên gọi, không tạo trùng. Trả số bạn mới thêm. */
    public int importLegacy(String year) {
        ClassRepo.Snapshot snap = ClassRepo.load();
        SQLiteDatabase db = getWritableDatabase();
        int added = 0;
        db.beginTransaction();
        try {
            for (String cls : snap.classes) classId(cls, year, true);
            for (ClassRepo.Student s : snap.students) {
                if (s.className == null || s.className.isEmpty()) continue;
                String cid = classId(s.className, year, true);
                String existing = null;
                try (Cursor c = db.rawQuery("SELECT id FROM student WHERE class_id=? AND legacy_key=?", new String[]{cid, s.name})) {
                    if (c.moveToFirst()) existing = c.getString(0);
                }
                ContentValues v = new ContentValues();
                v.put("grp", s.group);
                if (!s.display.equals(s.full)) v.put("alias", s.display);
                if (existing != null) {
                    db.update("student", v, "id=?", new String[]{existing});
                } else {
                    v.put("id", newId()); v.put("class_id", cid); v.put("name", s.full); v.put("legacy_key", s.name);
                    v.put("ord", added);
                    db.insert("student", null, v);
                    added++;
                }
            }
            db.setTransactionSuccessful();
        } finally { db.endTransaction(); }
        return added;
    }

    // ---------- sao lưu ----------
    /** Chép DB sang tệp sao lưu (đóng WAL trước). */
    public File backup(File dir) throws java.io.IOException {
        getWritableDatabase().rawQuery("PRAGMA wal_checkpoint(FULL)", null).close();
        dir.mkdirs();
        File out = new File(dir, "roster_" + new java.text.SimpleDateFormat("yyyyMMdd_HHmmss", java.util.Locale.US).format(new java.util.Date()) + ".db");
        try (java.io.InputStream in = new java.io.FileInputStream(FILE); java.io.OutputStream o = new java.io.FileOutputStream(out)) {
            byte[] buf = new byte[65536]; int n;
            while ((n = in.read(buf)) > 0) o.write(buf, 0, n);
        }
        return out;
    }
}
