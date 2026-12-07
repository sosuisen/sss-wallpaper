# sss-wallpaperの設計

この文書は、sss-wallpaperの今の設計を説明します。設計が変わったら、この文書も書き換えます。なぜそう決めたかは、ADR（`docs/adr/`）に書きます。

## 全体像

sss-wallpaperは、Windowsのモニターごとに別の壁紙を設定するJavaFXアプリです。

起動のしかたは2つあります。

- **ウィンドウあり：** 普通に起動すると、モニターの一覧の画面を開きます。
- **ウィンドウなし：** `--randomize`を付けて起動すると、画面を開きません。全モニターの壁紙をランダムに変えて、すぐに終了します。

画面は1つだけです。

| 画面 | クラス | 内容 |
|---|---|---|
| モニターの一覧 | `MonitorsView` | モニターごとの枠を、実際の並びと大きさの比率で横に並べる。枠には現在の壁紙のサムネイル、フォルダ名か画像名、「Open location」ボタン、寄せ方と埋める色のComboBoxがある。枠の真下に「Split」のCheckBoxがある。分割すると、枠の左右にそれぞれ名前とボタンとComboBoxが出る。上に「Randomize all」ボタンがある |

## 範囲と分割

モニターは、画面全体に1枚の画像を出すか、左右に分けて2枚の画像を並べます。左右に分けることを「分割」と呼びます。

画像を出す場所を「範囲」（`Area`）と呼びます。範囲は、全体（`WHOLE`）、左（`LEFT`）、右（`RIGHT`）の3つです。範囲ごとに、フォルダ、元の画像、寄せ方、埋める色を持ちます。

分割しないモニターは、全体の範囲だけを使います。分割したモニターは、左と右の範囲を使います。使う範囲は`MonitorSettings.activeAreas()`が決めます。使わない範囲の設定も残すので、分割を切り替えると、前のモードの画像に戻ります。

ウィンドウは`StageStyle.EXTENDED`で開きます。OSのタイトルバーは出ません。代わりに、各画面が`HeaderBar`を描き、その左にタイトルを置きます。`View`の`stageStyle()`の既定値が`EXTENDED`なので、新しい画面もこの形になります。

## レイヤーとパッケージ

構成はMVVMです。AppModelはありません。共有する状態がまだないためです。

画面のPropertyを持たない処理は、サービスに置きます。たとえば、壁紙を作って設定する手順と、ランダム変更の手順は`WallpaperChanger`にあります。`MonitorsViewModel`は、画面の状態だけを持ちます。

| パッケージ | 役割 | 主なクラス・インタフェース |
|---|---|---|
| `domain.model` | ドメインモデル | `Monitor`（IDと位置と大きさ）、`MonitorSettings`（モニターごとの設定。分割の有無と、3つの範囲の設定）、`Area`（範囲）、`AreaSettings`（範囲ごとの設定）、`Alignment`（寄せ方）、`FillColor`（埋める色）、`ImageFiles`（画像の拡張子の判定）、`WallpaperChange`（変えた壁紙。モニターのID、元の画像を入れた設定、壁紙） |
| `domain.service` | サービスのインタフェース | `WallpaperService`（モニターの列挙、壁紙の設定と取得）、`WallpaperChanger`（壁紙を作って設定する、ランダム変更）、`ImageComposer`（壁紙の画像の合成）、`ImagePicker`（フォルダから1枚を選ぶ）、`FolderOpener`（フォルダをOSのファイルマネージャーで開く） |
| `domain.repository` | リポジトリのインタフェース | `MonitorSettingsRepository`（設定の読み書き） |
| `domain.exception` | ドメイン例外 | `UnrecoverableException`と、その子の`WallpaperException`、`ImageComposeException`、`FolderReadException`、`FolderOpenException`、`RepositoryException` |
| `service` | サービスの実装 | `ComposingWallpaperChanger`、`DesktopWallpaperService`、`HResult`、`FitImageComposer`、`RandomImagePicker`、`ExplorerFolderOpener` |
| `repository` | リポジトリの実装 | `PropertiesMonitorSettingsRepository` |
| `presentation` | 画面の共通部品 | `View`、`WindowManager`、`FileDrop`（ファイルのドロップを受け取る） |
| `presentation.screens.alert` | 共通のダイアログ | `AlertDialog`（エラーダイアログ） |
| `presentation.screens.monitors` | モニターの一覧の画面 | `MonitorsView`、`MonitorsViewModel`、`FrameSize`（枠の大きさ） |
| `main` | 起動とコンポジションルート | `Launcher`（`main`メソッド）、`App`（`Application`の子クラス） |

依存の向きは、`presentation` → `domain`の一方向です。`service`と`repository`は、`domain`のインタフェースを実装します。`domain`は、ほかのパッケージに依存しません。

`MonitorsViewModel`は、5つのインタフェースをコンストラクタで受け取ります。具体的なクラスを組み立てるのは、`App.createMonitorsViewModel()`と`App.createWallpaperChanger()`だけです。テストでは、`NullWallpaperService`などのテスト用の実装に差し替えます。

クラスの関係は、次のクラス図で見られます。

