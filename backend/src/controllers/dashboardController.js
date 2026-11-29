const db = require('../config/db');
const {expiringThisMonthSql, isExpiringThisMonth} = require('../utils/contractExpiry');

exports.getStats = async (req, res) => {
  try {
    const userId = parseInt(req.user?.id || 1, 10);
    const currentDate = new Date();
    const targetMonth = req.query.month ? parseInt(req.query.month, 10) : (currentDate.getMonth() + 1);
    const targetYear = req.query.year ? parseInt(req.query.year, 10) : currentDate.getFullYear();

    if (db.isConnected) {
      const roomCountsRes = await db.query(`
        SELECT 
          COUNT(*) as total_rooms,
          COUNT(*) FILTER (WHERE status = 'AVAILABLE') as available_rooms,
          COUNT(*) FILTER (WHERE status = 'OCCUPIED') as occupied_rooms,
          COUNT(*) FILTER (WHERE status = 'MAINTENANCE') as maintenance_rooms
        FROM rooms
        WHERE user_id = $1
      `, [userId]);

      const tenantCountRes = await db.query('SELECT COUNT(*) as total_tenants FROM tenants WHERE user_id = $1', [userId]);
      const activeContractsRes = await db.query("SELECT COUNT(*) as active_contracts FROM contracts WHERE status = 'ACTIVE' AND user_id = $1", [userId]);
      
      const expiringContractsRes = await db.query(`
        SELECT COUNT(*) as expiring_contracts 
        FROM contracts 
        WHERE user_id = $1 
          AND ${expiringThisMonthSql()}
      `, [userId]);

      const overdueInvoicesRes = await db.query(`
        SELECT COUNT(*) as overdue_count 
        FROM invoices 
        WHERE user_id = $1 
          AND status IN ('UNPAID', 'PARTIAL') 
          AND due_date IS NOT NULL 
          AND due_date < CURRENT_DATE
      `, [userId]);

      const overdueDetails = await db.query(`
        SELECT i.id, r.room_code, t.full_name AS tenant_name,
               TO_CHAR(i.due_date, 'DD/MM/YYYY') AS due_date,
               GREATEST(i.total_amount - COALESCE(SUM(p.amount), 0), 0) AS remaining_amount
        FROM invoices i JOIN contracts c ON c.id = i.contract_id
        JOIN rooms r ON r.id = c.room_id JOIN tenants t ON t.id = c.tenant_id
        LEFT JOIN (SELECT invoice_id, SUM(amount) AS amount FROM payments GROUP BY invoice_id) p ON p.invoice_id = i.id
        WHERE i.user_id = $1 AND i.status IN ('UNPAID', 'PARTIAL')
          AND i.due_date IS NOT NULL AND i.due_date < CURRENT_DATE
        GROUP BY i.id, r.room_code, t.full_name, i.due_date, i.total_amount
        ORDER BY i.due_date, r.room_code
      `, [userId]);
      const expiringDetails = await db.query(`
        SELECT c.id, r.room_code, t.full_name AS tenant_name, TO_CHAR(c.end_date, 'DD/MM/YYYY') AS end_date
        FROM contracts c JOIN rooms r ON r.id = c.room_id JOIN tenants t ON t.id = c.tenant_id
        WHERE c.user_id = $1 AND ${expiringThisMonthSql('c')}
        ORDER BY c.end_date, r.room_code
      `, [userId]);
      const meterDetails = await db.query(`
        WITH monthly_contract_rooms AS (
          SELECT DISTINCT c.room_id
          FROM contracts c
          WHERE c.user_id = $1
            AND c.status IN ('ACTIVE', 'ENDED')
            AND c.start_date <= (MAKE_DATE($3, $2, 1) + INTERVAL '1 month - 1 day')::date
            AND (c.end_date IS NULL OR c.end_date >= MAKE_DATE($3, $2, 1))
        ), missing_readings AS (
          SELECT r.id AS room_id, r.room_code, s.name AS service_name
          FROM monthly_contract_rooms mcr
          JOIN rooms r ON r.id = mcr.room_id AND r.user_id = $1
          JOIN services s ON s.user_id = $1 AND s.is_metered = TRUE
          AND (LOWER(COALESCE(s.name, '')) LIKE '%điện%' OR LOWER(COALESCE(s.name, '')) LIKE '%dien%'
            OR LOWER(COALESCE(s.name, '')) LIKE '%nước%' OR LOWER(COALESCE(s.name, '')) LIKE '%nuoc%'
            OR LOWER(COALESCE(s.unit, '')) LIKE '%kwh%' OR LOWER(COALESCE(s.unit, '')) LIKE '%m3%'
            OR LOWER(COALESCE(s.unit, '')) LIKE '%m³%')
          WHERE NOT EXISTS (
            SELECT 1 FROM meter_readings mr
            WHERE mr.room_id = r.id AND mr.service_id = s.id AND mr.month = $2 AND mr.year = $3
          )
            AND NOT EXISTS (
              SELECT 1 FROM invoices i JOIN contracts ic ON ic.id = i.contract_id
              WHERE ic.room_id = r.id AND i.user_id = $1 AND i.month = $2 AND i.year = $3
            )
        )
        SELECT room_id, room_code, STRING_AGG(service_name, ', ' ORDER BY service_name) AS missing_services
        FROM missing_readings
        GROUP BY room_id, room_code
        ORDER BY room_code
      `, [userId, targetMonth, targetYear]);

      const invoicesRes = await db.query(`
        SELECT 
          COUNT(*) as total_invoices,
          COUNT(*) FILTER (WHERE status = 'PAID') as paid_invoices,
          COUNT(*) FILTER (WHERE status = 'UNPAID') as unpaid_invoices,
          COUNT(*) FILTER (WHERE status = 'PARTIAL') as partial_invoices,
          COALESCE(SUM(total_amount), 0) as total_invoiced_amount
        FROM invoices
        WHERE user_id = $1 AND month = $2 AND year = $3
      `, [userId, targetMonth, targetYear]);

      const paymentsRes = await db.query(`
        SELECT COALESCE(SUM(p.amount), 0) as month_revenue
        FROM payments p
        JOIN invoices i ON p.invoice_id = i.id
        WHERE i.user_id = $1 AND i.month = $2 AND i.year = $3
      `, [userId, targetMonth, targetYear]);

      const roomCounts = roomCountsRes.rows[0];
      const invCounts = invoicesRes.rows[0];
      const monthRevenue = Number(paymentsRes.rows[0].month_revenue);
      const totalInvoiced = Number(invCounts.total_invoiced_amount);
      const unpaidDebt = Math.max(0, totalInvoiced - monthRevenue);

      return res.json({
        success: true,
        data: {
          month: targetMonth,
          year: targetYear,
          total_rooms: Number(roomCounts.total_rooms),
          available_rooms: Number(roomCounts.available_rooms),
          occupied_rooms: Number(roomCounts.occupied_rooms),
          maintenance_rooms: Number(roomCounts.maintenance_rooms),
          total_tenants: Number(tenantCountRes.rows[0].total_tenants),
          active_contracts: Number(activeContractsRes.rows[0].active_contracts),
          expiring_contracts_count: Number(expiringContractsRes.rows[0].expiring_contracts),
          overdue_invoices_count: Number(overdueInvoicesRes.rows[0].overdue_count),
          missing_meter_rooms_count: meterDetails.rows.length,
          attention_details: {
            overdue_invoices: overdueDetails.rows.map(x => ({ id: Number(x.id), room_code: x.room_code, tenant_name: x.tenant_name, due_date: x.due_date, remaining_amount: Number(x.remaining_amount) })),
            expiring_contracts: expiringDetails.rows.map(x => ({ id: Number(x.id), room_code: x.room_code, tenant_name: x.tenant_name, end_date: x.end_date })),
            missing_meter_rooms: meterDetails.rows.map(x => ({ room_id: Number(x.room_id), room_code: x.room_code, missing_services: x.missing_services }))
          },
          total_invoices: Number(invCounts.total_invoices),
          paid_invoices: Number(invCounts.paid_invoices),
          unpaid_invoices: Number(invCounts.unpaid_invoices),
          partial_invoices: Number(invCounts.partial_invoices),
          total_revenue: monthRevenue,
          unpaid_debt: unpaidDebt
        }
      });
    } else {
      const rooms = db.memoryStore.rooms.filter(r => (r.user_id || 1) === userId);
      const tenants = db.memoryStore.tenants.filter(t => (t.user_id || 1) === userId);
      const contracts = db.memoryStore.contracts.filter(c => (c.user_id || 1) === userId);
      const allInvoices = db.memoryStore.invoices.filter(i => (i.user_id || 1) === userId);
      const allInvoiceIds = allInvoices.map(i => i.id);
      const allPayments = db.memoryStore.payments.filter(p => allInvoiceIds.includes(p.invoice_id));
      const allReadings = (db.memoryStore.meter_readings || []).filter(m => (m.user_id || 1) === userId);

      const now = new Date();
      now.setHours(0, 0, 0, 0);
      
      const expiringContractsCount = contracts.filter(c => {
        if (c.status !== 'ACTIVE' || !c.end_date) return false;
        const end = new Date(c.end_date);
        end.setHours(0, 0, 0, 0);
        return isExpiringThisMonth(c);
      }).length;

      const overdueInvoicesCount = allInvoices.filter(i => {
        if (i.status !== 'UNPAID' && i.status !== 'PARTIAL') return false;
        if (!i.due_date) return false;
        const due = new Date(i.due_date);
        due.setHours(0, 0, 0, 0);
        return due < now;
      }).length;

      const occupiedRooms = rooms.filter(r => r.status === 'OCCUPIED');
      const requiredMeteredServices = (db.memoryStore.services || []).filter(s => {
        if ((s.user_id || 1) !== userId || !(s.is_metered === true || s.is_metered === 'true')) return false;
        const name = String(s.name || '').toLowerCase();
        const unit = String(s.unit || '').toLowerCase();
        return name.includes('điện') || name.includes('dien') || name.includes('nước')
          || name.includes('nuoc') || unit.includes('kwh') || unit.includes('m3') || unit.includes('m³');
      });
      const invoicedRoomIds = new Set(allInvoices
        .filter(i => Number(i.month) === targetMonth && Number(i.year) === targetYear)
        .map(i => contracts.find(c => Number(c.id) === Number(i.contract_id))?.room_id)
        .filter(id => id != null)
        .map(Number));
      const periodStart = `${targetYear}-${String(targetMonth).padStart(2, '0')}-01`;
      const periodEnd = new Date(Date.UTC(targetYear, targetMonth, 0)).toISOString().slice(0, 10);
      const rentedRoomIds = new Set(contracts.filter(contract => {
        const status = String(contract.status || '').toUpperCase();
        if (status === 'CANCELLED') return false;
        const start = String(contract.start_date || '').slice(0, 10);
        const end = contract.end_date ? String(contract.end_date).slice(0, 10) : null;
        if (!start || (!end && status !== 'ACTIVE')) return false;
        return start <= periodEnd && (!end || end >= periodStart);
      }).map(contract => Number(contract.room_id)));
      const roomsRentedInPeriod = rooms.filter(r => rentedRoomIds.has(Number(r.id)));
      const missingMeterRooms = roomsRentedInPeriod.filter(r => !invoicedRoomIds.has(Number(r.id))).map(room => {
        const missing = requiredMeteredServices.filter(service => !allReadings.some(mr =>
          Number(mr.room_id) === Number(room.id) && Number(mr.service_id) === Number(service.id)
          && Number(mr.month) === targetMonth && Number(mr.year) === targetYear
        ));
        return missing.length ? { room_id: Number(room.id), room_code: room.room_code,
          missing_services: missing.map(s => s.name).join(', ') } : null;
      }).filter(Boolean);
      const missingMeterRoomsCount = missingMeterRooms.length;

      const overdueInvoiceDetails = allInvoices.filter(i => {
        if (!['UNPAID', 'PARTIAL'].includes(i.status) || !i.due_date) return false;
        const due = new Date(i.due_date); due.setHours(0, 0, 0, 0); return due < now;
      }).map(i => {
        const contract = contracts.find(c => Number(c.id) === Number(i.contract_id)) || {};
        const room = rooms.find(r => Number(r.id) === Number(contract.room_id)) || {};
        const tenant = tenants.find(t => Number(t.id) === Number(contract.tenant_id)) || {};
        const paid = allPayments.filter(p => Number(p.invoice_id) === Number(i.id)).reduce((sum, p) => sum + Number(p.amount || 0), 0);
        return { id: Number(i.id), room_code: room.room_code || '', tenant_name: tenant.full_name || '',
          due_date: String(i.due_date).slice(0, 10), remaining_amount: Math.max(0, Number(i.total_amount || 0) - paid) };
      });
      const expiringContractDetails = contracts.filter(c => {
        if (c.status !== 'ACTIVE' || !c.end_date) return false;
        const end = new Date(c.end_date); end.setHours(0, 0, 0, 0); return isExpiringThisMonth(c);
      }).map(c => {
        const room = rooms.find(r => Number(r.id) === Number(c.room_id)) || {};
        const tenant = tenants.find(t => Number(t.id) === Number(c.tenant_id)) || {};
        return { id: Number(c.id), room_code: room.room_code || '', tenant_name: tenant.full_name || '', end_date: String(c.end_date).slice(0, 10) };
      });

      const monthInvoices = allInvoices.filter(i => i.month === targetMonth && i.year === targetYear);
      const monthInvoiceIds = monthInvoices.map(i => i.id);
      const monthPayments = allPayments.filter(p => monthInvoiceIds.includes(p.invoice_id));

      let monthRevenue = monthPayments.reduce((sum, p) => sum + Number(p.amount), 0);
      let totalInvoiced = monthInvoices.reduce((sum, i) => sum + Number(i.total_amount), 0);
      let unpaidDebt = Math.max(0, totalInvoiced - monthRevenue);

      return res.json({
        success: true,
        data: {
          month: targetMonth,
          year: targetYear,
          total_rooms: rooms.length,
          available_rooms: rooms.filter(r => r.status === 'AVAILABLE').length,
          occupied_rooms: occupiedRooms.length,
          maintenance_rooms: rooms.filter(r => r.status === 'MAINTENANCE').length,
          total_tenants: tenants.length,
          active_contracts: contracts.filter(c => c.status === 'ACTIVE').length,
          expiring_contracts_count: expiringContractsCount,
          overdue_invoices_count: overdueInvoicesCount,
          missing_meter_rooms_count: missingMeterRoomsCount,
          attention_details: {
            overdue_invoices: overdueInvoiceDetails,
            expiring_contracts: expiringContractDetails,
            missing_meter_rooms: missingMeterRooms
          },
          total_invoices: monthInvoices.length,
          paid_invoices: monthInvoices.filter(i => i.status === 'PAID').length,
          unpaid_invoices: monthInvoices.filter(i => i.status === 'UNPAID').length,
          partial_invoices: monthInvoices.filter(i => i.status === 'PARTIAL').length,
          total_revenue: monthRevenue,
          unpaid_debt: unpaidDebt
        }
      });
    }
  } catch (error) {
    return res.status(500).json({ success: false, message: 'Lỗi lấy dữ liệu thống kê', error: error.message });
  }
};

