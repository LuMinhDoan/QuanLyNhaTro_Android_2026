const db = require('../config/db');
const loadContractProfile = require('../utils/contractProfile');
const {todaySql, expiringThisMonthSql, isExpiringThisMonth, daysRemaining} = require('../utils/contractExpiry');

exports.getContracts = async (req, res) => {
  try {
    const userId = req.user?.id || 1;
    const { status, roomId, tenantId, expiring } = req.query;

    if (db.isConnected) {
      let query = `
        SELECT c.*, 
               r.room_code, r.floor, r.area,
               t.full_name as tenant_name, t.phone as tenant_phone, t.id_card as tenant_id_card,
               (SELECT COUNT(DISTINCT ct.tenant_id) FROM contract_tenants ct WHERE ct.contract_id = c.id AND ct.tenant_id <> c.tenant_id AND EXISTS (SELECT 1 FROM tenants rt WHERE rt.id=ct.tenant_id AND rt.user_id=c.user_id)) as roommate_count,
               CASE 
                 WHEN c.end_date IS NOT NULL THEN (c.end_date - ${todaySql})
                 ELSE NULL 
               END as days_left,
               CASE 
                 WHEN ${expiringThisMonthSql('c')} THEN true
                 ELSE false
               END as is_expiring
        FROM contracts c
        JOIN rooms r ON c.room_id = r.id
        JOIN tenants t ON c.tenant_id = t.id
        WHERE c.user_id = $1
      `;
      const params = [userId];
      if (status) {
        params.push(status);
        query += ` AND c.status = $${params.length}`;
      }
      if (roomId) {
        params.push(roomId);
        query += ` AND c.room_id = $${params.length}`;
      }
      if (tenantId) {
        params.push(tenantId);
        query += ` AND c.tenant_id = $${params.length}`;
      }
      if (expiring === 'true') {
        query += ` AND ${expiringThisMonthSql('c')}`;
      }
      query += ' ORDER BY c.id DESC';
      const result = await db.query(query, params);
      return res.json({ success: true, data: result.rows });
    } else {
      let contracts = db.memoryStore.contracts.filter(c => (c.user_id || 1) === userId);
      if (status) {
        contracts = contracts.filter(c => c.status === status);
      }
      if (roomId) {
        contracts = contracts.filter(c => c.room_id === parseInt(roomId, 10));
      }
      if (tenantId) {
        contracts = contracts.filter(c => c.tenant_id === parseInt(tenantId, 10));
      }

      const now = new Date();
      now.setHours(0, 0, 0, 0);

      if (expiring === 'true') {
        contracts = contracts.filter(c => {
          if (c.status !== 'ACTIVE' || !c.end_date) return false;
          const end = new Date(c.end_date);
          end.setHours(0, 0, 0, 0);
          return isExpiringThisMonth(c);
        });
      }

      const enriched = contracts.map(c => {
        const room = db.memoryStore.rooms.find(r => r.id === c.room_id) || {};
        const tenant = db.memoryStore.tenants.find(t => t.id === c.tenant_id) || {};
        const roommates = db.memoryStore.contract_tenants.filter(ct => ct.contract_id === c.id);

        let daysLeft = null;
        let isExpiring = false;
        if (c.end_date) {
          const end = new Date(c.end_date);
          end.setHours(0, 0, 0, 0);
          daysLeft = daysRemaining(end);
          isExpiring = isExpiringThisMonth(c);
        }

        return {
          ...c,
          room_code: room.room_code || '',
          floor: room.floor || 1,
          area: room.area || 0,
          tenant_name: tenant.full_name || '',
          tenant_phone: tenant.phone || '',
          tenant_id_card: tenant.id_card || '',
          roommate_count: roommates.length,
          days_left: daysLeft,
          is_expiring: isExpiring
        };
      });

      return res.json({ success: true, data: enriched });
    }
  } catch (error) {
    return res.status(500).json({ success: false, message: 'Lỗi tải danh sách hợp đồng', error: error.message });
  }
};

