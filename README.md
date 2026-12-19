# Учебная практика: цифровой купол планетария

Проект включает Python-модули предыдущего этапа и настольное приложение на Java для проверки медиапакетов и регистрации условных сеансов. Реальное оборудование не подключено: команды сохраняются в SQLite со статусом `SIMULATED`.

## Структура

- `procedural/` — Python-версия алгоритмов и тестовый медиапакет;
- `java/src/planetarium/` — исходники настольного приложения;
- `java/test/planetarium/` — автоматические тесты, включая SQLite и демонстрационные пакеты;
- `java/lib/` — SQLite JDBC для сборки;
- `test-data/` — демонстрационные папки для успешного прогона и ошибок: `valid_package`, `invalid_checksum`, `missing_manifest`, `malformed_manifest`, `missing_manifest_entry`;
- `tools/packaging/` — сценарии подготовки зависимостей Windows-сборки;
- `tools/ffmpeg/THIRD-PARTY-NOTICES.txt` — сведения о сторонней сборке FFmpeg и лицензии.

## Python-модули

Нужен Python 3. Из каталога `procedural/`:

```bash
python make_package.py
python validator.py
python apply_profile.py
```

`make_package.py` создаёт тестовую папку `media_package/`, `validator.py` проверяет её, `apply_profile.py` демонстрирует применение профиля.

Для проверки Python-валидатора выполните из корня репозитория:

```bash
python -m unittest discover -s procedural -p 'test_validator.py'
```

В тестах проверяются корректный пакет, оба направления сверки манифеста, отсутствующий и повреждённый JSON и некорректные поля.

## Запуск и тестирование Java-приложения

Для разработки нужен JDK 21 или новее. Инструкции запуска находятся в `java/README.md`.

Автоматические тесты:

- Windows: `java/test.bat`;
- Linux/macOS: из `java/` выполнить `bash test.sh`.

В `test-data/` находятся пять сценариев. Их описание и ожидаемые результаты — в `test-data/README.md`. Для проверки реальных видео при запуске из исходников нужен `ffprobe` в `PATH`; в переносимом Windows-образе он включён рядом с приложением.

## Переносимый образ Windows

На Windows 10/11 x64 с JDK 21+ запустите `BUILD_WINDOWS_APP.bat`. Сценарий собирает приложение из Java-исходников, включает SQLite JDBC и `ffprobe`, затем создаёт `dist/windows/Planetarium/` и архив `dist/Planetarium-windows-x64.zip`. При первой сборке может скачиваться около 113 МБ FFmpeg; архив проверяется по SHA-256. Передавать нужно весь образ с `Planetarium.exe`, `app/` и `runtime/`, а не один EXE.

Сборка Windows выполняется на Windows, кросс-сборки из Linux нет. Образ здесь не приложен и не проверен на Windows. `dist/` — локальный результат сборки, его не хранят в Git; ZIP можно прикрепить к GitHub Release отдельно.

В образ включается сборка `ffprobe` от Gyan.dev, указанная поставщиком как GPLv3. Лицензия и сведения о сборке сохраняются в `app/`, но полный соответствующий исходный код не включён. Перед публичной раздачей бинарного образа нужно отдельно решить вопрос выполнения требований GPLv3; подробности — в `tools/ffmpeg/THIRD-PARTY-NOTICES.txt`.

Пользовательская база настольного приложения в Windows создаётся в `%LOCALAPPDATA%\Planetarium\data\planetarium.sqlite`.
