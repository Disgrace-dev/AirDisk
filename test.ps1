Set-Location $PSScriptRoot
$ErrorActionPreference='Stop'
if(!(Test-Path .tools/core-3.5.3.jar)){$env:QRJAR=(Get-ChildItem "$env:USERPROFILE\.gradle\caches\modules-2\files-2.1\com.google.zxing\core\3.5.3\*\core-3.5.3.jar")[0].FullName}
if(Test-Path .tools/core-3.5.3.jar){$env:QRJAR=(Resolve-Path .tools/core-3.5.3.jar).Path}
if((Get-FileHash $env:QRJAR).Hash -ne '8D8064C1636FDAEF7189DD9055C7D59950A8940A12F2293956446EC3C109FD82'){throw 'ZXing checksum mismatch'}
javac -encoding UTF-8 -cp $env:QRJAR -d .tools tests/Mock.java
if($LASTEXITCODE){throw 'java'}
.\desktop.ps1 -Test
.\dist\Lab.exe
if($LASTEXITCODE){throw 'Lab failed'}
