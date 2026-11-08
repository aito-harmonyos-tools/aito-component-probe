# AITO Component Probe

> **ВАЖНО: НИ В КОЕМ СЛУЧАЕ НЕ ОТКЛЮЧАЙТЕ РЕЖИМ ADB!**
> На проверенном ГУ включить его обратно через инженерные настройки не получается.
> Можно потерять доступ без рабочего способа восстановления. Не отключайте USB ADB
> ради эксперимента и не рассчитывайте на приложение ниже как на гарантированный откат.

ComponentProbe тоже требует работающего ADB: установить APK заранее недостаточно,
чтобы после потери доступа снова запустить instrumentation и восстановить канал.

Временное делегирование прав shell тестовому Android-приложению. Пример —
отключение гостевого экрана `com.huawei.ivi.usercenter/.SplashActivity`.
Я проверил отключение и восстановление на своей машине: AITO,
HarmonyOS 4.0.0.184, Android user 10. Главный экран после отключения доступен.
Проверил после сна и перезагрузки: всё работает, гостевой splash не появляется.

## Как это работает

На проверенной прошивке обычный `adb shell pm disable-user` не может отключить
отдельную Activity: PackageManager запрещает такое действие UID shell (`2000`)
для приложений без флага `TEST_ONLY`. При этом нужное разрешение
`android.permission.CHANGE_COMPONENT_ENABLED_STATE` у shell есть.

Вместо вызова `pm` я запускаю свой тестовый APK через `am instrument`:

1. Instrumentation работает с UID собственного приложения.
2. `getUiAutomation(FLAG_DONT_SUPPRESS_ACCESSIBILITY_SERVICES)` создаёт доступ
   к UiAutomation, сохраняя работающие службы Accessibility.
3. `adoptShellPermissionIdentity("android.permission.CHANGE_COMPONENT_ENABLED_STATE")`
   временно делегирует одно разрешение shell. UID приложения остаётся своим.
4. `PackageManager.setComponentEnabledSetting()` выполняется от UID приложения
   с делегированным разрешением и проходит проверку на этой прошивке.
5. Результат проверяется через `getComponentEnabledSetting()`, а в `finally`
   вызывается `dropShellPermissionIdentity()`.

Это позволяет обойти конкретный запрет на UID shell. Root и постоянные системные
права приложение не получает. Компонент остаётся отключённым после завершения
команды, хотя делегированное разрешение уже снято.

## Что умеет APK

Три режима: `status`, `disable`, `restore`. Цель и пользователь **жёстко заданы**:
только `SplashActivity` UserCenter и user 10. Интерфейса и фоновой службы нет.
Исходник: [ComponentProbe.java](src/local/aito/componentprobe/ComponentProbe.java).

Отключается только Activity, основной пакет UserCenter остаётся включённым.
Используется `DONT_KILL_APP`. Это подавление экрана, а не штатный вход гостем
или изменение состояния авторизации.

## Собрать APK

Нужны JDK 17, Android SDK Platform 34 и Build Tools 34.0.0, а также `zip`.
На моём Mac используются JDK и Android command-line tools из Homebrew.
Для своих путей задайте `JAVA_HOME` и `ANDROID_SDK_ROOT`; при необходимости
также `ANDROID_API` и `BUILD_TOOLS_VERSION`.

```sh
sh build.sh
```

Результат: `build/component-probe.apk`. Локальный тестовый ключ создаётся
в `build/`; его и готовые APK в Git не добавляем. Переподписывать OEM APK не нужно.

## Установить и отключить splash

Подключите ADB именно к головному устройству. Проверьте пользователя:

```sh
adb devices
adb shell am get-current-user
```

Этот пример рассчитан на **user 10**. Для другого пользователя потребуется
изменить исходник и отдельно проверить применимость способа.
Если устройств несколько, добавляйте `-s СЕРИЙНЫЙ_НОМЕР` после `adb`.

