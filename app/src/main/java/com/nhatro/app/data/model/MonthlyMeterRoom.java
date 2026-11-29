package com.nhatro.app.data.model;

import com.google.gson.annotations.SerializedName;
import java.io.Serializable;

public class MonthlyMeterRoom implements Serializable {
    @SerializedName("room_id") private Long roomId;
    @SerializedName("room_code") private String roomCode;
    @SerializedName("month") private Integer month;
    @SerializedName("year") private Integer year;
    @SerializedName("has_invoice") private boolean hasInvoice;
    @SerializedName("invoice_id") private Long invoiceId;
    @SerializedName("is_complete") private boolean complete;
    @SerializedName("electric") private MeterValue electric;
    @SerializedName("water") private MeterValue water;

    public Long getRoomId() { return roomId; }
    public void setRoomId(Long roomId) { this.roomId = roomId; }
    public String getRoomCode() { return roomCode != null ? roomCode : ""; }
    public void setRoomCode(String roomCode) { this.roomCode = roomCode; }
    public int getMonth() { return month != null ? month : 1; }
    public void setMonth(Integer month) { this.month = month; }
    public int getYear() { return year != null ? year : 2024; }
    public void setYear(Integer year) { this.year = year; }
    public boolean hasInvoice() { return hasInvoice; }
    public void setHasInvoice(boolean hasInvoice) { this.hasInvoice = hasInvoice; }
    public Long getInvoiceId() { return invoiceId; }
    public void setInvoiceId(Long invoiceId) { this.invoiceId = invoiceId; }
    public boolean isComplete() { return complete; }
    public void setComplete(boolean complete) { this.complete = complete; }
    public MeterValue getElectric() { return electric; }
    public void setElectric(MeterValue electric) { this.electric = electric; }
    public MeterValue getWater() { return water; }
    public void setWater(MeterValue water) { this.water = water; }

    public static class MeterValue implements Serializable {
        @SerializedName("service_id") private Long serviceId;
        @SerializedName("service_name") private String serviceName;
        @SerializedName("unit") private String unit;
        @SerializedName("unit_price") private Long unitPrice;
        @SerializedName("reading_id") private Long readingId;
        @SerializedName("old_value") private Double oldValue;
        @SerializedName("new_value") private Double newValue;
        @SerializedName("is_saved") private boolean saved;

        public Long getServiceId() { return serviceId; }
        public void setServiceId(Long serviceId) { this.serviceId = serviceId; }
        public String getServiceName() { return serviceName != null ? serviceName : ""; }
        public void setServiceName(String serviceName) { this.serviceName = serviceName; }
        public String getUnit() { return unit != null ? unit : ""; }
        public void setUnit(String unit) { this.unit = unit; }
        public long getUnitPrice() { return unitPrice != null ? unitPrice : 0L; }
        public void setUnitPrice(Long unitPrice) { this.unitPrice = unitPrice; }
        public Long getReadingId() { return readingId; }
        public void setReadingId(Long readingId) { this.readingId = readingId; }
        public double getOldValue() { return oldValue != null ? oldValue : 0.0; }
        public void setOldValue(Double oldValue) { this.oldValue = oldValue; }
        public Double getNewValue() { return newValue; }
        public void setNewValue(Double newValue) { this.newValue = newValue; }
        public boolean isSaved() { return saved; }
        public void setSaved(boolean saved) { this.saved = saved; }
    }
}
