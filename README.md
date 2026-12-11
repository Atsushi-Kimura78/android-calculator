# Calculator (Android)

Kotlin + Jetpack Compose で作ったシンプルな電卓アプリ。

## 機能

- 四則演算（`+` `−` `×` `÷`）と演算子の優先順位
- 括弧 `( )` と暗黙の乗算（例: `2(3+1)`）
- パーセント `%`（直前の数値を 1/100 にする）
- 符号反転 `±`、1文字削除 `⌫`、全消去 `AC`
- 入力中のリアルタイムプレビュー（`= 結果` を小さく表示）
- 0除算などのエラー表示と、エラー後の自動リスタート
- Material 3 テーマ（ライト/ダーク対応）
- 指数表記の結果（例: `9.999998e+13`）からそのまま続けて計算可能
- 画面回転やプロセス終了でも入力中の式を保持

## 構成

- `app/src/main/java/com/atsushi/calculator/CalculatorEngine.kt`
  電卓のロジック本体。入力ステートマシンと式パーサ/評価器。Android非依存で、JVMユニットテストで検証可能。
- `app/src/main/java/com/atsushi/calculator/MainActivity.kt`
  Compose UI（表示エリアとキーパッド）。
- `app/src/test/java/com/atsushi/calculator/CalculatorEngineTest.kt`
  ロジックのユニットテスト。

## 動作環境

- Android Studio（最新版推奨）
- JDK 17
- minSdk 26 / targetSdk 35

## ビルドと実行

1. このリポジトリを clone する
2. Gradle Wrapper の jar が含まれていないため、初回だけ次を実行する
   （Gradle が入っていない場合は `brew install gradle`）

   ```
   gradle wrapper --gradle-version 8.9
   ```

3. Android Studio でプロジェクトを開き、Gradle Sync する
4. エミュレータまたは実機で Run

ユニットテストは次で実行できる:

```
./gradlew testDebugUnitTest
```

## ライセンス

MIT
