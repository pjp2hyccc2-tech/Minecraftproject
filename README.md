# KeibaCraft (競馬クラフト)

Minecraft の中で競馬が遊べる MOD です。**Minecraft Java 版 1.20.1 / Forge 47.x** 用。

- コマンド 1 つで競馬場を自動建設 (芝コース・ダートコース・スタンド・パドック・着順掲示板・ナイター照明)
- AI 騎手のレースを観戦して**馬券**を買う / 自分で**騎乗**して出走する、の両方ができる
- 単勝・複勝・馬連・馬単・ワイド・3連複・3連単の 7 種類の馬券、オッズ、払戻、所持金
- 能力・脚質・毛色・調子を持った競走馬、枠番と帽子の色、勝負服、ゼッケン、発馬機、ファンファーレ、実況
- マルチプレイ対応 (レースの進行・オッズ・払戻はすべてサーバーが管理)
- 専用のシェーダーパック **KeibaCraft Shaders** 付き (Oculus / Iris / OptiFine)

![競馬場の設計図 (中サイズ・左回り)](docs/course_plan.png)

| 競馬場 (中サイズ) | パドック |
|---|---|
| ![](docs/shot_course.jpg) | ![](docs/shot_paddock.jpg) |
| **馬券の画面** | **ゴール前** |
| ![](docs/shot_betting.jpg) | ![](docs/shot_goal.jpg) |

上の 4 枚は、自動テストが実際のゲーム画面から撮ったスクリーンショットです。

> **動作確認について**
> このリポジトリでは、変更のたびに GitHub Actions で次の確認を自動で行っています (`.github/workflows/build.yml`)。
> 1. 本物の Minecraft 1.20.1 / Forge 47.4.0 に対してビルド
> 2. 画面なしのサーバーを起動して、競馬場の建設 → AI 騎手のレース → 払戻 までを実行 (GameTest)
> 3. 仮想ディスプレイの上で実際のゲーム画面を起動し、スーパーフラットに `/keiba course create` で競馬場を建て、
>    パドック・馬券の画面・ゲート・レース・結果・騎乗までを通してスクリーンショットを撮影
> 4. 同じことを Embeddium + Oculus を入れ、専用シェーダーパックを有効にした状態でも実行
>
> **まだ確認できていないこと**: 実際のグラフィックボードでの見え方と速度 (自動テストは CPU による描画です)、OptiFine での動作、
> 複数人で同時に遊んだときの動作、音の聞こえ方 (効果音の読み込みまでは確認)。
> 不具合が出たら、**エラーの文面 (ログ) をそのまま**教えてもらえれば直します。

---

## 1. jar (MOD 本体) の作り方

このフォルダはソースコードです。MOD として使うには 1 回ビルドして jar にします。どちらかの方法で。

### 方法 A: GitHub に置いて自動で作る (PC に開発環境を入れなくてよい)

1. GitHub で新しいリポジトリを作り、このフォルダの中身をそのままアップロードする (`.github` フォルダも忘れずに)
2. リポジトリの **Actions** タブを開く → 「Build」の実行が緑のチェックになるまで待つ (5〜10 分ほど)
3. その実行結果のページ下部 **Artifacts** から `keibacraft-mod` をダウンロードして展開 → `keibacraft-forge-1.20.1-1.0.0.jar`
   (`keibacraft-shaders` はシェーダーパック。zip のまま使えます)

### 方法 B: 自分の PC でビルドする

JDK 17 (または 21) を入れておきます。インターネット接続が必要です。

```
# Windows
gradlew.bat build
# macOS / Linux
./gradlew build
```

初回は Minecraft の取得と逆コンパイルで 10〜20 分かかります。できあがりは `build/libs/keibacraft-forge-1.20.1-1.0.0.jar`。
開発用にそのまま起動して試すなら `gradlew runClient`。

## 2. 導入

