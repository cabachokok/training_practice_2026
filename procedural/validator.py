import hashlib
import json
import os

PROFILE_RULES = {
    "allowed_formats": [".mp4", ".mov"],
    "min_resolution": (4000, 4000),
}
MANIFEST_NAME = "manifest.json"


def file_sha256(path):
    """Считает SHA-256 файла, читая его частями."""
    h = hashlib.sha256()
    with open(path, "rb") as f:
        for chunk in iter(lambda: f.read(8192), b""):
            h.update(chunk)
    return h.hexdigest()


def validate_package(package_path, rules):
    """Проверяет файлы пакета и записи манифеста; возвращает ошибки и число файлов."""
    errors = []
    if not os.path.isdir(package_path):
        return ["Папка с пакетом не найдена"], 0

    manifest_path = os.path.join(package_path, MANIFEST_NAME)
    if not os.path.isfile(manifest_path):
        return [f"В пакете нет файла {MANIFEST_NAME}"], 0
    try:
        with open(manifest_path, encoding="utf-8") as f:
            manifest = json.load(f)
        if not isinstance(manifest, dict):
            raise ValueError("корневое значение должно быть объектом")
    except (OSError, UnicodeError, json.JSONDecodeError, ValueError) as exc:
        return [f"[ОШИБКА] {MANIFEST_NAME}: {exc}"], 0

    for filename in sorted(manifest):
        if (not isinstance(filename, str) or not filename or filename in (".", "..")
                or "/" in filename or "\\" in filename):
            errors.append(f"[ОШИБКА] {MANIFEST_NAME}: недопустимое имя файла {filename!r}")
        elif not os.path.isfile(os.path.join(package_path, filename)):
            errors.append(f"[ОШИБКА] Файл {filename}: указан в {MANIFEST_NAME}, но отсутствует в папке")

    checked = 0
    for filename in sorted(os.listdir(package_path)):
        filepath = os.path.join(package_path, filename)
        if filename == MANIFEST_NAME or not os.path.isfile(filepath):
            continue
        checked += 1
        file_errors = []
        ext = os.path.splitext(filename)[1].lower()
        if ext not in rules["allowed_formats"]:
            file_errors.append(f"недопустимый формат {ext}")

        info = manifest.get(filename)
        if info is None:
            file_errors.append(f"файл не описан в {MANIFEST_NAME}")
        elif not isinstance(info, dict):
            file_errors.append(f"неверная запись файла в {MANIFEST_NAME}")
        else:
            resolution = info.get("resolution")
            checksum = info.get("sha256")
            if (not isinstance(resolution, list) or len(resolution) != 2
                    or any(not isinstance(value, int) or value < 1 for value in resolution)
                    or not isinstance(checksum, str) or len(checksum) != 64
                    or any(char not in "0123456789abcdefABCDEF" for char in checksum)):
                file_errors.append(f"неверные resolution или sha256 в {MANIFEST_NAME}")
            else:
                width, height = resolution
                min_w, min_h = rules["min_resolution"]
                if width < min_w or height < min_h:
                    file_errors.append(
                        f"разрешение {width}x{height} ниже требуемого {min_w}x{min_h}")
                try:
                    if file_sha256(filepath).lower() != checksum.lower():
                        file_errors.append("контрольная сумма не совпадает (файл повреждён)")
                except OSError as exc:
                    file_errors.append(f"не удалось прочитать файл: {exc}")

        if file_errors:
            for error in file_errors:
                errors.append(f"[ОШИБКА] Файл {filename}: {error}")
        else:
            print(f"[OK] Файл {filename}: прошёл проверку")
    return errors, checked


if __name__ == "__main__":
    package = "./media_package"
    print(f"Проверка пакета: {package}")
    errors, checked = validate_package(package, PROFILE_RULES)
    if errors:
        print(f"СТАТУС: ОШИБКА. Проверено файлов: {checked}. Найдено проблем: {len(errors)}")
        for error in errors:
            print(error)
    else:
        print(f"СТАТУС: УСПЕШНО. Проверено файлов: {checked}, все валидны.")