![クラス図](classdiagram.svg)

この図は、classdiagram-maven-pluginがビルドのたびに描き直します。`compile`フェーズで、コンパイラーの後に動きます。手で編集しないでください。

## 外部とのやり取り

### Windowsの壁紙のAPI

`DesktopWallpaperService`が、WindowsのCOMの`IDesktopWallpaper`を、FFM API（`java.lang.foreign`）で直接呼びます。使うメソッドは次のとおりです。

| メソッド | 用途 |
|---|---|
| `GetMonitorDevicePathCount`、`GetMonitorDevicePathAt` | モニターの列挙 |
| `GetMonitorRECT` | モニターの位置と大きさ。デスクトップから外れたモニターは、ここで失敗するので一覧から除く |
| `SetWallpaper` | 壁紙の設定 |
| `GetWallpaper` | 現在の壁紙の取得 |

モニターのIDは、Windowsが返すデバイスパスです。設定ファイルのキーにも、このIDを使います。

COMの呼び出しが失敗すると（HRESULTが負）、`HResult.check`が`WallpaperException`を投げます。

実装に必要なGUIDやvtableの並びと、その調べ方は、ADR 1にあります。

### 合成した壁紙の画像

Windowsの「Fit」は、画像を常に中央に置きます。左寄せや右寄せにするために、`FitImageComposer`がモニターと同じ大きさの画像をアプリで合成します。Windowsには、合成した画像を設定します。

- モニターを、使う範囲の数だけ、同じ幅の列に分けます。分割しないモニターは1列、分割したモニターは2列です。
- 各範囲の元の画像を、縦横比を保ってその列に収まる大きさに縮めます。
- 範囲の寄せ方に従って列の左か右に置き、縦は中央に置きます。
- 余白は、範囲の色（白か黒）で埋めます。元の画像のない範囲は、列全体をその色で埋めます。
- 保存先は`~/.sss-wallpaper/wallpapers/`です。
- ファイル名は`monitor-<IDのハッシュ>-<時刻>.png`です。合成のたびに名前を変えます。同じモニターの古い画像は、新しい画像を保存する前に消します。別のプロセスが開いていて消せない画像は残し、以降の合成でまた消します。

### 設定ファイル

`PropertiesMonitorSettingsRepository`が、モニターごとの設定をJavaのProperties形式で保存します。

- 場所は`~/.sss-wallpaper/settings.properties`です。システムプロパティ`sss.settings.file`で変えられます。テストはこれで一時フォルダに向けます。
- 文字コードはUTF-8です。
- 全体の範囲のキーは`<モニターID>.<項目>`です。左右の範囲のキーは`<モニターID>.left.<項目>`と`<モニターID>.right.<項目>`です。

| キー | 値 |
|---|---|
| `<ID>.split` | 分割していれば`true`、していなければ`false` |
| `<ID>[.left\|.right].folder` | 登録したフォルダのパス。ないときはキーがない |
| `<ID>[.left\|.right].image` | 最後に壁紙にした元の画像のパス。ないときはキーがない |
| `<ID>[.left\|.right].alignment` | `LEFT`または`RIGHT` |
| `<ID>[.left\|.right].fill` | `WHITE`または`BLACK` |

読み込むときは、全体の範囲の`.alignment`のキーでモニターを見つけます。`.left.alignment`と`.right.alignment`のキーは除きます。

分割の前の版で保存したファイルには、`.split`と左右のキーがありません。そのときは、分割せず、左右は既定の設定にします。

## 主な処理の流れ

### ウィンドウありの起動

1. `Launcher.main`が、`--randomize`がないことを確かめて、`Application.launch(App.class)`を呼びます。
2. `App.start`が、AtlantaFXの`PrimerLight`テーマを適用します。
3. `App.createMonitorsViewModel()`で、サービスとリポジトリを組み立てます。
4. `MonitorsView`を`WindowManager`に登録し、ウィンドウを開きます。
5. `MonitorsViewModel.loadMonitors()`を呼びます。
   1. `WallpaperService.listMonitors()`でモニターを取り、x座標の順に並べます。
   2. 各モニターの現在の壁紙を`getWallpaper`で取ります。
   3. 設定ファイルを読み、各モニターの設定を戻します。戻している間は、設定の変更で壁紙を作り直したり、保存したりしません。
   4. 枠の縮尺を決めます。枠の合計の幅が960px以内で、かつ最大でも1/8になるようにします。
   5. モニターの一覧を更新します。`MonitorsView`がこれを購読していて、枠を作り直します。

### ウィンドウなしの起動（`--randomize`）

1. `Launcher.main`が、`App.createWallpaperChanger()`で`WallpaperChanger`だけを作ります。成功したときは、JavaFXを起動しません。ViewModelも作りません。
2. `WallpaperChanger.randomizeAll()`を呼びます。処理は「ランダム変更」と同じです。
3. `UnrecoverableException`が起きたら、`Platform.startup`でJavaFXを起動します。`App.applyTheme()`でテーマを当て、`AlertDialog.showError`でメッセージのダイアログを出します。
4. ダイアログが閉じられたら、終了コード1で終わります。