1. Minecraft 1.20.1 に Forge 47.x (推奨 47.4.0) を入れる
2. jar を `mods` フォルダに入れる
3. マルチプレイでは**サーバーと全員のクライアントの両方**に入れる

## 3. 遊び方 (クイックスタート)

1. 平らで広い場所に立ち、コースを作りたい方向を向いて
   `/keiba course create m left 東京` → 範囲が表示されるので `/keiba course confirm`
   (サイズ: `s` 小 / `m` 中 / `l` 大、`left` 左回り / `right` 右回り。立っている場所がスタンド正面の中央になります。OP 権限が必要)
2. 建設が終わったら `/keiba kit` でムチ・出馬表・スターター旗をもらう
3. `/keiba race start` (またはスターター旗を右クリック) でレース開始
   - 例: `/keiba race start turf 1600 12` … 芝 1600m・12 頭立て
4. **馬券を買う**: `B` キー / 出馬表を右クリック / 馬券発売機を右クリック → 画面で式別と馬番を選んで購入
   - コマンドでも買えます: `/keiba bet win 500 3` (単勝 3 番に 500)、`/keiba bet trifecta 100 1 5 8`
5. パドック → ゲートイン → ファンファーレ → レース → 着順掲示板と払戻

### 自分で騎乗する

- 所属馬 (NPC の馬) に乗る: 出走受付〜発売中に `/keiba ride <馬番>` (購入画面の「騎乗する」ボタンでも可)
- 自分の馬で出る: 「競走馬のスポーンエッグ」で馬を出して乗り、出走受付中に `/keiba join`
- 操作

| 操作 | キー | 効果 |
|---|---|---|
| 馬なり | 前進 (W) | ふつうのペース |
| 追う | 前進 + ダッシュ (Ctrl) | 最高速。スタミナを多く使う |
| 抑える | 前進 + G | ゆっくり。スタミナを温存 |
| ムチ | V (またはムチを右クリック) | 少しの間だけ加速。スタミナを消費 |
| 出馬表・馬券 | B | 購入画面を開く |

キーは「設定 → 操作設定」の KeibaCraft の欄で変えられます (初期設定は、影MOD の Oculus / Iris が使う R・K・O と重ならないキーにしてあります)。

スタミナ (画面のゲージ) が切れると失速します。前半は抑えて、最後の直線で追ってムチ、が基本。
前の馬のすぐ後ろはスタミナが減りにくく、コース外を走り続けると失格です。
馬にニンジン・リンゴ・砂糖などをあげると調子が上がることがあります。スニーク + 右クリックで馬の能力を表示。

### 自動開催

`/keiba course auto on` で、その競馬場は近くにプレイヤーがいる間ずっとレースを自動開催します。

## 4. コマンド一覧

| コマンド | 内容 |
|---|---|
| `/keiba help` | ヘルプ |
| `/keiba kit` | ムチ・出馬表・スターター旗をもらう |
| `/keiba course create <s\|m\|l> <left\|right> <名前>` → `/keiba course confirm` | 競馬場を建設 |
| `/keiba course list` / `tp <名前>` / `records` | 一覧 / 移動 / レコードタイム |
| `/keiba course auto <on\|off>` | 自動開催の切り替え |
| `/keiba course rebuild <名前>` / `remove <名前>` | 建て直し / 登録の削除 (建物は残ります) |
| `/keiba race start [turf\|dirt] [距離] [頭数]` | 近くの競馬場でレースを始める |
| `/keiba race cancel` / `skip` | 中止 (馬券は返還) / 今の段階を飛ばす |
| `/keiba join` / `leave` | 乗っている馬で出走登録 / 取り消し |
| `/keiba ride <馬番>` | 所属馬に騎乗して出走 |
| `/keiba odds` | 出馬表とオッズ |
| `/keiba bet` | 購入画面を開く |
| `/keiba bet <式別> <金額> <馬番…>` | 馬券を買う。式別: `win` 単勝 / `place` 複勝 / `quinella` 馬連 / `exacta` 馬単 / `wide` ワイド / `trio` 3連複 / `trifecta` 3連単 |
| `/keiba wallet` | 所持金 (`give` / `set` は OP 用) |
| `/keiba exchange buy\|sell <個数>` | 所持金 ⇔ エメラルドの両替 |
| `/keiba horse info` / `name <名前>` | 乗っている馬の情報 / 名前を付ける |
| `/keiba roster [ページ]` | 所属馬の一覧と戦績 |

