package com.edamame.agent.network;

import com.edamame.agent.config.AgentConfig;
import com.edamame.agent.log.LogEntry;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.io.DataInputStream;
import java.io.DataOutputStream;
import java.lang.reflect.Field;
import java.lang.reflect.Method;
import java.net.ServerSocket;
import java.net.Socket;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;
import java.util.List;
import java.util.Queue;
import java.util.concurrent.atomic.AtomicBoolean;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

class LogTransmitterTest {

    @TempDir
    Path tempDir;

    @Test
    void processQueuedDataShouldEnterReconnectModeWhenReadTimeoutOccurs() throws Exception {
        AgentConfig config = new AgentConfig("non-existent-config.json");
        LogTransmitter transmitter = new LogTransmitter(config);

        try (ServerSocket serverSocket = new ServerSocket(0);
             Socket clientSocket = new Socket("127.0.0.1", serverSocket.getLocalPort());
             Socket acceptedSocket = serverSocket.accept()) {

            clientSocket.setSoTimeout(200);
            acceptedSocket.setSoTimeout(200);

            setField(transmitter, "socket", clientSocket);
            setField(transmitter, "out", new DataOutputStream(clientSocket.getOutputStream()));
            setField(transmitter, "in", new DataInputStream(clientSocket.getInputStream()));
            setField(transmitter, "connected", true);
            setField(transmitter, "authenticated", true);
            setField(transmitter, "reconnecting", false);
            setField(transmitter, "lastActivityTime", System.currentTimeMillis());

            Queue<LogEntry> queue = getQueue(transmitter);
            queue.offer(new LogEntry(
                "127.0.0.1",
                "03/Dec/2026:00:00:00 +0900",
                "GET / HTTP/1.1",
                200,
                "123",
                "-",
                "JUnit",
                "/var/log/nginx/access.log",
                "main-nginx",
                "nginx",
                LocalDateTime.now().format(DateTimeFormatter.ISO_LOCAL_DATE_TIME),
                false
            ));

            invokePrivate(transmitter, "processQueuedData");

            boolean reconnecting = (boolean) getField(transmitter, "reconnecting");
            assertTrue(reconnecting, "送信タイムアウト時は再接続モードへ遷移する必要があります");
        } finally {
            transmitter.cleanup();
        }
    }

    @Test
    void queueShouldDumpAndRequestFatalExitWhenNearLimit() throws Exception {
        AgentConfig config = new AgentConfig("non-existent-config.json");
        LogTransmitter transmitter = new LogTransmitter(config, tempDir);
        try {
            AtomicBoolean exitRequested = new AtomicBoolean(false);
            transmitter.setFatalQueueExitHookForTest(() -> exitRequested.set(true));

            int triggerSize = invokePrivateInt(transmitter, "resolveQueueDumpTriggerSize");
            Queue<LogEntry> queue = getQueue(transmitter);
            for (int i = 0; i < triggerSize - 1; i++) {
                queue.offer(buildLogEntry(i));
            }

            transmitter.transmitLogs(List.of(buildLogEntry(triggerSize)));

            assertTrue(exitRequested.get(), "キューダンプ時は異常終了要求が必要です");
            List<Path> dumpFiles;
            try (var stream = Files.list(tempDir)) {
                dumpFiles = stream.filter(Files::isRegularFile).toList();
            }
            assertEquals(1, dumpFiles.size(), "ダンプファイルは1件作成される必要があります");
            assertEquals(triggerSize, Files.readAllLines(dumpFiles.get(0)).size(), "ダンプ件数はキュー件数と一致する必要があります");
        } finally {
            transmitter.cleanup();
        }
    }

    @Test
    void cleanupShouldDumpRemainingQueuedLogs() throws Exception {
        AgentConfig config = new AgentConfig("non-existent-config.json");
        LogTransmitter transmitter = new LogTransmitter(config, tempDir);
        try {
            Queue<LogEntry> queue = getQueue(transmitter);
            queue.offer(buildLogEntry(1));
            queue.offer(buildLogEntry(2));

            transmitter.cleanup();

            List<Path> dumpFiles;
            try (var stream = Files.list(tempDir)) {
                dumpFiles = stream.filter(Files::isRegularFile).toList();
            }
            assertEquals(1, dumpFiles.size(), "クリーンアップ時は未送信キューをダンプする必要があります");
            assertEquals(2, Files.readAllLines(dumpFiles.get(0)).size(), "ダンプ件数はキュー件数と一致する必要があります");
        } finally {
            // cleanup実施済みでも安全に再呼び出しできることを確認するため再度実行
            transmitter.cleanup();
        }
    }

    @Test
    void readDumpLogEntryShouldIgnoreUnknownFields() throws Exception {
        AgentConfig config = new AgentConfig("non-existent-config.json");
        LogTransmitter transmitter = new LogTransmitter(config, tempDir);
        try {
            String dumpLine = """
                {"clientIp":"127.0.0.1","timestamp":"03/Dec/2026:00:00:00 +0900","request":"GET /legacy HTTP/1.1","statusCode":200,"responseSize":"123","referer":"-","userAgent":"JUnit","sourcePath":"/var/log/nginx/access.log","serverName":"main-nginx","logTag":"nginx","collectedAt":"2026-12-03T00:00:00","blockedByModSec":false,"httpMethod":"GET"}
                """;

            LogEntry entry = (LogEntry) invokePrivateWithArg(transmitter, "readDumpLogEntry", String.class, dumpLine);
            assertEquals("GET /legacy HTTP/1.1", entry.request(), "未知プロパティを含むダンプでもLogEntry復元に成功する必要があります");
        } finally {
            transmitter.cleanup();
        }
    }

    private LogEntry buildLogEntry(int index) {
        return new LogEntry(
            "127.0.0.1",
            "03/Dec/2026:00:00:00 +0900",
            "GET /" + index + " HTTP/1.1",
            200,
            "123",
            "-",
            "JUnit",
            "/var/log/nginx/access.log",
            "main-nginx",
            "nginx",
            LocalDateTime.now().format(DateTimeFormatter.ISO_LOCAL_DATE_TIME),
            false
        );
    }

    @SuppressWarnings("unchecked")
    private Queue<LogEntry> getQueue(LogTransmitter transmitter) throws Exception {
        return (Queue<LogEntry>) getField(transmitter, "logQueue");
    }

    private Object getField(LogTransmitter transmitter, String fieldName) throws Exception {
        Field field = LogTransmitter.class.getDeclaredField(fieldName);
        field.setAccessible(true);
        return field.get(transmitter);
    }

    private void setField(LogTransmitter transmitter, String fieldName, Object value) throws Exception {
        Field field = LogTransmitter.class.getDeclaredField(fieldName);
        field.setAccessible(true);
        field.set(transmitter, value);
    }

    private void invokePrivate(LogTransmitter transmitter, String methodName) throws Exception {
        Method method = LogTransmitter.class.getDeclaredMethod(methodName);
        method.setAccessible(true);
        method.invoke(transmitter);
    }

    private int invokePrivateInt(LogTransmitter transmitter, String methodName) throws Exception {
        Method method = LogTransmitter.class.getDeclaredMethod(methodName);
        method.setAccessible(true);
        return (int) method.invoke(transmitter);
    }

    private Object invokePrivateWithArg(LogTransmitter transmitter, String methodName, Class<?> argType, Object argValue) throws Exception {
        Method method = LogTransmitter.class.getDeclaredMethod(methodName, argType);
        method.setAccessible(true);
        return method.invoke(transmitter, argValue);
    }
}
