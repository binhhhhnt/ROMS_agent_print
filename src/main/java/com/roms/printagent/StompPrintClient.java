package com.roms.printagent;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.http.HttpEntity;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.messaging.converter.MappingJackson2MessageConverter;
import org.springframework.messaging.simp.stomp.*;
import org.springframework.stereotype.Component;
import org.springframework.web.client.RestTemplate;
import org.springframework.web.socket.WebSocketHttpHeaders;
import org.springframework.web.socket.client.standard.StandardWebSocketClient;
import org.springframework.web.socket.messaging.WebSocketStompClient;
import org.springframework.web.socket.sockjs.client.RestTemplateXhrTransport;
import org.springframework.web.socket.sockjs.client.SockJsClient;
import org.springframework.web.socket.sockjs.client.Transport;
import org.springframework.web.socket.sockjs.client.WebSocketTransport;

import java.lang.reflect.Type;
import java.util.*;
import java.util.concurrent.*;
import java.util.function.Consumer;

@Component
public class StompPrintClient {

    private static final Logger log = LoggerFactory.getLogger(StompPrintClient.class);
    private static final String PRINT_JOBS_TOPIC = "/topic/print-jobs";

    private final PrintRenderer printRenderer;
    private final RestTemplate restTemplate = new RestTemplate();
    private final ObjectMapper objectMapper = new ObjectMapper();
    private ScheduledExecutorService scheduler = Executors.newScheduledThreadPool(2);

    // Bounded LinkedHashMap keySet for deduplicating jobIds
    private final Map<String, Boolean> processedJobs = Collections.synchronizedMap(new LinkedHashMap<>() {
        @Override
        protected boolean removeEldestEntry(Map.Entry<String, Boolean> eldest) {
            return size() > 200;
        }
    });

    private AgentConfig config;
    private WebSocketStompClient stompClient;
    private volatile StompSession activeSession;
    private volatile boolean running = false;
    private volatile String lastError = "";
    private Consumer<Boolean> statusListener = connected -> {};

    public StompPrintClient(PrintRenderer printRenderer) {
        this.printRenderer = printRenderer;
    }

    public void start(AgentConfig config, Consumer<Boolean> statusListener) {
        this.config = config;
        this.statusListener = statusListener != null ? statusListener : connected -> {};
        this.running = true;

        if (this.scheduler.isShutdown()) {
            this.scheduler = Executors.newScheduledThreadPool(2);
        }

        List<Transport> transports = List.of(
                new WebSocketTransport(new StandardWebSocketClient()),
                new RestTemplateXhrTransport(restTemplate)
        );
        this.stompClient = new WebSocketStompClient(new SockJsClient(transports));
        this.stompClient.setMessageConverter(new MappingJackson2MessageConverter());

        if (config.isConfigured()) {
            scheduler.execute(this::connectWithRetry);
            scheduler.scheduleAtFixedRate(this::pushPrintersSafely, 1, config.getHeartbeatSeconds(), TimeUnit.SECONDS);
        } else {
            this.statusListener.accept(false);
        }
    }

    public synchronized void restart(AgentConfig newConfig) {
        stop();
        start(newConfig, this.statusListener);
    }

    public void pushPrintersNow() {
        scheduler.execute(this::pushPrintersSafely);
    }

    public boolean isConnected() {
        StompSession session = activeSession;
        return session != null && session.isConnected();
    }

    public String getLastError() {
        return lastError;
    }

    public void stop() {
        running = false;
        StompSession session = activeSession;
        if (session != null && session.isConnected()) {
            try {
                session.disconnect();
            } catch (Exception ignored) {
            }
        }
        scheduler.shutdownNow();
    }

    private void pushPrintersSafely() {
        if (!running || config == null || config.getServerUrl().isBlank()) return;
        try {
            List<String> printers = printRenderer.getInstalledPrinters();
            Set<String> installedLower = new HashSet<>();
            for (String p : printers) {
                installedLower.add(p.toLowerCase(Locale.ROOT));
            }
            List<Map<String, Object>> managedPayload = new ArrayList<>();
            for (AgentConfig.ManagedPrinterConfig mp : config.getManagedPrinters()) {
                if (!mp.enabled() || mp.windowsPrinterName().isBlank()) continue;
                Map<String, Object> item = new LinkedHashMap<>();
                item.put("printerId", mp.printerId());
                item.put("name", mp.windowsPrinterName());
                item.put("paperSize", mp.paperSize());
                item.put("role", mp.role());
                item.put("stationCode", mp.stationCode());
                item.put("stationName", mp.stationName());
                item.put("online", installedLower.contains(mp.windowsPrinterName().toLowerCase(Locale.ROOT)));
                managedPayload.add(item);
            }
            HttpHeaders headers = new HttpHeaders();
            headers.setContentType(MediaType.APPLICATION_JSON);
            headers.set("X-Print-Agent-Key", config.getPrintAgentKey());
            Map<String, Object> body = Map.of(
                    "agentId", config.getAgentId(),
                    "printers", printers,
                    "managedPrinters", managedPayload
            );
            HttpEntity<Map<String, Object>> entity = new HttpEntity<>(body, headers);
            restTemplate.postForEntity(config.getServerUrl() + "/api/print-agent/printers", entity, Void.class);
            lastError = "";
            statusListener.accept(isConnected());
            log.debug("Synced {} printers ({} managed) to backend", printers.size(), managedPayload.size());
        } catch (Exception e) {
            lastError = toFriendlyError(e);
            statusListener.accept(isConnected());
            log.warn("Failed to sync printers to {}: {}", config.getServerUrl(), e.getMessage());
        }
    }

