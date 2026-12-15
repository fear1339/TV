# NOIR TV Setup 1.1.0 Wizard

Android phone companion for an owner-authorized Android TV / Google TV. This version offers local mDNS discovery, manual IP fallback, classic RSA-authorized TCP ADB, diagnostic report, GitHub APK inspection, guarded fresh-only installation and phone update check. The original television launcher is not supplied in this repository.

## Для владельца телевизора
1. Установите NOIR-Setup-1.1.0-Wizard-debug.apk на телефон. Телефон и телевизор должны быть в одной доверенной сети.
2. Найдите телевизор или введите IP, откройте подсказку подготовки, включите поддерживаемый телевизором сетевой ADB. Подтвердите RSA на экране ТВ. TLS pairing по коду пока не реализован.
3. После подключения мастер автоматически выполнит диагностику, сохранит отчёт и позволит им поделиться.
4. Проверьте APK с GitHub или выберите локальный файл. Только точное соответствие встроенному профилю (прошивка, SHA-256 APK, сертификат, пакет, версия) разрешает отдельную установку после согласия.
5. Если установка разрешена, мастер проверит место, текущий HOME, пользователя 0 и отсутствие совпадающего установленного/системного пакета. Используется обычная потоковая установка без замены существующего пакета. Откройте приложение на телевизоре и проверьте пульт. HOME остаётся прежним.
6. Для возврата нажмите Home на пульте, при необходимости удалите только новое приложение из штатных настроек. Не удаляйте системные приложения. После работы выключите отладку.
7. Проверка обновлений телефона ведёт на официальный релиз GitHub. Debug-подпись может различаться; стабильные обновления требуют постоянного ключа.

## Safety gate
No root, remount, flashing, arbitrary commands, file push, launcher replacement, firmware changes, disabling packages, animation settings changes or unattended recovery. The only mutating ADB service is a typed fresh-install operation for an explicitly verified APK. No replacement flag (-R) and user 0 are mandatory. Network loss or unknown state requires inspection, not automatic retry. See Android AOSP package manager help for -R. Classic ADB is not encrypted; use only on a trusted LAN and never expose the port to the internet.

The embedded file app/src/main/assets/approved-tv.json deliberately contains zero approved profiles because the authentic NOIR TV APK, package ID, certificate and firmware have not been independently verified. An approval entry must contain packageName, apkSha256, certificateSha256, versionCode and exact firmwareFingerprint. Review the APK and test on exact firmware before adding an entry; no wildcard profiles, arbitrary local bypass, or remote approval. No physical TV test has yet been performed. The safety checks are not a guarantee of zero risk. A future stable signing key must be stored outside the repository.

CI runs command-policy regression tests, transport guard checks, build, Android Lint and APK signature verification. Published APK is a prerelease for testing. Do not use previous 1.0.0.
