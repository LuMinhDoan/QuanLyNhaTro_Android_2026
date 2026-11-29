package com.nhatro.app.utils;

import com.nhatro.app.data.model.Contract;
import com.nhatro.app.data.model.ContractStatement;
import com.nhatro.app.data.model.ServiceItem;
import com.nhatro.app.data.model.Tenant;
import java.text.NumberFormat;
import java.text.SimpleDateFormat;
import java.util.Locale;
import java.util.TimeZone;

public final class ContractStatementHtml {
    private ContractStatementHtml() {}
    public static String escape(String value) {
        return value == null ? "" : value.replace("&", "&amp;").replace("<", "&lt;").replace(">", "&gt;").replace("\"", "&quot;").replace("'", "&#39;");
    }
    public static String money(Double value) {
        if (value == null) return "—";
        return NumberFormat.getIntegerInstance(new Locale("vi","VN")).format(value) + " đ";
    }
    public static String date(String value) {
        if (value == null || value.isEmpty()) return "Chưa cập nhật";
        if (value.length() >= 10) return value.substring(8,10)+"/"+value.substring(5,7)+"/"+value.substring(0,4);
        return value;
    }
    private static String text(String value) {return escape(value == null || value.trim().isEmpty() ? "Chưa cập nhật" : value);}
    private static String amount(double value) {return escape(money(value));}
    private static String issued(String value) {
        try {
            SimpleDateFormat input = new SimpleDateFormat("yyyy-MM-dd'T'HH:mm:ss.SSS'Z'",Locale.ROOT);
            input.setTimeZone(TimeZone.getTimeZone("UTC"));
            SimpleDateFormat output = new SimpleDateFormat("dd/MM/yyyy HH:mm",Locale.ROOT);
            output.setTimeZone(TimeZone.getTimeZone("Asia/Ho_Chi_Minh"));
            return output.format(input.parse(value));
        } catch (Exception e) {return value == null ? "" : value;}
    }
    public static String build(ContractStatement report) {
        Contract c = report.contract;
        StringBuilder out = new StringBuilder("<!doctype html><html lang='vi'><head><meta charset='utf-8'><meta name='viewport' content='width=device-width,initial-scale=1'><style>");
        out.append("@page{size:A4;margin:14mm}body{font-family:Arial,sans-serif;color:#172739;font-size:12px;line-height:1.5}h1{text-align:center;font-size:23px;margin:0 0 5px}h2{font-size:16px;margin-top:22px;color:#315d90}.center{text-align:center}.muted{color:#526477}table{width:100%;border-collapse:collapse;margin:10px 0}th,td{border:1px solid #cad7e6;padding:7px;text-align:left;vertical-align:top}th{background:#e6effb}thead{display:table-header-group}tr{break-inside:avoid}.num{text-align:right;white-space:nowrap}.totals{margin-left:auto;width:65%}.green{color:#16783b}.debt{color:#b44d00;font-weight:bold}.signatures{display:flex;justify-content:space-around;margin-top:30px;min-height:90px}.notice{background:#f2f6fc;padding:10px}.info td{border:0;padding:3px 0}.foot{margin-top:24px;font-size:10px;color:#526477}</style></head><body>");
        out.append("<h1>BẢNG ĐỐI CHIẾU THANH TOÁN</h1><div class='center'>Hợp đồng #").append(c.getId()).append(" · Phòng ").append(text(c.getRoomCode())).append("</div>");
        out.append("<p class='center muted'>Kỳ hóa đơn: ").append(escape(ContractStatement.monthLabel(report.from_month))).append(" – ").append(escape(ContractStatement.monthLabel(report.to_month))).append("<br>Ngày xuất: ").append(escape(issued(report.generated_at))).append(" (giờ Việt Nam)</p>");
        out.append("<h2>Thông tin hợp đồng</h2><table class='info'>");
        info(out,"Chủ trọ",text(c.getOwnerName())+" · "+text(c.getOwnerPhone()));
        info(out,"Email chủ trọ",text(c.getOwnerEmail()));
        info(out,"Khách đứng tên",text(c.getTenantName())+" · "+text(c.getTenantPhone()));
        info(out,"CCCD/CMND",text(c.getTenantIdCard()));
        info(out,"Ngày sinh · Quê quán",escape(date(c.getTenantBirthDate()))+" · "+text(c.getTenantHometown()));
        info(out,"Thời hạn",escape(date(c.getStartDate()))+" – "+(c.getEndDate()==null?"Không thời hạn":escape(date(c.getEndDate()))));
        info(out,"Giá thuê theo hợp đồng",amount(c.getRentPrice().doubleValue())+" / tháng");
        info(out,"Tiền cọc theo hợp đồng",amount(c.getDeposit().doubleValue())+" (không cộng vào tiền thuê đã thu)");
        info(out,"Trạng thái",c.isActive()?"Đang hiệu lực":"Đã kết thúc / hủy");
        out.append("</table><h2>Đối chiếu theo tháng</h2><p class='muted'>Các khoản thu gắn với kỳ hóa đơn; ngày nộp có thể thuộc tháng khác. Kỳ chưa lập hóa đơn không được coi là đã thanh toán.</p>");
        out.append("<table><thead><tr><th>Kỳ hóa đơn</th><th>Phải trả</th><th>Đã thu</th><th>Còn thiếu</th><th>Trạng thái</th></tr></thead><tbody>");
        if (report.rows != null) for (ContractStatement.Row row : report.rows) {
            out.append("<tr><td>").append(escape(ContractStatement.monthLabel(row.period))).append("</td><td class='num'>").append(escape(money(row.invoiced))).append("</td><td class='num green'>").append(escape(money(row.paid))).append("</td><td class='num'>").append(escape(money(row.remaining))).append("</td><td>").append(escape(ContractStatement.statusLabel(row.status))).append("</td></tr>");
        }
        out.append("</tbody></table><table class='totals'><tr><td>Tổng phải trả</td><td class='num'>").append(amount(report.totals.invoiced)).append("</td></tr><tr><td>Tổng đã thu</td><td class='num green'>").append(amount(report.totals.paid)).append("</td></tr><tr><td><strong>Còn phải thanh toán</strong></td><td class='num debt'>").append(amount(report.totals.remaining)).append("</td></tr></table>");
        if (report.totals.credit > 0) out.append("<p>Dư thanh toán: ").append(amount(report.totals.credit)).append(". Chưa tự bù trừ sang hóa đơn khác.</p>");
        out.append("<p class='notice'>Tiền cọc được theo dõi riêng. Số tiền trên bảng lấy từ hóa đơn và các khoản thanh toán đã lưu của hợp đồng này.</p><h2>Các lần nộp tiền</h2>");
        if (report.totals.payment_count == 0) out.append("<p>Chưa ghi nhận thanh toán cho các kỳ đã chọn.</p>");
        else {
            out.append("<table><thead><tr><th>Ngày nộp</th><th>Kỳ hóa đơn</th><th>Hình thức</th><th>Số tiền</th></tr></thead><tbody>");
            for (ContractStatement.Row row : report.rows) if (row.payments != null) for (ContractStatement.PaymentEntry p : row.payments) {
                out.append("<tr><td>").append(text(p.paid_date)).append("</td><td>").append(escape(ContractStatement.monthLabel(row.period))).append("</td><td>").append(escape(ContractStatement.paymentMethod(p.method))).append("</td><td class='num'>").append(amount(p.amount)).append("</td></tr>");
            }
            out.append("</tbody></table>");
        }
        out.append("<h2>Thông tin phòng và người ở hiện tại</h2><p>Tầng ").append(c.getFloor()).append(" · Diện tích ").append(c.getArea()).append(" m²<br>Ghi chú: ").append(text(c.getRoomNote())).append("</p>");
        out.append("<p>Người đứng tên: ").append(text(c.getTenantName())).append("</p>");
        if (c.getRoommates()!=null) for(Tenant t:c.getRoommates())out.append("<p>Người ở cùng: ").append(text(t.getFullName())).append(" · SĐT: ").append(text(t.getPhone())).append(" · CCCD/CMND: ").append(text(t.getIdCard())).append(" · Quê quán: ").append(text(t.getHometown())).append("</p>");
        out.append("<h2>Bảng giá dịch vụ hiện tại</h2><p class='muted'>Tham khảo tại thời điểm xuất. Chi phí kỳ cũ theo từng hóa đơn, không tính lại bằng bảng giá hiện tại.</p><table><thead><tr><th>Dịch vụ</th><th>Đơn giá</th><th>Đơn vị</th></tr></thead><tbody>");
        if(c.getServices()!=null)for(ServiceItem s:c.getServices())out.append("<tr><td>").append(text(s.getName())).append("</td><td class='num'>").append(amount(s.getUnitPrice().doubleValue())).append("</td><td>").append(text(s.getUnit())).append("</td></tr>");
        out.append("</tbody></table><div class='signatures'><div>Chủ trọ<br><small>(Ký, ghi rõ họ tên)</small></div><div>Khách thuê<br><small>(Ký, ghi rõ họ tên)</small></div></div><p class='foot'>Bảng đối chiếu dữ liệu tại thời điểm xuất; không thay thế chứng từ thanh toán.</p></body></html>");
        return out.toString();
    }
    private static void info(StringBuilder out,String label,String value){out.append("<tr><td style='width:35%'>").append(escape(label)).append("</td><td>").append(value).append("</td></tr>");}
}
