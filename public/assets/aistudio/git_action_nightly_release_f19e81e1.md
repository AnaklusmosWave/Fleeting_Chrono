請產出 Android 專案的 `.github/workflows/nightly.yml`（若需修改 `.gitignore` 或 `app/build.gradle.kts`，請分開列出說明與 diff，不要混在 workflow 內）：

1. 觸發與安全設定
- 觸發：`push`（`main`）、每月排程（`cron: "0 0 1 * *"`、`timezone: "Asia/Taipei"`）、`workflow_dispatch`。
- 設定 `concurrency`（`cancel-in-progress: false`）、`timeout-minutes: 40`、`permissions: contents: write`，checkout 設 `persist-credentials: false`。
- Runner 固定 `ubuntu-24.04`；主要第三方 action 釘死 commit SHA（附版本註解）。

2. 建置與檢查
- 支援可選專案根目錄（預設 repo 根目錄；若偵測到 `android/gradlew` 則切換）。
- 安裝相容 JDK（預設 21）與 Android SDK（`platform-tools`、`platforms;android-<compileSdk>`，缺漏直接 `exit 1` 不吞錯），並快取 Gradle。
- 打包前執行 `./gradlew --no-daemon :app:testDebugUnitTest :app:lintDebug`。

3. JKS 簽章與 Debug 降級（相容 Google AI Studio 原型）
- 契約假設：`.gitignore` 排除 `*.jks`、`debug.keystore`、`.env`；`app/build.gradle.kts` 的 `release` 可讀環境變數 `KEYSTORE_PATH`、`STORE_PASSWORD`、`KEY_PASSWORD`（`keyAlias` 固定 `"upload"`）。
- 檢查 `KEYSTORE_BASE64`、`STORE_PASSWORD`、`KEY_PASSWORD`：
  - 齊全：走 `release`，去空白/換行後解碼至 `$RUNNER_TEMP/signing/release.jks`，檢查非空、`chmod 600`；若 `KEY_ALIAS` 非 `upload` 僅對暫存副本 `keytool -changealias`，寫入 `KEYSTORE_PATH`。
  - 缺漏：發 `::warning::` 降級為 `debug`，優先解碼 `debug.keystore.base64`，否則產生標準 `androiddebugkey` 建置 Debug APK。
- `if: always()` 清理 `$RUNNER_TEMP/signing` 與暫存 `debug.keystore`。

4. 簽章驗證與發布
- 產出 `<App英文名>-b<run_number>-<build_mode>.apk`（例如 `<App英文名>-b24-release.apk` 或 `<App英文名>-b24-debug.apk`）；`release` 以 `env:` 傳密碼執行 `apksigner sign`（啟用 v1/v2/v3）。
- 執行 `zipalign -c -P 16 4`、`aapt2 dump badging` 與對應的 `.sha256`（`<App英文名>-b<run_number>-<build_mode>.apk.sha256`）；`apksigner verify` 在 `release` 驗證 v1–v3 時改用 `--min-sdk-version 21`（不影響 App 原本 `minSdk`），避免 `minSdk >= 24` 預設跳過 v1 檢查而誤判；若仍顯示 `v1: false` 需回頭檢查 `apksigner sign` 是否確實寫入 v1 區塊；`debug` 做基本驗證。
- `actions/upload-artifact` 上傳 APK 與 `.sha256`（保留 30 天）。
- 同步強制更新 `nightly` tag 至 `$GITHUB_SHA`，覆蓋更新同一個 `nightly` prerelease；清理舊資產時以 `<App英文名>-b*-*.apk` / `.sha256` 前綴匹配並排除當次產出，刪除舊檔名、不同模式或舊序號的殘留資產。
- Release 序號與主標題：
  - 序號使用 GitHub Actions 內建 `${{ github.run_number }}`（跨專案各自從 `#1` 重置，每次觸發往上加 1）。
  - 主標題固定為 `Nightly Build (#${{ github.run_number }}) (<build_mode>)`（有觸發 Debug 降級則為 `debug`，否則為 `release`）。
- Release 說明欄固定六行（無粗體，Commit 7 碼短 SHA 需接超連結，sha256 與 trigger 欄位以等寬字體呈現）：
  - 建置時間：`YYYY-MM-DD HH:MM:SS CST (UTC+8)`（`Asia/Taipei`）
  - 建置模式：`<build_mode>`
  - 分支：`<branch_name>`
  - Commit：`[<short_sha>](${GITHUB_SERVER_URL}/${GITHUB_REPOSITORY}/commit/${GITHUB_SHA})`
  - sha256：`<full_sha256>`
  - trigger：`<event_name>` by `<actor>`
```[cite: 10]