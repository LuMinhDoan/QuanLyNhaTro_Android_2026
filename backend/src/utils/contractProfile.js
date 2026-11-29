const db=require('../config/db');
module.exports=async function loadContractProfile(userId,id) {
  const result=await db.query(`SELECT c.*,r.room_code,r.floor,r.area,r.price AS standard_price,r.note AS room_note,
    t.full_name AS tenant_name,t.phone AS tenant_phone,t.id_card AS tenant_id_card,t.hometown AS tenant_hometown,t.birth_date AS tenant_birth_date,
    u.full_name AS owner_name,u.email AS owner_email,u.phone AS owner_phone
    FROM contracts c JOIN rooms r ON r.id=c.room_id JOIN tenants t ON t.id=c.tenant_id JOIN users u ON u.id=c.user_id
    WHERE c.id=$1 AND c.user_id=$2`,[id,userId]);
  if(!result.rows.length)return null;
  const contract=result.rows[0];
  const [people,services]=await Promise.all([
    db.query('SELECT t.* FROM contract_tenants ct JOIN tenants t ON t.id=ct.tenant_id WHERE ct.contract_id=$1 AND t.user_id=$2 AND t.id<>$3 ORDER BY t.full_name,t.id',[id,userId,contract.tenant_id]),
    db.query('SELECT id,name,unit,unit_price,is_metered FROM services WHERE user_id=$1 ORDER BY id',[userId])
  ]);
  contract.roommates=people.rows;contract.roommate_count=people.rows.length;contract.occupant_count=1+people.rows.length;contract.services=services.rows;
  return contract;
};
