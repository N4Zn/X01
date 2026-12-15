package com.faceattendance.app

import android.app.AlertDialog
import android.content.Intent
import android.graphics.Color
import android.graphics.Typeface
import android.graphics.drawable.GradientDrawable
import android.os.Bundle
import android.view.Gravity
import android.view.View
import android.view.ViewGroup
import android.widget.ArrayAdapter
import android.widget.Button
import android.widget.EditText
import android.widget.FrameLayout
import android.widget.ImageView
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.Spinner
import android.widget.TextView
import android.widget.Toast
import androidx.appcompat.app.AppCompatActivity
import java.text.Collator
import java.util.Locale

/**
 * "Quản lý lớp" — entry point mới, thay MainActivity (màn camera) làm icon launcher chính của
 * FA. Bố cục 2 cột kiểu master-detail (giống ControlActivity: rail trái cố định + nội dung phải)
 * — cột trái là danh sách lớp (cuộn được nếu dài), bấm 1 lớp thì cột phải hiện danh sách học
 * sinh của đúng lớp đó, không chuyển hẳn sang màn khác. Dựng 100% bằng code (LinearLayout lồng
 * nhau, không RecyclerView/XML), cùng phong cách `showManageStudentsDialog()`/
 * `showStudentSamplesDialog()` đã có sẵn trong MainActivity.kt.
 *
 * Các thao tác thật (chụp camera, chọn ảnh từ thư viện, xem/xoá từng mẫu ảnh) đều giao lại cho
 * MainActivity qua Intent tường minh — không viết lại pipeline nhận diện/enroll ở đây.
 *
 * Bảng màu: nền sáng, đồng bộ với Launcher (D:\X_projects\Launcher) — xem hằng số màu bên dưới.
 */
class ClassManagementActivity : AppCompatActivity() {

    private lateinit var attendanceStore: AttendanceStore
    /** Điểm/lịch sử THẬT (đọc class_rounds.jsonl do ControlActivity ghi) — nạp lại mỗi onResume. */
    private lateinit var scoreBook: ScoreBook
    /** Điểm tổng theo tên thật, tính 1 lần/lần refreshAll() (sort + render đều dùng lại). */
    private val scoreCache = HashMap<String, Int>()

    private lateinit var addClassBtn: TextView
    private lateinit var classRailList: LinearLayout
    private lateinit var rightHeader: LinearLayout
    private lateinit var rightHeaderTitle: TextView
    private lateinit var renameBtn: TextView
    private lateinit var actionButtonsRow: LinearLayout
    private lateinit var dupWarningBadge: TextView
    private lateinit var viewModeBtn: TextView
    private lateinit var sortAliasBtn: TextView
    private lateinit var studentArea: FrameLayout
    private lateinit var sortRealBtn: TextView
    private lateinit var sortScoreBtn: TextView
    private lateinit var scroll: ScrollView

    /** Lớp đang chọn ở cột trái — null nếu chưa có lớp nào (hoặc chưa tạo lớp nào cả). */
    private var currentClass: String? = null

    /** "grid" (lưới ảnh, mặc định) hoặc "list" (danh sách hàng ngang, tên thường gọi/tên thật
     * tách cột) — xem nút viewModeBtn. */
    private var viewMode: String = "grid"
    /** "alias" (tên thường gọi), "real" (tên thật), hoặc "score" (điểm) — quyết định
     * sortedRoster() sắp theo cột nào, và cột nào được hiện thành tên chính (in đậm) ở cả 2 chế
     * độ xem. */
    private var sortMode: String = "alias"
    /** true = A→Z, false = Z→A — bấm lại đúng nút đang active (sortAliasBtn/sortRealBtn) thì đảo
     * chiều; bấm sang nút còn lại thì luôn reset về A→Z. */
    private var sortAscending: Boolean = true

    /** Nhóm học sinh (theo tên thật) bị trùng tên thường gọi trong lớp đang xem — set lại mỗi
     * lần renderRightPanel(), đọc lại khi bấm dupWarningBadge để hiện dialog đề xuất đổi tên. */
    private var currentDupGroups: List<List<String>> = emptyList()

    // Vietnamese-locale, accent/case-insensitive collator — dùng để sắp xếp theo TÊN (âm tiết
    // cuối), không phải theo cả chuỗi, vì tên đệm/họ đứng trước không quyết định thứ tự alphabet
    // theo cách gọi tên quen thuộc (vd "Khánh Vy" xếp theo "Vy", không phải "Khánh").
    private val vnCollator: Collator = Collator.getInstance(Locale.forLanguageTag("vi")).apply {
        strength = Collator.PRIMARY
    }
    /** Tách thành list từ cuối lên đầu: "Nguyễn Văn An" -> ["An", "Văn", "Nguyễn"]. So khớp danh
     * sách đã đảo này theo từng vị trí (âm tiết TÊN trước, rồi tới đệm, rồi tới họ) là cách sắp
     * xếp tên Việt Nam đúng chuẩn — so y hệt kiểu 1 chuỗi cắt lấy âm tiết cuối sẽ SAI khi 2 tên
     * trùng âm tiết cuối nhưng khác đệm (vd "Vũ Minh An" và "Nguyễn Văn An" đều tận cùng "An" —
     * cắt 1 âm tiết sẽ coi 2 tên này ngang hàng rồi phá hoà bằng cả chuỗi, tức sắp theo HỌ thay vì
     * theo TÊN/đệm, kết quả "...Văn An" nhảy lên trước "Minh An" một cách vô lý). */
    private fun reversedWords(s: String): List<String> =
        attendanceStore.baseName(s).trim().split(Regex("\\s+")).filter { it.isNotEmpty() }.asReversed()

    /** Điểm tổng THẬT của 1 học sinh (trung bình các môn đã chơi, thang 100) — cùng công thức với
     * ControlActivity, xem ScoreBook. -1 = chưa chơi gì → UI in "-" (KHÔNG phải 0). */
    private fun scoreOf(name: String): Int = scoreCache.getOrPut(name) { scoreBook.totalScore(name) }

    /** Sắp theo tên thường gọi/tên thật/điểm (tuỳ sortMode), chiều tăng/giảm (tuỳ sortAscending)
     * — xem reversedWords() ở trên cho lý do so tên theo từng âm tiết từ cuối lên. */
    private fun sortedRoster(names: List<String>): List<String> {
        if (sortMode == "score") {
            // Bạn chưa có điểm (-1) luôn nằm cuối, bất kể chiều sort; cùng điểm thì theo tên thường gọi.
            val cmp = Comparator<String> { a, b ->
                val sa = scoreOf(a)
                val sb = scoreOf(b)
                when {
                    (sa < 0) != (sb < 0) -> if (sa < 0) 1 else -1
                    sa != sb -> if (sortAscending) sa.compareTo(sb) else sb.compareTo(sa)
                    else -> vnCollator.compare(attendanceStore.aliasOf(a), attendanceStore.aliasOf(b))
                }
            }
            return names.sortedWith(cmp)
        }
        val keyOf: (String) -> String = if (sortMode == "real") { n -> n } else { n -> attendanceStore.aliasOf(n) }
        val cmp = Comparator<String> { a, b ->
            val wa = reversedWords(keyOf(a))
            val wb = reversedWords(keyOf(b))
            var result = 0
            for (i in 0 until minOf(wa.size, wb.size)) {
                result = vnCollator.compare(wa[i], wb[i])
                if (result != 0) break
            }
            if (result == 0) result = wa.size - wb.size
            if (result != 0) { if (sortAscending) result else -result }
            else attendanceStore.dupSuffix(a).compareTo(attendanceStore.dupSuffix(b))   // trùng tên thật: bạn gốc trước, (B), (C)... liền kề
        }
        return names.sortedWith(cmp)
    }

    /** Nhóm các học sinh (theo tên thật) có tên thường gọi trùng nhau trong cùng danh sách. */
    private fun findDuplicateAliasGroups(names: List<String>): List<List<String>> =
        names.groupBy { attendanceStore.aliasOf(it) }.values.filter { it.size > 1 }

    /** Đề xuất tên thường gọi phân biệt khi trùng: Họ + Tên (bỏ tên đệm ở giữa), ví dụ
     * "Nguyễn Văn An" / "Lê Văn An" cùng có tên thường gọi mặc định "Văn An" -> đề xuất
     * "Nguyễn An" / "Lê An". */
    private fun suggestedAlias(realName: String): String {
        val parts = realName.trim().split(Regex("\\s+")).filter { it.isNotEmpty() }
        return if (parts.size >= 2) "${parts.first()} ${parts.last()}" else realName
    }

    private val dp get() = resources.displayMetrics.density
    private fun px(v: Int) = (v * dp).toInt()

    // ── Bảng màu sáng, cùng token với Launcher/ControlActivity ─────────────────────────────
    private val cBg        = Color.parseColor("#F5F1E8")
    private val cRail       = Color.parseColor("#F8F5EC")
    private val cCard       = Color.parseColor("#FFFFFF")
    private val cCardLine   = Color.parseColor("#E5DFD0")
    private val cText       = Color.parseColor("#2A2338")
    private val cTextDim    = Color.parseColor("#6E6580")
    private val cTextFaint  = Color.parseColor("#9990A8")
    private val cAccent     = Color.parseColor("#5B3F9E")
    private val cAccentDim  = Color.parseColor("#EFE9FB")
    private val cWarn       = Color.parseColor("#C98A1F")
    private val cGood       = Color.parseColor("#2F9E6E")
    private val cBad        = Color.parseColor("#C0392B")

