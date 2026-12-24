# Youtube Pandora! Android v0.5.10-beta.6

[ベータ版APKをダウンロード](https://github.com/L1ZeroX/youtube-pandora-android/releases/download/v0.5.10-beta.6/YoutubePandora-Android-v0.5.10-beta.6.apk)

## 端末の曲とSpotifyの曲を続けて聴く

「ライブラリー」→「音楽」→「プレイリスト」に「Spotifyで聴く」を追加しました。連続再生にはSpotify公式アプリのプレイリストを使います。

1. Spotifyの「設定とプライバシー」→「アプリとデバイス」で「ローカルのオーディオファイル」をオンにします。[Androidでの設定手順](https://support.spotify.com/jp/article/local-files/)
2. Spotifyの「マイライブラリ」→「ローカルファイル」から、端末の曲をSpotifyの曲と同じプレイリストに追加します。曲が見つからないときは、パンドラで曲の「＋」→「Spotifyで聴く」→「Musicにコピー」をお試しください。確認後に端末内の対応する音声ファイルを Music/YoutubePandora/ に複製し、元ファイルを残します。
3. Spotifyでそのリストをパンドラに共有し、表示名を付けて「リンクを保存」を押します。次回は「Spotifyで聴く」の保存済みリンクから開き、Spotifyで再生を押してください。

曲、アルバム、プレイリストのリンクを保存できます。「お気に入りの曲」も直接開けます。パンドラにSpotifyのログイン情報を渡す必要はありません。ライブラリーの自動同期は行いません。

[公式APIの仕様](https://developer.spotify.com/personal/documentation/web-api/concepts/playlists)により、端末の曲の追加はSpotify側で行う必要があります。[Spotifyの開発者ポリシー](https://developer.spotify.com/policy)に沿い、パンドラの再生キューで音源を交互に自動再生する機能は含めていません。

**Spotifyの音源はダウンロードできません。** 共有、クリップボード、URL入力、キューの復元、保存範囲のプレビュー、ダウンロード処理でSpotifyのリンクを除外します。

v0.5.10-beta.5と正式版v0.5.9から差分更新できます。正式版と同じアプリに上書きされるため、更新後はv0.5.9に上書きで戻せません。[検証状況](VALIDATION.md)

---

# Youtube Pandora! Android v0.5.10-beta.5

[ベータ版APKをダウンロード](https://github.com/L1ZeroX/youtube-pandora-android/releases/download/v0.5.10-beta.5/YoutubePandora-Android-v0.5.10-beta.5.apk) · [4種類を比較](https://raw.githubusercontent.com/L1ZeroX/youtube-pandora-android/v0.5.10-beta.5/docs/beta/glass-compare.jpg) · [動きを見る（GIF）](https://raw.githubusercontent.com/L1ZeroX/youtube-pandora-android/v0.5.10-beta.5/docs/beta/glass-motion.gif)

## ダウンロードとライブラリーの画面デザイン

「環境設定」→「外観」→「画面デザイン」から、2つの画面をまとめて変更できます。初期設定は「標準」です。いつでも同じメニューから元の表示に戻せます。

- [フロスト](https://raw.githubusercontent.com/L1ZeroX/youtube-pandora-android/v0.5.10-beta.5/docs/beta/glass-frost.png) は青いすりガラスを使い、ジャケットと曲名を見やすく並べます。
- [プリズム](https://raw.githubusercontent.com/L1ZeroX/youtube-pandora-android/v0.5.10-beta.5/docs/beta/glass-prism.png) は虹色の反射と2列のアルバム表示で、ジャケットを大きく見せます。
- [スモーク](https://raw.githubusercontent.com/L1ZeroX/youtube-pandora-android/v0.5.10-beta.5/docs/beta/glass-smoke.png) は琥珀色のパネルで余白を詰め、一度に多くのアルバムを表示します。
- [パール](https://raw.githubusercontent.com/L1ZeroX/youtube-pandora-android/v0.5.10-beta.5/docs/beta/glass-pearl.png) は青緑のボタンと丸いジャケットが特徴です。比較画像ではライトモードを使用しています。

お使いの壁紙とライト・ダークの設定は維持されます。壁紙がないときは、デザインごとの背景が表示されます。タップ時に走る光やタブの動きは「UIアニメーション」でオフにできます。

ガラス表示で曲を標準レイアウトにすると、曲名の下に再生・追加・メニューが並びます。画面の幅が狭くても、曲名をより長く表示できます。

v0.5.10-beta.4と正式版v0.5.9からの差分更新に対応しています。同じアプリに上書きされるため、更新後はv0.5.9に上書きで戻せません。[検証状況](VALIDATION.md)

---

# Youtube Pandora! Android v0.5.10-beta.4

[ベータ版APKをダウンロード](https://github.com/L1ZeroX/youtube-pandora-android/releases/download/v0.5.10-beta.4/YoutubePandora-Android-v0.5.10-beta.4.apk) · [再生画面を見る（GIF）](https://raw.githubusercontent.com/L1ZeroX/youtube-pandora-android/v0.5.10-beta.4/docs/beta/artwork-glow.gif)

## ジャケットの光

音楽を全画面で再生すると、ジャケットの色に合わせた2つの光が縁を巡ります。曲を一時停止すると光がすっと消えます。ジャケットがない曲では表示しません。

初期設定はオンです。再生画面の右上にある「⋮」→「ジャケットの光」から、この演出だけをオフにできます。「環境設定」→「外観」→「UIアニメーション」またはAndroidのアニメーションがオフの場合も光は表示されません。

v0.5.10-beta.3と正式版v0.5.9からの差分更新に対応しています。ベータ版は同じアプリに上書きされます。インストール後はv0.5.9に上書きで戻せません。[検証状況](VALIDATION.md)

---

# Youtube Pandora! Android v0.5.10-beta.3

[ベータ版APKをダウンロード](https://github.com/L1ZeroX/youtube-pandora-android/releases/download/v0.5.10-beta.3/YoutubePandora-Android-v0.5.10-beta.3.apk) · [動きを見る（GIF）](https://raw.githubusercontent.com/L1ZeroX/youtube-pandora-android/v0.5.10-beta.3/docs/beta/motion.gif)

## 操作に合わせて動くUIを試せます

- MP4／MP3、アルバムアート、環境設定のタブ、ライブラリーの「探す・追加・管理」で、選択色がタップした項目まで滑ります。移動中もすぐに選び直せます。
- 「詳細設定」を開閉すると、矢印が回転し、保存設定のパネルの高さが変わります。
- 「リンクを追加」で貼り付けに成功すると、クリップボードのアイコンが約1秒間チェックに変わります。

初期設定はオンです。「環境設定」→「外観」→「UIアニメーション」でオフにできます。Android側でアニメーションを無効にしている場合も即座に切り替わります。

v0.5.10-beta.2と正式版v0.5.9からの差分更新に対応しています。ベータ版は同じアプリに上書きされます。インストール後はv0.5.9に上書きで戻せません。[検証状況](VALIDATION.md)

---

# Youtube Pandora! Android v0.5.10-beta.2

[ベータ版APKをダウンロード](https://github.com/L1ZeroX/youtube-pandora-android/releases/download/v0.5.10-beta.2/YoutubePandora-Android-v0.5.10-beta.2.apk)

## バブル

- 待機中はMP4／MP3、保存範囲、ダウンロード対象の件数を表示します。キューの各項目にはタイトルと状態、取得できた再生時間が並びます。
- ダウンロード中はサムネイル、進捗、速度、残り時間を上部に集めました。設定は選択内容だけを表示し、一時停止・再開・キャンセルをすぐに操作できます。
- 丸いバブルの中央を広げ、長い再生時間も収まるようにしました。パネルを開くと外周の色が変わり、もう一度タップすると閉じます。

## 保存範囲

- 開始・終了の画像と時刻、選択した区間の長さをまとめて表示します。画像の読み込み中もバーを操作できます。
- バーをタップすると近い側のつまみが移動します。ドラッグ中はつかんだ位置を保ちます。「−1秒」「＋1秒」や時刻の入力で細かく合わせられます。
- 取得済みの動画情報と画像を再利用します。開始と終了で別の画像ファイルが必要な場合は並行して取得します。
- 画像は配信元が提供する一定間隔のプレビューです。画像がない動画も時刻を入力して保存できます。

[画面例と使い方](https://github.com/L1ZeroX/youtube-pandora-android/blob/v0.5.10-beta.2/README.md) · [検証状況](VALIDATION.md)

v0.5.10-beta.1と正式版v0.5.9からの差分更新に対応しています。ベータ版は同じアプリに上書きされます。インストール後はv0.5.9に上書きで戻せません。

---

# Youtube Pandora! Android v0.5.10-beta.1

[ベータ版APKをダウンロード](https://github.com/L1ZeroX/youtube-pandora-android/releases/download/v0.5.10-beta.1/YoutubePandora-Android-v0.5.10-beta.1.apk)

正式版v0.5.9をベースにした試験版です。青いアイコンの右下に白い「β」の目印が付きます。テーマアイコンにも対応しました。

## 画面と設定

- 「リンクを追加」でコピーしたURLを貼り付けて「情報を取得」をタップします。キューに項目があるときは「保存設定」をタップすると、形式・画質・保存範囲・保存先を変更できます。
- 「詳細設定」からフレームレートとオートダビングを変更できます。MP3のアルバムアートは「サムネイル」「ギャラリー」「なし」から選べます。
- ダウンロード中は入力欄を畳み、下部にタイトル、進捗、取得できた速度・残り時間、一時停止・キャンセルを表示します。
- 環境設定を「外観」「通信」「バブル」「更新」に分けました。背景プレビューは新しい画面に合わせました。

## ダウンロードと動作

- 「環境設定 → 通信」で対応する分割配信の同時取得数を選べます。標準は4並列です。エラーが続く場合は1並列、高速回線では8並列も試せます。単一ファイルと範囲指定は対象外です。
- 共有したYouTubeの単体リンクは、全体保存時に動画情報をダウンロードと同時に取得します。情報が不足したときは再取得します。
- 設定変更時と進捗表示時のキュー処理を軽くしました。長いエラーログでも冒頭のメッセージと末尾の原因を確認できます。

## 更新時の注意

ダウンロードや再生を終えてから、正式版v0.5.9の「環境設定 → ベータ版をダウンロード」で切り替えてください。アプリ内の差分更新にも対応しています。

正式版と同じアプリを上書きします。v0.5.9への上書きダウングレードはできません。次の正式版が公開されたら「環境設定 → 更新 → リリース版に戻す」で切り替えられます。

[検証状況](VALIDATION.md)

---

## 旧ベータ版 v0.4.25-beta.11 — バブル終了後の再開ボタン

このベータ版の内容は[正式版v0.4.25](https://github.com/L1ZeroX/youtube-pandora-android/releases/tag/v0.4.25)へ統合済みです。環境設定の「リリース版に戻す」から更新できます。

[ベータ版APKをダウンロード](https://github.com/L1ZeroX/youtube-pandora-android/releases/download/v0.4.25-beta.11/YoutubePandora-Android-v0.4.25-beta.11.apk)

- バブルを終了しても、ダウンロード画面の「環境設定」の左に「バブル」ボタンを表示します。
- ボタンをタップするとバブルをオンにして再開し、アプリを最小化します。
- 表示権限がない場合は環境設定を開き、許可の設定へ進めます。

アプリを開いただけでは終了済みのバブルを再開しません。タップするまではオフの状態を保ちます。

単体テスト280件成功、Androidテストのコンパイル成功。

同じアプリID・署名、versionCode 63。beta.10からの差分更新に対応。今回はUSB接続端末がないため実機操作は未確認です。[検証状況](VALIDATION.md)。
