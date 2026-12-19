package com.roms.printagent;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.boot.CommandLineRunner;
import org.springframework.boot.autoconfigure.SpringBootApplication;
import org.springframework.boot.builder.SpringApplicationBuilder;

import javax.swing.*;
import javax.swing.border.EmptyBorder;
import java.awt.*;
import java.awt.event.MouseAdapter;
import java.awt.event.MouseEvent;
import java.awt.event.WindowAdapter;
import java.awt.event.WindowEvent;
import java.awt.image.BufferedImage;
import java.io.File;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Set;

@SpringBootApplication
public class RomsPrintAgentApp implements CommandLineRunner {

    private static final Logger log = LoggerFactory.getLogger(RomsPrintAgentApp.class);

    private final StompPrintClient stompPrintClient;
    private final PrintRenderer printRenderer;

    private AgentConfig currentConfig;
    private TrayIcon trayIcon;
    private MenuItem statusItem;
    private MenuItem serverItem;
    private JFrame settingsFrame;
    private JLabel dialogStatusLabel;

    public RomsPrintAgentApp(StompPrintClient stompPrintClient, PrintRenderer printRenderer) {
        this.stompPrintClient = stompPrintClient;
        this.printRenderer = printRenderer;
    }

    public static void main(String[] args) {
        new SpringApplicationBuilder(RomsPrintAgentApp.class)
                .headless(false)
                .run(args);
    }

    @Override
    public void run(String... args) {
        try {
            UIManager.setLookAndFeel(UIManager.getSystemLookAndFeelClassName());
        } catch (Exception ignored) {
        }

        currentConfig = AgentConfig.load();
        initSystemTray(currentConfig);
        stompPrintClient.start(currentConfig, this::updateConnectionStatus);

        if (!currentConfig.isConfigured()) {
            EventQueue.invokeLater(this::showSettingsWindow);
        }
    }

    private void initSystemTray(AgentConfig config) {
        if (!SystemTray.isSupported()) {
            log.warn("SystemTray is not supported in this environment; running headless.");
            return;
        }

        EventQueue.invokeLater(() -> {
            try {
                PopupMenu popup = new PopupMenu();
                statusItem = new MenuItem("Trạng thái: Đang kết nối...");
                statusItem.setEnabled(false);

                serverItem = new MenuItem("Server: " + config.getServerUrl());
                serverItem.setEnabled(false);

                MenuItem settingsItem = new MenuItem("Cài đặt...");
                settingsItem.addActionListener(e -> showSettingsWindow());

                MenuItem rescanItem = new MenuItem("Quét lại máy in & đồng bộ");
                rescanItem.addActionListener(e -> {
                    stompPrintClient.pushPrintersNow();
                    if (trayIcon != null) {
                        trayIcon.displayMessage("ROMS Print Agent", "Đã gửi danh sách máy in lên server.", TrayIcon.MessageType.INFO);
                    }
                });

                MenuItem openFolderItem = new MenuItem("Mở thư mục cấu hình");
                openFolderItem.addActionListener(e -> {
                    try {
                        File dir = AgentConfig.resolveConfigPath().getParent().toFile();
                        Desktop.getDesktop().open(dir);
                    } catch (Exception ex) {
                        log.warn("Cannot open config folder: {}", ex.getMessage());
                    }
                });

                MenuItem exitItem = new MenuItem("Thoát");
                exitItem.addActionListener(e -> shutdownApp());

                popup.add(statusItem);
                popup.add(serverItem);
                popup.addSeparator();
                popup.add(settingsItem);
                popup.add(rescanItem);
                popup.add(openFolderItem);
                popup.addSeparator();
                popup.add(exitItem);

                trayIcon = new TrayIcon(createTrayImage(false), "ROMS Print Agent (Chưa kết nối)", popup);
                trayIcon.setImageAutoSize(true);
                trayIcon.addMouseListener(new MouseAdapter() {
                    @Override
                    public void mouseClicked(MouseEvent e) {
                        if (e.getButton() == MouseEvent.BUTTON1 && e.getClickCount() >= 2) {
                            showSettingsWindow();
                        }
                    }
                });
                SystemTray.getSystemTray().add(trayIcon);
            } catch (Exception e) {
                log.error("Failed to initialize SystemTray: {}", e.getMessage(), e);
            }
        });
    }