    private val cMale   = 0xFF3E7FD1.toInt() // xanh blue — nam
    private val cFemale = 0xFFD6336C.toInt() // hồng đậm — nữ (trước dùng tím nhạt, hơi trung tính)
    private fun colorFor(gender: String): Int = if (gender == "nu") cFemale else cMale
    /** Chữ đầu tên đầu + chữ đầu tên cuối, vd "Vũ Minh An" -> "VA" (giống bản xem trước HTML) —
     * chỉ 1 chữ nếu tên có đúng 1 âm tiết. */
    private fun initialOf(name: String): String {
        val parts = attendanceStore.baseName(name).trim().split(Regex("\\s+")).filter { it.isNotEmpty() }
        val first = parts.firstOrNull()?.firstOrNull()?.uppercaseChar() ?: return "?"
        val last = if (parts.size > 1) parts.last().firstOrNull()?.uppercaseChar() else null
        return if (last != null) "$first$last" else first.toString()
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        CrashLog.install("ClassManagementActivity")
        attendanceStore = AttendanceStore(this)
        scoreBook = ScoreBook(this)
        setContentView(buildRoot())
        refreshAll()
        reportRosterImport()
    }

    /** Báo kết quả nạp /sdcard/EduXplore/roster.json (xem AttendanceStore): lỗi cú pháp hoặc có học sinh mới. */
    private fun reportRosterImport() {
        attendanceStore.rosterImportError?.let {
            Toast.makeText(this, "roster.json lỗi, chưa nạp: $it", Toast.LENGTH_LONG).show()
        } ?: attendanceStore.rosterAddedCount.takeIf { it > 0 }?.let {
            Toast.makeText(this, "Đã nạp roster.json: thêm $it học sinh mới", Toast.LENGTH_SHORT).show()
        }
    }

    override fun onResume() {
        super.onResume()
        // Quay lại từ MainActivity (vừa enroll/xoá/đổi tên...) — đọc lại dữ liệu từ đĩa và vẽ
        // lại toàn bộ (rail + nội dung lớp đang chọn).
        attendanceStore = AttendanceStore(this)
        scoreBook = ScoreBook(this)
        refreshAll()
        reportRosterImport()
    }

    /** Vẽ lại rail (danh sách lớp) + panel phải (học sinh của lớp đang chọn), giữ nguyên lựa
     * chọn hiện tại nếu lớp đó vẫn còn tồn tại; nếu không thì tự chọn lớp đầu tiên. */
    private fun refreshAll() {
        scoreCache.clear()
        val classes = attendanceStore.allClassNames()
        // Lớp đang dùng chung với tab Lớp học (ControlActivity) + nhận diện trong game: ưu tiên lớp đã ghi, không có thì lớp đầu tiên.
        if (currentClass !in classes) currentClass = ActiveClass.read()?.takeIf { it in classes } ?: classes.firstOrNull()
        ActiveClass.write(currentClass)
        renderClassRail(classes)
        renderRightPanel()
    }

    // ─────────────────────────────────────────────────────────────────────────  layout

    private fun buildRoot(): View {
        val root = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setBackgroundColor(cBg)
        }

