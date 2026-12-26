param([switch]$Release)
$ErrorActionPreference='Stop'
Set-Location $PSScriptRoot
$jdk=if($env:JAVA_HOME){$env:JAVA_HOME}else{"$env:USERPROFILE\dev\jdk21"}
$sdk=if($env:ANDROID_HOME){$env:ANDROID_HOME}else{"$env:USERPROFILE\dev\android-sdk"}
$env:JAVA_HOME=$jdk
$env:PATH="$jdk\bin;$env:PATH"
$bt="$sdk\build-tools\36.0.0"
$api="$sdk\platforms\android-36\android.jar"
New-Item .tools,dist -ItemType Directory -Force|Out-Null
$qr=Get-ChildItem "$env:USERPROFILE\.gradle\caches\modules-2\files-2.1\com.google.zxing\core\3.5.3\*\core-3.5.3.jar" -ErrorAction SilentlyContinue|Select-Object -First 1 -ExpandProperty FullName
if(!$qr){
  $qr="$PWD\.tools\core-3.5.3.jar"
  if(!(Test-Path $qr)){Invoke-WebRequest https://repo.maven.apache.org/maven2/com/google/zxing/core/3.5.3/core-3.5.3.jar -OutFile $qr}
}
if((Get-FileHash $qr).Hash -ne '8D8064C1636FDAEF7189DD9055C7D59950A8940A12F2293956446EC3C109FD82'){throw 'ZXing checksum mismatch'}
$out=Join-Path $PWD ('.tools\build-'+[guid]::NewGuid())
New-Item "$out\apk","$out\classes" -ItemType Directory -Force|Out-Null
& "$bt\aapt2.exe" compile --dir android/res -o "$out\resources.zip"
if($LASTEXITCODE){throw 'resources'}
& "$bt\aapt2.exe" link -I $api -A android/assets --manifest android/AndroidManifest.xml -o "$out\unsigned.apk" "$out\resources.zip"
if($LASTEXITCODE){throw 'manifest'}
javac -encoding UTF-8 -source 8 -target 8 -bootclasspath "$api;$bt\core-lambda-stubs.jar" -classpath $qr -d "$out\classes" android/Main.java
if($LASTEXITCODE){throw 'javac'}
jar cf "$out\code.jar" -C "$out\classes" .
& "$bt\d8.bat" --release --min-api 29 --lib $api --output "$out\apk" "$out\code.jar" $qr
if($LASTEXITCODE){throw 'dex'}
jar uf "$out\unsigned.apk" -C "$out\apk" classes.dex
& "$bt\zipalign.exe" -f 4 "$out\unsigned.apk" "$out\aligned.apk"
if($LASTEXITCODE){throw 'align'}
if($Release){
  $store=$env:AIRDISK_KEYSTORE
  if(!$store -or !$env:AIRDISK_STORE_PASS){throw 'Set AIRDISK_KEYSTORE and AIRDISK_STORE_PASS'}
  $password='env:AIRDISK_STORE_PASS'
  $apk='dist/AirDisk-1.0.0.apk'
}else{
  $store='.tools/debug.jks'
  if(!(Test-Path $store)){keytool -genkeypair -keystore $store -storepass android -keypass android -alias debug -keyalg RSA -keysize 2048 -validity 3650 -dname 'CN=AirDisk Debug'}
  $password='pass:android'
  $apk='dist/AirDisk.apk'
}
& "$bt\apksigner.bat" sign --ks $store --ks-pass $password --out $apk "$out\aligned.apk"
if($LASTEXITCODE){throw 'sign'}
& "$bt\apksigner.bat" verify --verbose $apk
if($LASTEXITCODE){throw 'verify'}
Get-Item $apk|Select-Object Name,Length
