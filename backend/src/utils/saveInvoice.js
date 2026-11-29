const db=require('../config/db');
module.exports=async function saveInvoice({userId,contractId,month,year,dueDate,items}) {
  const rows=items.map(item=>({description:item.description,quantity:Number(item.quantity ?? 1),unit_price:Number(item.unit_price ?? 0)}));
  if(rows.some(item=>!String(item.description || '').trim() || !Number.isFinite(item.quantity) || item.quantity<0 || !Number.isFinite(item.unit_price) || item.unit_price<0)) {
    const error=new Error('Danh sách khoản thu chưa hợp lệ. Số lượng và đơn giá phải từ 0 trở lên.');error.code='23514';throw error;
  }
  const total=rows.reduce((sum,item)=>sum+item.quantity*item.unit_price,0);
  return db.withTransaction(async client=>{
    const result=await client.query("INSERT INTO invoices(user_id,contract_id,month,year,total_amount,status,due_date) VALUES($1,$2,$3,$4,$5,'UNPAID',$6) RETURNING *",[userId,contractId,month,year,total,dueDate||null]);
    const invoice=result.rows[0];
    for(const item of rows) await client.query('INSERT INTO invoice_items(invoice_id,description,quantity,unit_price,amount) VALUES($1,$2,$3,$4,$5)',[invoice.id,item.description,item.quantity,item.unit_price,item.quantity*item.unit_price]);
    return invoice;
  });
};
