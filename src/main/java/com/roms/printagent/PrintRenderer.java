package com.roms.printagent;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Component;

import javax.print.PrintService;
import javax.print.PrintServiceLookup;
import java.awt.*;
import java.awt.print.*;
import java.math.BigDecimal;
import java.text.NumberFormat;
import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.Locale;

@Component
public class PrintRenderer {

    private static final Logger log = LoggerFactory.getLogger(PrintRenderer.class);
    private static final NumberFormat VND_FORMAT = NumberFormat.getInstance(Locale.forLanguageTag("vi-VN"));
    private static final DateTimeFormatter PRINTED_AT_FORMAT = DateTimeFormatter.ofPattern("HH:mm dd/MM/yyyy");

    public List<String> getInstalledPrinters() {
        PrintService[] services = PrintServiceLookup.lookupPrintServices(null, null);
        return Arrays.stream(services)
                .map(PrintService::getName)
                .sorted(String.CASE_INSENSITIVE_ORDER)
                .toList();
    }

    public void print(PrintJobEvent job) throws PrinterException {
        print(job, null);
    }

    public void print(PrintJobEvent job, AgentConfig config) throws PrinterException {
        if (config != null && job.getTargetAgentId() != null && !job.getTargetAgentId().isBlank()
                && !job.getTargetAgentId().trim().equalsIgnoreCase(config.getAgentId())) {
            log.debug("Skipping job {} ({}): targetAgentId '{}' != '{}'",
                    job.getJobId(), job.getType(), job.getTargetAgentId(), config.getAgentId());
            return;
        }

        AgentConfig.ManagedPrinterConfig matchedConfig = resolveManagedPrinter(job, config);
        String targetPrinterName = matchedConfig != null
                ? matchedConfig.windowsPrinterName()
                : (job.getPrinterName() != null && !job.getPrinterName().isBlank() ? job.getPrinterName().trim() : null);

        if (targetPrinterName == null || targetPrinterName.isBlank()) {
            log.debug("Job {} ({}) skipped: no matching printer configured on agent '{}'",
                    job.getJobId(), job.getType(), config != null ? config.getAgentId() : "none");
            return;
        }

        PrintService targetService = resolvePrintService(targetPrinterName);
        if (targetService == null) {
            log.info("Skipping print job {} ({}): printer '{}' not found on this PC", job.getJobId(), job.getType(), targetPrinterName);
            return;
        }

        String paperCode = matchedConfig != null
                ? matchedConfig.paperSize()
                : resolveTargetPaperCode(job);
        printJobToService(job, targetService, paperCode);
        log.info("Printed job {} ({}) to {} ({})", job.getJobId(), job.getType(), targetService.getName(), paperCode);
    }

    public void printTestPage(String windowsPrinterName, String paperSize) throws PrinterException {
        PrintService targetService = resolvePrintService(windowsPrinterName);
        if (targetService == null) {
            throw new PrinterException("Không tìm thấy máy in '" + windowsPrinterName + "' trên Windows.");
        }
        PrintJobEvent testJob = new PrintJobEvent();
        testJob.setJobId("TEST-" + System.currentTimeMillis());
        testJob.setType(PrintJobEvent.JobType.KITCHEN_ORDER);
        testJob.setTableCode("TEST PRINT");
        testJob.setOrderId(0L);
        testJob.setOrderCreatedAt(LocalDateTime.now().format(PRINTED_AT_FORMAT));
        PrintJobEvent.PrintJobItemDto item = new PrintJobEvent.PrintJobItemDto();
        item.setItemName("Máy in: " + windowsPrinterName);
        item.setQuantity(1);
        item.setNote("Khổ giấy: " + (paperSize != null ? paperSize : "K80") + " — Kết nối OK");
        testJob.setItems(List.of(item));
        printJobToService(testJob, targetService, paperSize != null ? paperSize : "K80");
    }

