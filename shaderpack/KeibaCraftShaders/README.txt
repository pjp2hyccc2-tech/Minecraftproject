KeibaCraft Shaders
==================

競馬 MOD「KeibaCraft」向けのシェーダーパックです (MOD なしのふつうのワールドでも使えます)。
Minecraft Java 版 1.20.1 / Oculus (+ Embeddium か Rubidium)・Iris・OptiFine 用。

■ 入れ方
  1. この zip を、Minecraft のフォルダの「shaderpacks」に zip のまま入れる
  2. ゲームの「ビデオ設定」→「シェーダーパック」で KeibaCraftShaders を選ぶ

■ できること
  ・太陽と月のやわらかい影、朝焼け・夕焼け、またたく星
  ・ナイター照明 … 光源ブロックの色を「たいまつ色 / スタジアムの白 / 青白い LED」から選べる。
    コース照明・シーランタン・グロウストーンなどは光がにじんで見える
  ・雨の日のぬれた地面 (暗くなり、空がうつり込む)
  ・KeibaCraft の芝コースとダートコースの質感 (広い範囲の色むら、芝のつや)
  ・風にゆれる草花と葉、水面のさざ波と空の反射、霧
  ・ブルーム、トーンマップ、色あいの調整、画面のふちの減光

■ 設定
  「シェーダーの詳細設定」で、画質プリセット (低・中・高・最高) と各項目を変えられます。
  ・重いとき … プリセットを「低」か「中」に。または「影の細かさ」「影の届く距離」を下げる
  ・大きな競馬場 … 「影の届く距離」を 160 以上にすると、遠くの馬にも影が付きます
  ・夜のレースが暗いとき … 「照明の明るさ」を上げる

■ ファイルの構成 (中身を変えたい人向け)
  shaders/lib/settings.glsl   設定項目の一覧と初期値
  shaders/lib/common.glsl     時刻ごとの光の色、空の色、霧
  shaders/lib/lighting.glsl   ライティング
  shaders/lib/shadow.glsl     影
  shaders/program/*.glsl      各描画段階の本体
  shaders/*.vsh, *.fsh        本体を読み込むだけの入口ファイル (world-1 = ネザー, world1 = エンド)

MIT ライセンス。
