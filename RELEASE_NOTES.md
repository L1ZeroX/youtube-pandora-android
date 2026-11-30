# Youtube Pandora! Android v0.4.40

[正式版APKをダウンロード](https://github.com/L1ZeroX/youtube-pandora-android/releases/download/v0.4.40/YoutubePandora-Android-v0.4.40.apk)

- アートワーク下の音声情報ラベルを小さくし、文字・余白・ラベル間の間隔を縮小しました。
- サンプリング周波数を「44.1 kHz」「48 kHz」「96 kHz」のように表示します。22.05 kHzなどの値も丸めずに保持します。
- 形式とbitを、塗りつぶしから背景なしの色付き枠線へ変更しました。文字は白で表示します。
- kHzのラベルは塗りつぶしを維持し、各ラベルの値に応じた色分けも引き継ぎます。

取得できない値は「— kHz」「— bit」と表示します。単体テスト371件成功、Androidテストのコンパイル成功、Lintエラー0。署名と差分復元を検証済みです。

実機での表示は未確認です。[検証状況](VALIDATION.md)。

正式版v0.4.39から差分更新に対応。同じアプリID・署名、versionCode 79で設定と保存ファイルを引き継ぎます。
