# AITO Component Probe

Временное делегирование прав shell тестовому Android-приложению. Пример —
отключение гостевого экрана `com.huawei.ivi.usercenter/.SplashActivity`.
Я проверил отключение и восстановление на своей машине: AITO,
HarmonyOS 4.0.0.184, Android user 10. Главный экран после отключения доступен.
Сохранение результата после сна и перезагрузки отдельно не проверял.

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

Подход можно исследовать для других компонентов и API, требующих прав,
которые уже есть у shell: Settings, AppOps, диагностика. Для этих задач в данном
APK кода нет и результат не проверен. Проверки UID, подписи и SELinux могут
дополнительно ограничивать доступ. Метод не открывает чужие приватные файлы
и не позволяет выдавать любые разрешения Huawei.

На других прошивках способ может не работать. Использование — на свой страх и риск.