    private void printJobToService(PrintJobEvent job, PrintService targetService, String paperCode) throws PrinterException {
        boolean is58mm = "58MM".equals(paperCode) || "K58".equals(paperCode);
        boolean isA5 = "A5".equals(paperCode);
        double widthPt = isA5 ? 420.0 : is58mm ? 156.0 : 212.0;
        double margin = isA5 ? 24.0 : is58mm ? 8.0 : 10.0;

        ReceiptPrintable printable = new ReceiptPrintable(job, widthPt, margin, is58mm, isA5);
        int totalHeight = Math.max(200, printable.calculateHeight((int) widthPt) + 24);

        PrinterJob printerJob = PrinterJob.getPrinterJob();
        printerJob.setPrintService(targetService);
        printerJob.setJobName("ROMS-" + (job.getType() != null ? job.getType().name() : "PRINT"));

        PageFormat pageFormat = printerJob.defaultPage();
        Paper paper = new Paper();
        paper.setSize(widthPt, totalHeight);
        paper.setImageableArea(0, 0, widthPt, totalHeight);
        pageFormat.setPaper(paper);

        Book book = new Book();
        book.append(printable, pageFormat);
        printerJob.setPageable(book);
        printerJob.print();
    }

    private AgentConfig.ManagedPrinterConfig resolveManagedPrinter(PrintJobEvent job, AgentConfig config) {
        if (config == null || job.getType() == null || config.getManagedPrinters().isEmpty()) {
            return null;
        }
        List<AgentConfig.ManagedPrinterConfig> enabled = config.getManagedPrinters().stream()
                .filter(AgentConfig.ManagedPrinterConfig::enabled)
                .filter(p -> !p.windowsPrinterName().isBlank())
                .toList();

        if (job.getType() == PrintJobEvent.JobType.BILL || job.getType() == PrintJobEvent.JobType.PROFORMA) {
            return enabled.stream()
                    .filter(p -> AgentConfig.ROLE_CASHIER.equals(p.role()))
                    .findFirst()
                    .orElse(null);
        }

        // KITCHEN_ORDER or KITCHEN_READY: 1) match specific station if job has stationCode/stationName
        String stCode = job.getStationCode() != null ? job.getStationCode().trim() : "";
        String stName = job.getStationName() != null ? job.getStationName().trim() : "";
        if (!stCode.isEmpty() || !stName.isEmpty()) {
            AgentConfig.ManagedPrinterConfig stationMatch = enabled.stream()
                    .filter(p -> AgentConfig.ROLE_STATION.equals(p.role()))
                    .filter(p -> (!stCode.isEmpty() && stCode.equalsIgnoreCase(p.stationCode()))
                            || (!stName.isEmpty() && stName.equalsIgnoreCase(p.stationName())))
                    .findFirst()
                    .orElse(null);
            if (stationMatch != null) {
                return stationMatch;
            }
        }

        // 2) match general KITCHEN_ORDER or KITCHEN_READY role
        String targetRole = job.getType().name();
        return enabled.stream()
                .filter(p -> targetRole.equals(p.role()))
                .findFirst()
                .orElse(null);
    }

    private String resolveTargetPaperCode(PrintJobEvent job) {
        return (job.getPaperSize() != null && !job.getPaperSize().isBlank())
                ? job.getPaperSize().trim().toUpperCase(Locale.ROOT)
                : "K80";
    }

    private PrintService resolvePrintService(String printerName) {
        if (printerName == null || printerName.isBlank()) {
            return null;
        }
        PrintService[] services = PrintServiceLookup.lookupPrintServices(null, null);
        for (PrintService service : services) {
            if (service.getName().equalsIgnoreCase(printerName.trim())) {
                return service;
            }
        }
        return null;
    }

    private static String formatMoney(BigDecimal value) {
        if (value == null) return "0đ";
        return VND_FORMAT.format(value.longValue()) + "đ";
    }

    private static String formatPrice(BigDecimal value) {
        if (value == null) return "0";
        return VND_FORMAT.format(value.longValue());
    }

    private static String safe(String s) {
        return s == null ? "" : s;
    }

    private static class ReceiptPrintable implements Printable {
        private final PrintJobEvent job;
        private final double widthPt;
        private final double margin;
        private final boolean is58mm;
        private final boolean isA5;

