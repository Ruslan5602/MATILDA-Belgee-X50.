MATILDA 2.2 — ВОССТАНОВЛЕНИЕ ФАЙЛОВ ДЛЯ GITHUB

Архив содержит комплект согласованных файлов для устранения ошибок текущей сборки.
Корень путей внутри архива — корень репозитория MATILDA-Belgee-X50.

ЗАМЕНИТЬ существующие файлы:
- app/build.gradle.kts
- app/src/main/assets/voisk_commands.json
- app/src/main/java/com/jarvis/belgee/MatildaAvatarView.kt
- app/src/main/java/com/jarvis/belgee/VoiskCommandEngine.kt

ДОБАВИТЬ новые файлы:
- app/src/main/java/com/jarvis/belgee/SplitScreenController.kt
- app/src/main/java/com/jarvis/belgee/SettingsTransfer.kt
- app/src/main/java/com/jarvis/belgee/PcmUtteranceBuffer.kt
- app/src/main/java/com/jarvis/belgee/VoiskContacts.kt
- app/src/main/java/com/jarvis/belgee/AppCellManager.kt
- app/src/main/java/com/jarvis/belgee/LunarisActionCatalog.kt
- app/src/main/java/com/jarvis/belgee/CommandPresetStore.kt
- app/src/main/java/com/jarvis/belgee/VoiskSynonymIndex.kt
- app/src/main/java/com/jarvis/belgee/VoiceRecognitionSettings.kt
- app/src/main/java/com/jarvis/belgee/VehicleController.kt

ВАЖНО:
Не удалять и не заменять существующий файл
app/src/main/java/com/jarvis/VehicleController.kt.
Он содержит общие модели и интерфейс VehicleController, используемые новым адаптером.
Файл с тем же именем в этом архиве находится в другом каталоге и содержит
реализацию LunarisVehicleController.

После загрузки всех файлов запустить GitHub Actions workflow
“MATILDA Android Build”. До успешной сборки APK не устанавливать.
