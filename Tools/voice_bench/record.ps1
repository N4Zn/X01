# Thu giong that qua mic mac dinh cua Windows, roi cham ngay. Ban thu nam trong %TEMP%, khong vao repo.
param([string]$Out = "$env:TEMP\voice_bench\thu_ten.wav")
[Console]::OutputEncoding = [Text.Encoding]::UTF8
New-Item -ItemType Directory -Force (Split-Path $Out) | Out-Null
Add-Type -Namespace W -Name Mci -MemberDefinition @'
[DllImport("winmm.dll", CharSet = CharSet.Unicode)]
public static extern int mciSendString(string cmd, System.Text.StringBuilder ret, int len, System.IntPtr cb);
'@
function Send-Mci([string]$c) { $r = [W.Mci]::mciSendString($c, $null, 0, [IntPtr]::Zero); if ($r -ne 0) { Write-Host "MCI err $r : $c" } }
$lines = @(Get-Content -Encoding UTF8 "$PSScriptRoot\lines.txt" | Where-Object { $_.Trim() })
Write-Host "Moi lan hien 1 cau: doc xong thi bam Enter. $($lines.Count) cau. Bam Enter de BAT DAU."
[void][Console]::ReadLine()
Send-Mci "open new type waveaudio alias rec"
Send-Mci "set rec bitspersample 16 samplespersec 16000 channels 1 bytespersec 32000 alignment 2"
Send-Mci "record rec"
$sw = [Diagnostics.Stopwatch]::StartNew()
$times = @()
$i = 0
foreach ($l in $lines) {
    $i++
    Write-Host "`n[$i/$($lines.Count)]  $($l.Substring(2))" -ForegroundColor Yellow
    [void][Console]::ReadLine()
    $times += $sw.Elapsed.TotalSeconds.ToString([Globalization.CultureInfo]::InvariantCulture)
}
Send-Mci "stop rec"
Send-Mci "save rec `"$Out`""
Send-Mci "close rec"
$times | Set-Content -Encoding ascii "$Out.times"
$L = "$PSScriptRoot\.local"
$env:PYTHONIOENCODING = "utf-8"
& "$L\venv\Scripts\python.exe" "$PSScriptRoot\score.py" "$L\models" $Out