exports.getContractById = async (req, res) => {
  try {
    const userId = req.user?.id || 1;
    const id = parseInt(req.params.id, 10);
    if (db.isConnected) {
      const contract = await loadContractProfile(userId,id);
      if (!contract) return res.status(404).json({success:false,message:'Không tìm thấy hợp đồng'});
      const now = new Date();
      now.setHours(0, 0, 0, 0);
      let daysLeft = null;
      let isExpiring = false;
      if (contract.end_date) {
        const end = new Date(contract.end_date);
        end.setHours(0, 0, 0, 0);
        daysLeft = daysRemaining(end);
        isExpiring = isExpiringThisMonth(contract);
      }
      contract.days_left = daysLeft;
      contract.is_expiring = isExpiring;

      return res.json({ success: true, data: contract });
    } else {
      const contract = db.memoryStore.contracts.find(c => c.id === id && (c.user_id || 1) === userId);
      if (!contract) {
        return res.status(404).json({ success: false, message: 'Không tìm thấy hợp đồng' });
      }
      const room = db.memoryStore.rooms.find(r => r.id === contract.room_id) || {};
      const tenant = db.memoryStore.tenants.find(t => t.id === contract.tenant_id) || {};
      const roommateIds = db.memoryStore.contract_tenants
        .filter(ct => ct.contract_id === id)
        .map(ct => ct.tenant_id);
      const roommates = db.memoryStore.tenants.filter(t => roommateIds.includes(t.id));

      const now = new Date();
      now.setHours(0, 0, 0, 0);
      let daysLeft = null;
      let isExpiring = false;
      if (contract.end_date) {
        const end = new Date(contract.end_date);
        end.setHours(0, 0, 0, 0);
        daysLeft = daysRemaining(end);
        isExpiring = isExpiringThisMonth(contract);
      }

      return res.json({
        success: true,
        data: {
          ...contract,
          room_code: room.room_code || '',
          floor: room.floor || 1,
          area: room.area || 0,
          standard_price: room.price || 0,
          tenant_name: tenant.full_name || '',
          tenant_phone: tenant.phone || '',
          tenant_id_card: tenant.id_card || '',
          tenant_hometown: tenant.hometown || '',
          roommates,
          days_left: daysLeft,
          is_expiring: isExpiring
        }
      });
    }
  } catch (error) {
    return res.status(500).json({ success: false, message: 'Lỗi tra cứu hợp đồng', error: error.message });
  }
};