        ReceiptPrintable(PrintJobEvent job, double widthPt, double margin, boolean is58mm, boolean isA5) {
            this.job = job;
            this.widthPt = widthPt;
            this.margin = margin;
            this.is58mm = is58mm;
            this.isA5 = isA5;
        }

        int calculateHeight(int pageWidth) {
            Graphics2D dummy = new java.awt.image.BufferedImage(1, 1, java.awt.image.BufferedImage.TYPE_INT_RGB).createGraphics();
            int height = render(dummy, pageWidth, false);
            dummy.dispose();
            return height;
        }

        @Override
        public int print(Graphics graphics, PageFormat pageFormat, int pageIndex) {
            if (pageIndex > 0) return NO_SUCH_PAGE;
            Graphics2D g2d = (Graphics2D) graphics;
            g2d.translate(pageFormat.getImageableX(), pageFormat.getImageableY());
            render(g2d, (int) widthPt, true);
            return PAGE_EXISTS;
        }

        private int render(Graphics2D g, int pageWidth, boolean draw) {
            int x = (int) margin;
            int contentWidth = pageWidth - (int) (margin * 2);
            int y = 12;

            Font titleFont = new Font(Font.SANS_SERIF, Font.BOLD, isA5 ? 13 : is58mm ? 9 : 10);
            Font boldFont = new Font(Font.SANS_SERIF, Font.BOLD, isA5 ? 10 : is58mm ? 7 : 8);
            Font normalFont = new Font(Font.SANS_SERIF, Font.PLAIN, isA5 ? 10 : is58mm ? 7 : 8);
            Font smallFont = new Font(Font.SANS_SERIF, Font.PLAIN, isA5 ? 9 : is58mm ? 6 : 7);
            Font italicFont = new Font(Font.SANS_SERIF, Font.ITALIC, isA5 ? 9 : is58mm ? 6 : 7);

            if (job.getType() == PrintJobEvent.JobType.KITCHEN_READY || job.getType() == PrintJobEvent.JobType.KITCHEN_ORDER) {
                boolean isOrderTicket = job.getType() == PrintJobEvent.JobType.KITCHEN_ORDER;
                String bannerText = isOrderTicket ? "--- ORDER MỚI VÀO BẾP ---" : "--- ĐÃ XONG ---";
                String footerLabel = isOrderTicket ? "Giờ nhận đơn" : "Giờ hoàn tất";

                y = drawCentered(g, "BÀN: " + safe(job.getTableCode()), titleFont, x, contentWidth, y, draw);
                y = drawCentered(g, "Mã order: #" + (job.getOrderId() != null ? job.getOrderId() : ""), smallFont, x, contentWidth, y, draw);
                if (!safe(job.getOrderCreatedAt()).isBlank()) {
                    y = drawCentered(g, "Đặt lúc: " + job.getOrderCreatedAt(), smallFont, x, contentWidth, y, draw);
                }
                y += 2;
                y = drawCentered(g, bannerText, titleFont, x, contentWidth, y, draw);
                y = drawDashedLine(g, x, contentWidth, y, draw);

                y = drawKeyValue(g, "Tên món", "SL", normalFont, x, contentWidth, y, draw);
                y = drawSolidLine(g, x, contentWidth, y, draw);

                if (job.getItems() != null) {
                    for (PrintJobEvent.PrintJobItemDto item : job.getItems()) {
                        y = drawItemNameWithQty(g, safe(item.getItemName()), "x" + item.getQuantity(), boldFont, x, contentWidth, y, draw);
                        if (!safe(item.getNote()).isBlank()) {
                            y = drawLeft(g, "* Ghi chú: " + item.getNote(), italicFont, x, contentWidth, y, draw);
                        }
                    }
                }
                y = drawDashedLine(g, x, contentWidth, y, draw);
                y = drawCentered(g, footerLabel + ": " + LocalDateTime.now().format(PRINTED_AT_FORMAT), italicFont, x, contentWidth, y, draw);
                return y + 10;
            }

            // BILL / PROFORMA matching FE receiptPrinter.ts
            String storeName = safe(job.getRestaurantName()).isBlank() ? "Nhà hàng ROMS" : job.getRestaurantName();
            y = drawCentered(g, storeName.toUpperCase(Locale.ROOT), titleFont, x, contentWidth, y, draw);
            if (!safe(job.getAddress()).isBlank()) {
                y = drawCentered(g, job.getAddress(), smallFont, x, contentWidth, y, draw);
            }
            if (!safe(job.getPhone()).isBlank()) {
                y = drawCentered(g, "Hotline: " + job.getPhone(), smallFont, x, contentWidth, y, draw);
            }

            y = drawDashedLine(g, x, contentWidth, y, draw);
            String docTitle = job.getType() == PrintJobEvent.JobType.PROFORMA ? "PHIẾU TẠM TÍNH" : "HÓA ĐƠN THANH TOÁN";
            y = drawCentered(g, docTitle, titleFont, x, contentWidth, y, draw);

            y = drawLeft(g, "Bàn: " + safe(job.getTableCode()), boldFont, x, contentWidth, y, draw);
            if (!safe(job.getBillCode()).isBlank()) {
                y = drawLeft(g, "Mã HĐ: " + job.getBillCode(), normalFont, x, contentWidth, y, draw);
            }
            String cashier = safe(job.getCashierName()).isBlank() ? "Thu ngân" : job.getCashierName();
            y = drawLeft(g, "Thu ngân: " + cashier, normalFont, x, contentWidth, y, draw);
            if (!safe(job.getOpenedAt()).isBlank()) {
                y = drawLeft(g, "Thời gian vào: " + job.getOpenedAt(), normalFont, x, contentWidth, y, draw);
            }
            if (!safe(job.getClosedAt()).isBlank()) {
                y = drawLeft(g, "Thời gian ra: " + job.getClosedAt(), normalFont, x, contentWidth, y, draw);
            }

            y = drawDashedLine(g, x, contentWidth, y, draw);
            y = drawReceiptHeader(g, smallFont, x, contentWidth, y, draw);
            y = drawDashedLine(g, x, contentWidth, y, draw);

            if (job.getItems() != null) {
                int idx = 1;
                for (PrintJobEvent.PrintJobItemDto item : job.getItems()) {
                    y = drawReceiptItemRow(
                            g,
                            String.valueOf(idx++),
                            safe(item.getItemName()),
                            String.valueOf(item.getQuantity()),
                            formatPrice(item.getUnitPrice()),
                            formatPrice(item.getSubtotal()),
                            smallFont,
                            x,
                            contentWidth,
                            y,
                            draw
                    );
                }
            }
            y = drawDashedLine(g, x, contentWidth, y, draw);

            if (job.getAmountBeforeDiscount() != null) {
                y = drawKeyValue(g, "Tổng tiền món:", formatMoney(job.getAmountBeforeDiscount()), normalFont, x, contentWidth, y, draw);
            }
            if (job.getDiscountAmount() != null && job.getDiscountAmount().compareTo(BigDecimal.ZERO) > 0) {
                String label = "Khuyến mãi" + (!safe(job.getPromotionCode()).isBlank() ? " (" + job.getPromotionCode() + ")" : "") + ":";
                y = drawKeyValue(g, label, "-" + formatMoney(job.getDiscountAmount()), normalFont, x, contentWidth, y, draw);
            }
            if (job.getSurchargeAmount() != null && job.getSurchargeAmount().compareTo(BigDecimal.ZERO) > 0) {
                String label = "Phụ phí" + (!safe(job.getSurchargeNote()).isBlank() ? " (" + job.getSurchargeNote() + ")" : "") + ":";
                y = drawKeyValue(g, label, "+" + formatMoney(job.getSurchargeAmount()), normalFont, x, contentWidth, y, draw);
            }
            if (job.getTaxRows() != null) {
                for (PrintJobEvent.PrintJobTaxDto tax : job.getTaxRows()) {
                    y = drawKeyValue(g, "Thuế VAT (" + tax.getRate() + "%):", formatMoney(tax.getAmount()), normalFont, x, contentWidth, y, draw);
                }
            }

            y = drawDoubleLine(g, x, contentWidth, y, draw);
            y = drawKeyValue(g, "TỔNG THANH TOÁN:", formatMoney(job.getTotalAmount()), boldFont, x, contentWidth, y, draw);

            if (job.getPayments() != null && !job.getPayments().isEmpty()) {
                for (PrintJobEvent.PrintJobPaymentDto p : job.getPayments()) {
                    String methodName = "CASH".equalsIgnoreCase(p.getMethod()) ? "Tiền mặt" : "Chuyển khoản";
                    y = drawKeyValue(g, "- " + methodName + ":", formatMoney(p.getAmount()), smallFont, x, contentWidth, y, draw);
                }
            }

            y = drawDashedLine(g, x, contentWidth, y, draw);
            if (job.getType() == PrintJobEvent.JobType.PROFORMA) {
                y = drawCentered(g, "(Phiếu tạm tính dùng đối soát trước khi thanh toán)", italicFont, x, contentWidth, y, draw);
            }
            String footerText = safe(job.getReceiptFooter()).isBlank()
                    ? "Cảm ơn Quý khách và Hẹn gặp lại!"
                    : job.getReceiptFooter();
            y = drawCentered(g, footerText, italicFont, x, contentWidth, y, draw);
            return y + 10;
        }

