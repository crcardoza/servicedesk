package dev.crcardoza.desk;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.ZoneId;
import java.util.List;
import java.util.UUID;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import static dev.crcardoza.desk.Model.*;

@Service
class Dispatch {
    private static final ZoneId EASTERN = ZoneId.of("America/New_York");
    private final JdbcTemplate db;
    Dispatch(JdbcTemplate jdbc) { this.db=jdbc; }

    // Lock one demo, never the whole service. All commands see a stable active office.
    @Transactional
    public Board execute(String visitor,Object command) {
        List<String> locked=db.queryForList("SELECT visitor FROM desk_visitors WHERE visitor=? FOR UPDATE",String.class,visitor);
        long now=System.currentTimeMillis();
        if (locked.isEmpty()) {
            if (command!=null) throw new Reject(401,"EXPIRED");
            db.update("INSERT INTO desk_visitors VALUES (?,?,?,?)",visitor,"NORTH","MANAGER",now+1800000);
            seed(visitor,Workspace.NORTH);
            seed(visitor,Workspace.SOUTH);
        }
        db.update("UPDATE desk_visitors SET expires_at=? WHERE visitor=?",now+1800000,visitor);
        if(command instanceof OfficeChange o)
            db.update("UPDATE desk_visitors SET active_office=? WHERE visitor=?",o.workspace().name(),visitor);
        if(command instanceof PersonaChange p)
            db.update("UPDATE desk_visitors SET persona=? WHERE visitor=?",p.role().name(),visitor);
        Context c=db.queryForObject("""
            SELECT o.tenant,o.office,v.persona FROM desk_visitors v
            JOIN desk_offices o ON o.visitor=v.visitor AND o.office=v.active_office
            WHERE v.visitor=?
            """,(rs,i)->new Context(visitor,rs.getString(1),Workspace.valueOf(rs.getString(2)),Role.valueOf(rs.getString(3))),visitor);
        if(command instanceof AddCustomer a) customer(c,a);
        if(command instanceof AddTechnician a) technician(c,a);
        if(command instanceof Schedule a) schedule(c,a);
        if(command instanceof Transition a) transition(c,a);
        return board(c);
    }

    private void authorize(Context c,Workspace expected,boolean managerOnly) {
        if(c.workspace()!=expected) throw new Reject(409,"STALE");
        if(c.role()==Role.AUDITOR || (managerOnly && c.role()!=Role.MANAGER)) throw new Reject(403,"DENIED");
    }

    private boolean exists(String sql,Object... args) {
        return db.queryForObject(sql,Integer.class,args)>0;
    }

    private void customer(Context c,AddCustomer data) {
        authorize(c,data.workspace(),false);
        String id=data.id().toString();
        if(exists("SELECT COUNT(*) FROM desk_customers WHERE tenant=? AND id=? AND display_name=? AND location=?",
                c.tenant(),id,data.name().strip(),data.location().strip())) return;
        if(db.queryForObject("SELECT COUNT(*) FROM desk_customers WHERE tenant=?",Integer.class,c.tenant())>=60) throw new Reject(429,"LIMIT");
        db.update("INSERT INTO desk_customers VALUES(?,?,?,?)",c.tenant(),id,data.name().strip(),data.location().strip());
        log(c,"CUSTOMER",data.name().strip());
    }

    private void technician(Context c,AddTechnician data) {
        authorize(c,data.workspace(),true);
        String id=data.id().toString();
        if(exists("SELECT COUNT(*) FROM desk_technicians WHERE tenant=? AND id=? AND display_name=?",
                c.tenant(),id,data.name().strip())) return;
        if(db.queryForObject("SELECT COUNT(*) FROM desk_technicians WHERE tenant=?",Integer.class,c.tenant())>=20)
            throw new Reject(429,"LIMIT");
        db.update("INSERT INTO desk_technicians VALUES(?,?,?)",c.tenant(),id,data.name().strip());
        log(c,"TECHNICIAN",data.name().strip());
    }

    private void schedule(Context c,Schedule data) {
        authorize(c,data.workspace(),false);
        if(data.date().getYear()<2000 || data.date().getYear()>2100) throw new Reject(400,"DATE");
        String customer=data.customer().toString(), tech=data.technician().toString(), id=data.id().toString();
        if(!exists("SELECT COUNT(*) FROM desk_customers WHERE tenant=? AND id=?",c.tenant(),customer)
                || !exists("SELECT COUNT(*) FROM desk_technicians WHERE tenant=? AND id=?",c.tenant(),tech))
            throw new Reject(404,"MISSING");
        if(exists("""
             SELECT COUNT(*) FROM desk_jobs WHERE tenant=? AND id=? AND customer=? AND technician=?
             AND description=? AND service_date=? AND slot=? AND amount=?
             """,c.tenant(),id,customer,tech,data.description().strip(),data.date(),data.hour(),data.amount())) return;
        int count=db.queryForObject("SELECT COUNT(*) FROM desk_jobs WHERE tenant=?",Integer.class,c.tenant());
        if(count>=100) throw new Reject(429,"LIMIT");
        add(c,new Job(id,1001+count,customer,tech,data.description().strip(),false,data.date(),
                data.hour(),data.amount(),Stage.SCHEDULED));
    }

