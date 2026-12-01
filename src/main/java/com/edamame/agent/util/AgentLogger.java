package com.edamame.agent.util;

import java.io.IOException;
import java.io.PrintWriter;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.Paths;
import java.nio.file.StandardOpenOption;
import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;

/**
 * Edamame Agent専用ログユーティリティクラス
 * メインアプリケーションと統一されたログフォーマットを提供
 * フォーマット: [yyyy-MM-dd HH:mm:ss][レベル] メッセージ
 *
 * @author Edamame Team
 * @version build.gradle の version を参照
 */
public class AgentLogger {

    private static final DateTimeFormatter TIMESTAMP_FORMATTER =
        DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm:ss");
    
    // デバッグモードフラグ（動的に変更可能）
    private static boolean debugEnabled = false;
    private static final Object OUTPUT_LOCK = new Object();
    private static PrintWriter fileWriter;
    private static String outputPath;
    private static OutputType outputType = OutputType.BOTH;

    private enum OutputType {
        SYSLOG,
        FILE,
        BOTH
    }

    /**
     * デバッグモードを設定
     * 
     * @param enabled デバッグモードを��効にするかどうか
     */
    public static void setDebugEnabled(boolean enabled) {
        debugEnabled = enabled;
    }

    /**
     * ログ出力先ファイルを設定する
     *
     * @param path 出力先ファイルパス（null/空の場合はファイル出力を無効化）
     */
    public static void configureFileOutput(String path) {
        configureOutput("both", path);
    }

    /**
     * ログ出力方式と出力先ファイルを設定する
     *
     * @param type ログ出力方式（syslog/file/both）
     * @param path 出力先ファイルパス（typeがfile/bothの場合に使用）
     */
    public static void configureOutput(String type, String path) {
        synchronized (OUTPUT_LOCK) {
            closeFileWriterQuietly();
            outputPath = null;
            outputType = parseOutputType(type);

            if (outputType == OutputType.SYSLOG) {
                log("ログ出力方式を設定しました: syslog", "INFO");
                return;
            }

            if (path == null || path.trim().isEmpty()) {
                outputType = OutputType.SYSLOG;
                log("ログファイル出力を有効化できません: outputPath が未設定のため syslog 出力へ切り替えます", "WARN");
                return;
            }

            Path logPath = Paths.get(path).toAbsolutePath().normalize();
            try {
                Path parent = logPath.getParent();
                if (parent != null) {
                    Files.createDirectories(parent);
                }
                fileWriter = new PrintWriter(Files.newBufferedWriter(
                    logPath,
                    StandardCharsets.UTF_8,
                    StandardOpenOption.CREATE,
                    StandardOpenOption.APPEND
                ), true);
                outputPath = logPath.toString();
                log("ログ出力方式を設定しました: " + type + " (file=" + outputPath + ")", "INFO");
            } catch (IOException e) {
                outputType = OutputType.SYSLOG;
                log("ログファイル出力の初期化に失敗しました: " + e.getMessage() + "。syslog 出力へ切り替えます", "WARN");
            }
        }
    }

    /**
     * 現在のログ出力先ファイルパスを返す
     *
     * @return ログ出力先パス（未設定時はnull）
     */
    public static String getOutputPath() {
        synchronized (OUTPUT_LOCK) {
            return outputPath;
        }
    }

    /**
     * INFOレベルのログを出力
     *
     * @param message ログメッセージ
     */
    public static void info(String message) {
        log(message, "INFO");
    }

    /**
     * WARNレベルのログを出力
     *
     * @param message ログメッセージ
     */
    public static void warn(String message) {
        log(message, "WARN");
    }

    /**
     * ERRORレベルのログを出力
     *
     * @param message ログメッセージ
     */
    public static void error(String message) {
        log(message, "ERROR");
    }

    /**
     * ERRORレベルのログを例外情報と共に出力
     *
     * @param message ログメッセージ
     * @param throwable 例外情報
     */
    public static void error(String message, Throwable throwable) {
        log(message + ": " + throwable.getMessage(), "ERROR");
    }

    /**
     * DEBUGレベルのログを出力
     * 設定ファイルのdebugModeまたは環境変数EDAMAME_AGENT_DEBUGがtrueの場合のみ出力
     *
     * @param message ログメッセージ
     */
    public static void debug(String message) {
        // 設定ファイルのデバッグモードまたは環境変数をチェック
        String envDebug = System.getenv("EDAMAME_AGENT_DEBUG");
        boolean envEnabled = "true".equalsIgnoreCase(envDebug);
        
        if (debugEnabled || envEnabled) {
            log(message, "DEBUG");
        }
    }

    /**
     * タイムスタンプ＋ログレベル付きで標準出力に出す共通関数
     *
     * @param message メッセージ
     * @param level ログレベル
     */
    private static void log(String message, String level) {
        LocalDateTime now = LocalDateTime.now();
        String timestamp = now.format(TIMESTAMP_FORMATTER);
        String formatted = String.format("[%s][%s] %s", timestamp, level, message);
        synchronized (OUTPUT_LOCK) {
            if (outputType == OutputType.SYSLOG || outputType == OutputType.BOTH) {
                System.out.println(formatted);
            }
            if (fileWriter != null) {
                fileWriter.println(formatted);
            }
        }
    }

    private static OutputType parseOutputType(String type) {
        if (type == null) {
            return OutputType.BOTH;
        }
        String normalized = type.trim().toLowerCase();
        return switch (normalized) {
            case "syslog" -> OutputType.SYSLOG;
            case "file" -> OutputType.FILE;
            case "both" -> OutputType.BOTH;
            default -> OutputType.BOTH;
        };
    }

    private static void closeFileWriterQuietly() {
        if (fileWriter != null) {
            fileWriter.close();
            fileWriter = null;
        }
    }
}