    private void showSettingsWindow() {
        if (settingsFrame != null) {
            settingsFrame.setVisible(true);
            settingsFrame.toFront();
            settingsFrame.requestFocus();
            return;
        }

        settingsFrame = new JFrame("ROMS Print Agent — Cài đặt");
        settingsFrame.setDefaultCloseOperation(WindowConstants.DO_NOTHING_ON_CLOSE);
        settingsFrame.addWindowListener(new WindowAdapter() {
            @Override
            public void windowClosing(WindowEvent e) {
                disposeSettingsWindow();
            }
        });
        settingsFrame.setResizable(false);
        settingsFrame.setIconImage(createTrayImage(stompPrintClient.isConnected()));

        JPanel root = new JPanel(new BorderLayout(12, 12));
        root.setBorder(new EmptyBorder(16, 18, 16, 18));

        // Header status (wrapped HTML so long messages never truncate with ...)
        dialogStatusLabel = new JLabel(formatStatusHtml(stompPrintClient.isConnected(), stompPrintClient.getLastError()));
        dialogStatusLabel.setFont(dialogStatusLabel.getFont().deriveFont(Font.BOLD, 12.5f));
        dialogStatusLabel.setForeground(stompPrintClient.isConnected() ? new Color(22, 163, 74) : new Color(220, 38, 38));
        root.add(dialogStatusLabel, BorderLayout.NORTH);

        // Form fields
        JPanel form = new JPanel(new GridBagLayout());
        GridBagConstraints gbc = new GridBagConstraints();
        gbc.insets = new Insets(5, 4, 5, 4);
        gbc.fill = GridBagConstraints.HORIZONTAL;
        gbc.anchor = GridBagConstraints.WEST;

        JTextField urlField = new JTextField(currentConfig.getServerUrl(), 28);
        JPasswordField keyField = new JPasswordField(currentConfig.getPrintAgentKey(), 28);
        JCheckBox showKeyCheck = new JCheckBox("Hiện Key");
        char defaultEcho = keyField.getEchoChar();
        showKeyCheck.addActionListener(e -> keyField.setEchoChar(showKeyCheck.isSelected() ? (char) 0 : defaultEcho));

        JTextField heartbeatField = new JTextField(String.valueOf(currentConfig.getHeartbeatSeconds()), 8);
        JCheckBox autoStartCheck = new JCheckBox("Khởi động cùng Windows", isAutoStartEnabled());
        autoStartCheck.setEnabled(isWindows());

        gbc.gridx = 0; gbc.gridy = 0; gbc.weightx = 0; gbc.gridwidth = 1;
        form.add(new JLabel("Agent ID:"), gbc);
        gbc.gridx = 1; gbc.weightx = 1; gbc.gridwidth = 2;
        JLabel agentIdLabel = new JLabel(currentConfig.getAgentId());
        agentIdLabel.setFont(agentIdLabel.getFont().deriveFont(Font.BOLD));
        form.add(agentIdLabel, gbc);

        gbc.gridx = 0; gbc.gridy = 1; gbc.weightx = 0; gbc.gridwidth = 1;
        form.add(new JLabel("Server URL:"), gbc);
        gbc.gridx = 1; gbc.weightx = 1; gbc.gridwidth = 2;
        form.add(urlField, gbc);

        gbc.gridx = 0; gbc.gridy = 2; gbc.weightx = 0; gbc.gridwidth = 1;
        form.add(new JLabel("Print Agent Key:"), gbc);
        gbc.gridx = 1; gbc.weightx = 1; gbc.gridwidth = 2;
        form.add(keyField, gbc);

        gbc.gridx = 1; gbc.gridy = 3; gbc.gridwidth = 2;
        form.add(showKeyCheck, gbc);

        gbc.gridx = 0; gbc.gridy = 4; gbc.weightx = 0; gbc.gridwidth = 1;
        form.add(new JLabel("Heartbeat (giây):"), gbc);
        gbc.gridx = 1; gbc.weightx = 1; gbc.gridwidth = 2;
        form.add(heartbeatField, gbc);

        gbc.gridx = 1; gbc.gridy = 5; gbc.gridwidth = 2;
        form.add(autoStartCheck, gbc);

        // Printer management list
        DefaultListModel<AgentConfig.ManagedPrinterConfig> printerModel = new DefaultListModel<>();
        currentConfig.getManagedPrinters().forEach(printerModel::addElement);
        JList<AgentConfig.ManagedPrinterConfig> printerList = new JList<>(printerModel);
        printerList.setSelectionMode(ListSelectionModel.SINGLE_SELECTION);
        printerList.setVisibleRowCount(5);
        printerList.setCellRenderer((list, value, index, isSelected, cellHasFocus) -> {
            Set<String> installed = new HashSet<>(printRenderer.getInstalledPrinters());
            boolean isOnline = installed.stream().anyMatch(p -> p.equalsIgnoreCase(value.windowsPrinterName()));
            String roleText = formatRoleLabel(value);
            String statusText = !value.enabled() ? "Đang tắt" : (isOnline ? "Online" : "Không tìm thấy");
            JLabel lbl = new JLabel(String.format(" %s  |  Khổ %s  |  %s  [%s]",
                    value.windowsPrinterName(), value.paperSize(), roleText, statusText));
            lbl.setOpaque(true);
            lbl.setBorder(new EmptyBorder(5, 6, 5, 6));
            if (isSelected) {
                lbl.setBackground(list.getSelectionBackground());
                lbl.setForeground(list.getSelectionForeground());
            } else {
                lbl.setBackground(list.getBackground());
                lbl.setForeground(value.enabled() && isOnline ? list.getForeground() : Color.GRAY);
            }
            return lbl;
        });

        JScrollPane listScroll = new JScrollPane(printerList);
        listScroll.setPreferredSize(new Dimension(480, 130));

        JPanel printerSection = new JPanel(new BorderLayout(6, 6));
        printerSection.setBorder(BorderFactory.createTitledBorder("Quản lý máy in trên máy này"));
        printerSection.add(listScroll, BorderLayout.CENTER);

        JPanel printerActions = new JPanel(new FlowLayout(FlowLayout.LEFT, 6, 0));
        JButton addPrinterBtn = new JButton("+ Thêm máy in");
        JButton editPrinterBtn = new JButton("Sửa");
        JButton testPrinterBtn = new JButton("In thử");
        JButton removePrinterBtn = new JButton("Xóa");

        addPrinterBtn.addActionListener(e -> {
            AgentConfig.ManagedPrinterConfig created = showPrinterEditorDialog(
                    settingsFrame, urlField.getText().trim(), new String(keyField.getPassword()).trim(), null);
            if (created != null) {
                printerModel.addElement(created);
                printerList.setSelectedIndex(printerModel.size() - 1);
            }
        });
        editPrinterBtn.addActionListener(e -> {
            int idx = printerList.getSelectedIndex();
            if (idx < 0) return;
            AgentConfig.ManagedPrinterConfig updatedItem = showPrinterEditorDialog(
                    settingsFrame, urlField.getText().trim(), new String(keyField.getPassword()).trim(), printerModel.get(idx));
            if (updatedItem != null) {
                printerModel.set(idx, updatedItem);
            }
        });
        testPrinterBtn.addActionListener(e -> {
            AgentConfig.ManagedPrinterConfig selected = printerList.getSelectedValue();
            if (selected == null) {
                JOptionPane.showMessageDialog(settingsFrame, "Vui lòng chọn 1 máy in trong danh sách để in thử.", "Chưa chọn máy in", JOptionPane.INFORMATION_MESSAGE);
                return;
            }
            try {
                printRenderer.printTestPage(selected.windowsPrinterName(), selected.paperSize());
                JOptionPane.showMessageDialog(settingsFrame, "Đã gửi lệnh in thử tới '" + selected.windowsPrinterName() + "'.", "Thành công", JOptionPane.INFORMATION_MESSAGE);
            } catch (Exception ex) {
                JOptionPane.showMessageDialog(settingsFrame, "In thử thất bại: " + ex.getMessage(), "Lỗi", JOptionPane.ERROR_MESSAGE);
            }
        });
        removePrinterBtn.addActionListener(e -> {
            int idx = printerList.getSelectedIndex();
            if (idx >= 0) printerModel.remove(idx);
        });

        printerActions.add(addPrinterBtn);
        printerActions.add(editPrinterBtn);
        printerActions.add(testPrinterBtn);
        printerActions.add(removePrinterBtn);
        printerSection.add(printerActions, BorderLayout.SOUTH);

        JPanel centerPanel = new JPanel(new BorderLayout(0, 10));
        centerPanel.add(form, BorderLayout.NORTH);
        centerPanel.add(printerSection, BorderLayout.CENTER);
        root.add(centerPanel, BorderLayout.CENTER);

        // Action buttons
        JPanel buttons = new JPanel(new FlowLayout(FlowLayout.RIGHT, 8, 0));
        JButton refreshPrintersBtn = new JButton("Quét lại máy in");
        refreshPrintersBtn.addActionListener(e -> printerList.repaint());

        JButton hideBtn = new JButton("Ẩn xuống khay");
        hideBtn.addActionListener(e -> disposeSettingsWindow());

        JButton exitBtn = new JButton("Thoát hẳn");
        exitBtn.addActionListener(e -> shutdownApp());

        JButton saveBtn = new JButton("Lưu & Kết nối");
        saveBtn.addActionListener(e -> {
            String url = urlField.getText().trim();
            String key = new String(keyField.getPassword()).trim();
            int hb = 30;
            try {
                hb = Integer.parseInt(heartbeatField.getText().trim());
            } catch (NumberFormatException ignored) {
            }
            if (url.isBlank() || key.isBlank()) {
                JOptionPane.showMessageDialog(settingsFrame, "Vui lòng nhập đầy đủ Server URL và Print Agent Key.", "Thiếu thông tin", JOptionPane.WARNING_MESSAGE);
                return;
            }
            List<AgentConfig.ManagedPrinterConfig> managed = new ArrayList<>();
            for (int i = 0; i < printerModel.size(); i++) {
                managed.add(printerModel.get(i));
            }
            AgentConfig updated = new AgentConfig(
                    url,
                    key,
                    hb,
                    currentConfig.getAgentId(),
                    managed
            );
            try {
                AgentConfig.save(updated);
                if (isWindows()) {
                    setAutoStartEnabled(autoStartCheck.isSelected());
                }
                currentConfig = updated;
                if (serverItem != null) {
                    serverItem.setLabel("Server: " + updated.getServerUrl());
                }
                stompPrintClient.restart(updated);
                if (dialogStatusLabel != null) {
                    dialogStatusLabel.setText("<html><body style='width:390px'>Trạng thái: Đang lưu cấu hình và kết nối lại...</body></html>");
                    dialogStatusLabel.setForeground(new Color(37, 99, 235));
                }
                if (trayIcon != null) {
                    trayIcon.displayMessage("ROMS Print Agent", "Đã lưu cấu hình và đang kết nối lại...", TrayIcon.MessageType.INFO);
                }
            } catch (Exception ex) {
                JOptionPane.showMessageDialog(settingsFrame, "Không thể lưu cấu hình: " + ex.getMessage(), "Lỗi", JOptionPane.ERROR_MESSAGE);
            }
        });

        buttons.add(refreshPrintersBtn);
        buttons.add(exitBtn);
        buttons.add(hideBtn);
        buttons.add(saveBtn);
        root.add(buttons, BorderLayout.SOUTH);

        settingsFrame.setContentPane(root);
        settingsFrame.pack();
        settingsFrame.setLocationRelativeTo(null);
        settingsFrame.setVisible(true);
    }

