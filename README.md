# WIFI開關（Android App + 桌面小工具）

兩顆按鈕：加壓馬達、熱水器。指令與狀態判斷和網頁版 index.html「即時控制」頁完全相同。

## 建置
1. 安裝 Android Studio（Hedgehog 以後版本），File > Open 選這個資料夾，等 Gradle Sync 完成。
2. 手機開啟「開發人員選項 > USB 偵錯」，接上電腦，按 ▶ Run；
   或 Build > Build APK(s)，把 app/build/outputs/apk/debug/app-debug.apk 傳到手機安裝。
3. 開啟 App，進「設定」填入 EMQX 的 Host、Port 8883、Username、Password。

## 加到桌面
長按手機桌面 > 小工具 > 「WIFI開關」> 拖曳到桌面。
- 點「加壓馬達」或「熱水器」方框：切換開關。
- 點上方的標題文字：重新讀取狀態。
- 熱水器開機約需 11 秒，小工具會在約 18 秒後自動再更新一次。

## 不裝 Android Studio：用 GitHub Actions 雲端建置
1. 在 GitHub 建立一個新的 repository（Private 即可）。
2. 解壓縮本專案，用電腦瀏覽器把資料夾內「所有檔案與資料夾」拖曳到 repo 頁面上傳（務必包含隱藏資料夾 .github）。
3. 上傳完成後進入 Actions 分頁，等 Build APK 跑完（約 3–6 分鐘），綠色勾勾代表成功。
4. 點進該次執行，頁面最下方 Artifacts 下載 WifiSwitch-debug-apk，解壓縮得到 app-debug.apk，傳到手機安裝。
