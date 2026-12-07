package com.eduxplore.control.ui;

import android.util.JsonReader;
import android.util.JsonToken;
import android.util.Log;

import java.io.File;
import java.io.FileInputStream;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Set;

/** Danh sách lớp + học sinh THẬT do "Quản lý lớp" (FaceEnrollAndroidLib/AttendanceStore.kt) ghi ở
 *  /sdcard/EduXplore/ — thay cho MockData cũ:
 *   • classes.json  — mảng tên lớp (gồm cả lớp rỗng chưa có ai).
 *   • enrolled.json — mảng người đã đăng ký; chỉ đọc name/alias/className, BỎ QUA mảng samples (embedding
 *     rất nặng) bằng JsonReader streaming nên không phải dựng cả file vào bộ nhớ.
 *  • roster.json  — bản nhỏ dễ sửa (FaceEnroll nạp lại mỗi lần mở Quản lý lớp, chỉ THÊM, không xoá): học sinh nhập mới ở chế độ TEST
 *     ghi vào đây ([addStudent]) → hiện ngay trong load() dù chưa vào Quản lý lớp.
 *  KHÔNG bao giờ ghi enrolled.json/classes.json (embedding nặng, do FaceEnroll quản). Gọi load() ở luồng nền. */
public final class ClassRepo {
    private static final String TAG = "ClassRepo";
    private static final String DIR = "/sdcard/EduXplore";

    private ClassRepo() {}

    public static final class Student {
        /** Khoá nhận diện (tên thật) — cùng khoá Unity gửi lên trong breakdown người chơi. */
        public final String name;
        /** Tên thường gọi hiện trên UI (alias nếu có, không thì tên thật — giống AttendanceStore.aliasOf). */
        public final String display;
        public final String className;
        /** Tổ 1-4, 0 = chưa chia tổ. */
        public final int group;
        Student(String name, String alias, String className, int group) {
            this.name = name;
            this.display = alias != null && !alias.trim().isEmpty() ? alias.trim() : name;
            this.className = className;
            this.group = group;
        }
    }

    public static final class Snapshot {
        public final List<String> classes = new ArrayList<>();
        public final List<Student> students = new ArrayList<>();

        public List<Student> inClass(String className) {
            List<Student> out = new ArrayList<>();
            if (className == null) return out;
            for (Student s : students) if (className.equals(s.className)) out.add(s);
            return out;
        }
    }

    public static Snapshot load() {
        Snapshot snap = new Snapshot();
        Set<String> classSet = new LinkedHashSet<>();

        File classesFile = new File(DIR, "classes.json");
        if (classesFile.exists()) {
            try (JsonReader r = new JsonReader(new InputStreamReader(new FileInputStream(classesFile), StandardCharsets.UTF_8))) {
                r.beginArray();
                while (r.hasNext()) {
                    if (r.peek() == JsonToken.STRING) classSet.add(r.nextString()); else r.skipValue();
                }
                r.endArray();
            } catch (Exception e) {
                Log.e(TAG, "đọc classes.json lỗi: " + e);
            }
        }

        File enrolledFile = new File(DIR, "enrolled.json");
        if (enrolledFile.exists()) {
            try (JsonReader r = new JsonReader(new InputStreamReader(new FileInputStream(enrolledFile), StandardCharsets.UTF_8))) {
                r.beginArray();
                while (r.hasNext()) {
                    String name = null, alias = null, cls = null;
                    int group = 0;
                    r.beginObject();
                    while (r.hasNext()) {
                        String key = r.nextName();
                        if (r.peek() == JsonToken.NULL) { r.skipValue(); continue; }
                        if ("name".equals(key)) name = r.nextString();
                        else if ("alias".equals(key)) alias = r.nextString();
                        else if ("className".equals(key)) cls = r.nextString();
                        else if ("group".equals(key) && r.peek() == JsonToken.NUMBER) group = r.nextInt();
                        else r.skipValue(); // samples/embedding/gender/birthdate...
                    }
                    r.endObject();
                    if (name == null) continue;
                    snap.students.add(new Student(name, alias, cls, group >= 1 && group <= 4 ? group : 0));
                    if (cls != null && !cls.isEmpty()) classSet.add(cls);
                }
                r.endArray();
            } catch (Exception e) {
                Log.e(TAG, "đọc enrolled.json lỗi: " + e);
            }
        }

        mergeRoster(snap, classSet);
        snap.classes.addAll(classSet);
        return snap;
    }

