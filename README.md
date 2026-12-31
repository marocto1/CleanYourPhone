# CleanYourPhone (ИИ-метод)

Чистит Android-телефон по USB или Wi-Fi без root: отключает рекламу, слежку и лишние системные приложения.
Отключённое возвращается командой `restore`. Обычные приложения удаляет только `remove`, после подтверждения и без отката.

Проверено на Samsung Galaxy A15 (Android 17).

Здесь же лежит свой домашний экран: [лаунчер CleanHome](#лаунчер-cleanhome).

## Как пользоваться
Откройте эту папку в ИИ-помощнике, который умеет запускать команды, и напишите: «Выполни PROMPT.md».
Нужны Python 3.8+ и adb: он либо в PATH, либо папка `platform-tools` лежит рядом с `tools`.

## Подключение
**USB:** включите «Отладку по USB», подключите кабель, нажмите «Разрешить».

**Wi-Fi (Android 11+):** ПК и телефон в одной сети, на телефоне включена «Беспроводная отладка». Первый раз
откройте «Подключить устройство с помощью кода подключения» и возьмите адрес из этого окна:

    python tools/phone.py wifi --pair IP:ПОРТ
    python tools/phone.py wifi [IP:ПОРТ]        # потом; адрес с главного экрана, если не нашёлся сам

**Без компьютера:** [TERMUX.md](TERMUX.md).

Остальные команды одинаковы для любого подключения. После работы выключите отладку.

## Команды
    python tools/phone.py scan [--out scan.txt]
    python tools/phone.py groups                      # что можно выбрать на этом телефоне
    python tools/phone.py disable <пакет или +группа> ... [--allow-risky]
    python tools/phone.py dns on|off
    python tools/phone.py remove <пакет> ...          # удалить своё приложение с данными, без отката
    python tools/phone.py clean [--cache]             # папки удалённых приложений; --cache: ещё и кэш всех установленных
    python tools/phone.py repair                      # собрать потерянный журнал отката заново
    python tools/phone.py audit [--out audit.txt]      # место, память, опасные права; ничего не меняет
    python tools/phone.py check [--fix]
    python tools/phone.py restore                     # вернуть всё
    python tools/phone.py restore +samsung-pay        # вернуть только это
    python tools/phone.py report [report.md]
    python tools/phone.py shot screen.png

Журнал отката: `~/.cleanyourphone/<серийный номер>.json`, копия на телефоне: `/data/local/tmp/cleanyourphone.json`.

## Лаунчер CleanHome
Домашний экран для Android 5 и новее без рекламы и сбора данных. Доступа в интернет у него нет.

<img src="launcher/themes/ink-and-ash/preview.webp" width="200" alt="Тема «Чернила и пепел»: чёрная обложка, часы, перо, яблоко и значки на бумаге">

*Тема «Чернила и пепел». Это эскиз, а не снимок с телефона.*

- 410 настроек: сетка, значки, папки, часы, жесты, движение, звуки.
- 4 готовых стиля: чёрный, мягкий, чистый, стекло.
- Темы одним файлом `.cleantheme`. Тему может собрать любой ИИ по [инструкции](launcher/THEME-GUIDE.md).
- 4 языка: русский, английский, узбекский, украинский.
- На живом телефоне проверен только на Galaxy A15.

**Собрать.** Готового APK здесь пока нет. Нужны JDK 17 и Android SDK (платформа 35+ и build-tools):

    python launcher/build.py --sdk ПАПКА_SDK

Первая сборка создаст в папке `key` ваш ключ подписи. Сохраните его и никому не давайте: без него новая версия не встанет поверх старой.

**Поставить:**

    adb install -r launcher/build/CleanHome.apk

Главным экраном лаунчер назначаете вы сами. На Samsung: «Настройки» → «Приложения» → «Приложения по умолчанию» → «Главный экран». Там же возвращается прежний стол. Заводской лаунчер не отключайте: это запасной выход.

**Поставить тему.** Откройте CleanHome на телефоне и запустите:

    python launcher/tools/theme.py install launcher/themes/ink-and-ash.cleantheme
    python launcher/tools/theme.py undo               # вернуть прежний вид

## Откуда уровни риска
Список Universal Android Debloater Next Generation (GPL-3.0). Скачивается при первом запуске, в репозиторий не входит.

## Тесты
    python -m unittest discover tests

## Документы
- [Отчёт по Galaxy A15 и сравнение с CleanYourTV](docs/report-galaxy-a15.md)
- [Как сделать тему для лаунчера](launcher/THEME-GUIDE.md)
- [Что в лаунчере своё и что изучали](launcher/CREDITS.md)

## Дальше
- Меню в командной строке.
- Группы для других марок.
- Готовый APK лаунчера, чтобы не собирать самому.

## Лицензия
[GPL-3.0](LICENSE). Код можно брать, менять и распространять. Если раздаёшь свою версию, её код тоже должен быть открыт под GPL-3.0.
