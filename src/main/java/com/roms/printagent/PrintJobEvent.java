package com.roms.printagent;

import java.math.BigDecimal;
import java.util.List;

public class PrintJobEvent {

    public enum JobType {
        BILL,
        PROFORMA,
        KITCHEN_READY,
        KITCHEN_ORDER
    }

    private String jobId;
    private JobType type;
    private String targetAgentId;
    private String printerName;
    private String paperSize;
    private String stationCode;
    private String stationName;

    private String restaurantName;
    private String address;
    private String phone;
    private String receiptFooter;

    private String tableCode;
    private String billCode;
    private String cashierName;
    private String openedAt;
    private String closedAt;

    private Long orderId;
    private String orderCreatedAt;

    private List<PrintJobItemDto> items;
    private BigDecimal amountBeforeDiscount;
    private BigDecimal discountAmount;
    private String promotionCode;
    private BigDecimal surchargeAmount;
    private String surchargeNote;
    private List<PrintJobTaxDto> taxRows;
    private BigDecimal totalAmount;
    private List<PrintJobPaymentDto> payments;

    public String getJobId() { return jobId; }
    public void setJobId(String jobId) { this.jobId = jobId; }
    public JobType getType() { return type; }
    public void setType(JobType type) { this.type = type; }
    public String getTargetAgentId() { return targetAgentId; }
    public void setTargetAgentId(String targetAgentId) { this.targetAgentId = targetAgentId; }
    public String getPrinterName() { return printerName; }
    public void setPrinterName(String printerName) { this.printerName = printerName; }
    public String getPaperSize() { return paperSize; }
    public void setPaperSize(String paperSize) { this.paperSize = paperSize; }
    public String getStationCode() { return stationCode; }
    public void setStationCode(String stationCode) { this.stationCode = stationCode; }
    public String getStationName() { return stationName; }
    public void setStationName(String stationName) { this.stationName = stationName; }
    public String getRestaurantName() { return restaurantName; }
    public void setRestaurantName(String restaurantName) { this.restaurantName = restaurantName; }
    public String getAddress() { return address; }
    public void setAddress(String address) { this.address = address; }
    public String getPhone() { return phone; }
    public void setPhone(String phone) { this.phone = phone; }
    public String getReceiptFooter() { return receiptFooter; }
    public void setReceiptFooter(String receiptFooter) { this.receiptFooter = receiptFooter; }
    public String getTableCode() { return tableCode; }
    public void setTableCode(String tableCode) { this.tableCode = tableCode; }
    public String getBillCode() { return billCode; }
    public void setBillCode(String billCode) { this.billCode = billCode; }
    public String getCashierName() { return cashierName; }
    public void setCashierName(String cashierName) { this.cashierName = cashierName; }
    public String getOpenedAt() { return openedAt; }
    public void setOpenedAt(String openedAt) { this.openedAt = openedAt; }
    public String getClosedAt() { return closedAt; }
    public void setClosedAt(String closedAt) { this.closedAt = closedAt; }
    public Long getOrderId() { return orderId; }
    public void setOrderId(Long orderId) { this.orderId = orderId; }
    public String getOrderCreatedAt() { return orderCreatedAt; }
    public void setOrderCreatedAt(String orderCreatedAt) { this.orderCreatedAt = orderCreatedAt; }
    public List<PrintJobItemDto> getItems() { return items; }
    public void setItems(List<PrintJobItemDto> items) { this.items = items; }
    public BigDecimal getAmountBeforeDiscount() { return amountBeforeDiscount; }
    public void setAmountBeforeDiscount(BigDecimal amountBeforeDiscount) { this.amountBeforeDiscount = amountBeforeDiscount; }
    public BigDecimal getDiscountAmount() { return discountAmount; }
    public void setDiscountAmount(BigDecimal discountAmount) { this.discountAmount = discountAmount; }
    public String getPromotionCode() { return promotionCode; }
    public void setPromotionCode(String promotionCode) { this.promotionCode = promotionCode; }
    public BigDecimal getSurchargeAmount() { return surchargeAmount; }
    public void setSurchargeAmount(BigDecimal surchargeAmount) { this.surchargeAmount = surchargeAmount; }
    public String getSurchargeNote() { return surchargeNote; }
    public void setSurchargeNote(String surchargeNote) { this.surchargeNote = surchargeNote; }
    public List<PrintJobTaxDto> getTaxRows() { return taxRows; }
    public void setTaxRows(List<PrintJobTaxDto> taxRows) { this.taxRows = taxRows; }
    public BigDecimal getTotalAmount() { return totalAmount; }
    public void setTotalAmount(BigDecimal totalAmount) { this.totalAmount = totalAmount; }
    public List<PrintJobPaymentDto> getPayments() { return payments; }
    public void setPayments(List<PrintJobPaymentDto> payments) { this.payments = payments; }

    public static class PrintJobItemDto {
        private String itemName;
        private Integer quantity;
        private BigDecimal unitPrice;
        private BigDecimal subtotal;
        private String note;

        public String getItemName() { return itemName; }
        public void setItemName(String itemName) { this.itemName = itemName; }
        public Integer getQuantity() { return quantity; }
        public void setQuantity(Integer quantity) { this.quantity = quantity; }
        public BigDecimal getUnitPrice() { return unitPrice; }
        public void setUnitPrice(BigDecimal unitPrice) { this.unitPrice = unitPrice; }
        public BigDecimal getSubtotal() { return subtotal; }
        public void setSubtotal(BigDecimal subtotal) { this.subtotal = subtotal; }
        public String getNote() { return note; }
        public void setNote(String note) { this.note = note; }
    }

    public static class PrintJobTaxDto {
        private BigDecimal rate;
        private BigDecimal amount;

        public BigDecimal getRate() { return rate; }
        public void setRate(BigDecimal rate) { this.rate = rate; }
        public BigDecimal getAmount() { return amount; }
        public void setAmount(BigDecimal amount) { this.amount = amount; }
    }

    public static class PrintJobPaymentDto {
        private String method;
        private BigDecimal amount;

        public String getMethod() { return method; }
        public void setMethod(String method) { this.method = method; }
        public BigDecimal getAmount() { return amount; }
        public void setAmount(BigDecimal amount) { this.amount = amount; }
    }
}