## 5. 細かい設定

- サーバー側: `<ワールド>/serverconfig/keibacraft-server.toml` (シングルでもここ。全ワールド共通の初期値にしたいときは `defaultconfigs` フォルダへ)
- クライアント側 (HUD): `config/keibacraft-client.toml`

| 区分 | 主な項目 (かっこ内は初期値) |
|---|---|
| `[race]` レース進行 | 出走受付 `entrySeconds`(20) / 発売時間 `bettingSeconds`(60) / ゲート `gateSeconds`(12) / 結果表示 `resultSeconds`(20) / 標準の頭数 `defaultRunners`(10)・距離 `defaultDistance`(1200) / 距離の候補 `randomDistances` / ダートの確率 `dirtRaceChance`(35) / 重賞の確率 `gradedRaceChance`(15) / 天気で馬場状態 `goingByWeather` / 一般プレイヤーの開催 `playersCanStartRaces` / 実況の届く範囲 `announceRadius`(400) / ファンファーレ・花火・実況のオンオフ / 失格までの秒数 `offCourseSeconds`(4) / 所属馬の頭数 `rosterSize`(60) |
| `[auto]` 自動開催 | 間隔 `intervalSeconds`(45) / 観客がいる時だけ `needsSpectators` / その範囲 `spectatorRadius`(300) |
| `[horse]` 馬の走り | 速度 `speedScale` / スタミナ `staminaScale` / 加速 `accelScale` / 抑える・馬なりの速度割合 / ムチの強さ・時間・間隔・消費 / 波乱の起きやすさ `formVariance`(0.015) / AI 騎手のうまさ `aiSkill` / スリップストリーム `draftSaving`(0.04) / 外を回るロスの補正 `wideRunCompensation`(1.0。小さくすると内枠有利) |
| `[betting]` 馬券 | 発売のオンオフ / 最初の所持金 `startingBalance`(10000) / 救済額 `bailoutBalance`(1000) / 最低・最高購入額 / 控除率 `takeoutRate`(0.20) / 人気の偏り `oddsNoise`(0.25) / 騎乗者の購入 `allowJockeyBets` / 両替アイテム `currencyItem`(エメラルド)・レート `currencyValue`(1000) / 賞金 `prizeMoney`(5000) / 発売しない式別 `disabledBetTypes` / 記念の馬券アイテム `ticketItems` |
| `[build]` 建設 | 建設の速さ `blocksPerTick`(2500) / さら地にする高さ `clearHeight`(24) / 基礎の深さ `foundationDepth`(2) / OP 限定 `needsOp` / ナイター設備 `nightLighting` (コースの上に見えない光源を置く) |
| `[hud]` 画面表示 | HUD のオンオフ / 順位表 / 左右の位置 / 表示頭数 / 速度の単位 |

## 6. レースのしくみ (概要)

- **能力**: スピード・スタミナ・パワー・根性・賢さ (1〜100)、芝/ダート適性、脚質 (逃げ・先行・差し・追込)、毛色 8 種 (鹿毛・黒鹿毛・青鹿毛・青毛・栗毛・栃栗毛・芦毛・白毛)、調子 (絶好調〜絶不調)
- **馬場状態**: 天気で 良 / 稍重 / 重 / 不良。パワーのある馬は道悪に強い
- **オッズ**: 出走馬ごとにそのレース条件での走破タイムを計算し、出来のばらつきを含めた数千回の試行から勝率を推定 → 控除率を引いてオッズにします (確定オッズ方式。買った時の倍率で払戻)。枠順の有利不利も織り込み済み
- **公平さの調整**: レース全体のシミュレーションで、脚質ごとの勝率 (同じ能力なら 0.85〜1.15 倍)・枠順の差・予想勝率と実際の勝率の一致を確認しながら調整しています
- 取消・除外になった馬を含む馬券は返還。所持金が尽きたら次のレースで最低額まで補充されます

