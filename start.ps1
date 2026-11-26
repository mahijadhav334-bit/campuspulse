param(
    [ValidateRange(1, 65535)]
    [int]$Port = 8080
)

$ErrorActionPreference = 'Stop'
$ProjectRoot = $PSScriptRoot
$ToolchainRoot = Join-Path $ProjectRoot '.tools'
$DownloadRoot = Join-Path $ToolchainRoot 'downloads'
$MavenLocalRepository = Join-Path $ProjectRoot '.m2\repository'
$JdkHome = Join-Path $ToolchainRoot 'jdk'
$MavenVersion = '3.9.9'
$MavenHome = Join-Path $ToolchainRoot "apache-maven-$MavenVersion"
New-Item -ItemType Directory -Force -Path $DownloadRoot, (Split-Path -Parent $MavenLocalRepository) | Out-Null

if ([string]::IsNullOrWhiteSpace($env:CAMPUS_ADMIN_USERNAME)) {
    $env:CAMPUS_ADMIN_USERNAME = Read-Host 'Administrator username'
}
if ([string]::IsNullOrWhiteSpace($env:CAMPUS_ADMIN_USERNAME)) {
    throw 'Set CAMPUS_ADMIN_USERNAME to a non-empty username.'
}
if ([string]::IsNullOrEmpty($env:CAMPUS_ADMIN_PASSWORD)) {
    $SecurePassword = Read-Host 'Administrator password (16–256 characters)' -AsSecureString
    if ($SecurePassword.Length -lt 16 -or $SecurePassword.Length -gt 256) {
        $SecurePassword.Dispose()
        throw 'The administrator password must contain between 16 and 256 characters.'
    }
    $PasswordPointer = [Runtime.InteropServices.Marshal]::SecureStringToBSTR($SecurePassword)
    try {
        $env:CAMPUS_ADMIN_PASSWORD = [Runtime.InteropServices.Marshal]::PtrToStringBSTR($PasswordPointer)
    }
    finally {
        [Runtime.InteropServices.Marshal]::ZeroFreeBSTR($PasswordPointer)
        $SecurePassword.Dispose()
    }
}
if ($env:CAMPUS_ADMIN_PASSWORD.Length -lt 16 -or $env:CAMPUS_ADMIN_PASSWORD.Length -gt 256) {
    throw 'The administrator password must contain between 16 and 256 characters.'
}

function Get-VerifiedArchive {
    param(
        [Parameter(Mandatory = $true)][string]$Url,
        [Parameter(Mandatory = $true)][string]$Path,
        [Parameter(Mandatory = $true)][string]$Algorithm,
        [Parameter(Mandatory = $true)][string]$Checksum
    )

    & curl.exe --fail --location --silent --show-error --retry 3 --output $Path $Url
    if ($LASTEXITCODE -ne 0) {
        throw "Download failed: $Url"
    }

    $ActualChecksum = (Get-FileHash -LiteralPath $Path -Algorithm $Algorithm).Hash.ToLowerInvariant()
    if ($ActualChecksum -ne $Checksum.ToLowerInvariant()) {
        throw "Checksum verification failed for $Path"
    }
}

