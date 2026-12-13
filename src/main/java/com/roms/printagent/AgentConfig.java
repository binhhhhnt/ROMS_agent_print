package com.roms.printagent;

import com.fasterxml.jackson.core.type.TypeReference;
import com.fasterxml.jackson.databind.ObjectMapper;

import java.io.FileInputStream;
import java.io.FileOutputStream;
import java.io.InputStream;
import java.io.OutputStream;
import java.net.InetAddress;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Properties;
import java.util.UUID;

public class AgentConfig {

    public static final String ROLE_CASHIER = "CASHIER";
    public static final String ROLE_KITCHEN_ORDER = "KITCHEN_ORDER";
    public static final String ROLE_KITCHEN_READY = "KITCHEN_READY";
    public static final String ROLE_STATION = "STATION";

    private static final ObjectMapper MAPPER = new ObjectMapper();

    public record ManagedPrinterConfig(
            String printerId,
            String windowsPrinterName,
            String paperSize,
            String role,
            String stationCode,
            String stationName,
            boolean enabled
    ) {
        public ManagedPrinterConfig {
            printerId = (printerId == null || printerId.isBlank()) ? "P-" + UUID.randomUUID().toString().substring(0, 6) : printerId.trim();
            windowsPrinterName = windowsPrinterName == null ? "" : windowsPrinterName.trim();
            paperSize = normalizePaper(paperSize);
            role = normalizeRole(role);
            stationCode = stationCode == null ? "" : stationCode.trim();
            stationName = stationName == null ? "" : stationName.trim();
        }
    }

    private final String serverUrl;
    private final String printAgentKey;
    private final int heartbeatSeconds;
    private final String agentId;
    private final List<ManagedPrinterConfig> managedPrinters;

    public AgentConfig(String serverUrl, String printAgentKey, int heartbeatSeconds) {
        this(serverUrl, printAgentKey, heartbeatSeconds, defaultAgentId(), List.of());
    }

    public AgentConfig(
            String serverUrl,
            String printAgentKey,
            int heartbeatSeconds,
            String agentId,
            List<ManagedPrinterConfig> managedPrinters) {
        this.serverUrl = serverUrl != null ? serverUrl.trim().replaceAll("/+$", "") : "";
        this.printAgentKey = printAgentKey != null ? printAgentKey.trim() : "";
        this.heartbeatSeconds = Math.max(10, heartbeatSeconds);
        this.agentId = (agentId != null && !agentId.isBlank()) ? agentId.trim() : defaultAgentId();
        this.managedPrinters = managedPrinters == null ? List.of() : List.copyOf(managedPrinters);
    }

    private static String normalizePaper(String val) {
        if (val == null || val.isBlank()) return "K80";
        String upper = val.trim().toUpperCase(Locale.ROOT);
        return ("K80".equals(upper) || "K58".equals(upper) || "A5".equals(upper)) ? upper : "K80";
    }

    private static String normalizeRole(String val) {
        if (val == null || val.isBlank()) return ROLE_CASHIER;
        String upper = val.trim().toUpperCase(Locale.ROOT);
        return switch (upper) {
            case ROLE_CASHIER, ROLE_KITCHEN_ORDER, ROLE_KITCHEN_READY, ROLE_STATION -> upper;
            default -> ROLE_CASHIER;
        };
    }

    private static String defaultAgentId() {
        try {
            return InetAddress.getLocalHost().getHostName();
        } catch (Exception e) {
            return "pos-agent";
        }
    }

    public static Path resolveConfigPath() {
        String appData = System.getenv("APPDATA");
        if (appData != null && !appData.isBlank()) {
            return Path.of(appData, "ROMS Print Agent", "agent-config.properties");
        }
        return Path.of(System.getProperty("user.home"), ".roms-print-agent", "agent-config.properties");
    }

    public static AgentConfig load() {
        Properties props = new Properties();
        Path configPath = resolveConfigPath();
        if (Files.exists(configPath)) {
            try (InputStream in = new FileInputStream(configPath.toFile())) {
                props.load(in);
            } catch (Exception e) {
                System.err.println("Failed to read " + configPath + ": " + e.getMessage());
            }
        }
        String serverUrl = props.getProperty("server.url", System.getenv().getOrDefault("ROMS_SERVER_URL", "http://localhost:8080"));
        String key = props.getProperty("print.agent.key", System.getenv().getOrDefault("PRINT_AGENT_KEY", ""));
        int heartbeat = 30;
        try {
            heartbeat = Integer.parseInt(props.getProperty("heartbeat.seconds", "30").trim());
        } catch (NumberFormatException ignored) {
        }
        String agentId = props.getProperty("agent.id", defaultAgentId());
        List<ManagedPrinterConfig> printers = parseManagedPrinters(props);
        return new AgentConfig(serverUrl, key, heartbeat, agentId, printers);
    }

    private static List<ManagedPrinterConfig> parseManagedPrinters(Properties props) {
        String json = props.getProperty("managed.printers.json");
        if (json != null && !json.isBlank()) {
            try {
                return MAPPER.readValue(json, new TypeReference<>() {});
            } catch (Exception e) {
                System.err.println("Failed to parse managed.printers.json: " + e.getMessage());
            }
        }
        // Migrate legacy 3-slot config if present
        List<ManagedPrinterConfig> migrated = new ArrayList<>();
        addMigrated(migrated, props.getProperty("local.bill.printer"), props.getProperty("local.bill.paper.size"), ROLE_CASHIER);
        addMigrated(migrated, props.getProperty("local.kitchen.order.printer"), props.getProperty("local.kitchen.order.paper.size"), ROLE_KITCHEN_ORDER);
        addMigrated(migrated, props.getProperty("local.kitchen.ready.printer"), props.getProperty("local.kitchen.ready.paper.size"), ROLE_KITCHEN_READY);
        return migrated;
    }

    private static void addMigrated(List<ManagedPrinterConfig> list, String printer, String paper, String role) {
        if (printer == null || printer.isBlank() || "__FOLLOW_DB__".equals(printer) || "__DISABLED__".equals(printer)) {
            return;
        }
        String cleanPaper = ("__FOLLOW_WEB__".equals(paper) || paper == null || paper.isBlank()) ? "K80" : paper;
        list.add(new ManagedPrinterConfig(null, printer, cleanPaper, role, "", "", true));
    }

    public static void save(AgentConfig config) throws Exception {
        Path configPath = resolveConfigPath();
        if (configPath.getParent() != null) {
            Files.createDirectories(configPath.getParent());
        }
        Properties props = new Properties();
        props.setProperty("server.url", config.getServerUrl());
        props.setProperty("print.agent.key", config.getPrintAgentKey());
        props.setProperty("heartbeat.seconds", String.valueOf(config.getHeartbeatSeconds()));
        props.setProperty("agent.id", config.getAgentId());
        props.setProperty("managed.printers.json", MAPPER.writeValueAsString(config.getManagedPrinters()));
        try (OutputStream out = new FileOutputStream(configPath.toFile())) {
            props.store(out, "ROMS Print Agent Configuration");
        }
    }

    public boolean isConfigured() {
        return !serverUrl.isBlank()
                && !printAgentKey.isBlank()
                && !"CHANGE_ME_SECRET_KEY".equals(printAgentKey);
    }

    public String getServerUrl() {
        return serverUrl;
    }

    public String getPrintAgentKey() {
        return printAgentKey;
    }

    public int getHeartbeatSeconds() {
        return heartbeatSeconds;
    }

    public String getAgentId() {
        return agentId;
    }

    public List<ManagedPrinterConfig> getManagedPrinters() {
        return managedPrinters;
    }
}