## 7. シェーダー (KeibaCraft Shaders)

`shaderpack/KeibaCraftShaders` が専用のシェーダーパックです (配布の zip は `KeibaCraftShaders.zip`)。

1. Forge 1.20.1 に **Oculus + Embeddium (または Rubidium)** か **OptiFine** を入れる
2. `KeibaCraftShaders.zip` を `shaderpacks` フォルダに入れる (zip のままで OK)
3. ビデオ設定 → シェーダーパック で選ぶ

内容: 太陽と月のやわらかい影 / 朝焼け・夕焼け・星空 / **ナイター照明** (光源ブロックの色を「スタジアムの白」などに切り替え可、照明ブロックは光がにじむ) / 雨の日のぬれた地面 (空がうつり込む) / 芝コースの色むらとつや / 風にゆれる草花と葉 / 水面のさざ波と反射 / 霧 / ブルーム / トーンマップ・色調整。
「シェーダーの詳細設定」で画質プリセット (低〜最高) と各項目を変えられます。大きな競馬場では「影の届く距離」を 160 以上にすると遠くの馬まで影が付きます。

Oculus + Embeddium で有効にした実際のゲーム画面 (自動テストで撮影):

![シェーダーを有効にしたゲート前](docs/shot_shader_gate.jpg)

下の 2 枚は、シェーダーの確認用に自作した簡易シーンの描画結果です (こちらは Minecraft の画面ではありません)。

| 昼 | 夜 (ナイター) |
|---|---|
| ![](docs/shader_test_noon.png) | ![](docs/shader_test_night.png) |

## 8. フォルダの中身

| 場所 | 内容 |
|---|---|
| `src/main/java/com/keibacraft/core` | レースの計算 (Minecraft に依存しない純粋な Java。速度・スタミナ・AI・オッズ・コース設計図) |
| `src/main/java/com/keibacraft/race` ほか | 競馬場・レース進行・馬/騎手/発馬機のエンティティ・コマンド・通信・画面 |
| `src/main/resources` | テクスチャ・モデル・効果音・言語ファイル・レシピなど |
| `shaderpack/KeibaCraftShaders` | シェーダーパック |
| `tools/` | 素材を作り直すためのスクリプトと、レースのテスト |
| `docs/` | 説明用の画像 (テクスチャの見本は `preview_horses.png` `preview_jockeys.png` `preview_gate.png`) |

### 素材の作り直し (必要なときだけ)

```
python3 tools/gen_textures.py     # テクスチャ (Pillow, numpy)
python3 tools/gen_sounds.py       # 効果音 (numpy, scipy, ffmpeg)
python3 tools/gen_json.py         # モデル・言語・レシピなどの JSON
python3 tools/gen_shaderpack.py   # シェーダーの入口ファイルと言語ファイル
```

### レースのテスト (Minecraft なしで動く)

```
mkdir -p out
javac -encoding UTF-8 -d out src/main/java/com/keibacraft/core/*.java tools/sim/*.java
java -cp out CoreTest          # 計算の単体テスト
java -cp out FullRaceSim       # レース全体のシミュレーション (脚質・枠順・オッズの統計)
```

## 9. ライセンスなど

MIT ライセンス (`LICENSE`)。テクスチャ・効果音・ファンファーレはこの MOD のために作ったオリジナルです (実在の競馬のファンファーレではありません)。
Minecraft は Mojang Studios の商標です。この MOD は Mojang・Microsoft・JRA とは関係ありません。
