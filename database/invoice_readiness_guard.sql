ALTER TABLE invoice_items DROP CONSTRAINT IF EXISTS invoice_items_quantity_check;
ALTER TABLE invoice_items ADD CONSTRAINT invoice_items_quantity_check CHECK (quantity >= 0);
CREATE OR REPLACE FUNCTION enforce_invoice_readiness() RETURNS trigger AS $$
DECLARE
  c RECORD;
  s RECORD;
  reading_key BIGINT;
  missing TEXT[] := ARRAY[]::TEXT[];
  metered_count INT := 0;
BEGIN
  SELECT contracts.*, rooms.room_code INTO c
  FROM contracts JOIN rooms ON rooms.id=contracts.room_id
  WHERE contracts.id=NEW.contract_id FOR SHARE OF contracts;
  IF NOT FOUND THEN RETURN NEW; END IF;
  IF NEW.user_id IS DISTINCT FROM c.user_id THEN
    RAISE EXCEPTION 'Hợp đồng không thuộc tài khoản lập hóa đơn' USING ERRCODE='23514';
  END IF;
  IF NOT EXISTS(SELECT 1 FROM services WHERE user_id=c.user_id) THEN
    RAISE EXCEPTION 'Phòng % chưa thống kê đủ điện nước, dịch vụ tháng %/%: chưa thiết lập bảng giá dịch vụ',c.room_code,NEW.month,NEW.year USING ERRCODE='23514';
  END IF;
  FOR s IN SELECT * FROM services WHERE user_id=c.user_id ORDER BY id FOR SHARE LOOP
    IF s.unit_price IS NULL OR s.unit_price < 0 OR s.unit_price IN ('NaN'::numeric,'Infinity'::numeric,'-Infinity'::numeric) OR TRIM(s.name)='' OR TRIM(s.unit)='' THEN
      RAISE EXCEPTION 'Bảng giá dịch vụ % chưa hợp lệ',s.name USING ERRCODE='23514';
    END IF;
    IF s.is_metered THEN
      metered_count := metered_count + 1;
      SELECT id INTO reading_key FROM meter_readings
      WHERE user_id=c.user_id AND room_id=c.room_id AND service_id=s.id
        AND month=NEW.month AND year=NEW.year
        AND old_value >= 0 AND new_value >= old_value
        AND old_value <> 'NaN'::numeric AND new_value <> 'NaN'::numeric
        AND old_value NOT IN ('Infinity'::numeric,'-Infinity'::numeric)
        AND new_value NOT IN ('Infinity'::numeric,'-Infinity'::numeric)
      LIMIT 1 FOR SHARE;
      IF NOT FOUND THEN missing := ARRAY_APPEND(missing,s.name); END IF;
    END IF;
  END LOOP;
  IF metered_count=0 THEN
    RAISE EXCEPTION 'Phòng % chưa thiết lập dịch vụ điện nước theo công tơ',c.room_code USING ERRCODE='23514';
  END IF;
  IF ARRAY_LENGTH(missing,1)>0 THEN
    RAISE EXCEPTION 'Phòng % chưa thống kê đủ điện nước, dịch vụ tháng %/%: chưa chốt %',c.room_code,NEW.month,NEW.year,ARRAY_TO_STRING(missing,', ') USING ERRCODE='23514';
  END IF;
  RETURN NEW;
END;
$$ LANGUAGE plpgsql;
DROP TRIGGER IF EXISTS invoices_readiness_guard ON invoices;
CREATE TRIGGER invoices_readiness_guard BEFORE INSERT OR UPDATE OF contract_id,month,year ON invoices
FOR EACH ROW EXECUTE FUNCTION enforce_invoice_readiness();
