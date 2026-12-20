Mascot Agent Android 1.2.0 / Java 17
=================================
対象：Android 8.0 (API 26)以上。compile/target SDK 35。
Android専用のスタンドアローンアプリ。Tomcat・MySQL・ログイン・INTERNET権限は不要。
全仕様完成ではありません。REMAINING.txtの未実装・未検証項目を先に確認してください。

■ 導入
配布のDebug APKをAndroid端末へコピーし、端末の指示に従ってインストールします。
以前のAPKと署名が異なる場合は上書きできません。アンインストール前に必ずバックアップしてください。
初回起動は設定画面。ハネッコをONにして「あそぶ」を開きます。

■ Android Studio / ビルド
1. プロジェクトを英数字だけの短いパスへ展開（例 C:\dev\mascotAgentAndroid）。
   Windowsの日本語パスではAAPT2が失敗するため、パスチェック解除だけでは解決しません。
2. Android StudioでフォルダをOpen。Gradle JDKは17を選択。
3. SDK ManagerでAndroid SDK 35 / Build Tools 35.0.0を導入。
4. Wrapperは同梱済み。Gradle 8.11.1 / Android Gradle Plugin 8.9.2を使用。
5. ターミナルから実行：
   .\gradlew.bat clean assembleDebug testDebugUnitTest lintDebug
6. app\build\outputs\apk\debug\app-debug.apk が生成されます。
7. 専用エミュレーターまたはテスト用端末を接続した場合：
   .\gradlew.bat connectedDebugAndroidTest
   テストは画面・個体・画像を操作するため、普段使いの保存データがある端末では実行しないでください。
初回ビルドは開発用依存の取得が必要。アプリ実行時の通信はありません。
JDK21で--release 17によるビルドも検証。実行結果はtest-results.txtを参照。

■ Release
.\gradlew.bat assembleRelease
署名指定がなければ未署名APK。配布には自分の署名鍵が必要です。
以下の環境変数をローカルで指定してからビルドします。
MASCOT_KEYSTORE：鍵の絶対パス
MASCOT_STORE_PASSWORD：ストアパスワード
MASCOT_KEY_ALIAS：エイリアス
MASCOT_KEY_PASSWORD：鍵パスワード
鍵・パスワードはプロジェクトやZIPへ含めないでください。

■ 操作ガイド
・設定の種別ON/OFFで表示対象を選択。手持ちは最大6体、同種の複数個体も可。
・手持ち画面で個別／一括呼び出し、収納、ボックス、ニックネーム、技、進化を操作。
・プレイ画面で空白タップ＝追跡、個体タップ＝なでる、ドラッグ＝位置変更、長押し＝メニュー。
・土や仮想アイコンに隠れた個体は草付近から十分に上へドラッグして引き抜きます。
・野生を長押ししてボールを選択、または上部のボールを選んで対象の位置で指を離します。
  揺れ演出後に捕獲判定。手持ち満員ならボックスへ転送。弾道による物理投球ではありません。
・なつき度は0～255、加算間隔は5秒。ハネッコ150／ポポッコ230以上で任意に進化。
・技は4枠、重複選択は枠交換。解禁記録は保存し、組み換えで失いません。
・バッグからきのみ給餌／5分栽培、むしよけ等を操作。
・設定の天候は擬似生成。昼夜と季節は端末日時を使用します。
・常駐開始は重ね合わせ権限を許可後、もう一度開始。通知から呼出し・収納・停止。
・他アプリのタッチや実ホームアイコンは監視しません。草むらは専用画面の仮想アイコンです。
・ライブ壁紙は設定ボタンからOSの画面で選択。非対話の簡易表示です。
・ホームのウィジェット一覧からMascot Agentを追加すると設定画面への入口になります。
・イベント設定の「独立TEST画面」は通常Sessionを使わず、終了時に仮データを破棄します。

■ 保存・復元
内部領域のsave.propertiesと.bakへ保存。アプリ操作・画面離脱・活動中30秒ごとに保存。
トレーナー／レポートの「セーブデータ出力」はpropertiesのみ。
「画像込みﾊﾞｯｸｱｯﾌﾟ」はセーブ＋カスタム画像7枠をZIPへ出力します。
「画像込み復元」は全項目を検証後、既存データを置換。画像のない枠は標準に戻ります。
通常の画像：PNG/JPEG/WebP、縦横比・透過維持、長辺512px以下の内部PNGへ変換。
元画像を削除しても使用可能。ホーム用アイコンはOSの固定ショートカットです。
初期化は確認ダイアログ後に手持ち・記録・画像を初期値へ戻します。
名前は全角英数字・空白を正規化。日本語・ポケモン名のカタカナは維持します。
破損した保存と.bakを両方読めない場合、自動保存を停止し、復元または初期化を促します。

■ キャラクター追加手順（現行の制約を含む）
1. Model.NAMESへ種別を追加し、seen/caught/enabled配列と検証上限を拡張。
2. 種別ごとの特性・習得技・世代出典を定義。既存の種別番号は変更しない。
3. Art.mascotの描画、進化条件、通常／色違いを追加。
4. IconStoreのキー配置とキャッシュ数、設定・図鑑ループ、バックアップ許可名を拡張。
5. Worldの行動を必要に応じて追加。共通ルールは手持ち6体と野生上限を維持。
6. DebugActivity.registerへ試験行動を登録し、Model/World/RegressionTestを追加。
7. 旧保存移行・画像バックアップ互換を検証してからversionCodeを更新。
現状は3種を前提とする配列があり、データだけでのカテゴリー追加には未対応です。

■ 構成
Model / World：Androidに依存しない保存・個体・行動
InputRules / BackupArchive：共通入力検証・ZIP保存
Session / DeviceEffects：実行周期、センサー、音・振動
MainActivity / PlayView / DebugActivity：設定・プレイ・独立試験
OverlayService / MascotWallpaper / MascotWidget：Android表示機能
IconStore / Art / EnvironmentArt：画像・キャラクター・背景
CHANGELOG.txt：修正・追加・統合・影響範囲
REMAINING.txt：未実装と実機確認項目
SOURCES.txt：OS仕様・習得技の参照資料
test-results.txt / REPORT.txt：実行結果と判定表

■ 2026-12-05 書式整理・配置
配置先：.
WorkHubと同じJava書式へ統一。詳細はFORMAT-20261205.txtを参照。
EclipseからJava起動クラスを実行できる構成を追加しました。実行手順はECLIPSE-RUN.txtを参照してください。