        private int drawReceiptHeader(Graphics2D g, Font font, int x, int width, int y, boolean draw) {
            g.setFont(font);
            FontMetrics fm = g.getFontMetrics();
            int colIdx = x;
            int colName = x + (is58mm ? 10 : 12);
            int colQtyRight = x + (int) (width * 0.56);
            int colPriceRight = x + (int) (width * 0.77);
            int colSubRight = x + width;
            if (draw) {
                g.drawString("#", colIdx, y);
                g.drawString("Món", colName, y);
                g.drawString("SL", colQtyRight - fm.stringWidth("SL"), y);
                g.drawString("Đ.Giá", colPriceRight - fm.stringWidth("Đ.Giá"), y);
                g.drawString("T.Tiền", colSubRight - fm.stringWidth("T.Tiền"), y);
            }
            return y + fm.getHeight();
        }

        private int drawReceiptItemRow(
                Graphics2D g,
                String idx,
                String name,
                String qty,
                String price,
                String sub,
                Font font,
                int x,
                int width,
                int y,
                boolean draw
        ) {
            g.setFont(font);
            FontMetrics fm = g.getFontMetrics();
            int colIdx = x;
            int colName = x + (is58mm ? 10 : 12);
            int colQtyRight = x + (int) (width * 0.56);
            int colPriceRight = x + (int) (width * 0.77);
            int colSubRight = x + width;
            int nameMaxW = Math.max(30, colQtyRight - colName - fm.stringWidth(qty) - 6);

            List<String> lines = wrap(name, fm, nameMaxW);
            if (lines.isEmpty()) lines = List.of("");
            for (int i = 0; i < lines.size(); i++) {
                if (draw) {
                    if (i == 0) {
                        g.drawString(idx, colIdx, y);
                        g.drawString(qty, colQtyRight - fm.stringWidth(qty), y);
                        g.drawString(price, colPriceRight - fm.stringWidth(price), y);
                        g.drawString(sub, colSubRight - fm.stringWidth(sub), y);
                    }
                    g.drawString(lines.get(i), colName, y);
                }
                y += fm.getHeight();
            }
            return y;
        }