exports.createContract = async (req, res) => {
  try {
    const userId = req.user?.id || 1;
    const { room_id, tenant_id, start_date, end_date, deposit, rent_price, roommate_ids, force_terminate_existing } = req.body;
    if (!room_id || !tenant_id || !start_date || rent_price === undefined) {
      return res.status(400).json({ success: false, message: 'Vui lòng cung cấp phòng, khách đại diện, ngày bắt đầu và giá thuê' });
    }

    if (end_date && new Date(end_date) <= new Date(start_date)) {
      return res.status(400).json({ success: false, message: 'Ngày kết thúc phải sau ngày bắt đầu' });
    }

    if (db.isConnected) {
      // Check room availability for this user
      const roomCheck = await db.query('SELECT status, room_code FROM rooms WHERE id = $1 AND user_id = $2', [room_id, userId]);
      if (roomCheck.rows.length === 0) {
        return res.status(404).json({ success: false, message: 'Không tìm thấy phòng thuộc quyền quản lý của bạn' });
      }

      // Check tenant belongs to this user
      const tenantCheck = await db.query('SELECT id FROM tenants WHERE id = $1 AND user_id = $2', [tenant_id, userId]);
      if (tenantCheck.rows.length === 0) {
        return res.status(404).json({ success: false, message: 'Không tìm thấy khách thuê thuộc quyền quản lý của bạn' });
      }

      // Check for existing ACTIVE contract on this room
      const activeContractRes = await db.query(`
        SELECT c.id, c.start_date, c.end_date, t.full_name as tenant_name, t.phone as tenant_phone
        FROM contracts c
        JOIN tenants t ON c.tenant_id = t.id
        WHERE c.room_id = $1 AND c.status = 'ACTIVE' AND c.user_id = $2
      `, [room_id, userId]);

      if (activeContractRes.rows.length > 0) {
        const existing = activeContractRes.rows[0];
        if (!force_terminate_existing) {
          return res.status(409).json({
            success: false,
            has_active_contract: true,
            message: `Phòng ${roomCheck.rows[0].room_code} đang có hợp đồng hiệu lực của khách ${existing.tenant_name}.`,
            active_contract: existing
          });
        }

        // Tự động kết thúc hợp đồng cũ sang 'ENDED'
        await db.query(
          `UPDATE contracts SET status = 'ENDED' WHERE room_id = $1 AND status = 'ACTIVE' AND user_id = $2`,
          [room_id, userId]
        );
      }

      const insert = await db.query(
        `INSERT INTO contracts (user_id, room_id, tenant_id, start_date, end_date, deposit, rent_price, status)
         VALUES ($1, $2, $3, $4, $5, $6, $7, 'ACTIVE') RETURNING *`,
        [userId, room_id, tenant_id, start_date, end_date || null, deposit || 0, rent_price]
      );
      const contract = insert.rows[0];

      // Update room to OCCUPIED
      await db.query(`UPDATE rooms SET status = 'OCCUPIED' WHERE id = $1 AND user_id = $2`, [room_id, userId]);

      // Add roommates if any
      if (Array.isArray(roommate_ids) && roommate_ids.length > 0) {
        for (const rId of roommate_ids) {
          await db.query(
            `INSERT INTO contract_tenants (contract_id, tenant_id) VALUES ($1, $2) ON CONFLICT DO NOTHING`,
            [contract.id, rId]
          );
        }
      }

      return res.status(201).json({ success: true, message: 'Tạo hợp đồng thành công', data: contract });
    } else {
      const room = db.memoryStore.rooms.find(r => r.id === parseInt(room_id, 10) && (r.user_id || 1) === userId);
      if (!room) {
        return res.status(404).json({ success: false, message: 'Không tìm thấy phòng thuộc quyền quản lý của bạn' });
      }

      // Check active contract in memory
      const existing = db.memoryStore.contracts.find(c => c.room_id === parseInt(room_id, 10) && c.status === 'ACTIVE' && (c.user_id || 1) === userId);
      if (existing) {
        const tenant = db.memoryStore.tenants.find(t => t.id === existing.tenant_id) || {};
        if (!force_terminate_existing) {
          return res.status(409).json({
            success: false,
            has_active_contract: true,
            message: `Phòng ${room.room_code} đang có hợp đồng hiệu lực của khách ${tenant.full_name || 'N/A'}.`,
            active_contract: {
              id: existing.id,
              tenant_name: tenant.full_name,
              phone: tenant.phone,
              end_date: existing.end_date
            }
          });
        }
        existing.status = 'ENDED';
      }

      const newId = db.memoryStore.contracts.length > 0 ? Math.max(...db.memoryStore.contracts.map(c => c.id)) + 1 : 1;
      const newContract = {
        id: newId,
        user_id: userId,
        room_id: parseInt(room_id, 10),
        tenant_id: parseInt(tenant_id, 10),
        start_date,
        end_date: end_date || null,
        deposit: Number(deposit) || 0,
        rent_price: Number(rent_price),
        status: 'ACTIVE'
      };
      db.memoryStore.contracts.push(newContract);
      room.status = 'OCCUPIED';

      if (Array.isArray(roommate_ids) && roommate_ids.length > 0) {
        for (const rId of roommate_ids) {
          db.memoryStore.contract_tenants.push({ contract_id: newId, tenant_id: parseInt(rId, 10) });
        }
      }

      return res.status(201).json({ success: true, message: 'Tạo hợp đồng thành công', data: newContract });
    }
  } catch (error) {
    return res.status(500).json({ success: false, message: 'Lỗi tạo hợp đồng', error: error.message });
  }
};

