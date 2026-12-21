# MuteCam (캠성 커스텀 빌드) — 빌드 · 설치 · 검증 가이드

캠성 1.2.1(`77381bf`)을 바탕으로 만든 빌드입니다. 셔터음 제어(`csc_pref_camera_forced_shuttersound_key`)와 재부팅 유지(자물쇠 + `Receiver`) 로직은 원본 그대로이며, **`targetSdkVersion`은 22로 고정**되어 있습니다.

## 변경 요약

| 항목 | 내용 |
|---|---|
| 앱 이름 | `MuteCam` (한/영 공통) |
| 패키지명 | `kr.custom.mutecam` (원본 `android.com.ericswpark.camsung`과 함께 설치 가능). 코드 namespace는 원본 그대로입니다. |
| 버전 | versionCode 10 / `1.2.1-mutecam` |
| 아이콘 | 카메라와 음소거 사선을 합친 벡터 아이콘입니다. Adaptive Icon(+ One UI 테마 아이콘용 monochrome), 레거시 아이콘(벡터에서 빌드할 때 PNG 자동 생성) |
| 빠른 설정 타일 | `MuteTileService`: 원터치로 토글하고, `STATE_ACTIVE`/`INACTIVE`, 라벨, 아이콘, 부제목(켜짐/꺼짐)을 표시합니다. 길게 누르면 MuteCam 화면이 열립니다. |
| 상태 동기화 | 모든 변경이 `CameraHelper.setMuted()` 하나를 거칩니다. 시스템 값을 쓴 뒤 `TileService.requestListeningState()`를 호출하고, 앱 화면은 `onResume`에서 다시 읽습니다. |
| 빌드 | `lint { disable 'ExpiredTargetSdkVersion', 'OldTargetApi' }`, `keystore.properties`가 있으면 릴리스 서명을 적용합니다. |
| 업데이트 후 무음 유지 (1.2.1-mutecam.2) | 부팅할 때 `Build.FINGERPRINT`를 지난번 값과 비교해 OS/보안 업데이트를 감지합니다(`BootMuteGuard`). 자물쇠가 켜져 있으면 부팅 직후 무음을 적용하고, `JobScheduler`로 재검증을 예약합니다. 일반 부팅이면 1분 후 한 번, 업데이트 직후면 1·3·5분 후에 확인합니다. `ShutterRecheckJobService`는 값이 0이 아니면 다시 0으로 쓰고 타일을 갱신한 뒤 바로 끝납니다. 외부 라이브러리는 쓰지 않습니다. |

> 상태의 기준은 항상 **시스템 설정값**입니다. 자물쇠(`start_at_boot`)는 원본과 같이 "부팅 시 무음을 다시 적용할지"만 뜻하며, 타일로 무음을 꺼도 자물쇠가 켜져 있으면 다음 부팅 때 다시 무음이 됩니다. 원본 캠성 스위치와 동작이 같습니다.

## 1. 빌드 (Windows PowerShell)

필요한 것: Android Studio(내장 JBR 21)와 Android SDK 36.

```powershell
$env:JAVA_HOME = "C:\Program Files\Android\Android Studio\jbr"
```

```powershell
.\gradlew.bat assembleDebug
```

결과물: `app\build\outputs\apk\debug\app-debug.apk` (디버그 키로 서명되어 바로 설치할 수 있습니다)

### 릴리스 서명 빌드

1) 키스토어를 한 번 만듭니다. 이 파일과 비밀번호를 잃어버리면 이후 업데이트 설치가 불가능합니다.

```powershell
& "$env:JAVA_HOME\bin\keytool.exe" -genkeypair -v -keystore mutecam-release.jks -keyalg RSA -keysize 4096 -validity 10000 -alias mutecam
```

2) 프로젝트 루트에 `keystore.properties`를 만듭니다. `.gitignore`에 포함되어 있습니다.

```properties
storeFile=mutecam-release.jks
storePassword=비밀번호
keyAlias=mutecam
keyPassword=비밀번호
```

3) 빌드합니다.

```powershell
.\gradlew.bat assembleRelease
```

결과물: `app\build\outputs\apk\release\app-release.apk`. `keystore.properties`가 없으면 `app-release-unsigned.apk`(설치 불가)가 나옵니다.

> 디버그 APK와 릴리스 APK는 서명이 다르므로 서로 덮어쓸 수 없습니다. 하나를 정해서 계속 쓰세요.

## 2. 설치 (S26 / Android 16)

Android 14 이상에서는 targetSdk 23 미만 앱 설치가 막혀 있으므로 우회 플래그가 필요합니다.

```powershell
adb install --bypass-low-target-sdk-block app\build\outputs\apk\debug\app-debug.apk
```

Shizuku + InstallWithOptions(PI)를 쓴다면 같은 APK를 "Bypass low target SDK block" 옵션으로 설치하면 됩니다.

