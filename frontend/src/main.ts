import {providePrimeNG} from 'primeng/config';
import Aura from '@primeuix/themes/aura';
import {definePreset} from '@primeuix/themes';
const controls=providePrimeNG({theme:{
  preset:definePreset(Aura,{semantic:{primary:{50:'{teal.50}',100:'{teal.100}',200:'{teal.200}',300:'{teal.300}',400:'{teal.400}',500:'{teal.500}',600:'{teal.600}',700:'{teal.700}',800:'{teal.800}',900:'{teal.900}',950:'{teal.950}'}}}),options:{darkModeSelector:false}}});
import {DatePickerModule} from 'primeng/datepicker';
import {PrimeNG} from 'primeng/config';
import {inject, effect as localeEffect} from '@angular/core';
import {SelectModule} from 'primeng/select';
import { Component, ElementRef, ViewChild, computed, signal } from '@angular/core';
import { FormsModule } from '@angular/forms';
import { bootstrapApplication } from '@angular/platform-browser';
import { Board, Job, Stage, easternDate, isSpanish, label, occupied, request, setLanguage } from './board';
import { Icon } from './icon';

type Panel='newCustomer'|'newTech'|'newJob'|'detail';
@Component({
  selector:'desk-root',imports:[DatePickerModule,SelectModule,FormsModule,Icon],templateUrl:'./desk.html'
})
class ServiceDesk {
  @ViewChild('dialog') dialog!:ElementRef<HTMLDialogElement>;
  board=signal<Board|null>(null);
  es=signal(isSpanish());
  busy=signal(false);
  error=signal('');
  tab=signal('board');
  panel=signal<Panel>('detail');
  query=signal('');
  readonly firstDate=new Date(2000,0,1);
  readonly lastDate=new Date(2100,11,31);
  get statusList(){return [{label:this.t('All statuses','Todos los estados'),value:''},
    ...this.stages.map(value=>({value,label:this.word(value)}))]}
  get technicianList(){return [{label:this.t('All technicians','Todo el equipo'),value:''},
    ...(this.board()?.technicians??[]).map(t=>({value:t.id,label:t.name}))]}
  filter=signal('');
  techFilter=signal('');
  selected=signal('');
  current=computed(()=>this.board()?.jobs.find(j=>j.id===this.selected()));
  jobs=computed(()=>this.board()?.jobs ?? []);
  filtered=computed(()=>this.jobs().filter(j=>{
    const c=this.customer(j);
    const text=`#${j.ticket} ${c?.name} ${c?.location} ${this.tech(j)} ${this.title(j)}`;
    return (!this.filter() || j.stage===this.filter()) && (!this.techFilter() || j.technician===this.techFilter())
      && text.toLowerCase().includes(this.query().trim().toLowerCase());
  }));
  metrics=computed(()=>{
    const orders=this.jobs().filter(j=>j.stage!=='CANCELLED');
    const done=orders.filter(j=>['COMPLETE','INVOICED','PAID'].includes(j.stage));
    const paid=orders.filter(j=>j.stage==='PAID').reduce((sum,j)=>sum+Math.round(j.amount*100),0);
    return [
      { icon:'board',text:this.t('Work orders','Órdenes'),value:orders.length },
      { icon:'time',text:this.t('In progress','En curso'),value:orders.filter(j=>j.stage==='ACTIVE').length },
      { icon:'check',text:this.t('Work completed','Finalizadas'),value:done.length },
      { icon:'money',text:this.t('Collected','Cobrado'),value:this.money(paid/100) }
    ];
  });
  readonly tabs=['board','customers','technicians','audit'];
  readonly stages:Stage[]=['SCHEDULED','ACTIVE','COMPLETE','INVOICED','PAID','CANCELLED'];
  readonly hours=[8,9,10,11,12,13,14,15,16,17];
  readonly roles=['MANAGER','DISPATCH','AUDITOR'];
  form=this.blank();

