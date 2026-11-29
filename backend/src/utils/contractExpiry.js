const todaySql = "(CURRENT_TIMESTAMP AT TIME ZONE 'Asia/Ho_Chi_Minh')::date";
function expiringThisMonthSql(alias = '') {
  const p = alias ? `${alias}.` : '';
  return `${p}status = 'ACTIVE' AND ${p}end_date >= ${todaySql} AND ${p}end_date < (DATE_TRUNC('month', CURRENT_TIMESTAMP AT TIME ZONE 'Asia/Ho_Chi_Minh') + INTERVAL '1 month')::date`;
}
function dateKey(date) {
  if (typeof date === 'string') return date.slice(0, 10);
  return date.toISOString().slice(0, 10);
}
function todayKey(now = new Date()) {
  const parts = new Intl.DateTimeFormat('en', {timeZone:'Asia/Ho_Chi_Minh',year:'numeric',month:'2-digit',day:'2-digit'}).formatToParts(now);
  const get = type => parts.find(p => p.type === type).value;
  return `${get('year')}-${get('month')}-${get('day')}`;
}
function isExpiringThisMonth(contract, now = new Date()) {
  if (contract.status !== 'ACTIVE' || !contract.end_date) return false;
  const end = dateKey(contract.end_date), today = todayKey(now);
  return end >= today && end.slice(0,7) === today.slice(0,7);
}
function daysRemaining(endDate, now = new Date()) {
  return Math.round((Date.parse(dateKey(endDate)) - Date.parse(todayKey(now))) / 86400000);
}
module.exports = {todaySql, expiringThisMonthSql, isExpiringThisMonth, daysRemaining};