exports.updateContract = async (req, res) => {
  try {
    const userId = req.user?.id || 1;
    const id = parseInt(req.params.id, 10);
    const { start_date, end_date, deposit, rent_price, status } = req.body;

    if (db.isConnected) {
      const update = await db.query(
        `UPDATE contracts 
         SET start_date = COALESCE($1, start_date),
             end_date = COALESCE($2, end_date),
             deposit = COALESCE($3, deposit),
             rent_price = COALESCE($4, rent_price),
             status = COALESCE($5, status)
         WHERE id = $6 AND user_id = $7 RETURNING *`,
        [start_date, end_date, deposit, rent_price, status, id, userId]
      );
      if (update.rows.length === 0) {
        return res.status(404).json({ success: false, message: 'Không tìm thấy hợp đồng' });
      }
      return res.json({ success: true, message: 'Cập nhật hợp đồng thành công', data: update.rows[0] });
    } else {
      const contract = db.memoryStore.contracts.find(c => c.id === id && (c.user_id || 1) === userId);
      if (!contract) {
        return res.status(404).json({ success: false, message: 'Không tìm thấy hợp đồng' });
      }
      if (start_date !== undefined) contract.start_date = start_date;
      if (end_date !== undefined) contract.end_date = end_date;
      if (deposit !== undefined) contract.deposit = Number(deposit);
      if (rent_price !== undefined) contract.rent_price = Number(rent_price);
      if (status !== undefined) contract.status = status;
      return res.json({ success: true, message: 'Cập nhật hợp đồng thành công', data: contract });
    }
  } catch (error) {
    return res.status(500).json({ success: false, message: 'Lỗi cập nhật hợp đồng', error: error.message });
  }
};

exports.endContract = async (req, res) => {
  try {
    const userId = req.user?.id || 1;
    const id = parseInt(req.params.id, 10);
    if (db.isConnected) {
      const result = await db.query(
        `UPDATE contracts SET status = 'ENDED' WHERE id = $1 AND user_id = $2 RETURNING *`,
        [id, userId]
      );
      if (result.rows.length === 0) {
        return res.status(404).json({ success: false, message: 'Không tìm thấy hợp đồng' });
      }
      const contract = result.rows[0];
      // Check if any other active contracts for this room
      const otherActive = await db.query(
        `SELECT id FROM contracts WHERE room_id = $1 AND status = 'ACTIVE' AND user_id = $2`,
        [contract.room_id, userId]
      );
      if (otherActive.rows.length === 0) {
        await db.query(`UPDATE rooms SET status = 'AVAILABLE' WHERE id = $1 AND user_id = $2`, [contract.room_id, userId]);
      }
      return res.json({ success: true, message: 'Kết thúc hợp đồng thành công', data: contract });
    } else {
      const contract = db.memoryStore.contracts.find(c => c.id === id && (c.user_id || 1) === userId);
      if (!contract) {
        return res.status(404).json({ success: false, message: 'Không tìm thấy hợp đồng' });
      }
      contract.status = 'ENDED';
      const hasOtherActive = db.memoryStore.contracts.some(c => c.room_id === contract.room_id && c.status === 'ACTIVE' && (c.user_id || 1) === userId);
      if (!hasOtherActive) {
        const room = db.memoryStore.rooms.find(r => r.id === contract.room_id && (r.user_id || 1) === userId);
        if (room) room.status = 'AVAILABLE';
      }
      return res.json({ success: true, message: 'Kết thúc hợp đồng thành công', data: contract });
    }
  } catch (error) {
    return res.status(500).json({ success: false, message: 'Lỗi kết thúc hợp đồng', error: error.message });
  }
};

