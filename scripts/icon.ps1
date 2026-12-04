# Draws the launcher icon: one letter on a solid colour. Called by build-app.ps1.

function Save-Icon([string]$ResDir, [string]$Letter, [int]$Red, [int]$Green, [int]$Blue) {
    Add-Type -AssemblyName System.Drawing
    foreach ($sub in @("mipmap-xxxhdpi", "drawable-nodpi", "mipmap-anydpi-v26", "values")) {
        New-Item -ItemType Directory -Force -Path (Join-Path $ResDir $sub) | Out-Null
    }

    # Filled icons are the legacy launcher. The letter-only one sits on icon_bg
    # inside the adaptive icon, so the mask does not crop a flat rectangle.
    function Draw([string]$Path, [bool]$Fill) {
        $bmp = New-Object System.Drawing.Bitmap 192, 192
        $g = [System.Drawing.Graphics]::FromImage($bmp)
        $g.SmoothingMode = "AntiAlias"
        $g.TextRenderingHint = "AntiAliasGridFit"
        if ($Fill) {
            $g.Clear([System.Drawing.Color]::FromArgb(255, $Red, $Green, $Blue))
        } else {
            $g.Clear([System.Drawing.Color]::Transparent)
        }
        $font = New-Object System.Drawing.Font "Segoe UI", 72, ([System.Drawing.FontStyle]::Bold), ([System.Drawing.GraphicsUnit]::Pixel)
        $brush = New-Object System.Drawing.SolidBrush ([System.Drawing.Color]::White)
        $fmt = New-Object System.Drawing.StringFormat
        $fmt.Alignment = "Center"
        $fmt.LineAlignment = "Center"
        $g.DrawString($Letter, $font, $brush, (New-Object System.Drawing.RectangleF 0, 0, 192, 192), $fmt)
        $bmp.Save($Path, [System.Drawing.Imaging.ImageFormat]::Png)
        $g.Dispose(); $brush.Dispose(); $font.Dispose(); $bmp.Dispose()
    }

    Draw (Join-Path $ResDir "mipmap-xxxhdpi\ic_launcher.png") $true
    Draw (Join-Path $ResDir "mipmap-xxxhdpi\ic_launcher_round.png") $true
    Draw (Join-Path $ResDir "drawable-nodpi\icon_letter.png") $false

    $hex = "#{0:X2}{1:X2}{2:X2}" -f $Red, $Green, $Blue
    $colors = "<?xml version=`"1.0`" encoding=`"utf-8`"?>`r`n<resources>`r`n    <color name=`"icon_bg`">$hex</color>`r`n</resources>`r`n"
    $adaptive = "<?xml version=`"1.0`" encoding=`"utf-8`"?>`r`n<adaptive-icon xmlns:android=`"http://schemas.android.com/apk/res/android`">`r`n    <background android:drawable=`"@color/icon_bg`"/>`r`n    <foreground android:drawable=`"@drawable/icon_letter`"/>`r`n</adaptive-icon>`r`n"
    Set-Content -Path (Join-Path $ResDir "values\colors.xml") -Value $colors -Encoding ascii
    Set-Content -Path (Join-Path $ResDir "mipmap-anydpi-v26\ic_launcher.xml") -Value $adaptive -Encoding ascii
    Set-Content -Path (Join-Path $ResDir "mipmap-anydpi-v26\ic_launcher_round.xml") -Value $adaptive -Encoding ascii
}