    private static File rosterFile() { return new File(DIR, "roster.json"); }

    /** Học sinh có trong roster.json mà enrolled.json chưa có (vừa thêm ở chế độ TEST, chờ FaceEnroll nạp) → gộp vào snapshot. */
    private static void mergeRoster(Snapshot snap, Set<String> classSet) {
        File f = rosterFile();
        if (!f.exists()) return;
        try {
            org.json.JSONObject root = new org.json.JSONObject(readAll(f));
            org.json.JSONArray cs = root.optJSONArray("classes");
            if (cs == null) return;
            Set<String> have = new LinkedHashSet<>();
            for (Student st : snap.students) have.add(st.name);
            for (int i = 0; i < cs.length(); i++) {
                org.json.JSONObject co = cs.getJSONObject(i);
                String cname = co.optString("name", "").trim();
                if (cname.isEmpty()) continue;
                classSet.add(cname);
                org.json.JSONArray ss = co.optJSONArray("students");
                if (ss == null) continue;
                for (int j = 0; j < ss.length(); j++) {
                    org.json.JSONObject so = ss.getJSONObject(j);
                    String name = so.optString("name", "").trim();
                    if (name.isEmpty() || have.contains(name)) continue;
                    String alias = so.isNull("alias") ? null : so.optString("alias", null);
                    int g = so.optInt("group", 0);
                    snap.students.add(new Student(name, alias, cname, g >= 1 && g <= 4 ? g : 0));
                    have.add(name);
                }
            }
        } catch (Exception e) {
            Log.e(TAG, "đọc roster.json lỗi: " + e);
        }
    }

    private static String readAll(File f) throws java.io.IOException {
        try (java.io.InputStream in = new FileInputStream(f)) {
            java.io.ByteArrayOutputStream bo = new java.io.ByteArrayOutputStream();
            byte[] buf = new byte[8192]; int n;
            while ((n = in.read(buf)) > 0) bo.write(buf, 0, n);
            return bo.toString("UTF-8");
        }
    }

    /** Thêm học sinh MỚI vào lớp (ghi roster.json, giữ nguyên phần còn lại của file) và vào snapshot đang dùng.
     *  FaceEnroll nạp file này ở lần mở Quản lý lớp kế tiếp (thêm học sinh "Cần ảnh"). Trả null nếu ghi lỗi (vd roster.json đang hỏng cú pháp). */
    public static Student addStudent(Snapshot snap, String className, String name) {
        if (className == null || name == null || name.trim().isEmpty()) return null;
        name = name.trim();
        for (Student st : snap.students) if (st.name.equalsIgnoreCase(name) && className.equals(st.className)) return st;
        try {
            File f = rosterFile();
            org.json.JSONObject root = f.exists() ? new org.json.JSONObject(readAll(f)) : new org.json.JSONObject().put("version", 1);
            org.json.JSONArray cs = root.optJSONArray("classes");
            if (cs == null) { cs = new org.json.JSONArray(); root.put("classes", cs); }
            org.json.JSONObject target = null;
            for (int i = 0; i < cs.length(); i++) if (className.equals(cs.getJSONObject(i).optString("name"))) { target = cs.getJSONObject(i); break; }
            if (target == null) { target = new org.json.JSONObject().put("name", className).put("students", new org.json.JSONArray()); cs.put(target); }
            org.json.JSONArray ss = target.optJSONArray("students");
            if (ss == null) { ss = new org.json.JSONArray(); target.put("students", ss); }
            ss.put(new org.json.JSONObject().put("name", name).put("gender", "nam"));
            File parent = f.getParentFile(); if (parent != null) parent.mkdirs();
            java.io.FileOutputStream out = new java.io.FileOutputStream(f);
            try { out.write(root.toString(2).getBytes(StandardCharsets.UTF_8)); } finally { out.close(); }
            Student st = new Student(name, null, className, 0);
            snap.students.add(st);
            if (!snap.classes.contains(className)) snap.classes.add(className);
            return st;
        } catch (Exception e) {
            Log.e(TAG, "ghi roster.json lỗi: " + e);
            return null;
        }
    }
}
