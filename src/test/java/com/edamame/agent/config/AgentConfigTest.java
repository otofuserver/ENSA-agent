package com.edamame.agent.config;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

class AgentConfigTest {

    @TempDir
    Path tempDir;

    @Test
    void loadShouldParseServerMappingsAndIgnoreComments() throws IOException {
        Path configFile = tempDir.resolve("agent-config.json");
        String log1 = tempDir.resolve("access.log").toString().replace("\\", "\\\\");
        String log2 = tempDir.resolve("error.log").toString().replace("\\", "\\\\");

        Files.writeString(configFile, """
            {
              "agent": {
                "name": "agent-test",
                "description": "Agent test"
              },
              "edamame": {
                "apiKey": "CHANGE_ME",
                "socketReadTimeoutSeconds": 75
              },
              "logging": {
                "servers": [
                  "# コメント行",
                  "main-nginx,%s",
                  "",
                  "api-server,%s",
                  "invalid-no-comma"
                ],
                "collectionInterval": 15,
                "format": "combined",
                "maxBatchSize": 250,
                "reconnectBatchSize": 8,
                "reconnectDrainDelayMillis": 900,
                "outputType": "file",
                "outputPath": "%s"
              }
            }
            """.formatted(log1, log2, tempDir.resolve("agent.log").toString().replace("\\", "\\\\")));

        AgentConfig config = new AgentConfig(configFile.toString());
        assertTrue(config.load());

        List<String> paths = config.getNginxLogPaths();
        Map<String, List<String>> mappings = config.getServerLogMappings();

        assertEquals(2, paths.size());
        assertTrue(paths.contains(tempDir.resolve("access.log").toString()));
        assertTrue(paths.contains(tempDir.resolve("error.log").toString()));
        assertEquals(List.of(tempDir.resolve("access.log").toString()), mappings.get("main-nginx"));
        assertEquals(List.of(tempDir.resolve("error.log").toString()), mappings.get("api-server"));
        assertEquals("main-nginx", config.getServerNameByLogPath(tempDir.resolve("access.log").toString()));
        assertEquals("main-nginx", config.getServerNameByLogPath("unknown-path.log"));
        assertEquals(15, config.getLogCollectionInterval());
        assertEquals(250, config.getMaxBatchSize());
        assertEquals(75, config.getSocketReadTimeoutSeconds());
        assertEquals(8, config.getReconnectBatchSize());
        assertEquals(900, config.getReconnectDrainDelayMillis());
        assertEquals("file", config.getLogOutputType());
        assertTrue(config.getLogOutputPath().endsWith("agent.log"));
    }

    @Test
    void loadShouldFallbackAgentNameToLegacyServerName() throws IOException {
        Path configFile = tempDir.resolve("legacy-config.json");
        Files.writeString(configFile, """
            {
              "server": {
                "name": "legacy-server-01"
              }
            }
            """);

        AgentConfig config = new AgentConfig(configFile.toString());
        assertTrue(config.load());
        assertEquals("legacy-server-01", config.getAgentId());
    }

    @Test
    void loadShouldAcceptDefenderSectionAsIptablesCompatibility() throws IOException {
        Path configFile = tempDir.resolve("windows-config.json");
        Files.writeString(configFile, """
            {
              "defender": {
                "enabled": false,
                "checkInterval": 45,
                "chain": "WINDOWS_FIREWALL_INBOUND",
                "blockDuration": 7200
              }
            }
            """);

        AgentConfig config = new AgentConfig(configFile.toString());
        assertTrue(config.load());
        assertFalse(config.isEnableIptables());
        assertEquals(45, config.getIptablesCheckInterval());
        assertEquals("WINDOWS_FIREWALL_INBOUND", config.getIptablesChain());
    }

    @Test
    void validateConfigFormatShouldFailWhenOutputTypeIsInvalid() throws IOException {
        Path configFile = tempDir.resolve("invalid-output-type.json");
        Files.writeString(configFile, """
            {
              "agent": {
                "name": "agent-test"
              },
              "edamame": {
                "apiKey": "CHANGE_ME"
              },
              "logging": {
                "servers": [
                  "main-nginx,/var/log/nginx/access.log"
                ],
                "outputType": "invalid"
              }
            }
            """);

        AgentConfig config = new AgentConfig(configFile.toString());
        assertFalse(config.validateConfigFormat());
    }

    @Test
    void validateConfigFormatShouldFailWhenSocketReadTimeoutIsInvalid() throws IOException {
        Path configFile = tempDir.resolve("invalid-timeout.json");
        Files.writeString(configFile, """
            {
              "agent": {
                "name": "agent-test"
              },
              "edamame": {
                "apiKey": "CHANGE_ME",
                "socketReadTimeoutSeconds": 0
              },
              "logging": {
                "servers": [
                  "main-nginx,/var/log/nginx/access.log"
                ]
              }
            }
            """);

        AgentConfig config = new AgentConfig(configFile.toString());
        assertFalse(config.validateConfigFormat());
    }

    @Test
    void loadShouldAutoFillMissingAndRemoveDeprecatedSettings() throws IOException {
        Path configFile = tempDir.resolve("normalize-config.json");
        Files.writeString(configFile, """
            {
              "agent": {
                "name": "agent-test"
              },
              "edamame": {
                "host": "localhost",
                "port": 2591,
                "protocol": "tcp",
                "apiKey": "CHANGE_ME",
                "connectionTimeout": 30,
                "socketKeepAlive": true,
                "useSSL": false
              },
              "logging": {
                "servers": [
                  "main-nginx,/var/log/nginx/access.log"
                ],
                "logLevel": "debug"
              },
              "advanced": {
                "debugMode": true
              }
            }
            """);

        AgentConfig config = new AgentConfig(configFile.toString());
        assertTrue(config.load());

        ObjectMapper mapper = new ObjectMapper();
        JsonNode normalized = mapper.readTree(Files.readString(configFile));

        assertTrue(normalized.path("edamame").has("socketReadTimeoutSeconds"));
        assertTrue(normalized.path("logging").has("outputType"));
        assertTrue(normalized.path("logging").has("outputPath"));
        assertFalse(normalized.path("edamame").has("useSSL"));
        assertFalse(normalized.path("logging").has("logLevel"));
        assertFalse(normalized.has("advanced"));
    }
}
