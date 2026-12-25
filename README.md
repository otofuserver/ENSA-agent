# Edamame Agent

NGINXログを収集し、Edamameサーバーへ送信するセキュリティエージェントです。

## 機能
### 主要機能
- ログ送信: NGINXアクセス/エラーログを収集し、EdamameサーバーへTCP送信
- iptablesブロック: ブロック要求を受信し、iptables / ip6tables へ反映
- ModSecurity連携: ModSecurityの検知ログを収集し、関連リクエストをサーバー側分析に連携

## 動作環境（使用のみ）
- Java 17 / 21 / 25（17以上）
- Linux / Windows

### Linux版インストール（.deb）
```bash
# 1) パッケージをインストール
sudo apt install ./EdamameAgent.deb

```

### Windows版インストール（.exe）
- 1回目の実行は新規インストールです。
- インストール先フォルダを選択できます。
- インストール済み環境で再実行するとメンテナンスモードになり、修復または削除を選択できます。
- 初回起動時に Windows 設定テンプレートを `C:\ProgramData\Edamame\agent\agent-config.json` へ自動配置します。
- 初回起動時に `ensaa` コマンドをセットアップし、PATHへ自動追加します（反映後は新しいターミナルで利用可能）。
- Windowsサービス化は `ensaa --service-install` で登録できます（NSSMが必要、初期状態は手動起動）。

### 起動方法（Linux / systemd）
```bash
# 起動（手動）
sudo systemctl start edamame-agent

# 自動起動を有効化する場合
sudo systemctl enable edamame-agent
```

初期状態は停止・無効です。
（新規インストール時のみ。バージョンアップ時は既存の有効/起動状態を維持し、稼働中なら再起動します）

### 起動方法（Windows / サービス）
```powershell
# 1) サービス登録（初回のみ、管理者PowerShell）
ensaa --service-install --config "C:\ProgramData\Edamame\agent\agent-config.json"

# 2) サービス起動
ensaa --service-start

```

## 設定リンク（予定）
- [設定ガイド（準備中）](#)
- [ModSecurity連携設定（準備中）](#)

設定サンプル:
- `config\agent-config.json`（Linux向け）
- `config\agent-config-windows.json`（Windows向け）

※ セキュリティのため、`edamame.apiKey` は必ず `CHANGE_ME` から実運用キーへ変更してから起動してください。
※ 既定ログ出力先: Linux `/var/log/Edamame/agent/edamame-agent.log` / Windows `C:\ProgramData\Edamame\agent\edamame-agent.log`
※ ログ出力方式は `logging.outputType` で `syslog` / `file` / `both` を選択できます（既定: `both`）。
※ 通信タイムアウトと再接続キュー送信は `edamame.socketReadTimeoutSeconds`（既定: 60秒）、`logging.reconnectBatchSize`（既定: 10）、`logging.reconnectDrainDelayMillis`（既定: 500ms）で調整できます。
※ 未送信キューが 95%（9,500件）に到達すると、実行ファイルと同じ場所の `queue-dumps` フォルダへダンプファイルを出力して異常終了します（終了コード: 2）。通信復旧後は新規ログ送信を優先しつつダンプを少量ずつ再送し、完了したダンプは自動削除します。
※ 停止・再起動時に未送信キューが残っている場合も、終了前に `queue-dumps` へ退避ダンプしてログ消失を抑止します。
※ 起動時に設定ファイルを自己修復し、不足項目は既定値で補完、廃止項目（`edamame.useSSL` / `logging.logLevel` / `advanced`）は自動削除します。

## コマンド一覧（共通）
```bash
# バージョン表示
ensaa --version

# ヘルプ表示
ensaa --help

# 設定ファイルを指定して通常起動
ensaa --config /etc/Edamame/agent/agent-config.json

# ログ出力先をオプションで指定して起動
ensaa --config /etc/Edamame/agent/agent-config.json --log-output /var/log/Edamame/agent/edamame-agent.log

# 設定書式チェック + エラー診断（統合コマンド）
ensaa -T --config /etc/Edamame/agent/agent-config.json

# 実行中エージェントへ設定リロード要求（Windows / Linux 共通）
ensaa --reload
```

## コマンド一覧（Windowsサービス）
```powershell
# Windowsサービス登録（NSSM必須）
ensaa --service-install --config "C:\ProgramData\Edamame\agent\agent-config.json"

# Windowsサービス起動
ensaa --service-start

# Windowsサービス停止
ensaa --service-stop

# Windowsサービス状態確認
ensaa --service-status

# Windowsサービス登録解除
ensaa --service-uninstall
```

## コマンド一覧（Linux systemd）
```bash
# サービス状態確認
sudo systemctl status edamame-agent

# サービス起動
sudo systemctl start edamame-agent

# 設定リロード（プロセス再起動なし）
sudo systemctl reload edamame-agent

# サービス停止
sudo systemctl stop edamame-agent
```

### Linuxログローテーション
- `.deb` インストール時に `/etc/logrotate.d/edamame-agent` を自動配置します。
- バージョンアップ時も、定義ファイルが欠落している場合は自動で再作成します。
- 対象ログ: `/var/log/Edamame/agent/edamame-agent.log`
- ローテート後は `postrotate` で `systemctl reload edamame-agent`（非systemd環境では `ensaa --reload`）を実行し、エージェントに新しいログファイルを再認識させます。

Windows でも同じく `ensaa -T` / `ensaa --reload` / `ensaa --help` を利用できます。

## 自分でbuildしたい人向けの情報

### 必要な環境
- JDK 17+（推奨: 17 / 21 / 25、`java -version` / `javac -version` で確認）
- Git
- インターネット接続（初回Gradle依存取得時）

### 環境構築（Windows）
```powershell
# 1) JDK 17+（推奨: 17 / 21 / 25）をインストール
# 2) Git for Windows をインストール
# 3) 確認
java -version
javac -version
git --version
```

### 環境構築（Linux）
```bash
# 1) JDK 17+ をインストール（例: Ubuntu）
sudo apt update
sudo apt install -y openjdk-17-jdk git
# 2) 確認
java -version
javac -version
git --version
```

### gitクローンからbuildまで（Windows）
```powershell
git clone <REPOSITORY_URL>
cd ENSA-agent
.\gradlew.bat clean build
```

### gitクローンからbuildまで（Linux）
```bash
git clone <REPOSITORY_URL>
cd ENSA-agent
./gradlew clean build
```

### ビルド成果物
- `build\libs\EdamameAgent.jar`（実行可能JAR）
