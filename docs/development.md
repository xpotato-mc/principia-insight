# 開発と検証

JDK 21 を使用し、リポジトリ直下で実行します。Windows では `./gradlew` を `gradlew.bat` に置き換えてください。

## Fabric

- `./gradlew -p fabric build` で配布用 JAR を `fabric/build/libs/` に生成します。
- `./gradlew -p fabric runClient` で起動します。[Fabric CI](../.github/workflows/fabric.yml) は JAR の内容とクライアントの起動を確認します。ワールド内での検索・履歴・お気に入りの操作は別途確認が必要です。
- 検索画面は `shared/src/main/java`、検索処理は `search/src/main/java` にあり、両ローダーから参照します。

## NeoForge

[CI](../.github/workflows/build.yml)では試験専用の作業ディレクトリでクライアントを起動し、設定、キー配置図、サンプル値のHUD描画と失効を確認する。実サーバーとの通信を含む目視試験は別途行う。

- `./gradlew build runGameTestServer` で検索の契約とサーバー試験1件を検証する。配布用 JAR は build/libs に生成する。
- `./gradlew runClient` で単独起動する。併用試験では run/mods に Core と Artisans の配布用 JAR だけを置き、別の新規ワールドを使う。
- Core と Artisans のクライアント機能は NeoForge IMC で受け取る。未導入時にも検索・HUD・採掘は動作する。

## 一括採掘の性能試験

Java 21 HotSpot で `INSIGHT_BENCH=1 ./gradlew --no-daemon runGameTestServer` を実行すると、通常の合否判定に加えてログに `XP_PERF` が出る。専用のテストワールドで実行する。外部MODと比べる場合は別の作業ツリーの `build/gametest/mods` に検証するJARだけを配置する。計測は配布用JARに入らない。

ダイヤのツルハシで縦4個の石の根元を壊し、サーバー上の模擬プレイヤーに24回の tick 後イベントを送る。石4個の消失と耐久消費4を毎回確認する。40回のウォームアップ後、100回の中央値と95パーセンタイルを出す。時間は候補計算の開始から24回目のイベント終了までの合計で、他MODの同じイベントに対する処理を含む。割当量は処理スレッドで新規に割り当てたバイト数。ブロックの設置とドロップの掃除は計測区間外。実際の24 tick分の待ち時間、サーバー全体のMSPT、描画FPS、常駐メモリを表す値ではない。

他MODが自動登録する試験を分離する場合は、起動時に `JAVA_TOOL_OPTIONS=-Dneoforge.enabledGameTestNamespaces=minecraft` を指定する。このリポジトリの試験は minecraft 名前空間のテンプレートを使用する。外部MOD本体とイベント購読は有効なまま、別名前空間のテストを除外できる。これは他MODの全機能の互換性試験を兼ねない。

[READMEに戻る](../README.md)