exports.addRoommate = async (req,res) => {
  const reject=(message,status=400)=>{const error=new Error(message);error.status=status;throw error;};
  try {
    const userId=req.user.id, contractId=Number(req.params.id);
    const {tenant_id,new_tenant}=req.body;
    if (!Number.isSafeInteger(contractId)||contractId<=0) reject('Mã hợp đồng không hợp lệ');
    if (!!tenant_id===!!new_tenant) reject('Chọn một khách đã có hoặc nhập thông tin khách mới');
    let profile=null;
    if (new_tenant) {
      if (typeof new_tenant!=='object'||Array.isArray(new_tenant)) reject('Thông tin khách mới không hợp lệ');
      const clean=key=>typeof new_tenant[key]==='string'?new_tenant[key].trim():'';
      profile={full_name:clean('full_name'),phone:clean('phone'),id_card:clean('id_card'),hometown:clean('hometown'),birth_date:clean('birth_date')};
      if(!profile.full_name||profile.full_name.length>100) reject('Vui lòng nhập họ tên, tối đa 100 ký tự');
      if(profile.phone&&!/^(0\d{9}|\+84\d{9})$/.test(profile.phone)) reject('Số điện thoại không hợp lệ');
      if(profile.id_card&&!/^(\d{9}|\d{12})$/.test(profile.id_card)) reject('CCCD/CMND phải có 9 hoặc 12 chữ số');
      if(profile.hometown.length>255) reject('Quê quán tối đa 255 ký tự');
      if(profile.birth_date&&(!/^\d{4}-\d{2}-\d{2}$/.test(profile.birth_date)||!Number.isFinite(Date.parse(profile.birth_date))||new Date(profile.birth_date).toISOString().slice(0,10)!==profile.birth_date)) reject('Ngày sinh không hợp lệ');
    } else if(!Number.isSafeInteger(Number(tenant_id))||Number(tenant_id)<=0) reject('Mã khách thuê không hợp lệ');
    await db.withTransaction(async client=>{
      const result=await client.query('SELECT id,tenant_id,status FROM contracts WHERE id=$1 AND user_id=$2 FOR UPDATE',[contractId,userId]);
      if(!result.rows.length) reject('Không tìm thấy hợp đồng',404);
      const contract=result.rows[0];
      if(contract.status!=='ACTIVE') reject('Chỉ được thêm người ở cùng vào hợp đồng đang hiệu lực',409);
      let selectedId=Number(tenant_id);
      if(profile) {
        const duplicate=await client.query("SELECT id FROM tenants WHERE user_id=$1 AND (($2<>'' AND id_card=$2) OR ($3<>'' AND phone=$3 AND LOWER(TRIM(full_name))=LOWER($4))) LIMIT 1",[userId,profile.id_card,profile.phone,profile.full_name]);
        if(duplicate.rows.length) reject('Khách này đã có hồ sơ. Vui lòng chọn từ danh sách khách đã có.',409);
        const inserted=await client.query('INSERT INTO tenants(user_id,full_name,phone,id_card,birth_date,hometown) VALUES($1,$2,$3,$4,$5,$6) RETURNING id',[userId,profile.full_name,profile.phone||null,profile.id_card||null,profile.birth_date||null,profile.hometown||null]);
        selectedId=Number(inserted.rows[0].id);
      } else {
        const tenant=await client.query('SELECT id FROM tenants WHERE id=$1 AND user_id=$2 FOR UPDATE',[selectedId,userId]);
        if(!tenant.rows.length) reject('Không tìm thấy khách thuê thuộc tài khoản của bạn',404);
      }
      if(selectedId===Number(contract.tenant_id)) reject('Người đại diện đã được tính trong phòng, không thể thêm trùng',409);
      const exists=await client.query('SELECT 1 FROM contract_tenants WHERE contract_id=$1 AND tenant_id=$2',[contractId,selectedId]);
      if(exists.rows.length) reject('Khách này đã có trong danh sách người ở cùng',409);
      await client.query('INSERT INTO contract_tenants(contract_id,tenant_id) VALUES($1,$2)',[contractId,selectedId]);
    });
    return res.json({success:true,message:profile?'Đã tạo hồ sơ khách mới và thêm vào phòng':'Đã thêm người ở cùng vào hợp đồng'});
  } catch(error) {
    return res.status(error.status||(error.code==='23505'?409:500)).json({success:false,message:error.status?error.message:error.code==='23505'?'Khách này đã có trong phòng':'Không thể thêm người ở cùng. Vui lòng thử lại.'});
  }
};


