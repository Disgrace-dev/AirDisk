<p align="center"><img src="docs/cover.png" width="100%" alt="AirDisk — файлы между телефоном и ПК по домашнему Wi-Fi"></p>

<p align="center">
  <a href="https://github.com/Disgrace-dev/AirDisk/releases/latest"><img alt="Последний релиз" src="https://img.shields.io/github/v/release/Disgrace-dev/AirDisk?color=08796c&amp;label=AirDisk"></a>
  <a href="https://github.com/Disgrace-dev/AirDisk/actions/workflows/check.yml"><img alt="Проверки" src="https://github.com/Disgrace-dev/AirDisk/actions/workflows/check.yml/badge.svg"></a>
  <a href="LICENSE"><img alt="MIT" src="https://img.shields.io/badge/license-MIT-183955"></a>
</p>

**AirDisk** передаёт файлы напрямую между Android и Windows в одной локальной сети. Открой программу на ПК, отсканируй код телефоном и выбери файл. Копия появится в папке **Загрузки → AirDisk**. Для передачи не нужны интернет, аккаунт или облачное хранилище.

<p align="center">
  <a href="https://github.com/Disgrace-dev/AirDisk/releases/latest/download/AirDisk.exe"><img alt="Скачать EXE для Windows x64" src="https://img.shields.io/badge/Windows_x64-Скачать_EXE-126B91?style=for-the-badge"></a>
  &nbsp;
  <a href="https://github.com/Disgrace-dev/AirDisk/releases/latest/download/AirDisk.apk"><img alt="Скачать APK для Android 10+" src="https://img.shields.io/badge/Android_10+-Скачать_APK-08796c?style=for-the-badge"></a>
</p>

## Первый запуск

1. **На ПК** запусти [AirDisk.exe](https://github.com/Disgrace-dev/AirDisk/releases/latest/download/AirDisk.exe). Нужны Windows x64 и .NET Framework 4.8. Для отдельной буквы диска в Проводнике установи [WinFsp](https://winfsp.dev/).
2. **На телефоне** установи [AirDisk.apk](https://github.com/Disgrace-dev/AirDisk/releases/latest/download/AirDisk.apk). Приложение запросит доступ к камере для сканирования.
3. Подключи устройства к одной доверенной сети. Компьютер можно подключить к тому же роутеру кабелем. Если Windows запросит сетевой доступ, разреши его для частной сети.
4. Выбери на ПК адрес локальной сети. На Android нажми **«Сканировать QR-код»** и наведи камеру на код в окне программы.

> [!IMPORTANT]
> Если на телефоне уже есть тестовая версия 0.x, сначала скопируй важные файлы в отдельное место. Для 1.0 используется новая подпись. Перед установкой нужно удалить тестовый APK. Файлы старой установки могут не появиться в списке новой версии.

| Подключение | Передача |
|:---:|:---:|
| ![Тёмная тема Windows и демонстрационный код](docs/windows.png) | ![Светлая тема Windows и ход передачи](docs/transfer.png) |

## Что можно делать

| Задача | Как это работает |
|---|---|
| Отправить с ПК | Перетащи файлы в окно AirDisk или нажми «Выбрать файлы». |
| Отправить с телефона | Нажми «Отправить на ПК». Сначала появится копия в AirDisk на телефоне, затем в Загрузках на ПК. Если имя занято, Windows-клиент добавит номер. |
| Открыть в Проводнике | Нажми «Открыть AirDisk». Виртуальный диск доступен **только для чтения** и показывает файлы, добавленные через приложение на Android. |
| Найти недавний файл | На Android доступны три последних файла AirDisk. Нажми на имя, чтобы открыть его в подходящем приложении. |
| Сменить тему | Переключатель справа вверху есть на обоих устройствах. Каждый клиент запоминает свой выбор. |

![Экраны AirDisk на Android 13 в тестовой среде](docs/android.png)

## Если телефон не подключается

- Убедись, что в списке на ПК выбран адрес домашней сети. Гостевой Wi-Fi может изолировать устройства друг от друга. Проверь маршруты VPN и доступ приложения к TCP-порту `45841` в частной сети.
- Нажми **«Новый код»** и повтори сканирование. Код нужен для одного подключения. Не публикуй его и не отправляй посторонним.
- Держи оба приложения открытыми до конца передачи. При обрыве отправь файл заново. В этой версии нет докачки, фоновой синхронизации, передачи папок целиком и одновременного подключения нескольких телефонов.

## Как устроен AirDisk

**Rust** создаёт QR-код, принимает соединение и передаёт данные по TLS. Клиент Android сверяет отпечаток сертификата с кодом на экране ПК. **C# и WPF** отвечают за интерфейс Windows и чтение через WinFsp. При первом запуске EXE извлекает встроенный модуль в `%LOCALAPPDATA%\AirDisk\bin`. **Java** на Android использует ZXing и MediaStore.

<details>
<summary><b>Сборка из исходников и тесты</b></summary>

Нужны PowerShell 7, Rust stable для MSVC, Visual Studio Build Tools с C++, .NET Framework 4.8 и WinFsp. Для Android установи JDK 21, Android SDK Platform 36 и Build Tools 36.0.0. Укажи `JAVA_HOME` и `ANDROID_HOME`, добавь JDK в PATH.

```powershell
cargo test --locked
cargo build --release --locked
.\desktop.ps1
.\apk.ps1
.\test.ps1
```

Результат сборки находится в `dist`. Скрипт Android использует локальный кэш Gradle или загружает ZXing Core 3.5.3 из Maven Central с проверкой SHA-256. По умолчанию APK подписывается отладочным ключом. Для своей подписи задай переменные среды `AIRDISK_KEYSTORE` и `AIRDISK_STORE_PASS`, затем запусти `.\apk.ps1 -Release`. Храни ключи вне репозитория.

Для интеграционной проверки закрой запущенный AirDisk. Тест использует Java-клиент на 127.0.0.1 и временную букву диска. Он проверяет сопряжение, передачу в обе стороны, совпадение имён и чтение через WinFsp.

</details>

## Лицензия

[MIT](LICENSE) · [Сторонние компоненты](THIRD-PARTY.txt) · [ZXing](https://github.com/zxing/zxing)

[WinFsp - Windows File System Proxy, Copyright (C) Bill Zissimopoulos](https://github.com/winfsp/winfsp)
