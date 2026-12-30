# Installs SimpleLingo on Windows without Docker. In PowerShell:
#   irm https://raw.githubusercontent.com/josee9988/local-simple-lingo-app/master/scripts/install.ps1 | iex
# It downloads the installer from the latest release (it carries its own Java and its own database), checks it against the
# published checksums and runs it.
& {
    $ErrorActionPreference = 'Stop'
    $ProgressPreference = 'SilentlyContinue' # Windows PowerShell 5.1 downloads many times slower while it draws the bar
    $base = 'https://github.com/josee9988/local-simple-lingo-app/releases/latest/download'
    $asset = 'SimpleLingo-windows-x64.msi'
    $folder = Join-Path ([IO.Path]::GetTempPath()) ("simplelingo-" + [guid]::NewGuid())
    New-Item -ItemType Directory -Path $folder | Out-Null
    try {
        $file = Join-Path $folder $asset
        $sums = Join-Path $folder 'SHA256SUMS.txt'
        Write-Host "Downloading $asset ..."
        Invoke-WebRequest "$base/$asset" -OutFile $file -UseBasicParsing
        # to a file, not to memory: GitHub serves it as binary, and PowerShell would hand over bytes instead of text
        Invoke-WebRequest "$base/SHA256SUMS.txt" -OutFile $sums -UseBasicParsing
        $line = Get-Content $sums | Where-Object { $_ -match ([regex]::Escape($asset) + '$') } | Select-Object -First 1
        if (-not $line) { throw "There is no checksum for $asset, so it cannot be verified. Nothing was installed." }
        $expected = ($line.Trim() -split '\s+')[0]
        if ((Get-FileHash $file -Algorithm SHA256).Hash -ne $expected) { throw 'The download is corrupt (checksum does not match). Nothing was installed.' }

        $installer = Start-Process msiexec.exe -ArgumentList '/i', "`"$file`"" -Wait -PassThru
        switch ($installer.ExitCode) {
            0       { Write-Host 'Done. Open SimpleLingo from the Start menu.' }
            3010    { Write-Host 'Done. Restart Windows and then open SimpleLingo from the Start menu.' }
            1602    { Write-Host 'Installation cancelled: nothing was installed.' }
            default { throw "The installer failed (msiexec code $($installer.ExitCode))." }
        }
    } finally {
        Remove-Item $folder -Recurse -Force -ErrorAction SilentlyContinue
    }
}