Установка — через [проверенный способ установки APK](https://github.com/aito-harmonyos-tools/aito-apk-install).
Следующие команды рассчитаны на исходное `enabled=0` у `com.android.packageinstaller`
для user 10; проверьте его через `adb shell dumpsys package com.android.packageinstaller`.

```sh
adb push build/component-probe.apk /data/local/tmp/component-probe.apk
adb shell pm disable-user --user 10 com.android.packageinstaller
adb shell pm install -r -t --user 10 -i com.huawei.appinstaller.car /data/local/tmp/component-probe.apk
adb shell pm default-state --user 10 com.android.packageinstaller
adb shell rm /data/local/tmp/component-probe.apk
```

**Восстановите стандартный установщик через `default-state` даже при ошибке установки.**
Флаг `-t` нужен, потому что APK помечен как тестовый.

Проверьте состояние Activity:

```sh
adb shell am instrument --user 10 -w -e mode status local.aito.componentprobe/.ComponentProbe
```

На моей машине исходное состояние — `before=0` (`DEFAULT`). Если состояние
другое, сначала определите подходящий откат: `restore` в этом примере возвращает
именно `DEFAULT`, а не автоматически сохранённое предыдущее значение.

Отключить экран:

```sh
adb shell am instrument --user 10 -w -e mode disable local.aito.componentprobe/.ComponentProbe
```

Проверяйте **`result=OK` и `after=2`**, а не только код завершения команды.
Runner сообщает пойманные ошибки как `result=ERROR` с полем `error`.

## Вернуть экран

Откат проверен на машине: `DISABLED=2` → `DEFAULT=0`.

```sh
adb shell am instrument --user 10 -w -e mode restore local.aito.componentprobe/.ComponentProbe
```

Ожидаемый ответ: `result=OK`, `after=0`. **Удаление тестового APK само по себе
не восстанавливает Activity.** Сохраните APK до завершения эксперимента.

## Где ещё может пригодиться

| Возможность | Что известно |
| --- | --- |
| Точечное включение и отключение Activity, service, receiver | На SplashActivity отключение и откат проверены. Другие цели требуют отдельных проверок. |
| Чтение и изменение системных Settings через API | Кандидат с `WRITE_SECURE_SETTINGS` / `WRITE_SETTINGS`; полезен для API, которых нет в CLI. |
| Настройка AppOps | Кандидат с `MANAGE_APP_OPS_MODES`; не равнозначен выдаче любых системных прав. |
| Диагностика, журналы, статистика использования | Кандидат с `DUMP`, `READ_LOGS`, `PACKAGE_USAGE_STATS`. |
| Локальный сетевой ADB и попытка включения USB ADB | Отдельное экспериментальное приложение, описано ниже. |

Права из таблицы обнаружены у shell на моей прошивке, но общий успех всех этих
API не проверен. ComponentProbe реализует только пример со splash. Проверки UID,
подписи и SELinux могут дополнительно ограничивать доступ. Метод не открывает
чужие приватные файлы и не позволяет выдавать любые разрешения Huawei.

## Эксперимент: локальный ADB

Добавил [APK](apk/aito-local-adb.apk) и [исходники приложения](local-adb/).
Это отдельное приложение `local.aito.localadb`, а не дополнительный режим
ComponentProbe. Оно исследует возможность включать сетевой TLS ADB на самом ГУ,
находить его динамический порт и подключаться к `127.0.0.1` собственным ADB-клиентом.

После предварительной настройки я проверил подключение с `uid=2000(shell)` и
автономный возврат **сетевого** ADB по таймеру. Но при отключении обоих каналов
значения Settings вернулись, а **физический USB ADB — нет**. Возврат флага
`adb_enabled=1` не доказывает, что USB снова работает.

В текущей версии остались только включение USB ADB и включение сетевого ADB
с проверкой подключения. Кнопки отключения, сам код отключения, таймеры и фоновые
компоненты полностью удалены. Запись `allow_charging_adb=1` и `adb_enabled=1`
остаётся экспериментальной попыткой включения USB, а не доказанным восстановлением.

Привязки к моей Wi-Fi-сети, IP и серийному номеру нет. Порт определяется
автоматически для самого ГУ. Для любой новой точки Wi-Fi требуется разрешение
прошивки: добавил помощник, который через **уже работающий ADB** определяет
текущий BSSID и разрешает именно эту точку. Это не работает как восстановление
после полной потери ADB. Команды — в [local-adb/README.md](local-adb/README.md).

**Одной установки APK недостаточно:** для включения нужны заранее выданные права
`WRITE_SECURE_SETTINGS`, а для локального TLS-подключения — разрешённая Wi-Fi-сеть
и отдельно сопряжённый ключ клиента в приватных данных приложения. Ключей в APK
и репозитории нет, автоматической подготовки pairing в этом примере тоже нет.

APK `0.3-enable-only` собран из приложенных исходников и прошёл проверку подписи,
но на ГУ не запускался. Включение USB и работа этой версии на разных сетях пока
требуют проверки. **Не отключайте работающий ADB ради тестирования.**

На других прошивках способ может не работать. Использование — на свой страх и риск.