        // Chữ "Quản lý lớp" đẩy kịch lề trái (không còn căn theo bề rộng rail bên dưới nữa) +
        // nút "+ Thêm lớp" ngay cạnh nó — logo đẩy hẳn sang phải, đồng bộ bố cục với top bar của
        // ControlActivity (logo luôn ở góc phải), tránh logo to đè lên chữ tiêu đề.
        val header = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            setPadding(px(20), px(16), px(16), px(14))
        }
        header.addView(TextView(this).apply {
            text = "Quản lý lớp"
            textSize = 22f
            setTypeface(typeface, Typeface.BOLD)
            setTextColor(cText)
        })
        addClassBtn = pillButton("+ Thêm lớp") { promptAddClass() }
        addClassBtn.layoutParams = LinearLayout.LayoutParams(
            ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT
        ).also { it.marginStart = px(8) }
        header.addView(addClassBtn)
        // Chỉnh 3 vùng nhận diện (2 vùng game + vùng chữ nhật enroll) — mở màn camera ở chế độ chỉnh vùng.
        header.addView(pillButton("⚙ Vùng nhận diện") {
            startActivity(Intent(this, MainActivity::class.java).apply {
                putExtra(MainActivity.EXTRA_MODE, MainActivity.MODE_ZONE_SETUP)
            })
        }.also {
            it.layoutParams = LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT
            ).also { lp -> lp.marginStart = px(8) }
        })
        header.addView(View(this).apply {
            layoutParams = LinearLayout.LayoutParams(0, 0, 1f) // đẩy logo sát lề phải
        })
        header.addView(ImageView(this).apply {
            setImageResource(R.drawable.logo_eduxplore)
            adjustViewBounds = true
            scaleType = ImageView.ScaleType.FIT_END
            layoutParams = LinearLayout.LayoutParams(px(120), px(46))
        })
        root.addView(header)

        val body = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            layoutParams = LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, 0, 1f)
        }
        root.addView(body)

        // Cột trái: danh sách lớp — cố định bề rộng, cuộn được nếu dài (giống rail của
        // ControlActivity, xem activity_control.xml action_zone).
        val classRailScroll = ScrollView(this).apply {
            layoutParams = LinearLayout.LayoutParams(px(220), ViewGroup.LayoutParams.MATCH_PARENT)
            setBackgroundColor(cRail)
        }
        classRailList = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(px(12), px(12), px(12), px(12))
        }
        classRailScroll.addView(classRailList)
        body.addView(classRailScroll)

        body.addView(View(this).apply {
            layoutParams = LinearLayout.LayoutParams(px(1), ViewGroup.LayoutParams.MATCH_PARENT)
            setBackgroundColor(cCardLine)
        })

        // Cột phải: học sinh của lớp đang chọn.
        // 1 ScrollView DUY NHẤT chứa TẤT CẢ (header + thanh công cụ + vùng học sinh) — 2 lần sửa
        // trước (LinearLayout+weight, rồi RelativeLayout với vùng cuộn riêng neo dưới header) đều
        // KHÔNG fix được — dump lại trên máy K02 thật (2026-09-18) vẫn thấy y hệt hiện tượng cũ
        // dù đổi hẳn cơ chế định vị, nên nguyên nhân gốc không phải do weight/RelativeLayout như
        // đoán ban đầu. Chuyển hẳn sang cấu trúc đơn giản nhất có thể - 1 LinearLayout dọc
        // (scrollContent) trong 1 ScrollView, không còn "vùng cố định + vùng cuộn riêng" nữa -
        // để loại trừ hoàn toàn khả năng lỗi đo layout dạng 2-vùng. Đánh đổi: header/thanh công
        // cụ giờ cuộn theo luôn thay vì dính cố định trên đỉnh.
        val rightCol = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            layoutParams = LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.MATCH_PARENT, 1f)
        }
        body.addView(rightCol)

        scroll = ScrollView(this).apply {
            layoutParams = LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT
            )
        }
        rightCol.addView(scroll)

        val scrollContent = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            layoutParams = LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT
            )
        }
        scroll.addView(scrollContent)
        val topBlock = scrollContent

        // Tất cả trên 1 hàng: tên lớp (bấm để đổi tên) + icon bút chì, để dành không gian cho tên
        // lớp dài — 3 nút phụ + cảnh báo trùng tên dồn hẳn sát lề phải cạnh nhau bằng spacer.
        rightHeader = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            setPadding(px(20), px(14), px(20), px(14))
        }
        rightHeaderTitle = TextView(this).apply {
            textSize = 20f
            setTypeface(typeface, Typeface.BOLD)
            setTextColor(cText)
            isClickable = true
            isFocusable = true
            setPadding(px(4), px(4), px(4), px(4))
            setOnClickListener { currentClass?.let { promptRenameClass(it) } }
        }
        rightHeader.addView(rightHeaderTitle)
        renameBtn = TextView(this).apply {
            text = "✏"
            textSize = 15f
            setTextColor(cAccent)
            setPadding(px(6), px(6), px(6), px(6))
            rotation = 135f // glyph render nằm ngang trên font máy — xoay chéo cho giống bút chì thật (135, không phải -45, vì -45 làm đầu bút lộn ngược)
            setOnClickListener { currentClass?.let { promptRenameClass(it) } }
        }
        rightHeader.addView(renameBtn)
        rightHeader.addView(View(this).apply {
            layoutParams = LinearLayout.LayoutParams(0, 0, 1f) // đẩy 3 nút phụ + cảnh báo sát lề phải
        })
        actionButtonsRow = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL }
        actionButtonsRow.addView(smallActionButton("+ Học sinh mới") { onAddStudentClicked() })
        actionButtonsRow.addView(smallActionButton("Camera") { onCheckCameraClicked() })
        actionButtonsRow.addView(smallActionButton("Thêm từ camera") { onAddStudentClicked() })
        actionButtonsRow.addView(smallActionButton("Thêm từ ảnh") { onBulkAddClicked() })
        actionButtonsRow.addView(smallActionButton("Từ DS đã có") { onAssignExistingClicked() })
        rightHeader.addView(actionButtonsRow)
        // Cảnh báo trùng tên thường gọi trong lớp — ngay cạnh 3 nút phụ, sát góc trên-phải, ẩn khi
        // không có trùng. Bấm vào hiện dialog đề xuất đổi tên phân biệt (xem showDuplicateAliasDialog).
        dupWarningBadge = TextView(this).apply {
            text = "⚠"
            textSize = 26f // to hơn cho dễ bấm — trước 18f hơi nhỏ so với vùng chạm
            setTextColor(cWarn)
            setPadding(px(12), px(8), px(12), px(8))
            visibility = View.GONE
            setOnClickListener { showDuplicateAliasDialog() }
        }
        rightHeader.addView(dupWarningBadge)
        topBlock.addView(rightHeader)

        // Hàng công cụ phụ: chuyển lưới/danh sách + chọn cột sắp xếp — tách riêng khỏi rightHeader
        // (đã khá đầy) thành 1 hàng mỏng ngay trên vùng cuộn danh sách học sinh.
        val listControlsRow = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            setPadding(px(20), 0, px(20), px(10))
        }
        viewModeBtn = pillButton("☰ Xem dạng danh sách") { toggleViewMode() }
        listControlsRow.addView(viewModeBtn)
        listControlsRow.addView(View(this).apply {
            layoutParams = LinearLayout.LayoutParams(px(18), ViewGroup.LayoutParams.WRAP_CONTENT)
        })
        listControlsRow.addView(TextView(this).apply {
            text = "Sắp xếp:"
            textSize = 12f
            setTextColor(cTextFaint)
            setPadding(0, 0, px(8), 0)
        })
        sortAliasBtn = sortToggleButton("Tên thường gọi") { setSortMode("alias") }
        sortRealBtn = sortToggleButton("Tên thật") { setSortMode("real") }
        sortScoreBtn = sortToggleButton("Điểm") { setSortMode("score") }
        listControlsRow.addView(sortAliasBtn)
        listControlsRow.addView(sortRealBtn)
        listControlsRow.addView(sortScoreBtn)
        topBlock.addView(listControlsRow)

        studentArea = FrameLayout(this).apply {
            layoutParams = LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT
            )
        }
        scrollContent.addView(studentArea)
        return root
    }

    private fun pillButton(label: String, onClick: () -> Unit): TextView = TextView(this).apply {
        text = label
        setTextColor(cAccent)
        textSize = 14f
        setTypeface(typeface, Typeface.BOLD)
        setPadding(px(12), px(8), px(12), px(8))
        setOnClickListener { onClick() }
    }

    /** Nút dạng segmented-control (2 lựa chọn cạnh nhau, 1 cái luôn "active") — dùng cho chọn cột
     * sắp xếp. Trạng thái active/inactive được set lại mỗi renderRightPanel() qua styleSortToggle(). */
    private fun sortToggleButton(label: String, onClick: () -> Unit): TextView = TextView(this).apply {
        text = label
        textSize = 11.5f
        setTypeface(typeface, Typeface.BOLD)
        setPadding(px(10), px(6), px(10), px(6))
        layoutParams = LinearLayout.LayoutParams(
            ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT
        ).also { it.marginEnd = px(6) }
        setOnClickListener { onClick() }
    }

    private fun styleSortToggle(v: TextView, active: Boolean) {
        v.setTextColor(if (active) Color.WHITE else cAccent)
        v.background = GradientDrawable().apply {
            setColor(if (active) cAccent else Color.TRANSPARENT)
            setStroke(px(1), cAccent)
            cornerRadius = px(8).toFloat()
        }
    }

    private fun toggleViewMode() {
        viewMode = if (viewMode == "grid") "list" else "grid"
        renderRightPanel()
    }

    private fun setSortMode(mode: String) {
        if (sortMode == mode) {
            sortAscending = !sortAscending // bấm lại đúng cột đang sort -> đảo chiều
        } else {
            sortMode = mode
            // Đổi sang cột khác -> reset chiều mặc định: tên A->Z, điểm cao->thấp (giống roster
            // mặc định "Tổng" giảm dần bên ControlActivity).
            sortAscending = mode != "score"
        }
        renderRightPanel()
    }

    /** Nút nhỏ, gọn cho chức năng phụ (thêm học sinh/từ camera/từ ảnh) — không stretch full-width
     * như Button mặc định, chỉ vừa đủ chữ, xếp cạnh nhau ở cuối hàng tiêu đề lớp. */
    private fun smallActionButton(label: String, onClick: () -> Unit): TextView = TextView(this).apply {
        text = label
        textSize = 13.5f
        setTypeface(typeface, Typeface.BOLD)
        setTextColor(Color.WHITE)
        background = GradientDrawable().apply {
            setColor(cAccent)
            cornerRadius = px(8).toFloat()
        }
        setPadding(px(12), px(8), px(12), px(8))
        layoutParams = LinearLayout.LayoutParams(
            ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT
        ).also { it.marginStart = px(6) }
        setOnClickListener { onClick() }
    }

    /** Xếp items thành lưới N cột bằng LinearLayout lồng nhau (không cần RecyclerView/GridLayout
     * cho vài chục item — cùng phong cách "build View bằng tay" đã dùng trong MainActivity). */
    private fun buildGrid(items: List<View>, columns: Int = 3): View {
        val container = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL }
        var i = 0
        while (i < items.size) {
            val row = LinearLayout(this).apply {
                orientation = LinearLayout.HORIZONTAL
                layoutParams = LinearLayout.LayoutParams(
                    ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT
                ).also { it.topMargin = px(4) }
            }
            for (c in 0 until columns) {
                val cell = FrameLayout(this).apply {
                    layoutParams = LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f).also {
                        if (c < columns - 1) it.marginEnd = px(10)
                    }
                }
                if (i < items.size) {
                    // Card phải fill hết bề rộng cell (MATCH_PARENT) — nếu không, FrameLayout mặc
                    // định wrap_content theo nội dung riêng của từng card (tên dài/ngắn khác nhau),
                    // khiến các card trong cùng 1 hàng to nhỏ lệch nhau dù cell đã đều nhau.
                    items[i].layoutParams = FrameLayout.LayoutParams(
                        ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT
                    )
                    cell.addView(items[i])
                    i++
                }
                row.addView(cell)
            }
            container.addView(row)
        }
        return container
    }

    private fun emptyState(msg: String): View = TextView(this).apply {
        text = msg
        setTextColor(cTextFaint)
        textSize = 14f
        gravity = Gravity.CENTER
        setPadding(px(40), px(60), px(40), px(60))
    }

    private fun card(onClick: () -> Unit): LinearLayout = LinearLayout(this).apply {
        orientation = LinearLayout.VERTICAL
        setPadding(px(14), px(14), px(14), px(14))
        background = GradientDrawable().apply {
            setColor(cCard)
            setStroke(px(1), cCardLine)
            cornerRadius = px(14).toFloat()
        }
        elevation = px(2).toFloat()
        isClickable = true
        isFocusable = true
        setOnClickListener { onClick() }
    }

    /** Circular avatar: the student's representative sample photo if one exists, otherwise a
     * colored circle with their name's initial (same "no photo yet" look the roster/photo grids
     * use to flag someone as needing a picture). */
    private fun avatarWithInitial(name: String, sizeDp: Int, photoPath: String?, gender: String): View {
        val sizePx = px(sizeDp)
        val bmp = photoPath?.let { attendanceStore.loadPhotoBitmap(it, sizePx) }
        val frame = FrameLayout(this).apply {
            layoutParams = LinearLayout.LayoutParams(sizePx, sizePx)
        }
        frame.addView(ImageView(this).apply {
            layoutParams = FrameLayout.LayoutParams(sizePx, sizePx)
            scaleType = ImageView.ScaleType.CENTER_CROP
            background = GradientDrawable().apply {
                shape = GradientDrawable.OVAL
                setColor(if (bmp != null) cCardLine else colorFor(gender))
            }
            clipToOutline = true
            if (bmp != null) setImageBitmap(bmp)
        })
        if (bmp == null) {
            frame.addView(TextView(this).apply {
                text = initialOf(name)
                setTextColor(Color.WHITE)
                textSize = sizeDp * 0.36f
                setTypeface(typeface, Typeface.BOLD)
                gravity = Gravity.CENTER
                layoutParams = FrameLayout.LayoutParams(sizePx, sizePx)
            })
        }
        return frame
    }

    // ─────────────────────────────────────────────────────────────────────────  render

    private fun renderClassRail(classes: List<String>) {
        classRailList.removeAllViews()
        if (classes.isEmpty()) {
            classRailList.addView(TextView(this).apply {
                text = "Chưa có lớp nào.\nBấm \"+ Thêm lớp\" ở trên."
                setTextColor(cTextFaint)
                textSize = 12.5f
                setPadding(px(6), px(10), px(6), px(10))
            })
            return
        }
        classes.forEachIndexed { i, className ->
            val students = attendanceStore.studentsInClass(className)
            val needing = students.count { attendanceStore.samplesOf(it).isEmpty() }
            val selected = className == currentClass
            val row = LinearLayout(this).apply {
                orientation = LinearLayout.VERTICAL
                setPadding(px(12), px(10), px(12), px(10))
                background = GradientDrawable().apply {
                    setColor(if (selected) cAccentDim else Color.TRANSPARENT)
                    cornerRadius = px(10).toFloat()
                }
                isClickable = true
                isFocusable = true
                layoutParams = LinearLayout.LayoutParams(
                    ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT
                ).also { it.bottomMargin = px(4) }
                setOnClickListener {
                    currentClass = className
                    ActiveClass.write(className)
                    renderClassRail(classes)
                    renderRightPanel()
                }
            }
            row.addView(TextView(this).apply {
                text = "${i + 1}. $className"
                setTextColor(if (selected) cAccent else cText)
                textSize = 14f
                setTypeface(typeface, Typeface.BOLD)
                maxLines = 1
            })
            row.addView(TextView(this).apply {
                text = "${students.size} học sinh" + if (needing > 0) " · $needing cần ảnh" else ""
                setTextColor(if (needing > 0) cWarn else cTextDim)
                textSize = 11.5f
                setPadding(0, px(2), 0, 0)
            })
            classRailList.addView(row)
        }
    }

    private fun renderRightPanel() {
        val className = currentClass
        if (className == null) {
            rightHeaderTitle.text = "Chưa có lớp nào"
            renameBtn.visibility = View.GONE
            actionButtonsRow.visibility = View.GONE
            studentArea.removeAllViews()
            studentArea.addView(emptyState("Bấm \"+ Thêm lớp\" ở góc trên để tạo lớp đầu tiên."))
            return
        }

        rightHeaderTitle.text = className
        renameBtn.visibility = View.VISIBLE
        actionButtonsRow.visibility = View.VISIBLE

        viewModeBtn.text = if (viewMode == "grid") "☰ Xem dạng danh sách" else "▦ Xem dạng lưới"
        val nameDirArrow = if (sortAscending) " A→Z" else " Z→A"
        val scoreDirArrow = if (sortAscending) " Thấp→Cao" else " Cao→Thấp"
        sortAliasBtn.text = "Tên thường gọi" + if (sortMode == "alias") nameDirArrow else ""
        sortRealBtn.text = "Tên thật" + if (sortMode == "real") nameDirArrow else ""
        sortScoreBtn.text = "Điểm" + if (sortMode == "score") scoreDirArrow else ""
        styleSortToggle(sortAliasBtn, sortMode == "alias")
        styleSortToggle(sortRealBtn, sortMode == "real")
        styleSortToggle(sortScoreBtn, sortMode == "score")

        val students = sortedRoster(attendanceStore.studentsInClass(className))
        currentDupGroups = findDuplicateAliasGroups(students)
        dupWarningBadge.visibility = if (currentDupGroups.isNotEmpty()) View.VISIBLE else View.GONE
        studentArea.removeAllViews()
        studentArea.addView(
            when {
                students.isEmpty() -> emptyState("Lớp \"$className\" chưa có học sinh nào.\nDùng các nút bên trên để thêm.")
                viewMode == "list" -> buildListView(students)
                else -> buildGrid(students.mapIndexed { i, s -> studentCardView(s, i) }, 5)
            }
        )
    }

    /** Danh sách hàng ngang, 1 học sinh/hàng: STT, tên thường gọi, tên thật, ghi chú ảnh mẫu —
     * dành cho lớp đông (mục tiêu 30 học sinh), dễ rà soát/đối chiếu hơn lưới ảnh. */
    private fun buildListView(students: List<String>): View {
        val emphasizeReal = sortMode == "real" // cột nào đang là "tên chính" (in đậm) - xem sortedRoster()/setSortMode()
        val emphasizeScore = sortMode == "score" // đang sort theo Điểm -> tô đậm cột Điểm
        val container = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL }
        container.addView(listRow("STT", "Tên thường gọi", "Tên thật", "Điểm", "Ảnh mẫu", header = true, emphasizeReal = emphasizeReal, emphasizeScore = emphasizeScore))
        students.forEachIndexed { i, name ->
            val samples = attendanceStore.samplesOf(name)
            val needsUpdate = samples.isEmpty()
            val alias = attendanceStore.aliasOf(name)
            container.addView(
                listRow(
                    "${i + 1}", alias, if (alias != name) attendanceStore.shownName(name) else "—",
                    ScoreBook.text(scoreOf(name)),
                    if (needsUpdate) "Cần thêm ảnh" else "${samples.size} ảnh",
                    warn = needsUpdate,
                    onClick = { openStudent(name) },
                    zebra = i % 2 == 0,
                    emphasizeReal = emphasizeReal,
                    emphasizeScore = emphasizeScore
                )
            )
        }
        return container
    }

    private fun listCell(text: String, weight: Float, bold: Boolean, color: Int, sizeSp: Float): TextView =
        TextView(this).apply {
            this.text = text
            setTextColor(color)
            textSize = sizeSp
            if (bold) setTypeface(typeface, Typeface.BOLD)
            maxLines = 1
            layoutParams = LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, weight)
        }

    /** emphasizeReal quyết định cột nào là "tên chính" (in đậm, màu chữ chính) — mặc định tên
     * thường gọi là chính; bấm nút sort "Tên thật" thì đảo lại, tên thật thành chính (xem
     * "click vào tên thường gọi/tên thật thì hiện thành tên chính" trong yêu cầu). emphasizeScore
     * tô đậm/màu accent cột Điểm khi đang sort theo Điểm — điểm thật, "-" = chưa có (xem scoreOf()). */
    private fun listRow(
        stt: String, alias: String, realName: String, score: String, note: String,
        header: Boolean = false, warn: Boolean = false, zebra: Boolean = false,
        emphasizeReal: Boolean = false, emphasizeScore: Boolean = false, onClick: (() -> Unit)? = null
    ): View = LinearLayout(this).apply {
        orientation = LinearLayout.HORIZONTAL
        gravity = Gravity.CENTER_VERTICAL
        setPadding(px(10), if (header) px(4) else px(9), px(10), if (header) px(6) else px(9))
        if (!header) {
            background = GradientDrawable().apply {
                setColor(if (zebra) cCard else Color.TRANSPARENT)
                cornerRadius = px(8).toFloat()
            }
        }
        if (onClick != null) { isClickable = true; isFocusable = true; setOnClickListener { onClick() } }
        val dimColor = if (header) cTextFaint else cTextDim
        val mainColor = if (header) cTextFaint else cText
        val aliasBold = header || !emphasizeReal
        val realBold = !header && emphasizeReal
        val aliasColor = if (!header && emphasizeReal) dimColor else mainColor
        val realColor = if (!header && emphasizeReal) mainColor else dimColor
        val scoreColor = if (!header && emphasizeScore) cAccent else dimColor
        addView(listCell(stt, 0.6f, header, dimColor, if (header) 11.5f else 13f))
        addView(listCell(alias, 1.8f, aliasBold, aliasColor, if (header) 11.5f else 13.5f))
        addView(listCell(realName, 1.8f, realBold, realColor, if (header) 11.5f else 13.5f))
        addView(listCell(score, 0.9f, !header && emphasizeScore, scoreColor, if (header) 11.5f else 16.2f)) // điểm x1.2
        addView(listCell(note, 1.3f, header, if (warn) cWarn else dimColor, if (header) 11.5f else 12f))
    }

    /** Hiện dialog liệt kê từng nhóm trùng tên thường gọi + đề xuất đổi tên phân biệt (Họ + Tên,
     * bỏ tên đệm), cho phép áp dụng hàng loạt luôn. */
    private fun showDuplicateAliasDialog() {
        val groups = currentDupGroups
        if (groups.isEmpty()) return
        val msg = StringBuilder()
        for (group in groups) {
            val alias = attendanceStore.aliasOf(group.first())
            msg.append("\"$alias\" trùng giữa: ${group.joinToString(", ")}\n")
            msg.append("Đề xuất: ${group.joinToString(" · ") { suggestedAlias(it) }}\n\n")
        }
        AlertDialog.Builder(this)
            .setTitle("Tên thường gọi bị trùng")
            .setMessage(msg.toString().trim())
            .setPositiveButton("Áp dụng đề xuất") { _, _ ->
                for (group in groups) {
                    for (realName in group) attendanceStore.setAlias(realName, suggestedAlias(realName))
                }
                renderRightPanel()
            }
            .setNegativeButton("Để sau", null)
            .show()
    }

    private fun studentCardView(name: String, index: Int): View {
        val samples = attendanceStore.samplesOf(name)
        val needsUpdate = samples.isEmpty()
        val alias = attendanceStore.aliasOf(name)
        // Tên chính hiện trên card đổi theo sortMode — bấm nút sort "Tên thật" thì tên thật lên
        // thành tên chính thay vì tên thường gọi (đồng bộ với buildListView()'s emphasizeReal).
        val primaryName = if (sortMode == "real") attendanceStore.shownName(name) else alias
        return card { openStudent(name) }.apply {
            gravity = Gravity.CENTER_HORIZONTAL
            addView(TextView(this@ClassManagementActivity).apply {
                text = "${index + 1}"
                setTextColor(cTextDim)
                textSize = 15f
                setTypeface(typeface, Typeface.BOLD)
            })
            addView(avatarWithInitial(primaryName, 60, attendanceStore.representativePhoto(name), attendanceStore.genderOf(name)).also {
                (it.layoutParams as? ViewGroup.MarginLayoutParams)?.topMargin = px(4)
                it.setPadding(0, px(4), 0, px(8))
            })
            addView(TextView(this@ClassManagementActivity).apply {
                text = primaryName
                setTextColor(cText)
                textSize = 13.5f
                setTypeface(typeface, Typeface.BOLD)
                gravity = Gravity.CENTER
                // Tên thật dài hơn tên thường gọi nhiều (vd "Nguyễn Khánh Vy" so với "Khánh Vy") —
                // 1 dòng bị cắt cụt mất nửa tên. Cho phép 2 dòng, NHƯNG minLines=2 luôn giữ đúng 2
                // dòng dù tên ngắn chỉ cần 1 dòng — để mọi card cùng hàng cao đều nhau, tránh lệch
                // trục Y như trước (xem buildGrid()'s MATCH_PARENT fix).
                maxLines = 2
                minLines = 2
                ellipsize = android.text.TextUtils.TruncateAt.END
                setLineSpacing(0f, 1f)
            })
            addView(TextView(this@ClassManagementActivity).apply {
                text = if (needsUpdate) "Cần cập nhật ảnh" else "${samples.size} mẫu ảnh"
                setTextColor(if (needsUpdate) cWarn else cTextDim)
                textSize = 11f
                gravity = Gravity.CENTER
                setPadding(0, px(4), 0, 0)
            })
            // Điểm tổng thật; "-" = chưa có điểm (chưa chơi), KHÔNG phải 0.
            val score = scoreOf(name)
            addView(TextView(this@ClassManagementActivity).apply {
                text = if (score < 0) "Điểm: -" else "Điểm: $score"
                setTextColor(if (sortMode == "score" || score >= 0) cAccent else cTextFaint)
                textSize = 13.8f // x1.2 (2026-10-05)
                setTypeface(typeface, Typeface.BOLD)
                gravity = Gravity.CENTER
                setPadding(0, px(2), 0, 0)
            })
        }
    }

    // ─────────────────────────────────────────────────────────────────────────  actions

    private fun onAddStudentClicked() {
        val cls = currentClass ?: return
        startActivity(Intent(this, MainActivity::class.java).apply {
            putExtra(MainActivity.EXTRA_TARGET_CLASS, cls)
            putExtra(MainActivity.EXTRA_MODE, MainActivity.MODE_NEW_STUDENT) // học sinh mới: KHÔNG nhận diện, chụp xong mới kiểm trùng trong lớp
        })
    }

    /** Camera kiểm tra: preview + nhận diện mọi người trong khung hình theo lớp đang chọn, hiện tên thường gọi (không điểm danh). */
    private fun onCheckCameraClicked() {
        val cls = currentClass ?: return
        startActivity(Intent(this, MainActivity::class.java).apply {
            putExtra(MainActivity.EXTRA_TARGET_CLASS, cls)
            putExtra(MainActivity.EXTRA_MODE, MainActivity.MODE_CHECK)
        })
    }

    private fun onBulkAddClicked() {
        val cls = currentClass ?: return
        startActivity(Intent(this, MainActivity::class.java).apply {
            putExtra(MainActivity.EXTRA_TARGET_CLASS, cls)
            putExtra(MainActivity.EXTRA_MODE, MainActivity.MODE_BULK_PICK)
        })
    }

    /** Học sinh đã có ảnh/embedding thật (enroll qua camera trước đó — kể cả từ lúc app còn
     * chưa có "Quản lý lớp") nhưng chưa gán lớp nào thì không hiện ở bất kỳ lớp nào cả, dù đã
     * "có trong db" (enrolled.json). Nút này cho giáo viên chọn thẳng từ danh sách đó, gán vào
     * lớp đang xem — không phải enroll lại, không đụng ảnh/embedding đã có sẵn. */
    private fun onAssignExistingClicked() {
        val cls = currentClass ?: return
        val unassigned = attendanceStore.realEnrolledNames()
            .filter { attendanceStore.classNameOf(it) == null }
        if (unassigned.isEmpty()) {
            android.widget.Toast.makeText(this, "Không có học sinh nào đã enroll mà chưa gán lớp.", android.widget.Toast.LENGTH_SHORT).show()
            return
        }
        val labels = unassigned.map { n ->
            val alias = attendanceStore.aliasOf(n)
            val samples = attendanceStore.samplesOf(n).size
            val nameLabel = if (alias != n) "$alias ($n)" else n
            "$nameLabel — $samples ảnh"
        }.toTypedArray()
        val checked = BooleanArray(unassigned.size)
        AlertDialog.Builder(this)
            .setTitle("Thêm học sinh đã có sẵn vào \"$cls\"")
            .setMultiChoiceItems(labels, checked) { _, which, isChecked -> checked[which] = isChecked }
            .setPositiveButton("Gán vào lớp") { _, _ ->
                var count = 0
                unassigned.forEachIndexed { i, name -> if (checked[i]) { attendanceStore.setClassName(name, cls); count++ } }
                if (count > 0) android.widget.Toast.makeText(this, "Đã thêm $count học sinh vào \"$cls\"", android.widget.Toast.LENGTH_SHORT).show()
                refreshAll()
            }
            .setNegativeButton("Hủy", null)
            .show()
    }

    private fun openStudent(name: String) {
        showStudentDetailPanel(name)
    }

    private fun panelActionButton(label: String, bgColor: Int, onClick: () -> Unit): TextView = TextView(this).apply {
        text = label
        setTextColor(Color.WHITE)
        textSize = 13f
        setTypeface(typeface, Typeface.BOLD)
        gravity = Gravity.CENTER
        background = GradientDrawable().apply { setColor(bgColor); cornerRadius = px(10).toFloat() }
        setPadding(0, px(12), 0, px(12))
        layoutParams = LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f)
        setOnClickListener { onClick() }
    }

    private fun panelGhostButton(label: String, onClick: () -> Unit): TextView = TextView(this).apply {
        text = label
        setTextColor(cTextDim)
        textSize = 13f
        setTypeface(typeface, Typeface.BOLD)
        gravity = Gravity.CENTER
        background = GradientDrawable().apply { setColor(Color.TRANSPARENT); setStroke(px(1), cCardLine); cornerRadius = px(10).toFloat() }
        setPadding(0, px(12), 0, px(12))
        layoutParams = LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f)
        setOnClickListener { onClick() }
    }

    private fun hGap(dp: Int): View = View(this).apply { layoutParams = LinearLayout.LayoutParams(px(dp), 0) }

    private fun photoThumbnail(name: String, index: Int, sample: Sample, onDeleted: () -> Unit): View {
        val size = px(64)
        val frame = FrameLayout(this).apply { layoutParams = LinearLayout.LayoutParams(size, size) }
        val bmp = attendanceStore.loadPhotoBitmap(sample.photo, size)
        frame.addView(ImageView(this).apply {
            layoutParams = FrameLayout.LayoutParams(size, size)
            scaleType = ImageView.ScaleType.CENTER_CROP
            background = GradientDrawable().apply { setColor(cCardLine); cornerRadius = px(8).toFloat() }
            clipToOutline = true
            if (bmp != null) setImageBitmap(bmp)
        })
        frame.addView(TextView(this).apply {
            text = "✕"
            setTextColor(Color.WHITE)
            textSize = 10f
            gravity = Gravity.CENTER
            background = GradientDrawable().apply { shape = GradientDrawable.OVAL; setColor(0xCC2A2338.toInt()) }
            layoutParams = FrameLayout.LayoutParams(px(18), px(18)).also { it.gravity = Gravity.TOP or Gravity.END }
            setOnClickListener {
                if (!attendanceStore.deleteSample(name, index)) {
                    Toast.makeText(this@ClassManagementActivity, "Cảnh báo: dữ liệu nhận diện chưa khớp sau khi xoá ảnh, thử lại", Toast.LENGTH_LONG).show()
                }
                onDeleted()
            }
        })
        return frame
    }

    // ─────────────────────────────────────────────────────────────────────────  điểm / lịch sử (đọc từ ScoreBook)

    private fun noteText(text: String): TextView = TextView(this).apply {
        this.text = text
        textSize = 12.5f
        setTextColor(cTextFaint)
        setPadding(0, px(14), 0, px(10))
    }

    /** 1 hàng "nhãn + thanh + điểm"; score < 0 → thanh rỗng + "-". */
    private fun barRow(label: String, score: Int, bold: Boolean, indentDp: Int, low: Boolean = false): View =
        LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            setPadding(px(indentDp), px(if (bold) 8 else 5), 0, px(if (bold) 8 else 5))
            addView(TextView(this@ClassManagementActivity).apply {
                text = label
                textSize = if (bold) 13f else 12f
                if (bold) setTypeface(typeface, Typeface.BOLD)
                setTextColor(if (low) cBad else if (bold) cText else cTextDim)
                layoutParams = LinearLayout.LayoutParams(px(150), ViewGroup.LayoutParams.WRAP_CONTENT)
            })
            val v = score.coerceIn(0, 100)
            addView(LinearLayout(this@ClassManagementActivity).apply {
                orientation = LinearLayout.HORIZONTAL
                background = GradientDrawable().apply { setColor(cCardLine); cornerRadius = px(3).toFloat() }
                layoutParams = LinearLayout.LayoutParams(0, px(6), 1f)
                addView(View(this@ClassManagementActivity).apply {
                    background = GradientDrawable().apply { setColor(if (low) cBad else cAccent); cornerRadius = px(3).toFloat() }
                    layoutParams = LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.MATCH_PARENT, v.toFloat())
                })
                if (v < 100) addView(View(this@ClassManagementActivity).apply {
                    layoutParams = LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.MATCH_PARENT, (100 - v).toFloat())
                })
            })
            addView(TextView(this@ClassManagementActivity).apply {
                text = ScoreBook.text(score)
                textSize = 14.4f // x1.2 (2026-10-05)
                setTextColor(cTextDim)
                gravity = Gravity.END
                layoutParams = LinearLayout.LayoutParams(px(38),ViewGroup.LayoutParams.WRAP_CONTENT).also { it.marginStart = px(6) }
            })
        }

    /** Tab "Năng lực": điểm từng MÔN (chưa chơi = "-") + các học phần đã chơi trong môn (đúng/đã chơi). */
    private fun buildCompetencyView(name: String): View {
        val col = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL }
        val phan = scoreBook.phanScores(name)
        val total = scoreOf(name)
        col.addView(TextView(this).apply {
            text = if (total < 0) "Điểm trung bình: -  (chưa chơi môn nào)" else "Điểm trung bình các môn đã chơi: $total"
            textSize = 15.6f // x1.2 (2026-10-05)
            setTypeface(typeface, Typeface.BOLD)
            setTextColor(cAccent)
            setPadding(0, px(8), 0, px(6))
        })
        if (scoreBook.categoryNames.isEmpty()) { col.addView(noteText("Chưa đọc được danh sách môn học.")); return col }
        col.addView(noteText("Điểm học phần = round đúng / round đã chơi trên 50 round gần nhất (thang 100). " +
            "Điểm môn = trung bình các học phần đã chơi; môn chưa chơi hiện \"-\" và không tính vào trung bình.").apply { setPadding(0, 0, 0, px(6)); textSize = 11f })
        scoreBook.categoryNames.forEachIndexed { ci, cat ->
            val sc = scoreBook.categoryScore(phan, ci)
            if (sc < 0 && cat == "Khác") return@forEachIndexed // môn "Khác" chỉ hiện khi có điểm
            col.addView(barRow(cat, sc, bold = true, indentDp = 0))
            val played = phan.filter { (p, t) -> t[1] > 0 && scoreBook.categoryOfPhan(p) == ci }
            val minPct = played.values.minOfOrNull { ScoreBook.pct(it[0], it[1]) }
            for ((p, t) in played) {
                val pc = ScoreBook.pct(t[0], t[1])
                col.addView(barRow("$p · ${t[0]}/${t[1]}", pc, bold = false, indentDp = 14, low = played.size > 1 && pc == minPct))
            }
        }
        return col
    }

    /** Tab "Lịch sử": các ván (mới → cũ) gom theo ngày; bấm 1 ván để xem từng câu. */
    private fun buildHistoryView(name: String, open: MutableSet<Long>, rerender: () -> Unit): View {
        val col = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL }
        val rounds = scoreBook.roundsOf(name) // mới trước
        if (rounds.isEmpty()) { col.addView(noteText("Chưa có câu nào được ghi lại.")); return col }
        val bySession = LinkedHashMap<Long, MutableList<ScoreBook.Round>>()
        for (r in rounds) bySession.getOrPut(r.session) { ArrayList() }.add(r)
        val dayFmt = java.text.SimpleDateFormat("EEEE dd/MM/yyyy", Locale("vi"))
        val timeFmt = java.text.SimpleDateFormat("HH:mm", Locale.US)
        var lastDay: String? = null
        fun cell(text: String, wDp: Int, color: Int, bold: Boolean = false): TextView = TextView(this).apply {
            this.text = text
            textSize = 12.5f
            setTextColor(color)
            if (bold) setTypeface(typeface, Typeface.BOLD)
            layoutParams = if (wDp > 0) LinearLayout.LayoutParams(px(wDp), ViewGroup.LayoutParams.WRAP_CONTENT)
                           else LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f)
        }
        for ((sid, sr) in bySession) {
            val first = sr.last() // câu đầu tiên của ván (sr đang mới → cũ)
            val day = dayFmt.format(java.util.Date(first.time))
            if (day != lastDay) {
                lastDay = day
                col.addView(TextView(this).apply {
                    text = day; textSize = 12f; setTypeface(typeface, Typeface.BOLD); setTextColor(cTextFaint)
                    setPadding(0, px(10), 0, px(4))
                })
            }
            val ok = sr.count { it.correct }
            val avg = sr.sumOf { it.sec.toDouble() } / sr.size
            val isOpen = sid in open
            col.addView(LinearLayout(this).apply {
                orientation = LinearLayout.HORIZONTAL
                gravity = Gravity.CENTER_VERTICAL
                setPadding(px(8), px(9), px(8), px(9))
                background = GradientDrawable().apply { setColor(cAccentDim); cornerRadius = px(8).toFloat() }
                layoutParams = LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT).also { it.bottomMargin = px(4) }
                addView(cell(timeFmt.format(java.util.Date(first.time)), 44, cTextFaint))
                addView(cell(scoreBook.displayNameOf(first.game), 0, cText))
                addView(cell("$ok/${sr.size}", 46, if (ok * 2 >= sr.size) cGood else cBad, bold = true).apply { gravity = Gravity.CENTER })
                addView(cell(String.format(Locale.US, "%.1fs", avg), 46, cTextDim).apply { gravity = Gravity.END })
                addView(cell(if (isOpen) "▾" else "▸", 22, cAccent).apply { gravity = Gravity.END })
                setOnClickListener { if (!open.remove(sid)) open.add(sid); rerender() }
            })
            if (!isOpen) continue
            for (r in sr.asReversed()) { // cũ → mới = đúng thứ tự câu
                col.addView(LinearLayout(this).apply {
                    orientation = LinearLayout.HORIZONTAL
                    setPadding(px(12), px(6), px(6), px(6))
                    addView(LinearLayout(this@ClassManagementActivity).apply {
                        orientation = LinearLayout.VERTICAL
                        layoutParams = LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f)
                        val q = if (r.question.isEmpty()) "Câu hỏi media" else r.question
                        addView(TextView(this@ClassManagementActivity).apply { text = "Câu ${r.round}: $q"; textSize = 12.5f; setTypeface(typeface, Typeface.BOLD); setTextColor(cText) })
                        addView(TextView(this@ClassManagementActivity).apply {
                            text = "Chọn: " + (if (r.answer.isEmpty()) "—" else r.answer); textSize = 12f
                            setTextColor(if (r.correct) cGood else cBad)
                        })
                        if (!r.correct && r.correctAnswer.isNotEmpty()) addView(TextView(this@ClassManagementActivity).apply {
                            text = "Đúng: ${r.correctAnswer}"; textSize = 12f; setTextColor(cTextDim)
                        })
                    })
                    addView(LinearLayout(this@ClassManagementActivity).apply {
                        orientation = LinearLayout.VERTICAL
                        gravity = Gravity.END
                        layoutParams = LinearLayout.LayoutParams(px(64), ViewGroup.LayoutParams.WRAP_CONTENT)
                        addView(TextView(this@ClassManagementActivity).apply {
                            text = if (r.correct) "✓ Đúng" else "✗ Sai"; textSize = 12f; setTypeface(typeface, Typeface.BOLD)
                            setTextColor(if (r.correct) cGood else cBad)
                        })
                        addView(TextView(this@ClassManagementActivity).apply {
                            text = String.format(Locale.US, "%.1fs", r.sec); textSize = 11.5f; setTextColor(cTextDim)
                        })
                    })
                })
                col.addView(View(this).apply {
                    setBackgroundColor(cCardLine)
                    layoutParams = LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, px(1))
                })
            }
        }
        return col
    }

    /** Panel xem/sửa 1 học sinh — dựng NGAY trong ClassManagementActivity, KHÔNG mở MainActivity
     * (không bật camera chỉ để xem thông tin). Sửa được tên gọi/tên thật/giới tính/lớp/ngày sinh,
     * xem + xoá từng ảnh mẫu. Camera chỉ bật lên khi bấm 1 trong 2 nút "Chụp ảnh mới"/"Từ ảnh có
     * sẵn" ở cuối panel (MODE_ADD_SAMPLES_CAMERA/GALLERY mới thêm ở MainActivity — bỏ qua hộp
     * thoại đặt tên vì đã biết tên rồi, add thẳng mẫu vào đúng học sinh này). */
    private fun showStudentDetailPanel(nameArg: String) {
        var currentName = nameArg
        var selectedGender = attendanceStore.genderOf(currentName)
        var selectedBirthdateIso: String? = attendanceStore.birthdateOf(currentName)

        val root = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL }
        // Phần nội dung cuộn chiếm hết chỗ còn lại (weight 1), footer nút Lưu/Xoá/Thêm ảnh CỐ ĐỊNH ở
        // đáy — trước đây scroll là wrap_content nên nội dung dài đẩy footer ra ngoài màn hình (mất nút
        // Lưu và nút thêm ảnh). Dialog có chiều cao cố định (xem cuối hàm) để weight có hiệu lực.
        val scroll = ScrollView(this).apply {
            layoutParams = LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, 0, 1f)
        }
        val body = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(px(20), px(18), px(20), px(4))
        }
        scroll.addView(body)
        root.addView(scroll)

        val header = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            setPadding(0, 0, 0, px(14))
        }
        val avatarHolder = FrameLayout(this)
        fun refreshAvatar() {
            avatarHolder.removeAllViews()
            avatarHolder.addView(avatarWithInitial(
                attendanceStore.aliasOf(currentName), 52, attendanceStore.representativePhoto(currentName), selectedGender
            ))
        }
        refreshAvatar()
        header.addView(avatarHolder)
        val headerAlias = TextView(this).apply { textSize = 17f; setTypeface(typeface, Typeface.BOLD); setTextColor(cText) }
        val headerReal = TextView(this).apply { textSize = 12f; setTextColor(cTextDim); setPadding(0, px(2), 0, 0) }
        header.addView(LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(px(12), 0, 0, 0)
            addView(headerAlias)
            addView(headerReal)
        })
        body.addView(header)
        fun refreshHeaderText() {
            headerAlias.text = attendanceStore.aliasOf(currentName)
            headerReal.text = currentName
        }
        refreshHeaderText()

        fun fieldLabel(text: String): TextView = TextView(this).apply {
            this.text = text
            textSize = 11.5f
            setTypeface(typeface, Typeface.BOLD)
            setTextColor(cTextFaint)
            setPadding(0, px(10), 0, px(5))
        }

        // Chia 2 cột (trái: thông tin sửa được, phải: năng lực + ảnh) — panel thấp hơn hẳn so
        // với xếp dọc 1 cột, ít bị bàn phím ảo (chiếm ~nửa màn hình khi gõ) che mất nội dung.
        val columns = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL }
        val leftCol = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            layoutParams = LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f)
        }
        val rightCol = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            layoutParams = LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f)
            setPadding(px(16), 0, 0, 0)
        }
        columns.addView(leftCol)
        columns.addView(rightCol)
        body.addView(columns)

        leftCol.addView(fieldLabel("TÊN THƯỜNG GỌI"))
        // Enter (phím cứng hoặc nút ➜ trên bàn phím ảo) = xong ô này, nhảy sang ô kế tiếp:
        // tên thường gọi → tên thật → chọn ngày sinh (xem setOnEditorActionListener bên dưới).
        val aliasInput = EditText(this).apply {
            setText(attendanceStore.aliasOf(currentName))
            setSingleLine(true)
            imeOptions = android.view.inputmethod.EditorInfo.IME_ACTION_NEXT
        }
        leftCol.addView(aliasInput)

        leftCol.addView(fieldLabel("TÊN THẬT"))
        val realInput = EditText(this).apply {
            setText(attendanceStore.shownName(currentName))
            setSingleLine(true)
            imeOptions = android.view.inputmethod.EditorInfo.IME_ACTION_NEXT
        }
        leftCol.addView(realInput)
        aliasInput.setOnEditorActionListener { _, _, _ -> realInput.requestFocus(); true }

        leftCol.addView(fieldLabel("GIỚI TÍNH"))
        val btnNam = TextView(this).apply {
            text = "Nam"; textSize = 13f; gravity = Gravity.CENTER; setTypeface(typeface, Typeface.BOLD)
            setPadding(0, px(9), 0, px(9))
            layoutParams = LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f)
        }
        val btnNu = TextView(this).apply {
            text = "Nữ"; textSize = 13f; gravity = Gravity.CENTER; setTypeface(typeface, Typeface.BOLD)
            setPadding(0, px(9), 0, px(9))
            layoutParams = LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f)
        }
        fun refreshGenderButtons() {
            btnNam.setTextColor(if (selectedGender == "nam") Color.WHITE else cTextDim)
            btnNam.background = GradientDrawable().apply {
                cornerRadius = px(8).toFloat()
                if (selectedGender == "nam") setColor(cMale) else { setColor(Color.TRANSPARENT); setStroke(px(1), cCardLine) }
            }
            btnNu.setTextColor(if (selectedGender == "nu") Color.WHITE else cTextDim)
            btnNu.background = GradientDrawable().apply {
                cornerRadius = px(8).toFloat()
                if (selectedGender == "nu") setColor(cFemale) else { setColor(Color.TRANSPARENT); setStroke(px(1), cCardLine) }
            }
        }
        btnNam.setOnClickListener { selectedGender = "nam"; refreshGenderButtons(); refreshAvatar() }
        btnNu.setOnClickListener { selectedGender = "nu"; refreshGenderButtons(); refreshAvatar() }
        refreshGenderButtons()
        leftCol.addView(LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            addView(btnNam); addView(hGap(8)); addView(btnNu)
        })

        leftCol.addView(fieldLabel("LỚP"))
        val classNamesList = attendanceStore.allClassNames()
        val classSpinner = Spinner(this).apply {
            adapter = ArrayAdapter(this@ClassManagementActivity, android.R.layout.simple_spinner_dropdown_item, classNamesList)
            val idx = classNamesList.indexOf(attendanceStore.classNameOf(currentName)).let { if (it < 0) 0 else it }
            setSelection(idx)
        }
        leftCol.addView(classSpinner)

        leftCol.addView(fieldLabel("NGÀY SINH"))
        fun isoToDisplay(iso: String): String {
            val p = iso.split("-")
            return "${p[2]}/${p[1]}/${p[0]}"
        }
        val birthdateInput = EditText(this).apply {
            isFocusable = false
            isFocusableInTouchMode = false
            hint = "Chưa đặt — bấm để chọn"
            selectedBirthdateIso?.let { setText(isoToDisplay(it)) }
        }
        birthdateInput.setOnClickListener {
            val cal = java.util.Calendar.getInstance()
            selectedBirthdateIso?.let {
                val p = it.split("-")
                cal.set(p[0].toInt(), p[1].toInt() - 1, p[2].toInt())
            }
            // Hộp chọn ngày: mỗi lần cuộn đổi ngày là LƯU NGAY vào dữ liệu + cập nhật ô ngày sinh; bấm ra
            // ngoài hộp để đóng vẫn giữ nguyên ngày đã chọn (không cần nút). Nút "Lưu" tổng của học sinh
            // vẫn hoạt động như cũ (cũng ghi selectedBirthdateIso).
            val picker = android.widget.DatePicker(android.view.ContextThemeWrapper(this, R.style.SpinnerDatePickerDialog)).apply {
                calendarViewShown = false
                spinnersShown = true
                maxDate = System.currentTimeMillis()
            }
            picker.init(
                cal.get(java.util.Calendar.YEAR), cal.get(java.util.Calendar.MONTH), cal.get(java.util.Calendar.DAY_OF_MONTH)
            ) { _, y, m, d ->
                selectedBirthdateIso = "%04d-%02d-%02d".format(y, m + 1, d)
                birthdateInput.setText("%02d/%02d/%04d".format(d, m + 1, y))
                attendanceStore.setBirthdate(currentName, selectedBirthdateIso!!)
            }
            val box = LinearLayout(this).apply {
                orientation = LinearLayout.VERTICAL
                setPadding(px(16), px(16), px(16), px(12))
                background = GradientDrawable().apply { setColor(cCard); cornerRadius = px(16).toFloat() }
                addView(TextView(this@ClassManagementActivity).apply {
                    text = "Chọn ngày sinh"
                    textSize = 16f
                    setTextColor(cText)
                    setTypeface(typeface, Typeface.BOLD)
                    gravity = Gravity.CENTER
                    setPadding(0, 0, 0, px(4))
                })
                addView(TextView(this@ClassManagementActivity).apply {
                    text = "Chọn ngày nào lưu ngày đó — bấm ra ngoài để đóng"
                    textSize = 12f
                    setTextColor(cTextDim)
                    gravity = Gravity.CENTER
                    setPadding(0, 0, 0, px(8))
                })
                addView(picker, LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT))
            }
            android.app.Dialog(this).apply {
                requestWindowFeature(android.view.Window.FEATURE_NO_TITLE)
                setContentView(box)
                setCanceledOnTouchOutside(true)
                window?.setBackgroundDrawable(GradientDrawable().apply { setColor(Color.TRANSPARENT) })
            }.show()
        }
        leftCol.addView(birthdateInput)

        // TỔ 1-4: lưu NGAY khi chọn (giống ngày sinh). Máy gọi tên theo tổ: lượt 1 = tổ 1 vs 2, lượt 2 = tổ 3 vs 4.
        leftCol.addView(fieldLabel("TỔ"))
        val groupLabels = listOf("Chưa chia tổ", "Tổ 1", "Tổ 2", "Tổ 3", "Tổ 4")
        val groupSpinner = Spinner(this).apply {
            adapter = ArrayAdapter(this@ClassManagementActivity, android.R.layout.simple_spinner_dropdown_item, groupLabels)
            setSelection(attendanceStore.groupOf(currentName) ?: 0)
        }
        groupSpinner.onItemSelectedListener = object : android.widget.AdapterView.OnItemSelectedListener {
            override fun onItemSelected(parent: android.widget.AdapterView<*>?, view: View?, position: Int, id: Long) {
                val g = position.takeIf { it in 1..4 }
                if (g != attendanceStore.groupOf(currentName)) attendanceStore.setGroup(currentName, g)
            }
            override fun onNothingSelected(parent: android.widget.AdapterView<*>?) {}
        }
        leftCol.addView(groupSpinner)
        // Enter ở ô tên thật: ẩn bàn phím, mở luôn bộ chọn ngày sinh (ô kế tiếp).
        realInput.setOnEditorActionListener { v, _, _ ->
            (getSystemService(INPUT_METHOD_SERVICE) as android.view.inputmethod.InputMethodManager)
                .hideSoftInputFromWindow(v.windowToken, 0)
            birthdateInput.performClick()
            true
        }

        val photosContainer = FrameLayout(this)
        fun refreshPhotos() {
            photosContainer.removeAllViews()
            val samples = attendanceStore.samplesOf(currentName)
            photosContainer.addView(
                if (samples.isEmpty()) emptyState("Chưa có ảnh nào — bấm \"Chụp ảnh\" hoặc \"Thêm ảnh\" bên dưới (thêm đúng cho bạn này).")
                else buildGrid(samples.mapIndexed { i, s -> photoThumbnail(currentName, i, s) { refreshPhotos() } }, 4)
            )
        }
        refreshPhotos()

        // Cột phải có 3 tab: Ảnh (đã lưu) / Năng lực (điểm từng môn, học phần) / Lịch sử (các ván → từng câu) —
        // 2 tab sau lấy đúng số liệu thật như tab "Năng lực"/"Lịch sử" của ControlActivity.
        val openSessions = HashSet<Long>()
        val tabBar = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL; setPadding(0, px(6), 0, px(4)) }
        val tabContent = FrameLayout(this)
        var activeTab = "photos"
        lateinit var renderTab: () -> Unit
        val tabDefs = listOf("photos" to "Ảnh", "competency" to "Năng lực", "history" to "Lịch sử")
        val tabViews = tabDefs.map { (key, label) ->
            TextView(this).apply {
                text = label
                textSize = 13f
                setTypeface(typeface, Typeface.BOLD)
                setPadding(px(12), px(8), px(12), px(8))
                setOnClickListener { activeTab = key; renderTab() }
            }
        }
        tabViews.forEach { tabBar.addView(it) }
        renderTab = {
            tabDefs.forEachIndexed { i, (key, _) ->
                val on = key == activeTab
                tabViews[i].setTextColor(if (on) Color.WHITE else cAccent)
                tabViews[i].background = GradientDrawable().apply {
                    setColor(if (on) cAccent else Color.TRANSPARENT)
                    cornerRadius = px(8).toFloat()
                }
            }
            tabContent.removeAllViews()
            when (activeTab) {
                "photos" -> { refreshPhotos(); (photosContainer.parent as? ViewGroup)?.removeView(photosContainer); tabContent.addView(photosContainer) }
                "competency" -> tabContent.addView(buildCompetencyView(currentName))
                else -> tabContent.addView(buildHistoryView(currentName, openSessions) { renderTab() })
            }
        }
        rightCol.addView(tabBar)
        rightCol.addView(tabContent)
        renderTab()
        body.addView(View(this).apply { layoutParams = LinearLayout.LayoutParams(0, px(6)) })

        lateinit var dialog: android.app.Dialog

        val footer = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(px(20), px(10), px(20), px(14))
            setBackgroundColor(cCard)
        }
        footer.addView(View(this).apply {
            setBackgroundColor(cCardLine)
            layoutParams = LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, px(1)).also { it.bottomMargin = px(10) }
        })
        footer.addView(LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            addView(panelActionButton("🗑 Xóa học sinh", cBad) {
                val label = attendanceStore.aliasOf(currentName)
                val n = attendanceStore.samplesOf(currentName).size
                AlertDialog.Builder(this@ClassManagementActivity)
                    .setTitle("Xóa học sinh \"$label\"?")
                    .setMessage("Xóa hẳn $label khỏi danh sách, cùng $n ảnh mẫu và dữ liệu nhận diện. Không khôi phục được.")
                    .setPositiveButton("Xóa") { _, _ ->
                        val clean = attendanceStore.deleteEnrollment(currentName)
                        Toast.makeText(this@ClassManagementActivity,
                            if (clean) "Đã xóa $label" else "Đã xóa $label nhưng dữ liệu trên đĩa chưa khớp, thử mở lại",
                            Toast.LENGTH_SHORT).show()
                        dialog.dismiss()
                        refreshAll()
                    }
                    .setNegativeButton("Hủy", null)
                    .show()
            })
            addView(hGap(6))
            addView(panelActionButton("📷 Chụp ảnh", cGood) {
                startActivity(Intent(this@ClassManagementActivity, MainActivity::class.java).apply {
                    putExtra(MainActivity.EXTRA_MODE, MainActivity.MODE_ADD_SAMPLES_CAMERA)
                    putExtra(MainActivity.EXTRA_STUDENT_NAME, currentName)
                })
                dialog.dismiss()
            })
            addView(hGap(6))
            addView(panelActionButton("🖼 Thêm ảnh", cGood) {
                startActivity(Intent(this@ClassManagementActivity, MainActivity::class.java).apply {
                    putExtra(MainActivity.EXTRA_MODE, MainActivity.MODE_ADD_SAMPLES_GALLERY)
                    putExtra(MainActivity.EXTRA_STUDENT_NAME, currentName)
                })
                dialog.dismiss()
            })
            addView(hGap(6))
            addView(panelGhostButton("Đóng") { dialog.dismiss() })
            addView(hGap(6))
            addView(panelActionButton("Lưu", cAccent) {
                val newAlias = aliasInput.text.toString()
                val newReal = realInput.text.toString().trim()
                if (newReal.isNotEmpty() && newReal != attendanceStore.shownName(currentName)) {
                    if (attendanceStore.renameEnrollment(currentName, newReal)) {
                        currentName = newReal
                    } else {
                        Toast.makeText(this@ClassManagementActivity, "Không đổi được tên thật — trùng người khác?", Toast.LENGTH_SHORT).show()
                    }
                }
                attendanceStore.setAlias(currentName, newAlias)
                attendanceStore.updateGender(currentName, selectedGender)
                (classSpinner.selectedItem as? String)?.let { attendanceStore.setClassName(currentName, it) }
                selectedBirthdateIso?.let { attendanceStore.setBirthdate(currentName, it) }
                Toast.makeText(this@ClassManagementActivity, "Đã lưu", Toast.LENGTH_SHORT).show()
                dialog.dismiss()
                refreshAll()
            })
        })
        root.addView(footer)

        // Dialog thường (không phải AlertDialog) để tự định chiều cao: AlertDialog bọc custom view theo
        // wrap_content nên footer bị đẩy khỏi màn hình khi nội dung dài.
        dialog = android.app.Dialog(this).apply {
            requestWindowFeature(android.view.Window.FEATURE_NO_TITLE)
            setContentView(root, ViewGroup.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT))
            window?.setBackgroundDrawable(GradientDrawable().apply { setColor(cCard); cornerRadius = px(16).toFloat() })
        }
        // Mặc định Android tự focus vào EditText ĐẦU TIÊN trong dialog rồi tự bật bàn phím theo
        // — đúng bug "mở ra để xem mà bàn phím tự bật, che hết nội dung" bạn báo. STATE_HIDDEN
        // chặn hẳn việc tự bật đó; bàn phím giờ CHỈ hiện khi cô bấm thẳng vào 1 ô để sửa.
        // ADJUST_RESIZE (thay vì PAN mặc định) để panel tự co lại gọn trong phần còn trống phía
        // trên bàn phím lúc đó, thay vì đẩy/che nội dung.
        dialog.window?.setSoftInputMode(
            android.view.WindowManager.LayoutParams.SOFT_INPUT_STATE_HIDDEN or
            android.view.WindowManager.LayoutParams.SOFT_INPUT_ADJUST_RESIZE
        )
        dialog.show()
        val dm = resources.displayMetrics
        dialog.window?.setLayout(minOf(px(760), (dm.widthPixels * 0.96f).toInt()), (dm.heightPixels * 0.92f).toInt())
    }

    private fun promptAddClass() {
        val input = EditText(this).apply { hint = "Tên lớp, ví dụ: Lớp Lá" }
        AlertDialog.Builder(this)
            .setTitle("Thêm lớp mới")
            .setView(wrapDialogInput(input))
            .setPositiveButton("Tạo") { _, _ ->
                val name = input.text.toString().trim()
                if (name.isNotEmpty()) {
                    attendanceStore.addClass(name)
                    currentClass = name
                    refreshAll()
                }
            }
            .setNegativeButton("Hủy", null)
            .show()
    }

    private fun promptRenameClass(oldName: String) {
        val input = EditText(this).apply { setText(oldName); setSelection(oldName.length) }
        AlertDialog.Builder(this)
            .setTitle("Đổi tên lớp")
            .setView(wrapDialogInput(input))
            .setPositiveButton("Lưu") { _, _ ->
                val newName = input.text.toString().trim()
                if (newName.isNotEmpty() && newName != oldName) {
                    attendanceStore.renameClass(oldName, newName)
                    if (currentClass == oldName) currentClass = newName
                    refreshAll()
                }
            }
            .setNegativeButton("Hủy", null)
            .show()
    }

    private fun wrapDialogInput(input: EditText): View {
        val pad = px(20)
        return FrameLayout(this).apply {
            setPadding(pad, px(8), pad, 0)
            addView(input)
        }
    }
}
