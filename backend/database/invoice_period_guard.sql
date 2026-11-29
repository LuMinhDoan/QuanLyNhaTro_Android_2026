CREATE OR REPLACE FUNCTION enforce_invoice_start_month() RETURNS trigger AS $$
DECLARE contract_start DATE;
BEGIN
  IF NEW.month NOT BETWEEN 1 AND 12 OR NEW.year NOT BETWEEN 1 AND 9999 THEN
    RAISE EXCEPTION 'Tháng hoặc năm hóa đơn không hợp lệ' USING ERRCODE = '23514';
  END IF;
  IF MAKE_DATE(NEW.year, NEW.month, 1) > DATE_TRUNC('month', CURRENT_TIMESTAMP AT TIME ZONE 'Asia/Ho_Chi_Minh')::date THEN
    RAISE EXCEPTION 'Chưa thể lập hóa đơn tháng %/%. Chỉ được lập hóa đơn đến tháng hiện tại (%)', NEW.month, NEW.year, TO_CHAR(CURRENT_TIMESTAMP AT TIME ZONE 'Asia/Ho_Chi_Minh', 'MM/YYYY') USING ERRCODE = '23514';
  END IF;
  SELECT start_date INTO contract_start FROM contracts WHERE id = NEW.contract_id FOR SHARE;
  IF FOUND AND MAKE_DATE(NEW.year, NEW.month, 1) < DATE_TRUNC('month', contract_start)::date THEN
    RAISE EXCEPTION 'Không thể lập hóa đơn tháng %/% trước tháng bắt đầu hợp đồng %', NEW.month, NEW.year, TO_CHAR(contract_start, 'MM/YYYY') USING ERRCODE = '23514';
  END IF;
  RETURN NEW;
END;
$$ LANGUAGE plpgsql;
DROP TRIGGER IF EXISTS invoices_start_month_guard ON invoices;
CREATE TRIGGER invoices_start_month_guard BEFORE INSERT OR UPDATE OF contract_id, month, year ON invoices FOR EACH ROW EXECUTE FUNCTION enforce_invoice_start_month();