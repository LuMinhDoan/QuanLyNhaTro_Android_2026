const db = require('../config/db');
const {periodError} = require('./invoicePeriod');

function evaluateReadiness(contract, services, readings, month, year) {
  const fail = (message, missing = []) => ({ready:false,message,missing_services:missing});
  const invalidPeriod = periodError(contract, month, year);
  if (invalidPeriod) return fail(invalidPeriod);
  const prefix = `Phòng ${contract.room_code || contract.room_id} chưa thống kê đủ điện nước, dịch vụ tháng ${month}/${year}`;
  if (!services.length) return fail(`${prefix}: chưa thiết lập bảng giá dịch vụ.`);
  const invalidPrices = services.filter(s => !String(s.name || '').trim() || !String(s.unit || '').trim() || s.unit_price == null || !Number.isFinite(Number(s.unit_price)) || Number(s.unit_price)<0);
  if (invalidPrices.length) return fail(`${prefix}: bảng giá chưa hợp lệ (${invalidPrices.map(s=>s.name || 'dịch vụ').join(', ')}).`);
  const metered = services.filter(s=>s.is_metered===true || s.is_metered==='true');
  if (!metered.length) return fail(`${prefix}: chưa thiết lập dịch vụ điện nước theo công tơ.`);
  const missing = metered.filter(s => !readings.some(r =>
    Number(r.room_id)===Number(contract.room_id) && Number(r.service_id)===Number(s.id)
    && Number(r.month)===Number(month) && Number(r.year)===Number(year)
    && Number(r.user_id)===Number(contract.user_id)
    && r.old_value != null && r.new_value != null
    && Number.isFinite(Number(r.old_value)) && Number.isFinite(Number(r.new_value))
    && Number(r.old_value)>=0 && Number(r.new_value)>=Number(r.old_value)
  )).map(s=>s.name);
  if (missing.length) return fail(`${prefix}: chưa chốt ${missing.join(', ')}. Vui lòng lưu đủ chỉ số rồi lập hóa đơn.`,missing);
  return {ready:true,message:`Phòng ${contract.room_code || contract.room_id} đã đủ dữ liệu lập hóa đơn tháng ${month}/${year}.`,missing_services:[]};
}
async function getReadiness(contract, userId, month, year) {
  if (!db.isConnected) throw new Error('PostgreSQL is not connected');
  const [services, readings] = await Promise.all([
    db.query('SELECT * FROM services WHERE user_id=$1 ORDER BY id',[userId]),
    db.query('SELECT * FROM meter_readings WHERE user_id=$1 AND room_id=$2 AND month=$3 AND year=$4',[userId,contract.room_id,month,year])
  ]);
  return evaluateReadiness(contract,services.rows,readings.rows,month,year);
}
module.exports={evaluateReadiness,getReadiness};