    private void disposeSettingsWindow() {
        if (settingsFrame != null) {
            settingsFrame.dispose();
            settingsFrame = null;
        }
        dialogStatusLabel = null;
    }

    private String formatRoleLabel(AgentConfig.ManagedPrinterConfig cfg) {
        return switch (cfg.role()) {
            case AgentConfig.ROLE_CASHIER -> "Hóa đơn & Tạm tính";
            case AgentConfig.ROLE_KITCHEN_ORDER -> "Order bếp (chung)";
            case AgentConfig.ROLE_KITCHEN_READY -> "Ra món (chung)";
            case AgentConfig.ROLE_STATION -> "Trạm: " + (!cfg.stationName().isBlank() ? cfg.stationName() : cfg.stationCode());
            default -> cfg.role();
        };
    }

    private AgentConfig.ManagedPrinterConfig showPrinterEditorDialog(
            JFrame owner,
            String serverUrl,
            String agentKey,
            AgentConfig.ManagedPrinterConfig existing) {
        List<String> installed = printRenderer.getInstalledPrinters();
        if (installed.isEmpty()) {
            JOptionPane.showMessageDialog(owner, "Không tìm thấy máy in nào trên Windows.", "Thông báo", JOptionPane.WARNING_MESSAGE);
            return null;
        }
        JComboBox<String> printerCombo = new JComboBox<>(installed.toArray(new String[0]));
        if (existing != null && !existing.windowsPrinterName().isBlank()) {
            boolean hasExisting = installed.stream().anyMatch(p -> p.equalsIgnoreCase(existing.windowsPrinterName()));
            if (!hasExisting) {
                printerCombo.addItem(existing.windowsPrinterName());
            }
            printerCombo.setSelectedItem(existing.windowsPrinterName());
        }

        JComboBox<String> paperCombo = new JComboBox<>(new String[]{"K80", "K58", "A5"});
        if (existing != null) {
            paperCombo.setSelectedItem(existing.paperSize());
        }

        List<RoleTargetOption> roleOptions = new ArrayList<>();
        roleOptions.add(new RoleTargetOption(AgentConfig.ROLE_CASHIER, "", "", "Hóa đơn & Tạm tính (Thu ngân)"));
        roleOptions.add(new RoleTargetOption(AgentConfig.ROLE_KITCHEN_ORDER, "", "", "Order bếp (chung)"));
        roleOptions.add(new RoleTargetOption(AgentConfig.ROLE_KITCHEN_READY, "", "", "Ra món (chung)"));

        List<StompPrintClient.StationOption> stations = stompPrintClient.fetchStations(serverUrl, agentKey);
        for (StompPrintClient.StationOption st : stations) {
            roleOptions.add(new RoleTargetOption(AgentConfig.ROLE_STATION, st.code(), st.name(), "Trạm bếp: " + st.name()));
        }
        if (existing != null && AgentConfig.ROLE_STATION.equals(existing.role())) {
            boolean alreadyInList = roleOptions.stream().anyMatch(o ->
                    AgentConfig.ROLE_STATION.equals(o.role())
                            && o.stationCode().equalsIgnoreCase(existing.stationCode()));
            if (!alreadyInList) {
                String labelName = !existing.stationName().isBlank() ? existing.stationName() : existing.stationCode();
                roleOptions.add(new RoleTargetOption(AgentConfig.ROLE_STATION, existing.stationCode(), existing.stationName(), "Trạm bếp: " + labelName));
            }
        }

        JComboBox<RoleTargetOption> roleCombo = new JComboBox<>(roleOptions.toArray(new RoleTargetOption[0]));
        if (existing != null) {
            for (RoleTargetOption opt : roleOptions) {
                if (AgentConfig.ROLE_STATION.equals(existing.role()) && AgentConfig.ROLE_STATION.equals(opt.role())) {
                    if (opt.stationCode().equalsIgnoreCase(existing.stationCode())
                            || opt.stationName().equalsIgnoreCase(existing.stationName())) {
                        roleCombo.setSelectedItem(opt);
                        break;
                    }
                } else if (opt.role().equals(existing.role())) {
                    roleCombo.setSelectedItem(opt);
                    break;
                }
            }
        }

        JCheckBox enabledCheck = new JCheckBox("Đang bật", existing == null || existing.enabled());

        JPanel panel = new JPanel(new GridLayout(4, 2, 8, 8));
        panel.add(new JLabel("Máy in Windows:"));
        panel.add(printerCombo);
        panel.add(new JLabel("Khổ giấy:"));
        panel.add(paperCombo);
        panel.add(new JLabel("Dùng cho:"));
        panel.add(roleCombo);
        panel.add(new JLabel("Trạng thái:"));
        panel.add(enabledCheck);

        int res = JOptionPane.showConfirmDialog(
                owner,
                panel,
                existing == null ? "Thêm máy in" : "Chỉnh sửa máy in",
                JOptionPane.OK_CANCEL_OPTION,
                JOptionPane.PLAIN_MESSAGE
        );
        if (res != JOptionPane.OK_OPTION) {
            return null;
        }
        RoleTargetOption chosenRole = (RoleTargetOption) roleCombo.getSelectedItem();
        return new AgentConfig.ManagedPrinterConfig(
                existing != null ? existing.printerId() : null,
                (String) printerCombo.getSelectedItem(),
                (String) paperCombo.getSelectedItem(),
                chosenRole != null ? chosenRole.role() : AgentConfig.ROLE_CASHIER,
                chosenRole != null ? chosenRole.stationCode() : "",
                chosenRole != null ? chosenRole.stationName() : "",
                enabledCheck.isSelected()
        );
    }

