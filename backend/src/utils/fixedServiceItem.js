function isInternet(service) {
  const name=String(service.name||'').normalize('NFD').replace(/[\u0300-\u036f]/g,'').toLowerCase();
  return /internet|mang|wi[ -]?fi/.test(name);
}
function fixedServiceItem(service,contract) {
  const unit=String(service.unit||'').normalize('NFD').replace(/[\u0300-\u036f]/g,'').trim().toLowerCase();
  const people=Math.max(1,Number(contract.occupant_count)||1);
  const quantity=!isInternet(service)&&/^nguoi(?:\s*\/.*)?$/.test(unit)?people:1;
  const price=Number(service.unit_price);
  return {description:service.name,quantity,unit_price:price,amount:quantity*price};
}
module.exports={fixedServiceItem,isInternet};
