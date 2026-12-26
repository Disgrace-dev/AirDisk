param([switch]$Test)
$ErrorActionPreference='Stop'
Set-Location $PSScriptRoot
New-Item .tools,dist -ItemType Directory -Force | Out-Null
$fx="$env:WINDIR\Microsoft.NET\Framework64\v4.0.30319"
$w="$fx\WPF"
$fsp="\WinFsp\bin\winfsp-msil.dll"
$opt=if($Test){'/define:TEST','/target:exe','/out:dist\Lab.exe','tests\Lab.cs'}else{'/target:winexe','/out:dist\AirDisk.exe'}
& "$fx\csc.exe" @opt /platform:x64 /win32icon:desktop\AirDisk.ico /nologo /optimize+ /codepage:65001 /r:System.Xaml.dll "/r:$w\PresentationCore.dll" "/r:$w\PresentationFramework.dll" "/r:$w\WindowsBase.dll" "/r:$(Get-ItemPropertyValue 'HKLM:\SOFTWARE\Microsoft\Windows\CurrentVersion' 'ProgramFilesDir (x86)')$fsp" /resource:desktop\Panel.xaml,Panel.xaml /resource:target\release\airdisk-core.exe,airdisk-core.exe /resource:THIRD-PARTY.txt,THIRD-PARTY.txt /resource:LICENSE,LICENSE desktop\App.cs
if($LASTEXITCODE){throw 'Windows build failed'}