exports.removeRoommate = async (req, res) => {
  try {
    const userId = req.user?.id || 1;
    const contractId = parseInt(req.params.id, 10);
    const tenantId = parseInt(req.params.tenantId, 10);

    if (db.isConnected) {
      const cCheck = await db.query('SELECT id FROM contracts WHERE id = $1 AND user_id = $2', [contractId, userId]);
      if (cCheck.rows.length === 0) {
        return res.status(404).json({ success: false, message: 'Không tìm thấy hợp đồng' });
      }
      await db.query(
        `DELETE FROM contract_tenants WHERE contract_id = $1 AND tenant_id = $2`,
        [contractId, tenantId]
      );
      return res.json({ success: true, message: 'Đã xóa người ở cùng khỏi hợp đồng' });
    } else {
      const contract = db.memoryStore.contracts.find(c => c.id === contractId && (c.user_id || 1) === userId);
      if (!contract) {
        return res.status(404).json({ success: false, message: 'Không tìm thấy hợp đồng' });
      }
      const idx = db.memoryStore.contract_tenants.findIndex(ct => ct.contract_id === contractId && ct.tenant_id === tenantId);
      if (idx !== -1) {
        db.memoryStore.contract_tenants.splice(idx, 1);
      }
      return res.json({ success: true, message: 'Đã xóa người ở cùng khỏi hợp đồng' });
    }
  } catch (error) {
    return res.status(500).json({ success: false, message: 'Lỗi xóa người ở cùng', error: error.message });
  }
};

exports.extendContract = async (req, res) => {
  try {
    const userId = req.user?.id || 1;
    const id = parseInt(req.params.id, 10);
    const { new_end_date, end_date, rent_price } = req.body;
    const targetEndDate = new_end_date || end_date;

    if (!targetEndDate) {
      return res.status(400).json({ success: false, message: 'Vui lòng cung cấp ngày kết thúc mới' });
    }

    if (db.isConnected) {
      const cCheck = await db.query('SELECT * FROM contracts WHERE id = $1 AND user_id = $2', [id, userId]);
      if (cCheck.rows.length === 0) {
        return res.status(404).json({ success: false, message: 'Không tìm thấy hợp đồng' });
      }
      const oldContract = cCheck.rows[0];
      if (new Date(targetEndDate) <= new Date(oldContract.start_date)) {
        return res.status(400).json({ success: false, message: 'Ngày gia hạn phải sau ngày bắt đầu hợp đồng' });
      }

      const update = await db.query(
        `UPDATE contracts 
         SET end_date = $1,
             rent_price = COALESCE($2, rent_price),
             status = 'ACTIVE'
         WHERE id = $3 AND user_id = $4 RETURNING *`,
        [targetEndDate, rent_price || null, id, userId]
      );

      // Đảm bảo trạng thái phòng là OCCUPIED
      await db.query(`UPDATE rooms SET status = 'OCCUPIED' WHERE id = $1 AND user_id = $2`, [oldContract.room_id, userId]);

      return res.json({ success: true, message: 'Gia hạn hợp đồng thành công', data: update.rows[0] });
    } else {
      const contract = db.memoryStore.contracts.find(c => c.id === id && (c.user_id || 1) === userId);
      if (!contract) {
        return res.status(404).json({ success: false, message: 'Không tìm thấy hợp đồng' });
      }
      if (new Date(targetEndDate) <= new Date(contract.start_date)) {
        return res.status(400).json({ success: false, message: 'Ngày gia hạn phải sau ngày bắt đầu hợp đồng' });
      }

      contract.end_date = targetEndDate;
      if (rent_price !== undefined && rent_price !== null) contract.rent_price = Number(rent_price);
      contract.status = 'ACTIVE';

      const room = db.memoryStore.rooms.find(r => r.id === contract.room_id && (r.user_id || 1) === userId);
      if (room) room.status = 'OCCUPIED';

      return res.json({ success: true, message: 'Gia hạn hợp đồng thành công', data: contract });
    }
  } catch (error) {
    return res.status(500).json({ success: false, message: 'Lỗi gia hạn hợp đồng', error: error.message });
  }
};