  private readonly prime = inject(PrimeNG);
  private readonly original = {...this.prime.translation};
  private readonly calendarLocale = localeEffect(()=>{
    this.prime.setTranslation(this.es()?{
      dayNames:'domingo lunes martes miércoles jueves viernes sábado'.split(' '),
      dayNamesShort:'dom lun mar mié jue vie sáb'.split(' '),
      dayNamesMin:'Do Lu Ma Mi Ju Vi Sá'.split(' '),
      monthNames:'enero febrero marzo abril mayo junio julio agosto septiembre octubre noviembre diciembre'.split(' '),
      monthNamesShort:'ene feb mar abr may jun jul ago sep oct nov dic'.split(' '),
      firstDayOfWeek:1,today:'Hoy',clear:'Borrar',chooseDate:'Elegir fecha',chooseMonth:'Elegir mes',
      chooseYear:'Elegir año',prevMonth:'Mes anterior',nextMonth:'Mes siguiente',
      prevYear:'Año anterior',nextYear:'Año siguiente',emptyMessage:'Sin resultados',
      aria:{...this.original.aria,selectAll:'Seleccionar todo',unselectAll:'Desmarcar todo'}
    }:this.original);
  });
  constructor(){
    document.documentElement.lang=this.es()?'es':'en';
    void this.load();
  }
  blank(){
    return { id:crypto.randomUUID(),name:'',location:'',customer:'',technician:'',description:'',
      date:easternDate(),hour:9,amount:null as number|null };
  }
  t(en:string,es:string){return this.es()?es:en;}
  word(key:string){return label(key,this.es());}
  toggle(){this.es.update(x=>!x);setLanguage(this.es());}
  office(){return this.board()?.workspace==='NORTH'?'North Mechanical':'South Mechanical';}
  title(j:Job){return j.demo?this.word(j.description):j.description;}
  customer(j:Job){return this.board()?.customers.find(c=>c.id===j.customer);}
  tech(j:Job){return this.board()?.technicians.find(c=>c.id===j.technician)?.name ?? '';}
  initials(name:string){return name.trim().split(/\s+/).map(s=>s[0]).slice(0,2).join('').toUpperCase();}
  money(value:number){
    return new Intl.NumberFormat(this.t('en-US','es-US'),{style:'currency',currency:'USD'}).format(value);
  }
  date(value:string|number){
    const service=typeof value==='string';
    return new Date(service?value+'T12:00:00Z':value).toLocaleString(this.t('en-US','es-US'),{
      timeZone:'America/New_York',month:'short',day:'numeric',year:'numeric',
      ...(service?{}:{hour:'numeric',minute:'2-digit'})
    });
  }
  time(hour:number){return (hour%12||12)+':00 '+(hour<12?'AM':'PM');}
  count(id:string,by:'customer'|'technician'){
    return this.jobs().filter(j=>j[by]===id && j.stage!=='CANCELLED').length;
  }
  taken(hour:number){return occupied(this.board()!,this.form.technician,this.form.date,hour);}
  suggestSlot(){
    this.form.hour=this.hours.find(h=>!this.taken(h)) ?? 8;
  }
  reset(){this.query.set('');this.filter.set('');this.techFilter.set('');}
  browse(tab:string){
    this.reset();this.tab.set(tab);this.error.set('');
  }
  async send(path:string,body?:object){
    if(this.busy()) return false;
    this.error.set('');this.busy.set(true);
    try{
      this.board.set(await request(path,body));
      return true;
    } catch(e){
      this.error.set(typeof e==='string'?e:'NETWORK');
      return false;
    } finally {this.busy.set(false);}
  }
  async load(path='board',body?:object) {
    if(await this.send(path,body)) this.browse('board');
    else if(body) this.board.update(b=>b?{...b}:null);
  }
  open(panel:Panel,id=''){
    this.form=this.blank();
    this.form.customer=this.board()!.customers[0].id;
    this.form.technician=this.board()!.technicians[0].id;
    this.suggestSlot();
    this.error.set('');
    this.selected.set(id);this.panel.set(panel);
    this.dialog.nativeElement.showModal();
  }
  close(){
    this.dialog.nativeElement.close();this.error.set('');
  }
  async save(){
    const {id,name,location,customer,technician,description,date,hour,amount}=this.form;
    const workspace=this.board()!.workspace;
    if(this.panel()==='newJob'){
      if(await this.send('jobs',{workspace,id,customer,technician,description,date,hour,amount})){
        this.reset();this.selected.set(id);this.panel.set('detail');
      }
    } else {
      const client=this.panel()==='newCustomer';
      if(await this.send(client?'customers':'technicians',client?{workspace,id,name,location}:{workspace,id,name})){
        this.close();
        this.browse(client?'customers':'technicians');
      }
    }
  }
  async move(next:Stage){
    if(next==='CANCELLED' && !confirm(this.t('Cancel this order and free its slot?','¿Cancelar esta orden y liberar el turno?'))) return;
    await this.send('transition',{workspace:this.board()!.workspace,id:this.selected(),next});
  }
  print(){window.print();}
  reload(){window.location.reload();}
}

bootstrapApplication(ServiceDesk,{providers:[controls]}).catch(console.error);