        private int drawItemNameWithQty(Graphics2D g, String name, String qty, Font font, int x, int width, int y, boolean draw) {
            g.setFont(font);
            FontMetrics fm = g.getFontMetrics();
            int qtyW = fm.stringWidth(qty) + 6;
            List<String> lines = wrap(name, fm, Math.max(40, width - qtyW));
            if (lines.isEmpty()) lines = List.of("");
            for (int i = 0; i < lines.size(); i++) {
                if (draw) {
                    g.drawString(lines.get(i), x, y);
                    if (i == 0) {
                        g.drawString(qty, x + width - fm.stringWidth(qty), y);
                    }
                }
                y += fm.getHeight();
            }
            return y;
        }

        private int drawCentered(Graphics2D g, String text, Font font, int x, int width, int y, boolean draw) {
            g.setFont(font);
            FontMetrics fm = g.getFontMetrics();
            for (String line : wrap(text, fm, width)) {
                int lineX = x + Math.max(0, (width - fm.stringWidth(line)) / 2);
                if (draw) g.drawString(line, lineX, y);
                y += fm.getHeight();
            }
            return y;
        }

        private int drawLeft(Graphics2D g, String text, Font font, int x, int width, int y, boolean draw) {
            g.setFont(font);
            FontMetrics fm = g.getFontMetrics();
            for (String line : wrap(text, fm, width)) {
                if (draw) g.drawString(line, x, y);
                y += fm.getHeight();
            }
            return y;
        }