    private record RoleTargetOption(String role, String stationCode, String stationName, String label) {
        @Override
        public String toString() {
            return label;
        }
    }

    private void shutdownApp() {
        stompPrintClient.stop();
        if (trayIcon != null) {
            SystemTray.getSystemTray().remove(trayIcon);
        }
        System.exit(0);
    }

    private boolean isWindows() {
        return System.getProperty("os.name", "").toLowerCase().contains("win");
    }

    private boolean isAutoStartEnabled() {
        if (!isWindows()) return false;
        try {
            Process p = new ProcessBuilder(
                    "reg", "query", "HKCU\\Software\\Microsoft\\Windows\\CurrentVersion\\Run", "/v", "ROMSPrintAgent"
            ).redirectErrorStream(true).start();
            return p.waitFor() == 0;
        } catch (Exception e) {
            return false;
        }
    }

    private void setAutoStartEnabled(boolean enabled) {
        try {
            if (enabled) {
                String exePath = ProcessHandle.current().info().command().orElse("");
                if (exePath.isBlank()) return;
                String value = "\"" + exePath + "\"";
                new ProcessBuilder(
                        "reg", "add", "HKCU\\Software\\Microsoft\\Windows\\CurrentVersion\\Run",
                        "/v", "ROMSPrintAgent", "/t", "REG_SZ", "/d", value, "/f"
                ).redirectErrorStream(true).start().waitFor();
            } else {
                new ProcessBuilder(
                        "reg", "delete", "HKCU\\Software\\Microsoft\\Windows\\CurrentVersion\\Run",
                        "/v", "ROMSPrintAgent", "/f"
                ).redirectErrorStream(true).start().waitFor();
            }
        } catch (Exception e) {
            log.warn("Failed to update Windows startup setting: {}", e.getMessage());
        }
    }

