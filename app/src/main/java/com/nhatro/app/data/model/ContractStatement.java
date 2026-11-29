package com.nhatro.app.data.model;

import java.io.Serializable;
import java.util.List;

public class ContractStatement implements Serializable {
    public Contract contract;
    public String from_month;
    public String to_month;
    public String generated_at;
    public Totals totals;
    public List<Row> rows;
    public static class Totals implements Serializable {
        public double invoiced, paid, remaining, credit;
        public int invoice_count, payment_count;
    }
    public static class Row implements Serializable {
        public String period, status, due_date;
        public Long invoice_id;
        public Double invoiced, paid, remaining, credit;
        public List<PaymentEntry> payments;
    }
    public static class PaymentEntry implements Serializable {
        public Long id;
        public double amount;
        public String method, paid_at, paid_date;
    }
    public static String statusLabel(String status) {
        if ("PAID".equals(status)) return "Đã thanh toán";
        if ("PARTIAL".equals(status)) return "Trả một phần";
        if ("UNPAID".equals(status)) return "Chưa thanh toán";
        return "Chưa lập hóa đơn";
    }
    public static String paymentMethod(String method) {
        return "CASH".equals(method) ? "Tiền mặt" : "TRANSFER".equals(method) ? "Chuyển khoản" : method == null ? "Chưa ghi hình thức" : method;
    }
    public static String monthLabel(String value) {
        return value != null && value.length() == 7 ? value.substring(5) + "/" + value.substring(0,4) : "—";
    }
}
