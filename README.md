# NOIR TV Setup
Android companion installer for an owner-authorized Android/Google TV (TCL 50V6C). Separate from NOIR Remote. Phone and TV must be on the same trusted LAN. Enable developer options and ADB on the TV; approve the RSA prompt on its screen. This version supports classic TCP ADB (typically port 5555), not TLS pairing. If the TV has no TCP listener, a one-time supported ADB activation via computer may be necessary. Never expose ADB to the internet.
The wizard connects, reads TV model, downloads a NOIR-TV-*.apk asset from a published GitHub release of this repository, verifies the GitHub SHA-256 digest, transfers and installs after confirmation. A local APK can be selected instead. No stock launcher is disabled. Choose the home app in TV settings if supported. The TV launcher APK must be supplied separately; the setup APK is NOT a launcher.
Build: JDK 17, Android SDK 35, Gradle 8.9, gradle :app:assembleDebug. Debug signing is not a permanent update identity. For stable releases use a retained private release signing key. Do not commit keys.

## Использование

1. Установите NOIR-Setup APK на Samsung (Android). Подключите телефон и ТВ к одной доверенной сети.
2. Включите отладку на ТВ, введите его IP и порт 5555, подтвердите RSA на экране ТВ.
3. Нажмите «Скачать и настроить автоматически». Мастер ищет опубликованный стабильный релиз с `NOIR-TV-<версия>.apk`, проверяет SHA-256, устанавливает APK. Локальный файл можно выбрать отдельно.
4. Опционально мастер выбирает HOME (если прошивка разрешает) и выставляет анимации 0,5×. Исходные параметры сохраняются в приватном хранилище телефона отдельно для каждого ТВ (по хешу модели и идентификатора). Восстановление доступно после повторного подключения. Если идентификатор ТВ недоступен, настройки HOME и анимаций не изменяются. Штатный лаунчер не отключается. При необходимости можно вручную выбрать штатный HOME и вернуть анимации в параметрах разработчика.

## Сборка

GitHub Actions публикует тестовый APK `NOIR-Setup-1.0.0-debug.apk` в предварительный релиз. Не путать с `NOIR-TV-*.apk`: это отдельная телевизионная оболочка, которую необходимо опубликовать как стабильный релиз. Debug-подпись может отличаться между сборками; для стабильных обновлений нужна постоянная приватная подпись.
