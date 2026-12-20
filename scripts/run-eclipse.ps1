# EclipseのJava起動クラスから呼び出す。Android本体のビルドはGradleへ委譲する。
[CmdletBinding()]
param(
	[ValidateSet('Run', 'Build', 'Check')]
	[string]$Action = 'Run',
	[string]$DeviceSerial = '',
	[string]$AvdName = ''
)

$ErrorActionPreference = 'Stop'
[Console]::OutputEncoding = [Text.UTF8Encoding]::new($false)
$projectRoot = Split-Path $PSScriptRoot -Parent

# 引数は配列で渡し、空白を含むSDK・プロジェクトパスをそのまま扱う。
function Invoke-Checked {
	param([string]$Program, [string[]]$Arguments)
	& $Program @Arguments
	if ($LASTEXITCODE -ne 0) {
		throw "コマンドが失敗しました（終了コード $LASTEXITCODE）: $Program"
	}
}

function Get-Devices {
	param([string]$Adb)
	$lines = & $Adb devices
	if ($LASTEXITCODE -ne 0) { throw 'ADBで端末を確認できません。' }
	@($lines | ForEach-Object {
		if ($_ -match '^(\S+)\s+device$') { $Matches[1] }
	} | Select-Object -Unique)
}

try {
	Set-Location -LiteralPath $projectRoot
	# Javaアプリケーションの実行に使用したJDKを優先する。
	$javaCommand = Get-Command java.exe -ErrorAction SilentlyContinue
	if (!$env:JAVA_HOME -and $javaCommand) {
		$env:JAVA_HOME = Split-Path (Split-Path $javaCommand.Source -Parent) -Parent
	}
	$localSdk = ''
	$localProperties = Join-Path $projectRoot 'local.properties'
	if (Test-Path -LiteralPath $localProperties) {
		foreach ($line in Get-Content -LiteralPath $localProperties) {
			if ($line -match '^\s*sdk\.dir\s*=(.*)$') {
				$localSdk = $Matches[1].Trim().Replace('\\', '\').Replace('\:', ':')
			}
		}
		if ($localSdk -and !(Test-Path -LiteralPath (Join-Path $localSdk 'platform-tools\adb.exe'))) {
			throw 'local.propertiesのsdk.dirに有効なAndroid SDKを指定してください。'
		}
	}
	$sdkCandidates = @($localSdk, $env:ANDROID_SDK_ROOT, $env:ANDROID_HOME,
		(Join-Path $env:LOCALAPPDATA 'Android\Sdk')) | Where-Object { $_ }
	$sdkRoot = $sdkCandidates | Where-Object { Test-Path -LiteralPath (Join-Path $_ 'platform-tools\adb.exe') } | Select-Object -First 1
	if (!$sdkRoot) { throw 'Android SDKが見つかりません。ANDROID_SDK_ROOTを設定してください。' }
	if (!(Test-Path -LiteralPath (Join-Path $sdkRoot 'platforms\android-35\android.jar')) -or
		!(Test-Path -LiteralPath (Join-Path $sdkRoot 'build-tools\35.0.0\aapt2.exe'))) {
		throw 'Android SDK Platform 35とBuild Tools 35.0.0をSDK Managerから導入してください。'
	}
	$env:ANDROID_HOME = $sdkRoot
	$env:ANDROID_SDK_ROOT = $sdkRoot
	$adb = Join-Path $sdkRoot 'platform-tools\adb.exe'
	Write-Host "Project: $projectRoot"
	Write-Host "SDK: $sdkRoot"
	Write-Host "JAVA_HOME: $env:JAVA_HOME"
	if ($Action -eq 'Check') {
		Invoke-Checked $adb @('version')
		Write-Host '環境確認が完了しました。端末の起動・APKの導入は行っていません。'
		exit 0
	}

	# GradleとADBが同じSDKを使うよう、local.propertiesの指定も事前に確認する。
	Invoke-Checked (Join-Path $projectRoot 'gradlew.bat') @('assembleDebug', '--console=plain')
	if ($Action -eq 'Build') { Write-Host 'Debug APKを生成しました。'; exit 0 }

	if (!$DeviceSerial -and $env:MASCOT_DEVICE_SERIAL) { $DeviceSerial = $env:MASCOT_DEVICE_SERIAL }
	if (!$AvdName -and $env:MASCOT_AVD_NAME) { $AvdName = $env:MASCOT_AVD_NAME }
	$devices = @(Get-Devices $adb)
	if ($DeviceSerial) {
		if ($devices -notcontains $DeviceSerial) { throw '指定した端末が接続されていません。USBデバッグの許可も確認してください。' }
	} elseif ($devices.Count -eq 1) {
		$DeviceSerial = $devices[0]
	} elseif ($devices.Count -gt 1) {
		throw '端末が複数あります。MASCOT_DEVICE_SERIALに起動先の端末番号を指定してください。'
	} else {
		# 起動済み端末がofflineなら別インスタンスを重ねて作らず、復旧方法を通知する。
		$deviceStates = & $adb devices
		if (($deviceStates -join "`n") -match '(?m)^emulator-\d+\s+offline') {
			throw '起動済みエミュレーターがofflineです。エミュレーターを閉じて、この実行設定から起動し直してください。保存データの消去は不要です。'
		}
		$emulator = Join-Path $sdkRoot 'emulator\emulator.exe'
		if (!(Test-Path -LiteralPath $emulator)) { throw '端末が未接続です。USB端末を接続するかAndroid Emulatorを導入してください。' }
		$avds = @(& $emulator -list-avds | Where-Object { $_.Trim() })
		if (!$AvdName) {
			if ($avds -contains 'Pixel_6_API_33') {
				$AvdName = 'Pixel_6_API_33'
			} elseif ($avds.Count -eq 1) {
				$AvdName = $avds[0]
			} else {
				throw ('MASCOT_AVD_NAMEに使用する仮想端末名を指定してください。候補: ' + ($avds -join ', '))
			}
		}
		if ($avds -notcontains $AvdName) { throw '指定した仮想端末が見つかりません。' }
		if ($AvdName -notmatch '^[A-Za-z0-9_.-]+$') { throw '仮想端末名は英数字・ドット・ハイフン・下線で指定してください。' }
		# Eclipseで実行したユーザーが操作するエミュレーター画面を表示する。
		# 古いQuick Boot状態の復元によるADBのoffline化を避ける。端末データは消去しない。
		$logDirectory = Join-Path $projectRoot 'logs'
		[IO.Directory]::CreateDirectory($logDirectory) | Out-Null
		Start-Process -FilePath $emulator -ArgumentList @('-avd', $AvdName, '-no-snapshot-load') -WindowStyle Normal -RedirectStandardOutput (Join-Path $logDirectory 'emulator.log') -RedirectStandardError (Join-Path $logDirectory 'emulator-error.log') | Out-Null
		Write-Host '仮想端末の接続を待っています…'
		$deadline = [DateTime]::UtcNow.AddMinutes(3)
		do {
			Start-Sleep -Seconds 2
			$devices = @(Get-Devices $adb)
			if ($devices.Count -gt 1) { throw '複数端末を検出しました。MASCOT_DEVICE_SERIALを指定して再実行してください。' }
		} while ($devices.Count -eq 0 -and [DateTime]::UtcNow -lt $deadline)
		if ($devices.Count -ne 1) { throw '仮想端末の起動が時間内に完了しませんでした。' }
		$DeviceSerial = $devices[0]
	}
	$deadline = [DateTime]::UtcNow.AddMinutes(3)
	do {
		$booted = & $adb -s $DeviceSerial shell getprop sys.boot_completed 2>$null
		if ("$booted".Trim() -eq '1') { break }
		if ([DateTime]::UtcNow -ge $deadline) { throw 'Androidの起動完了を確認できません。' }
		Start-Sleep -Seconds 2
	} while ($true)
	# -rでデータを保持して更新する。署名が異なる場合に自動アンインストールはしない。
	$apk = Join-Path $projectRoot 'app\build\outputs\apk\debug\app-debug.apk'
	Invoke-Checked $adb @('-s', $DeviceSerial, 'install', '-r', $apk)
	# am startはエラーを文字列で返す場合もあるため、終了コードだけで成功としない。
	$launchOutput = & $adb -s $DeviceSerial shell am start -W --activity-clear-top -n mascotagent.android/mascotagent.MainActivity 2>&1
	$launchCode = $LASTEXITCODE
	$launchOutput | ForEach-Object { Write-Host $_ }
	if ($launchCode -ne 0 -or ($launchOutput -join "`n") -notmatch 'Status:\s*ok') {
		throw 'Mascot Agentの起動を確認できません。コンソールのam start結果を確認してください。'
	}
	$foreground = $false
	for ($attempt = 0; $attempt -lt 10; $attempt++) {
		$activities = & $adb -s $DeviceSerial shell dumpsys activity activities
		if (($activities -join "`n") -match '(mResumedActivity|topResumedActivity)[^\r\n]*mascotagent\.android/mascotagent\.MainActivity') {
			$foreground = $true
			break
		}
		Start-Sleep -Seconds 1
	}
	if (!$foreground) { throw 'マスコット画面が前面に出ていません。端末のロックや権限確認画面を確認してください。' }
	Write-Host 'Mascot Agent Androidを起動しました。Eclipseの起動処理を終了してもアプリは端末で動作します。'
} catch {
	Write-Error $_ -ErrorAction Continue
	exit 1
}