    private void updateConnectionStatus(boolean connected) {
        EventQueue.invokeLater(() -> {
            if (trayIcon != null && statusItem != null) {
                statusItem.setLabel(connected ? "Trạng thái: Đã kết nối (Online)" : "Trạng thái: Mất kết nối (Offline)");
                trayIcon.setToolTip(connected ? "ROMS Print Agent — Online" : "ROMS Print Agent — Offline");
                trayIcon.setImage(createTrayImage(connected));
            }
            if (dialogStatusLabel != null) {
                dialogStatusLabel.setText(formatStatusHtml(connected, stompPrintClient.getLastError()));
                dialogStatusLabel.setForeground(connected ? new Color(22, 163, 74) : new Color(220, 38, 38));
                if (settingsFrame != null && settingsFrame.isVisible()) {
                    settingsFrame.pack();
                }
            }
        });
    }

    private String formatStatusHtml(boolean connected, String err) {
        String base = connected ? "Trạng thái: Đã kết nối (Online)" : "Trạng thái: Chưa kết nối (Offline)";
        if (err == null || err.isBlank()) {
            return "<html><body style='width: 390px'>" + base + "</body></html>";
        }
        String safeErr = err.replace("&", "&amp;").replace("<", "&lt;").replace(">", "&gt;");
        return "<html><body style='width: 390px'>" + base + "<br/><span style='font-weight:normal'>" + safeErr + "</span></body></html>";
    }

    private Image createTrayImage(boolean connected) {
        int size = 16;
        BufferedImage img = new BufferedImage(size, size, BufferedImage.TYPE_INT_ARGB);
        Graphics2D g = img.createGraphics();
        g.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON);

        // Navy rounded background
        g.setColor(new Color(15, 23, 42));
        g.fillRoundRect(0, 0, size, size, 4, 4);

        // White printer glyph
        g.setColor(Color.WHITE);
        g.fillRect(4, 2, 8, 3);
        g.fillRoundRect(2, 5, 12, 6, 2, 2);
        g.setColor(new Color(56, 189, 248));
        g.fillRect(4, 9, 8, 5);

        // Status dot (green if connected, red if offline)
        g.setColor(connected ? new Color(34, 197, 94) : new Color(239, 68, 68));
        g.fillOval(10, 10, 5, 5);
        g.dispose();
        return img;
    }
}
