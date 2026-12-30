# Без компьютера: прямо на телефоне

Нужны Android 11+ и Wi-Fi. Termux берите с F-Droid: https://f-droid.org/packages/com.termux/

1. Включите «Параметры разработчика», в них «Беспроводную отладку».
2. Положите `CleanYourPhone.zip` в «Загрузки» телефона и откройте Termux:

       termux-setup-storage
       pkg update && pkg install android-tools python unzip
       unzip -o ~/storage/downloads/CleanYourPhone.zip -d ~
       cd ~/cleanyourphone

3. Разделите экран: Termux и «Беспроводная отладка» (иначе код пропадёт).
   Нажмите «Подключить устройство с помощью кода подключения»:

       adb pair localhost:ПОРТ_ИЗ_ОКНА_С_КОДОМ

   и введите код. Это нужно один раз.
4. Порт с главного экрана «Беспроводной отладки» (он другой и меняется):

       adb connect localhost:ПОРТ
       python tools/phone.py scan --out ~/storage/downloads/scan.txt

Не удаляйте Termux, пока не нужен откат: журнал для `restore` лежит в его памяти.
После работы выключите «Беспроводную отладку».