### 画像やフォルダのドロップ

`MonitorsView`は、`FileDrop`を使って、枠の範囲ごとにファイルのドロップを受け取ります。分割しない枠では枠全体が、分割した枠では左右の半分が、それぞれ受け取ります。落とされたファイルは、範囲と一緒に`MonitorsViewModel.dropFiles`に渡します。

- **フォルダのとき：** その範囲のフォルダとして登録します。`RandomImagePicker`がフォルダの直下から画像を1枚選び、その範囲の元の画像にします。画像がなければ、壁紙は変えません。
- **画像のとき：** その範囲のフォルダの登録を外し、その画像を範囲の元の画像にします。
- 範囲が使われていれば、新しい元の画像で壁紙を作ります。壁紙を作れたら、設定を変えて保存します。壁紙を作れないときは、設定を変えません。
- 複数のファイルが落とされたときは、最初に当てはまった1つだけを使います。

壁紙を作る処理（`WallpaperChanger.change`）は、モニターの設定を受け取り、次の順に進みます。

1. 使う範囲を取り出します。どの範囲にも元の画像がなければ、何もしません。
2. `FitImageComposer.compose`で画像を合成します。
3. `DesktopWallpaperService.setWallpaper`で、Windowsに設定します。
4. 合成した画像を返します。ViewModelは、自分の現在の壁紙をこの画像に変えます。`MonitorsView`がこれを購読していて、サムネイルを背景で読み込みます。

### ランダム変更

「Randomize all」ボタンで`MonitorsViewModel.randomizeAll()`を呼びます。ViewModelは`WallpaperChanger.randomizeAll()`に任せます。

1. モニターの一覧と、設定ファイルを読みます。
2. 各モニターの使う範囲のうち、フォルダを登録した範囲で、フォルダから画像を1枚選びます。ほかに画像があれば、その範囲の現在の画像は選びません。フォルダのない範囲の画像は変えません。
3. 選べたモニターが1つもなければ、何もしません。
4. 選んだ画像を元の画像として、設定を保存します。
5. 左のモニターから順に、壁紙を作ります。
6. モニターごとに、元の画像を入れた設定と壁紙を返します。ViewModelは、この結果で各範囲の元の画像と壁紙を更新します。

### 場所を開く

枠の「Open location」ボタンで`openLocation()`を呼びます。ボタンは範囲ごとにあり、その範囲の場所を開きます。

- フォルダを登録した範囲では、そのフォルダを開きます。
- フォルダがなく、元の画像がある範囲では、画像のあるフォルダを開きます。
- どちらもない範囲では、ボタンを押せません。

`ExplorerFolderOpener`が`explorer.exe`を起動して開きます。起動できないときは`FolderOpenException`を投げます。

### 寄せ方や埋める色の変更

ComboBoxとViewModelのPropertyは、双方向にバインドしています。値が変わると、ViewModelの購読が動きます。設定を保存し、その範囲が使われていれば、各範囲の元の画像で壁紙を作り直します。

### 分割の切り替え

「Split」のCheckBoxと、ViewModelの`splitProperty`は、双方向にバインドしています。値が変わると、ViewModelの購読が動きます。設定を保存し、新しいモードで使う範囲の元の画像で壁紙を作り直します。

枠は、ViewModelの`activeAreasProperty`を購読しています。分割が変わると、範囲の部品（名前、ボタン、ComboBox）を1組か2組に作り直します。

## エラーの扱い

回復できないエラーは、`UnrecoverableException`の子クラスで表します。

- ウィンドウなしの起動では、`Launcher`がエラーダイアログを出します。ダイアログが閉じられたら、終了コード1で終わります。
- ウィンドウありの起動では、`App.start()`の冒頭で、FXスレッドの未捕捉例外のハンドラを登録します。ドロップ、ComboBoxの変更、ランダム変更、場所を開く、のどれで起きた例外も、このハンドラに届きます。
  - `UnrecoverableException`なら、`AlertDialog.showError`で、そのメッセージのダイアログを出します。
  - それ以外の例外はバグです。スタックトレースを標準エラー出力に書いてから、`AlertDialog.showUnexpectedError`で、スタックトレースのダイアログを出します。
  - ダイアログを閉じても、アプリは続きます。
- 起動時の`loadMonitors()`は`App.start()`の中で呼ぶので、例外がハンドラに届きません。そのため、`try/catch`で`UnrecoverableException`を捕まえて、同じダイアログを出します。ウィンドウは開いたままです。

## 関連する文書

- ADR
  - [ADR 1: IDesktopWallpaper COM via FFM API](adr/adr-001-idesktopwallpaper-via-ffm.md)
- クラス図：[classdiagram.svg](classdiagram.svg)（ビルドで自動生成）
- リアクティブな依存の図：[reactive-dependencies.png](reactive-dependencies.png)（元のファイルは`reactive-dependencies.drawio`）
- ストーリーマップ：[storymap.md](storymap.md)。図は[storymap.svg](storymap.svg)（ビルドで`storymap.md`から自動生成）

  ![ストーリーマップ](storymap.svg)