    public record StationOption(String code, String name) {}

    public List<StationOption> fetchStations(String serverUrl, String agentKey) {
        if (serverUrl == null || serverUrl.isBlank() || agentKey == null || agentKey.isBlank()) {
            return List.of();
        }
        try {
            String base = serverUrl.trim().replaceAll("/+$", "");
            HttpHeaders headers = new HttpHeaders();
            headers.set("X-Print-Agent-Key", agentKey.trim());
            HttpEntity<Void> entity = new HttpEntity<>(headers);
            var response = restTemplate.exchange(
                    base + "/api/print-agent/stations",
                    org.springframework.http.HttpMethod.GET,
                    entity,
                    String.class
            );
            if (response.getBody() == null) return List.of();
            JsonNode root = objectMapper.readTree(response.getBody());
            JsonNode data = root.path("data");
            if (!data.isArray()) return List.of();
            List<StationOption> result = new ArrayList<>();
            for (JsonNode node : data) {
                String code = node.path("code").asText("");
                String name = node.path("name").asText("");
                if (!code.isBlank() || !name.isBlank()) {
                    result.add(new StationOption(code, name));
                }
            }
            return result;
        } catch (Exception e) {
            log.debug("Could not fetch stations from {}: {}", serverUrl, e.getMessage());
            return List.of();
        }
    }

    private String toFriendlyError(Exception e) {
        String msg = e.getMessage() != null ? e.getMessage() : "";
        if (msg.contains("401")) {
            return "Sai Print Agent Key (hoặc server chưa cấu hình Key).";
        }
        if (msg.contains("403")) {
            return "Không có quyền kết nối tới server (403).";
        }
        if (msg.contains("404")) {
            return "Không tìm thấy địa chỉ API trên server (404). Kiểm tra lại Server URL.";
        }
        if (msg.contains("502") || msg.contains("503")) {
            return "Server đang khởi động lại hoặc tạm gián đoạn. Vui lòng đợi vài giây.";
        }
        if (msg.contains("SSL") || msg.contains("PKIX") || msg.contains("certificate")) {
            return "Lỗi chứng chỉ bảo mật HTTPS. Vui lòng kiểm tra lại đường dẫn https://.";
        }
        return "Không kết nối được tới server (" + config.getServerUrl() + "). Kiểm tra lại Server URL hoặc mạng Internet.";
    }

    private void connectWithRetry() {
        if (!running || config == null || config.getServerUrl().isBlank()) return;
        if (isConnected()) return;

        String wsUrl = config.getServerUrl() + "/ws";
        StompHeaders connectHeaders = new StompHeaders();
        connectHeaders.add("X-Print-Agent-Key", config.getPrintAgentKey());

        try {
            log.info("Connecting to STOMP endpoint {}", wsUrl);
            stompClient.connectAsync(wsUrl, new WebSocketHttpHeaders(), connectHeaders, new StompSessionHandlerAdapter() {
                @Override
                public void afterConnected(StompSession session, StompHeaders connectedHeaders) {
                    activeSession = session;
                    lastError = "";
                    statusListener.accept(true);
                    log.info("Connected to STOMP as Print Agent");
                    session.subscribe(PRINT_JOBS_TOPIC, new StompFrameHandler() {
                        @Override
                        public Type getPayloadType(StompHeaders headers) {
                            return PrintJobEvent.class;
                        }

                        @Override
                        public void handleFrame(StompHeaders headers, Object payload) {
                            if (payload instanceof PrintJobEvent job) {
                                handlePrintJob(job);
                            }
                        }
                    });
                    pushPrintersNow();
                }

                @Override
                public void handleTransportError(StompSession session, Throwable exception) {
                    log.warn("STOMP transport error: {}", exception.getMessage());
                    activeSession = null;
                    statusListener.accept(false);
                    scheduleReconnect();
                }

                @Override
                public void handleException(StompSession session, StompCommand command, StompHeaders headers, byte[] payload, Throwable exception) {
                    log.error("STOMP frame exception: {}", exception.getMessage(), exception);
                }
            });
        } catch (Exception e) {
            log.warn("STOMP connect failed: {}", e.getMessage());
            statusListener.accept(false);
            scheduleReconnect();
        }
    }

    private void scheduleReconnect() {
        if (!running) return;
        scheduler.schedule(this::connectWithRetry, 3, TimeUnit.SECONDS);
    }

    private void handlePrintJob(PrintJobEvent job) {
        if (job.getJobId() != null && processedJobs.putIfAbsent(job.getJobId(), Boolean.TRUE) != null) {
            log.debug("Skipping duplicate print job {}", job.getJobId());
            return;
        }
        try {
            printRenderer.print(job, config);
        } catch (Exception e) {
            log.error("Failed to print job {}: {}", job.getJobId(), e.getMessage(), e);
        }
    }
}