**서명 충돌(`INSTALL_FAILED_UPDATE_INCOMPATIBLE`) 관련:** 패키지명이 다르기 때문에 기존 캠성 위에 덮어 설치되지 않고 별도 앱으로 설치됩니다. 따라서 이 오류는 생기지 않습니다. 검증이 끝나면 기존 캠성은 다음 순서로 정리하세요.

1. 기존 캠성의 자물쇠를 해제합니다. 두 앱이 같은 시스템 키를 쓰므로, 자물쇠가 남아 있으면 부팅 때 무음이 다시 켜집니다.
2. 기존 캠성을 삭제합니다.

```powershell
adb uninstall android.com.ericswpark.camsung
```

그 이후 MuteCam을 다시 빌드해 업데이트할 때는 **같은 키로 서명한 APK**를 `adb install -r --bypass-low-target-sdk-block ...`로 설치하면 설정과 권한이 유지됩니다.

## 3. S26 동작 검증 체크리스트

- [ ] 설치된 앱의 targetSdk가 22인지 확인합니다.

  ```powershell
  adb shell dumpsys package kr.custom.mutecam | Select-String targetSdk
  ```

- [ ] 처음 실행할 때 나오는 "시스템 설정 변경" 권한 대화상자에서 허용합니다. adb로 대신 허용할 수도 있습니다.

  ```powershell
  adb shell appops set kr.custom.mutecam WRITE_SETTINGS allow
  ```

- [ ] 앱 스위치를 켠 뒤 시스템 값이 `0`인지 확인합니다. 끄면 `1`이어야 합니다.

  ```powershell
  adb shell settings get system csc_pref_camera_forced_shuttersound_key
  ```

- [ ] 제어센터 → 편집 → "셔터음 무음" 타일을 추가합니다. 탭할 때마다 활성/비활성 색, 아이콘, 부제목(켜짐/꺼짐)이 바로 바뀌고 위 명령의 값도 함께 바뀌는지 확인합니다.
- [ ] 타일로 상태를 바꾼 뒤 MuteCam 앱으로 돌아오면 스위치가 같은 상태인지 확인합니다.
- [ ] 앱에서 상태를 바꾼 뒤 제어센터를 내리면 타일이 같은 상태인지 확인합니다.
- [ ] 타일을 길게 누르면 MuteCam 화면이 열리는지 확인합니다.
- [ ] 권한을 취소한 상태(`adb shell appops set kr.custom.mutecam WRITE_SETTINGS deny`)에서 타일을 누르면 앱이 열리고 권한 대화상자가 나오는지 확인합니다.
- [ ] 자물쇠를 켜고 재부팅한 뒤 값이 `0`이고 타일이 활성 상태인지 확인합니다.
- [ ] 재부팅 직후 재검증 작업이 예약되었는지 확인합니다. 일반 부팅이면 7301 하나, 업데이트 직후면 7301~7303이 보여야 합니다.

  ```powershell
  adb shell dumpsys jobscheduler kr.custom.mutecam | Select-String "JOB #"
  ```

- [ ] 재부팅 직후 `adb shell settings put system csc_pref_camera_forced_shuttersound_key 1`로 값을 강제로 되돌린 뒤, 1분 안팎에 다시 `0`이 되고 타일도 활성으로 바뀌는지 확인합니다.
- [ ] 다음 펌웨어(보안 패치) 업데이트 후에 자물쇠를 켠 채로 재부팅하면, 5분 뒤에도 값이 `0`으로 유지되는지 확인합니다.
- [ ] 런처 아이콘을 길게 눌러 나오는 바로가기(카메라 무음/해제)가 동작하는지 확인합니다.
- [ ] 기본 카메라 앱으로 실제 촬영해 셔터음이 나지 않는지 확인합니다. (FAQ대로 벨소리 모드에 따라 결과가 다를 수 있으니 무음/진동/소리 모드를 각각 확인하세요.)
- [ ] 설정 → 배경화면 및 스타일 → 테마 아이콘을 켰을 때 아이콘이 제대로 표시되는지 확인합니다(선택).

> 참고: One UI 8.5에서 삼성이 이 키를 계속 지원하는지는 이 빌드가 보장할 수 없습니다. 위 `settings get` 값이 0인데도 셔터음이 난다면 앱 문제가 아니라 펌웨어가 이 방식을 막은 것입니다(원본 FAQ "업데이트 후 동작 안 함" 항목과 같은 경우).

## 4. GitHub Actions로 빌드하려면 (선택)

`ubuntu-latest` + `actions/setup-java@v4`(temurin 21) + `./gradlew assembleDebug`를 실행하는 워크플로를 추가하면 됩니다. 릴리스 서명이 필요하면 키스토어를 base64로 바꿔 Secrets에 넣고, 빌드 전에 `keystore.properties`를 만드는 단계를 넣으세요.