    private void add(Context c,Job job) {
        db.update("INSERT INTO desk_jobs VALUES(?,?,?,?,?,?,?,?,?,?,?)",
                c.tenant(),job.id(),job.ticket(),job.customer(),job.technician(),job.description(),job.demo(),
                job.date(),job.hour(),job.amount(),job.stage().name());
        db.update("INSERT INTO desk_reservations VALUES(?,?,?,?,?)",c.tenant(),job.technician(),job.id(),job.date(),job.hour());
        log(c,job.stage().name(),"#"+job.ticket());
    }

    private void transition(Context c,Transition data) {
        Stage next=data.next();
        authorize(c,data.workspace(),next==Stage.INVOICED || next==Stage.PAID || next==Stage.CANCELLED);
        var found=db.queryForList("SELECT ticket,stage FROM desk_jobs WHERE tenant=? AND id=?",c.tenant(),data.id().toString());
        if(found.isEmpty()) throw new Reject(404,"MISSING");
        Stage current=Stage.valueOf(found.getFirst().get("stage").toString());
        if(current==next) return;
        if(!current.permits(next)) throw new Reject(409,"STAGE");
        db.update("UPDATE desk_jobs SET stage=? WHERE tenant=? AND id=?",next.name(),c.tenant(),data.id().toString());
        if(next==Stage.CANCELLED)
            db.update("DELETE FROM desk_reservations WHERE tenant=? AND job=?",c.tenant(),data.id().toString());
        log(c,next.name(),"#"+found.getFirst().get("ticket"));
    }

    private void log(Context c,String action,String subject) {
        db.update("INSERT INTO desk_events(tenant,actor,action_type,subject,occurred) VALUES(?,?,?,?,?)",
                c.tenant(),c.role().name(),action,subject,System.currentTimeMillis());
    }

    private Board board(Context c) {
        var customers=db.query("SELECT * FROM desk_customers WHERE tenant=? ORDER BY display_name,id",
                (rs,i)->new Customer(rs.getString("id"),rs.getString("display_name"),rs.getString("location")),c.tenant());
        var team=db.query("SELECT * FROM desk_technicians WHERE tenant=? ORDER BY display_name,id",
                (rs,i)->new Technician(rs.getString("id"),rs.getString("display_name")),c.tenant());
        var jobs=db.query("SELECT * FROM desk_jobs WHERE tenant=? ORDER BY service_date,slot,ticket",
                (rs,i)->new Job(rs.getString("id"),rs.getInt("ticket"),rs.getString("customer"),
                        rs.getString("technician"),rs.getString("description"),rs.getBoolean("demo"),
                        rs.getDate("service_date").toLocalDate(),rs.getInt("slot"),rs.getBigDecimal("amount"),
                        Stage.valueOf(rs.getString("stage"))),c.tenant());
        var history=db.query("SELECT * FROM desk_events WHERE tenant=? ORDER BY seq DESC LIMIT 80",
                (rs,i)->new Event(rs.getString("actor"),rs.getString("action_type"),rs.getString("subject"),
                        rs.getLong("occurred")),c.tenant());
        return new Board(c.workspace(),c.role(),customers,team,jobs,history);
    }

    private void seed(String visitor,Workspace workspace) {
        String tenant=UUID.randomUUID().toString();
        db.update("INSERT INTO desk_offices VALUES(?,?,?)",tenant,visitor,workspace.name());
        Context c=new Context(visitor,tenant,workspace,Role.MANAGER);
        boolean north=workspace==Workspace.NORTH;
        String[] names=north?new String[]{"Oak & Elm","Meridian Lofts","Juniper Café","Parkside Dental","Pine Street Co."}
                :new String[]{"Harbor House","Ridge Gallery","Vista Kitchen","Marlin Studio","Cedar Supply"};
        String[] locations=north?new String[]{"Cary","Raleigh","Apex","Durham","Chapel Hill"}
                :new String[]{"Garner","Clayton","Kenly","Selma","Smithfield"};
        String[] staff=north?new String[]{"Maya Reed","Jon Bell","Leo Cruz"}:new String[]{"Ella West","Ana Park","Sam Lee"};
        String[] techIds=new String[3];
        for(int i=0;i<staff.length;i++) {
            techIds[i]=UUID.randomUUID().toString();
            db.update("INSERT INTO desk_technicians VALUES(?,?,?)",tenant,techIds[i],staff[i]);
        }
        String[] tasks={"FILTER","UNIT","SENSOR","CHECK","DUCT"};
        Stage[] stages={Stage.PAID,Stage.COMPLETE,Stage.ACTIVE,Stage.SCHEDULED,Stage.SCHEDULED};
        LocalDate today=LocalDate.now(EASTERN);
        for(int i=0;i<names.length;i++) {
            String customer=UUID.randomUUID().toString();
            db.update("INSERT INTO desk_customers VALUES(?,?,?,?)",tenant,customer,names[i],locations[i]);
            add(c,new Job(UUID.randomUUID().toString(),1001+i,customer,techIds[i%3],tasks[i],true,
                    today,i*2+8,BigDecimal.valueOf((north?125:190)+i*35L),stages[i]));
        }
    }
}
