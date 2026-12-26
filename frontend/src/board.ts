export interface Customer { id:string; name:string; location:string }
export interface Technician { id:string; name:string }
export type Role = 'MANAGER'|'DISPATCH'|'AUDITOR';
export type Stage = 'SCHEDULED'|'ACTIVE'|'COMPLETE'|'INVOICED'|'PAID'|'CANCELLED';
export interface Job {
  id:string; ticket:number; customer:string; technician:string;
  demo:boolean; description:string; date:string; hour:number; amount:number; stage:Stage;
}
export interface Board {
  workspace:'NORTH'|'SOUTH'; role:Role;
  customers:Customer[]; technicians:Technician[]; jobs:Job[];
  audit:{ actor:Role; action:string; subject:string; occurred:number }[];
}

const labels:Record<string,[string,string]> = {
  MANAGER:['Manager','Gerente'], DISPATCH:['Dispatcher','Coordinador'], AUDITOR:['Auditor','Auditor'],
  SCHEDULED:['Scheduled','Programada'], ACTIVE:['In progress','En curso'], COMPLETE:['Completed','Finalizada'],
  INVOICED:['Invoiced','Facturada'], PAID:['Paid','Pagada'], CANCELLED:['Cancelled','Cancelada'],
  CUSTOMER:['Customer added','Cliente agregado'], TECHNICIAN:['Technician added','Técnico agregado'],
  FILTER:['Replace air filters','Cambio de filtros de aire'], UNIT:['Repair rooftop unit','Reparación de unidad de techo'],
  SENSOR:['Calibrate thermostat','Calibración del termostato'], CHECK:['Seasonal maintenance','Mantenimiento de temporada'],
  DUCT:['Inspect ductwork','Inspección de ductos'],
  CONFLICT:['This time or ID is taken. Choose a different slot.','Ese horario o identificador está ocupado. Elige otro turno.'],
  DENIED:['Your role cannot perform this action.','Tu rol no permite esta acción.'],
  STAGE:['The order has changed. Reload to continue.','La orden cambió. Recarga para continuar.'],
  STALE:['Office changed in another tab. Reload to continue.','Cambiaste de empresa en otra pestaña. Recarga para continuar.'],
  LIMIT:['Demo limit reached. Try the other company.','Límite de la demo alcanzado. Prueba la otra empresa.'],
  EXPIRED:['Your session expired. Reload to start over.','Tu sesión venció. Recarga para empezar de nuevo.'],
  MISSING:['Record unavailable. Reload to continue.','Registro no disponible. Recarga para continuar.'],
  INVALID:['Check the form fields and try again.','Revisa los campos y vuelve a intentarlo.'],
  DATE:['Choose a year from 2000 to 2100.','Elige un año entre 2000 y 2100.'],
  NETWORK:['Unable to connect. Please retry.','No se pudo conectar. Intenta nuevamente.'],
  board:['Dispatch board','Panel de órdenes'], customers:['Customers','Clientes'],
  technicians:['Technicians','Técnicos'], audit:['Activity log','Historial'],
  newCustomer:['New customer','Nuevo cliente'], newTech:['New technician','Nuevo técnico'],
  newJob:['New order','Nueva orden'], detail:['Work order','Orden de servicio']
};
export function label(key:string,es:boolean){
  return labels[key]?.[es?1:0] ?? key;
}
const portfolio = /(^|\.)carlosrcardoza\.uk$/.test(location.hostname);
export function isSpanish(){
  if(portfolio) return document.cookie.split('; ').includes('cc_lang=es');
  try { return localStorage.getItem('cc_lang')==='es'; } catch { return false; }
}
export function setLanguage(es:boolean) {
  const lang = es?'es':'en';
  document.documentElement.lang=lang;
  if(portfolio) document.cookie=`cc_lang=${lang}; Path=/; Domain=carlosrcardoza.uk; Max-Age=31536000; Secure; SameSite=Lax`;
  else try { localStorage.setItem('cc_lang',lang); } catch { /* Browser storage can be disabled. */ }
}
export function easternDate(){
  return new Intl.DateTimeFormat('sv-SE',{timeZone:'America/New_York'}).format(new Date());
}
export function occupied(board:Board,tech:string,date:string,hour:number){
  return board.jobs.some(j=>j.technician===tech && j.date===date && j.hour===hour && j.stage!=='CANCELLED');
}
export async function request(route:string,body?:object):Promise<Board>{
  const response=await fetch('api/'+route,body ? {
    method:'POST',headers:{'Content-Type':'application/json'},body:JSON.stringify(body)
  }:{cache:'no-store'});
  const data=await response.json();
  if(!response.ok) throw data.code || (response.status===400?'INVALID':'NETWORK');
  return data;
}