if (!(Test-Path (Join-Path $JdkHome 'bin\javac.exe'))) {
    Write-Host 'Getting Java 17 from Eclipse Adoptium (SHA-256 verified)...' -ForegroundColor Cyan
    $Release = (Invoke-RestMethod -Uri 'https://api.adoptium.net/v3/assets/latest/17/hotspot?architecture=x64&image_type=jdk&os=windows&vendor=eclipse' -TimeoutSec 60)[0]
    $JdkZip = Join-Path $DownloadRoot 'campuspulse-jdk17.zip'
    $JdkExtract = Join-Path $ToolchainRoot 'jdk-extract'
    Get-VerifiedArchive -Url $Release.binary.package.link -Path $JdkZip -Algorithm 'SHA256' -Checksum $Release.binary.package.checksum
    if (Test-Path $JdkExtract) {
        Remove-Item -LiteralPath $JdkExtract -Recurse -Force
    }
    Expand-Archive -LiteralPath $JdkZip -DestinationPath $JdkExtract -Force
    $JdkArchive = Get-ChildItem -LiteralPath $JdkExtract -Directory | Select-Object -First 1
    if (!$JdkArchive -or !(Test-Path (Join-Path $JdkArchive.FullName 'bin\javac.exe'))) {
        throw 'The downloaded Java archive did not contain the expected JDK.'
    }
    if (Test-Path $JdkHome) {
        Remove-Item -LiteralPath $JdkHome -Recurse -Force
    }
    Move-Item -LiteralPath $JdkArchive.FullName -Destination $JdkHome
    Remove-Item -LiteralPath $JdkExtract -Recurse -Force
    Remove-Item -LiteralPath $JdkZip -Force
}

if (!(Test-Path (Join-Path $MavenHome 'bin\mvn.cmd'))) {
    Write-Host "Getting Apache Maven $MavenVersion (SHA-512 verified)..." -ForegroundColor Cyan
    $MavenZip = Join-Path $DownloadRoot "campuspulse-maven-$MavenVersion.zip"
    $MavenExtract = Join-Path $ToolchainRoot 'maven-extract'
    $MavenUrl = "https://repo.maven.apache.org/maven2/org/apache/maven/apache-maven/$MavenVersion/apache-maven-$MavenVersion-bin.zip"
    $MavenChecksum = '8beac8d11ef208f1e2a8df0682b9448a9a363d2ad13ca74af43705549e72e74c9378823bf689287801cbbfc2f6ea9596201d19ccacfdfb682ee8a2ff4c4418ba'
    Get-VerifiedArchive -Url $MavenUrl -Path $MavenZip -Algorithm 'SHA512' -Checksum $MavenChecksum
    if (Test-Path $MavenExtract) {
        Remove-Item -LiteralPath $MavenExtract -Recurse -Force
    }
    Expand-Archive -LiteralPath $MavenZip -DestinationPath $MavenExtract -Force
    $MavenArchive = Join-Path $MavenExtract "apache-maven-$MavenVersion"
    if (!(Test-Path (Join-Path $MavenArchive 'bin\mvn.cmd'))) {
        throw 'The downloaded Maven archive did not contain the expected Maven launcher.'
    }
    if (Test-Path $MavenHome) {
        Remove-Item -LiteralPath $MavenHome -Recurse -Force
    }
    Move-Item -LiteralPath $MavenArchive -Destination $MavenHome
    Remove-Item -LiteralPath $MavenExtract -Recurse -Force
    Remove-Item -LiteralPath $MavenZip -Force
}

$env:JAVA_HOME = $JdkHome
$env:PATH = "$(Join-Path $JdkHome 'bin');$(Join-Path $MavenHome 'bin');$env:PATH"

Push-Location $ProjectRoot
try {
    Write-Host 'Building CampusPulse...' -ForegroundColor Cyan
    & (Join-Path $MavenHome 'bin\mvn.cmd') -B "-Dmaven.repo.local=$MavenLocalRepository" package
    if ($LASTEXITCODE -ne 0) {
        throw "The CampusPulse build failed with exit code $LASTEXITCODE."
    }

    $BindHost = if ($env:HOST) { $env:HOST } else { '127.0.0.1' }
    Write-Host "CampusPulse is running at http://${BindHost}:$Port" -ForegroundColor Green
    Write-Host 'Press Ctrl+C to stop the server.' -ForegroundColor DarkGray
    & (Join-Path $JdkHome 'bin\java.exe') -jar (Join-Path $ProjectRoot 'target\campuspulse-1.0.0.jar') $Port
    if ($LASTEXITCODE -ne 0) {
        throw "CampusPulse stopped with exit code $LASTEXITCODE."
    }
}
finally {
    Pop-Location
}