exports.getMonthlyRevenue = async (req, res) => {
  try {
    const userId = parseInt(req.user?.id || 1, 10);
    const monthsCount = Math.min(Math.max(parseInt(req.query.months || 6, 10), 1), 24);

    const currentDate = new Date();
    const monthsList = [];
    for (let i = monthsCount - 1; i >= 0; i--) {
      const d = new Date(currentDate.getFullYear(), currentDate.getMonth() - i, 1);
      monthsList.push({
        month: d.getMonth() + 1,
        year: d.getFullYear(),
        label: `T${d.getMonth() + 1}`
      });
    }

    if (db.isConnected) {
      const revenueRes = await db.query(`
        SELECT 
          i.month, 
          i.year, 
          COALESCE(SUM(p.amount), 0) as revenue,
          COALESCE(SUM(i.total_amount), 0) as invoiced
        FROM invoices i
        LEFT JOIN (SELECT invoice_id, SUM(amount) AS amount FROM payments GROUP BY invoice_id) p ON p.invoice_id = i.id
        WHERE i.user_id = $1
        GROUP BY i.month, i.year
      `, [userId]);

      const revMap = new Map();
      revenueRes.rows.forEach(r => {
        revMap.set(`${r.year}-${r.month}`, {
          revenue: Number(r.revenue),
          invoiced: Number(r.invoiced)
        });
      });

      const result = monthsList.map(m => {
        const key = `${m.year}-${m.month}`;
        const found = revMap.get(key);
        return {
          month: m.month,
          year: m.year,
          label: m.label,
          revenue: (found && found.revenue > 0) ? found.revenue : 0,
          invoiced: (found && found.invoiced > 0) ? found.invoiced : 0
        };
      });

      return res.json({ success: true, data: result });
    } else {
      const invoices = db.memoryStore.invoices.filter(i => (i.user_id || 1) === userId);
      const invoiceIds = invoices.map(i => i.id);
      const payments = db.memoryStore.payments.filter(p => invoiceIds.includes(p.invoice_id));

      const revMap = new Map();
      invoices.forEach(i => {
        const key = `${i.year}-${i.month}`;
        const invPayments = payments.filter(p => p.invoice_id === i.id);
        const pSum = invPayments.reduce((s, p) => s + Number(p.amount), 0);
        if (!revMap.has(key)) {
          revMap.set(key, { revenue: pSum, invoiced: Number(i.total_amount) });
        } else {
          const cur = revMap.get(key);
          cur.revenue += pSum;
          cur.invoiced += Number(i.total_amount);
        }
      });

      const result = monthsList.map(m => {
        const key = `${m.year}-${m.month}`;
        const found = revMap.get(key);
        return {
          month: m.month,
          year: m.year,
          label: m.label,
          revenue: (found && found.revenue > 0) ? found.revenue : 0,
          invoiced: (found && found.invoiced > 0) ? found.invoiced : 0
        };
      });

      return res.json({ success: true, data: result });
    }
  } catch (error) {
    return res.status(500).json({ success: false, message: 'Lỗi lấy báo cáo doanh thu', error: error.message });
  }
};