        private int drawKeyValue(Graphics2D g, String left, String right, Font font, int x, int width, int y, boolean draw) {
            g.setFont(font);
            FontMetrics fm = g.getFontMetrics();
            int rightW = fm.stringWidth(right);
            int leftMaxW = Math.max(30, width - rightW - 6);
            List<String> leftLines = wrap(left, fm, leftMaxW);
            if (leftLines.isEmpty()) leftLines = List.of("");
            for (int i = 0; i < leftLines.size(); i++) {
                if (draw) {
                    g.drawString(leftLines.get(i), x, y);
                    if (i == 0) {
                        g.drawString(right, x + width - rightW, y);
                    }
                }
                y += fm.getHeight();
            }
            return y;
        }

        private int drawDashedLine(Graphics2D g, int x, int width, int y, boolean draw) {
            if (draw) {
                Stroke old = g.getStroke();
                g.setStroke(new BasicStroke(0.6f, BasicStroke.CAP_BUTT, BasicStroke.JOIN_BEVEL, 0, new float[]{2f}, 0));
                g.drawLine(x, y - 2, x + width, y - 2);
                g.setStroke(old);
            }
            return y + 7;
        }

        private int drawSolidLine(Graphics2D g, int x, int width, int y, boolean draw) {
            if (draw) {
                Stroke old = g.getStroke();
                g.setStroke(new BasicStroke(0.7f));
                g.drawLine(x, y - 2, x + width, y - 2);
                g.setStroke(old);
            }
            return y + 6;
        }

        private int drawDoubleLine(Graphics2D g, int x, int width, int y, boolean draw) {
            if (draw) {
                Stroke old = g.getStroke();
                g.setStroke(new BasicStroke(0.7f));
                g.drawLine(x, y - 3, x + width, y - 3);
                g.drawLine(x, y - 1, x + width, y - 1);
                g.setStroke(old);
            }
            return y + 7;
        }

        private List<String> wrap(String text, FontMetrics fm, int maxWidth) {
            List<String> lines = new ArrayList<>();
            if (text == null || text.isBlank()) return lines;
            String[] words = text.split("\\s+");
            StringBuilder current = new StringBuilder();
            for (String word : words) {
                if (fm.stringWidth(word) > maxWidth) {
                    if (!current.isEmpty()) {
                        lines.add(current.toString());
                        current = new StringBuilder();
                    }
                    StringBuilder chunk = new StringBuilder();
                    for (int i = 0; i < word.length(); i++) {
                        char c = word.charAt(i);
                        if (fm.stringWidth(chunk.toString() + c) <= maxWidth || chunk.isEmpty()) {
                            chunk.append(c);
                        } else {
                            lines.add(chunk.toString());
                            chunk = new StringBuilder().append(c);
                        }
                    }
                    current = chunk;
                    continue;
                }
                String candidate = current.isEmpty() ? word : current + " " + word;
                if (fm.stringWidth(candidate) <= maxWidth) {
                    current = new StringBuilder(candidate);
                } else {
                    if (!current.isEmpty()) lines.add(current.toString());
                    current = new StringBuilder(word);
                }
            }
            if (!current.isEmpty()) lines.add(current.toString());
            return lines;
        }
    }
}
