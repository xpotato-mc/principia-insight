# Principia: Insight

[![NeoForge 0.1.4](docs/badges/release.svg)](https://github.com/xpotato-mc/principia-insight/releases/tag/v0.1.4)
[![Fabric 0.1.5-beta.1](docs/badges/fabric.svg)](https://github.com/xpotato-mc/principia-insight/releases/tag/v0.1.5-beta.1)
[![Minecraft 1.21.1](docs/badges/minecraft.svg)](src/main/resources/META-INF/neoforge.mods.toml)
[![Java 21](docs/badges/java.svg)](build.gradle)
[![NeoForge CI](https://github.com/xpotato-mc/principia-insight/actions/workflows/build.yml/badge.svg?branch=main)](https://github.com/xpotato-mc/principia-insight/actions/workflows/build.yml)
[![Fabric CI](https://github.com/xpotato-mc/principia-insight/actions/workflows/fabric.yml/badge.svg?branch=main)](https://github.com/xpotato-mc/principia-insight/actions/workflows/fabric.yml)
[![All Rights Reserved](docs/badges/license.svg)](LICENSE)

Minecraft Java Edition 1.21.1 で、作りたいアイテムから材料を調べたり、手に持ったアイテムの使い道を探したりできる MOD です。木を切る前には、一緒に落ちる原木と葉を色分けして確認できます。

[English guide](docs/listing.md) · [操作ガイド](docs/controls.md) · [サーバー設定](docs/server.md) · [不具合の報告](https://github.com/xpotato-mc/principia-insight/issues)

## ダウンロード

どちらも Java 21 を使用します。お使いのローダーに合う JAR を **1 本だけ** 選んでください。

| ローダー | 正式版 | ベータ版 |
|---|---|---|
| NeoForge 21.1.268 | [0.1.4](https://github.com/xpotato-mc/principia-insight/releases/download/v0.1.4/principia-insight-neoforge-1.21.1-0.1.4.jar) | [0.1.5-beta.1](https://github.com/xpotato-mc/principia-insight/releases/download/v0.1.5-beta.1/principia-insight-neoforge-1.21.1-0.1.5-beta.1.jar) |
| Fabric Loader 0.18.4 以降 ＋ Fabric API 0.116.7 以降 | 未公開 | [0.1.5-beta.1](https://github.com/xpotato-mc/principia-insight/releases/download/v0.1.5-beta.1/principia-insight-fabric-1.21.1-0.1.5-beta.1.jar) |

**Fabric 版を以前から使っている方へ**　ベータ版ではレシピ検索に加え、一括採掘・伐採、所持品と収納の整理、キー配置図、負荷表示、ブロック・Mob 情報が使えます。以前の検索履歴とお気に入りは引き継がれます。

1. ゲームを終了し、使用するインスタンスの `mods` フォルダーに JAR を入れます。旧版の Insight があれば入れ替えてください。
2. Fabric 版では Minecraft 1.21.1 用の Fabric API も入れます。どちらの版も、ほかの Principia MOD は不要です。
3. ワールドに入り、**K** でレシピ検索を開きます。

**マルチプレイ**で整理、一括作業、広域回収、サーバー計測を使うには、サーバーにも同じローダー・バージョンの Insight を入れてください。Fabric サーバーには Fabric API も必要です。レシピ検索やキー配置図はクライアントだけで使えます。

以下の画像は NeoForge 版です。基本操作は Fabric 版も共通です。

## 木を切る前に範囲を確かめる

![オークの伐採候補と左上の負荷表示](docs/screenshots/tree.png)

金枠が最初に切る原木、水色が追加の原木、緑が葉です。中央の **58 個** は葉を含む合計です。

1. サバイバルで **K → 設定 → 伐採一括** をオンにします。
2. 斧を持って幹に照準を合わせ、**Grave Accent** を一度押します。
3. 範囲を確認し、金枠の原木を切ります。作業を止めるには、もう一度同じキーを押します。

導入前の建築物などは自然の木と区別できない場合があります。既存のワールドでは先にバックアップを取ってください。JIS 配列でキーが反応しない場合は、操作設定の「一括破壊の切り替え」を変更できます。

## 作り方と使い道を調べる

![ダイヤモンドのツルハシに必要なダイヤモンド3個と棒2本の配置](docs/screenshots/recipes.png)

**K** で「ダイヤモンド」を検索し、左の一覧からツルハシを選ぶと、右側に材料の配置が表示されます。材料をクリックすると、その材料の作り方までたどれます。

| やりたいこと | 操作 |
|---|---|
| 紙のレシピだけを見る | `=minecraft:paper` と入力 |
| 手に持った品の使い道を探す | メインハンドに品を持ち、「全レシピ」を押して「手持ちの用途」に切り替える |
| レシピのない品も探す | 「アイテム」に切り替える |
| 必要な材料の合計を調べる | ＋と−で製作回数を変更する |
| よく使うレシピを保存する | ☆を押す |

## キーの競合を調べる

![キー配置図でWに割り当てられた前進を確認する画面](docs/screenshots/keys.png)

**操作設定 → キー割り当て → キー配置図** でキーを押すと、図の下に操作名が表示されます。緑は空き、青は使用中、黄土色は共有、赤は競合です。右上で US 配列と JIS 配列を切り替えられます。

## 表示と一括作業を設定する

![上段に表示設定、下段にワールドごとの一括作業と回収の設定](docs/screenshots/settings.png)

**K → 設定** で負荷表示やブロック情報を切り替えます。一括作業と広域回収は初期設定ではオフです。「制限」はサーバー側で許可されていない項目です。

収納画面で **R** を押すと、カーソルが所持品の枠にある場合は所持品、それ以外は収納を整理します。固定したい所持品の枠は **Alt ＋ 左クリック** で指定できます。

[機能一覧](docs/features.md) · [開発と検証](docs/development.md) · [リリース履歴](https://github.com/xpotato-mc/principia-insight/releases)

## MOD パックへの同梱

公式 JAR を改変せず、MOD 名・作者名・公式 URL を明記するなどの条件で同梱できます。単体での再配布やミラーは許可していません。[同梱時の表記例](docs/distribution.md)と[ライセンス全文](LICENSE)をご確認ください。

## 配布用JARの検査

[命名規則と公開前の検査手順](JAR-NAMING.md)を参照してください。
