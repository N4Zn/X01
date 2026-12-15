# Đóng gói thư mục TroLy chạy được ngay (không cần cài Python): copy Python 3.11 + thư viện từ venv + mô hình + câu trả lời.
# Dùng: powershell -ExecutionPolicy Bypass -File Tools\voice_bench\build_tro_ly.ps1   -> Tools\voice_bench\dist\TroLy\
$ErrorActionPreference = "Stop"
$here = Split-Path -Parent $MyInvocation.MyCommand.Path
$local = Join-Path $here ".local"
$out = Join-Path $here "dist\TroLy"
$cfg = Get-Content (Join-Path $local "venv\pyvenv.cfg") | Where-Object { $_ -match "^home" }
$py = ($cfg -split "=", 2)[1].Trim()
if (-not (Test-Path (Join-Path $py "python.exe"))) { throw "Không thấy Python gốc: $py" }
foreach ($need in @("models\sherpa-onnx-zipformer-vi-int8-2025-04-20", "models\silero_vad.onnx", "replies\wake.wav")) {
    if (-not (Test-Path (Join-Path $local $need))) { throw "Thiếu $need trong .local (chạy listen.py --fetch để tải câu trả lời)" }
}
# Build lại KHÔNG được xoá data\ (dữ liệu đã thu); chỉ xoá phần còn lại.
if (Test-Path $out) { Get-ChildItem $out -Force | Where-Object { $_.Name -ne "data" } | Remove-Item -Recurse -Force }
New-Item -ItemType Directory -Force $out | Out-Null

# 1) Python chạy được: exe + dll + DLLs + Lib (bỏ test/IDE/tk), thư viện lấy từ venv
$rt = Join-Path $out "runtime"
New-Item -ItemType Directory -Force $rt | Out-Null
Copy-Item (Join-Path $py "python.exe"), (Join-Path $py "pythonw.exe"), (Join-Path $py "python3.dll"), (Join-Path $py "python311.dll"), (Join-Path $py "vcruntime140.dll"), (Join-Path $py "vcruntime140_1.dll") $rt
robocopy (Join-Path $py "DLLs") (Join-Path $rt "DLLs") /E /NFL /NDL /NJH /NJS /NP | Out-Null
robocopy (Join-Path $py "Lib") (Join-Path $rt "Lib") /E /XD site-packages test tests idlelib tkinter turtledemo lib2to3 ensurepip __pycache__ /NFL /NDL /NJH /NJS /NP | Out-Null
robocopy (Join-Path $local "venv\Lib\site-packages") (Join-Path $rt "Lib\site-packages") /E /XD pip setuptools pkg_resources _distutils_hack __pycache__ /NFL /NDL /NJH /NJS /NP | Out-Null
Remove-Item (Join-Path $rt "Lib\site-packages\distutils-precedence.pth") -ErrorAction SilentlyContinue

# 2) chương trình, mô hình, câu trả lời
foreach ($f in "listen.py", "gop.py", "voice_cmd.py", "report.py") { Copy-Item (Join-Path $here $f) $out }
$m = Join-Path $out "models"
New-Item -ItemType Directory -Force $m | Out-Null
Copy-Item (Join-Path $local "models\silero_vad.onnx") $m
robocopy (Join-Path $local "models\sherpa-onnx-zipformer-vi-int8-2025-04-20") (Join-Path $m "sherpa-onnx-zipformer-vi-int8-2025-04-20") /E /XD test_wavs /NFL /NDL /NJH /NJS /NP | Out-Null
robocopy (Join-Path $local "replies") (Join-Path $out "replies") *.wav /NFL /NDL /NJH /NJS /NP | Out-Null
New-Item -ItemType Directory -Force (Join-Path $out "data") | Out-Null

# 3) file chạy
$utf8 = New-Object System.Text.UTF8Encoding($false)
[IO.File]::WriteAllText((Join-Path $out "Chay_Tro_Ly.bat"), "@echo off`r`nchcp 65001 >nul`r`ncd /d `"%~dp0`"`r`nruntime\python.exe listen.py %*`r`necho.`r`npause`r`n", $utf8)
[IO.File]::WriteAllText((Join-Path $out "Bao_Cao.bat"), "@echo off`r`nchcp 65001 >nul`r`ncd /d `"%~dp0`"`r`nruntime\python.exe report.py %*`r`necho.`r`npause`r`n", $utf8)
[IO.File]::WriteAllText((Join-Path $out "DOC_TOI.txt"), @"
TRO LY GIONG NOI (wake word "Xu mi o oi" / "Xu mi o") - chay offline

1) Bam doi Chay_Tro_Ly.bat, de cua so mo ca ngay. Ctrl-C de dung.
2) Goi "Xu mi o oi" -> "Da em nghe"; goi kem lenh: tam dung / chay tiep di / ket thuc game / bat dau.
3) Moi doan noi duoc luu vao data\<ngay>\ (file wav + log.jsonl kem chu STT nhan ra). KHONG gui di dau.
   Luu y: day la giong that cua co va hoc sinh; giu o may, dung chia se ra ngoai.
4) Cuoi ngay bam doi Bao_Cao.bat: thong ke + tao data\<ngay>\nhan.csv.
   Mo nhan.csv bang Excel, dien cot "dung" = cau that su da noi cho ~50 doan (nghe wav tuong ung); "-" = khong phai tieng noi.
   Chay Bao_Cao.bat lai de co WER/CER cua STT. Them  --all  de gop moi ngay.
5) Mic = micro mac dinh cua Windows. Chon dung mic (tai nghe) truoc khi bat.
"@, $utf8)
$size = (Get-ChildItem $out -Recurse | Measure-Object Length -Sum).Sum / 1MB
"Xong: $out  ({0:N0} MB)" -f $size
