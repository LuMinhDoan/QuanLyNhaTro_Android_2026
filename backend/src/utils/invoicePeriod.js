function validPeriod(month, year) {
  if (typeof month === 'string' && !/^\d+$/.test(month.trim())) return false;
  if (typeof year === 'string' && !/^\d+$/.test(year.trim())) return false;
  const m=Number(month), y=Number(year);
  return Number.isInteger(m) && m>=1 && m<=12 && Number.isInteger(y) && y>=1 && y<=9999;
}
function calendarPeriodError(month, year, now = new Date()) {
  if (!validPeriod(month,year)) return 'Vui lòng chọn tháng (1–12) và năm hợp lệ';
  const parts=new Intl.DateTimeFormat('en',{timeZone:'Asia/Ho_Chi_Minh',year:'numeric',month:'2-digit'}).formatToParts(now);
  const currentYear=Number(parts.find(p=>p.type==='year').value);
  const currentMonth=Number(parts.find(p=>p.type==='month').value);
  if (Number(year)*12+Number(month)>currentYear*12+currentMonth) {
    return `Chưa thể lập hóa đơn tháng ${month}/${year}. Hiện tại là tháng ${currentMonth}/${currentYear}; chỉ được lập hóa đơn đến tháng hiện tại vì chưa đến kỳ tính điện nước, dịch vụ tháng sau.`;
  }
  return null;
}
function periodError(contract, month, year, now = new Date()) {
  const calendarError=calendarPeriodError(month,year,now);
  if (calendarError) return calendarError;
  const value=contract.start_date;
  const date=typeof value==='string'?value.slice(0,10):value.toISOString().slice(0,10);
  const [startYear,startMonth]=date.split('-').map(Number);
  if (Number(year)*12+Number(month)<startYear*12+startMonth) {
    return `Không thể lập hóa đơn tháng ${month}/${year}. Hợp đồng bắt đầu từ tháng ${startMonth}/${startYear}. Vui lòng chọn kỳ từ tháng ${startMonth}/${startYear} trở đi.`;
  }
  return null;
}
module.exports={validPeriod,calendarPeriodError,periodError};