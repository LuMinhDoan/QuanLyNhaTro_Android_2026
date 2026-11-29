const db=require('../config/db');
const loadContractProfile=require('./contractProfile');
const key=(year,month)=>`${String(year).padStart(4,'0')}-${String(month).padStart(2,'0')}`;
function index(value) {
  if(typeof value!=='string'||!/^\d{4}-(0[1-9]|1[0-2])$/.test(value)||Number(value.slice(0,4))<1)return null;
  return Number(value.slice(0,4))*12+Number(value.slice(5))-1;
}
function fromIndex(n){return key(Math.floor(n/12),n%12+1);}
function currentMonth(now=new Date()){
  const parts=new Intl.DateTimeFormat('en',{timeZone:'Asia/Ho_Chi_Minh',year:'numeric',month:'2-digit'}).formatToParts(now);
  return key(Number(parts.find(p=>p.type==='year').value),Number(parts.find(p=>p.type==='month').value));
}
function buildStatement(contract,invoices,from,to,now=new Date()){
  const monthOf=value=>typeof value==='string'?value.slice(0,7):value.toISOString().slice(0,7);
  const start=monthOf(contract.start_date);
  const periods=invoices.map(i=>key(Number(i.year),Number(i.month))).sort();
  const end=contract.end_date?monthOf(contract.end_date):currentMonth(now);
  const defaultEnd=[start,end<currentMonth(now)?end:currentMonth(now),...periods].sort().pop();
  const defaultStart=[start,...periods].sort()[0];
  const fromMonth=from||defaultStart,toMonth=to||defaultEnd;
  const first=index(fromMonth),last=index(toMonth);
  if(first==null||last==null||last<first||last-first>=600){const e=new Error('Chọn khoảng tháng hợp lệ (từ tháng không sau đến tháng, tối đa 600 tháng).');e.status=400;throw e;}
  const invoiceMap=new Map(invoices.map(i=>[key(Number(i.year),Number(i.month)),i]));
  const totals={invoiced:0,paid:0,remaining:0,credit:0,invoice_count:0,payment_count:0};
  const rows=[];
  for(let n=first;n<=last;n++){
    const period=fromIndex(n),invoice=invoiceMap.get(period);
    if(!invoice){rows.push({period,invoice_id:null,invoiced:null,paid:null,remaining:null,credit:null,status:'NOT_INVOICED',payments:[]});continue;}
    const amount=Number(invoice.total_amount),paid=Number(invoice.paid_amount),remaining=Math.max(0,amount-paid),credit=Math.max(0,paid-amount);
    if(!Number.isFinite(amount)||!Number.isFinite(paid)||amount<0||paid<0)throw new Error('Invalid financial amount');
    const payments=invoice.payments||[];
    const row={period,invoice_id:Number(invoice.id),due_date:invoice.due_date,invoiced:amount,paid,remaining,credit,status:remaining===0?'PAID':paid>0?'PARTIAL':'UNPAID',payments};
    rows.push(row);totals.invoiced+=amount;totals.paid+=paid;totals.remaining+=remaining;totals.credit+=credit;totals.invoice_count++;totals.payment_count+=payments.length;
  }
  return {contract,from_month:fromMonth,to_month:toMonth,generated_at:now.toISOString(),totals,rows};
}
async function getContractStatement(req,res){
  try{
    const id=Number(req.params.id),userId=req.user.id;
    if(!Number.isSafeInteger(id)||id<=0)return res.status(400).json({success:false,message:'Mã hợp đồng không hợp lệ'});
    const contract=await loadContractProfile(userId,id);
    if(!contract)return res.status(404).json({success:false,message:'Không tìm thấy hợp đồng thuộc tài khoản của bạn'});
    const invoices=await db.query(`SELECT i.id,i.month,i.year,i.total_amount,i.due_date,
      COALESCE(p.paid_amount,0) AS paid_amount,COALESCE(p.payments,'[]'::jsonb) AS payments
      FROM invoices i LEFT JOIN LATERAL (
        SELECT SUM(amount) AS paid_amount,JSONB_AGG(JSONB_BUILD_OBJECT('id',id,'amount',amount,'method',method,
          'paid_at',paid_at,'paid_date',TO_CHAR(paid_at AT TIME ZONE 'Asia/Ho_Chi_Minh','DD/MM/YYYY HH24:MI')) ORDER BY paid_at,id) AS payments
        FROM payments WHERE invoice_id=i.id
      ) p ON TRUE WHERE i.contract_id=$1 AND i.user_id=$2 ORDER BY i.year,i.month,i.id`,[id,userId]);
    const data=buildStatement(contract,invoices.rows,req.query.from,req.query.to);
    return res.json({success:true,data});
  }catch(error){return res.status(error.status||500).json({success:false,message:error.status?error.message:'Không tải được bảng đối chiếu thanh toán. Vui lòng thử lại.'});}
}
module.exports={getContractStatement,buildStatement};
