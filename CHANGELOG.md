# CHANGELOG

このプロジェクトの主な変更はこのファイルで管理します。

## [1.2.2] - 2026-12-25

### Fixed
- 旧形式ダンプに `httpMethod` など未知フィールドが含まれていても再送時に復元できるよう、ダンプ読み込みの後方互換性を改善

## [1.2.1] - 2026-12-25

### Changed
- 停止・再起動時に未送信キューが残っている場合、終了前に `queue-dumps` へ退避ダンプしてログ消失を抑止する挙動を追加

### Fixed
- 未送信キュー95%到達時のダンプ作成後に `System.exit(2)` 起因で停止が中途半端になるケースを修正し、`Runtime.halt(2)` で即時終了するよう改善
- クリーンアップ時にキュー残存がある場合のダンプ退避回帰テストを追加し、停止シーケンスの回帰を検知できるよう改善

## [1.2.0] - 2026-12-21

### Added
- 未送信キューが 95%（9,500件）に到達した際、実行ファイルと同じ場所の `queue-dumps` フォルダへユニーク名のダンプファイル（ndjson）を出力する保護機能を追加

### Changed
- キューダンプ作成後にエージェントを異常終了（終了コード: 2）し、再起動後に新規ログ送信を優先しつつダンプログを少量ずつ再送する処理を追加

### Fixed
- ダンプログ再送が完了したファイルを自動削除し、再送完了後の残存ファイルが蓄積しないよう修正

## [1.1.7] - 2026-12-03

### Fixed
- DEB バージョンアップ時に `postinst` がサービスを常時 `disable --now` してしまう問題を修正し、アップグレードでは既存の有効/起動状態を維持するよう改善
- アップグレード時にサービスが稼働中であれば `systemctl restart edamame-agent` を実行するよう改善
- バージョンアップ時に logrotate 定義ファイルが欠落している場合、`/etc/logrotate.d/edamame-agent` を自動再作成するよう改善

## [1.1.6] - 2026-12-03

### Added
- 設定ファイル読み込み時の自己修復機能を追加し、不足項目をデフォルト値で自動補完する処理を実装

### Changed
- 通信/再送制御設定（`edamame.socketReadTimeoutSeconds`、`logging.reconnectBatchSize`、`logging.reconnectDrainDelayMillis`）を設定テンプレートへ追加

### Fixed
- 廃止設定項目（`edamame.useSSL` / `logging.logLevel` / `advanced`）を読み込み時に自動削除するよう修正
- 旧形式 `server.name` の互換読み込みが自己修復後も維持されるよう修正

## [1.1.5] - 2026-12-03

### Added
- 再接続キュー送信で `Read timed out` が発生した場合に再接続モードへ遷移する回帰テストを追加（`LogTransmitterTest`）

### Fixed
- 再接続後のキュー送信がタイムアウトで失敗した際に再接続モードへ戻らず、ログキューが増加し続ける問題を修正
- 通常ログ送信で分割送信が失敗した場合、接続不整合を検知した際に接続喪失処理へ遷移するよう改善

## [1.1.4] - 2026-12-02

### Added
- DEB インストール時に `/etc/logrotate.d/edamame-agent` を自動配置し、`/var/log/Edamame/agent/edamame-agent.log` のローテーション定義を追加

### Changed
- ログローテート後の `postrotate` で `systemctl reload edamame-agent`（失敗時は `ensaa --reload`）を実行し、ログファイル再認識フローを追加
- systemd の `ExecStart` から `--log-output` 指定を外し、ログ出力設定の変更を設定ファイル側で完結できるよう調整

## [1.1.3] - 2026-12-02

### Added
- `ensaa` 起動時オプション `--log-output` / `--log-output=<path>` を追加し、ログ出力先をCLIから上書き指定できるように対応

### Changed
- ログ出力の既定値を設定ファイルテンプレートへ追加（Linux: `/var/log/Edamame/agent/edamame-agent.log` / Windows: `C:\ProgramData\Edamame\agent\edamame-agent.log`）
- DEB インストール時にログ出力ディレクトリを作成し、systemd `ExecStart` へ `--log-output` を反映

### Fixed
- `ensaa -T` 実行時に設定ファイル権限で `Permission denied` が発生した場合、Linuxでは sudo で再実行すべき旨を明示
- サーバー強制終了などで認証失効レスポンスを受けた際に再接続遷移しないケースを修正し、復旧後の再接続安定性を改善

## [1.1.2] - 2026-11-03

### Fixed
- Shadow プラグインの推移依存が CI 環境で解決できない問題を修正（`settings.gradle` の `pluginManagement.repositories` に `mavenCentral()` を追加）
- エージェント起動時の送信キューログ表示を再接続時キューログ表示に統一

## [1.1.1] - 2026-11-03

### Fixed
- Java 25 実行環境で `Unsupported class file major version 69` が発生する問題を修正（Gradle Wrapper を 9.1.0 へ更新）
- Gradle 9 系移行に伴うテスト実行不整合を修正（`junit-platform-launcher` を test runtime に追加）
- `workflow_run` 連携時に PR 由来実行が write 権限へ到達する経路を遮断（push + 同一リポジトリ + `v*` 条件へ厳格化）

## [1.1.0] - 2026-11-02

### Added
- Java 17 / 21 / 25 互換チェック用の GitHub Actions マトリクスを追加
- Linux / Windows 両環境で利用できる `ensaa --reload` 運用を追加
- Windows サービス操作コマンド（`--service-install` / `--service-start` / `--service-stop` / `--service-status`）を追加

### Changed
- 通信方式を TLS 設定依存から API キー利用のアプリ層暗号化（ENCv1）へ移行
- `edamame.useSSL` 設定項目を廃止し、暗号化前提の設定へ統一
- Linux DEB インストール時の systemd / 設定ファイル / `ensaa` ラッパー導線を強化
- README の運用手順（Linux / Windows、診断、リロード、サービス化）を全面更新

### Fixed
- リリースアーティファクト構成を整理し、重複しやすい source 配布導線を見直し
- パッケージ版数と `build.gradle` の version の不一致が起きないよう統一
