package dev.crcardoza.desk;

import java.net.*;
import java.net.http.*;
import java.util.UUID;
import java.util.concurrent.*;
import java.util.stream.IntStream;
import java.time.Instant;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.web.server.LocalServerPort;
import org.springframework.jdbc.core.JdbcTemplate;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.json.JsonMapper;
import static org.assertj.core.api.Assertions.*;

@SpringBootTest(webEnvironment=SpringBootTest.WebEnvironment.RANDOM_PORT, properties="spring.datasource.url=jdbc:h2:mem:desk_test;MODE=PostgreSQL;DB_CLOSE_DELAY=-1")
class DispatchTest {
    @LocalServerPort int port;
    @Autowired JdbcTemplate db;
    final JsonMapper json=JsonMapper.builder().build();

    class Person {
        final HttpClient client=HttpClient.newBuilder().cookieHandler(new CookieManager(null,CookiePolicy.ACCEPT_ALL)).build();
        HttpResponse<String> call(String route,String body) {
            try {
                var builder=HttpRequest.newBuilder(URI.create("http://127.0.0.1:"+port+"/api/"+route));
                if (body!=null) builder.header("Content-Type","application/json").POST(HttpRequest.BodyPublishers.ofString(body));
                return client.send(builder.build(),HttpResponse.BodyHandlers.ofString());
            } catch(Exception e){ throw new RuntimeException(e); }
        }
        JsonNode read(){
            var r=call("board",null);
            assertThat(r.statusCode()).as(r.body()).isEqualTo(200);
            return json.readTree(r.body());
        }
        void expect(int status,String route,String body) {
            var r=call(route,body);
            assertThat(r.statusCode()).as(r.body()).isEqualTo(status);
        }
    }
    String uuid(){return UUID.randomUUID().toString();}
    String job(JsonNode board,String id) {
        return """
          {"workspace":"NORTH","id":"%s","customer":"%s","technician":"%s","description":"Load test","date":"2030-07-01","hour":12,"amount":99.99}
          """.formatted(id,board.get("customers").get(0).get("id").asString(),board.get("technicians").get(0).get("id").asString());
    }
    String stage(String id,String next){
        return """
          {"workspace":"NORTH","id":"%s","next":"%s"}
          """.formatted(id,next);
    }

    @Test void boundariesAndStaleContext() {
        Person a=new Person(), b=new Person();
        var board=a.read();b.read();
        String id=uuid();
        a.expect(200,"jobs",job(board,id));
        b.expect(404,"transition",stage(id,"ACTIVE"));
        b.expect(404,"jobs",job(board,uuid()));
        assertThat(b.read().toString()).doesNotContain("Load test");
        a.expect(200,"workspace","{\"workspace\":\"SOUTH\"}");
        assertThat(a.read().toString()).doesNotContain("Load test");
        a.expect(409,"transition",stage(id,"ACTIVE"));
        a.expect(404,"transition",stage(id,"ACTIVE").replace("NORTH","SOUTH"));
        a.expect(400,"workspace","{\"workspace\":\"UNKNOWN\"}");
    }

    @Test void rolesAndOneWayBilling() {
        var p=new Person();
        var board=p.read();
        String id=uuid();
        p.expect(400,"jobs",job(board,id).replace("99.99","-1"));
        p.expect(200,"jobs",job(board,id));
        p.expect(200,"jobs",job(board,id));
        p.expect(409,"transition",stage(id,"PAID"));
        p.expect(200,"role","{\"role\":\"AUDITOR\"}");
        p.expect(403,"transition",stage(id,"ACTIVE"));
        p.expect(200,"role","{\"role\":\"DISPATCH\"}");
        p.expect(200,"transition",stage(id,"ACTIVE"));
        p.expect(200,"transition",stage(id,"COMPLETE"));
        p.expect(403,"transition",stage(id,"INVOICED"));
        p.expect(200,"role","{\"role\":\"MANAGER\"}");
        p.expect(200,"transition",stage(id,"INVOICED"));
        p.expect(200,"transition",stage(id,"PAID"));
        p.expect(200,"transition",stage(id,"PAID"));
        p.expect(409,"transition",stage(id,"ACTIVE"));
        assertThat(p.read().get("jobs").toString()).contains("99.99","PAID");
    }

    @Test void parallelOrdersHaveOneWinnerAndCancellationReleasesSlot() {
        Person p=new Person();
        var board=p.read();
        var attempts=IntStream.range(0,6).mapToObj(i->CompletableFuture.supplyAsync(
            ()->p.call("jobs",job(board,uuid())).statusCode())).toList();
        assertThat(attempts.stream().map(CompletableFuture::join)).containsExactlyInAnyOrder(200,409,409,409,409,409);
        var result=p.read().get("jobs");
        for(var j:result) if(j.get("description").asString().equals("Load test")){
            p.expect(200,"transition",stage(j.get("id").asString(),"CANCELLED"));
        }
        p.expect(200,"jobs",job(board,uuid()));
    }

    @Test void expiryRemovesTheWholeSandbox() {
        var p=new Person();
        var board=p.read();
        p.expect(200,"jobs",job(board,uuid()));
        db.update("UPDATE desk_visitors SET expires_at=?",Instant.now().minusSeconds(30).toEpochMilli());
        cleanup.expire();
        assertThat(db.queryForObject("SELECT COUNT(*) FROM desk_jobs",Integer.class)).isZero();
        assertThat(p.read().toString()).doesNotContain("Load test");
    }
    @Autowired Cleanup cleanup;
    @Test void everyStageAllowsExactlyItsSuccessors() {
        for(Model.Stage current:Model.Stage.values()){
            var targets=java.util.Arrays.stream(Model.Stage.values()).filter(current::permits).toList();
            switch(current){
                case SCHEDULED -> assertThat(targets).containsExactly(Model.Stage.ACTIVE,Model.Stage.CANCELLED);
                case ACTIVE -> assertThat(targets).containsExactly(Model.Stage.COMPLETE);
                case COMPLETE -> assertThat(targets).containsExactly(Model.Stage.INVOICED);
                case INVOICED -> assertThat(targets).containsExactly(Model.Stage.PAID);
                case PAID,CANCELLED -> assertThat(targets).isEmpty();
            }
        }
    }

    @Test void directoriesAreScopedAndRetriesAreIdempotent() {
        var p=new Person();
        String customer="""
          {"workspace":"NORTH","id":"%s","name":" Atlas ","location":" Wilson "}
          """.formatted(uuid());
        String technician="""
          {"workspace":"NORTH","id":"%s","name":" Finch "}
          """.formatted(uuid());
        p.expect(401,"customers",customer);
        var original=p.read();
        p.expect(400,"technicians",technician.replace("Finch"," "));
        p.expect(400,"customers",customer.replace("Wilson"," "));
        p.expect(200,"role","{\"role\":\"AUDITOR\"}");
        p.expect(403,"customers",customer);
        p.expect(200,"role","{\"role\":\"DISPATCH\"}");
        p.expect(403,"technicians",technician);
        p.expect(200,"customers",customer);
        p.expect(200,"role","{\"role\":\"MANAGER\"}");
        p.expect(200,"customers",customer);
        p.expect(200,"technicians",technician);
        p.expect(200,"technicians",technician);
        p.expect(409,"technicians",technician.replace("Finch","Hugo"));
        p.expect(409,"customers",customer.replace("Wilson","Raleigh"));
        var result=p.read();
        assertThat(result.get("customers").size()).isEqualTo(original.get("customers").size()+1);
        assertThat(result.get("technicians").size()).isEqualTo(original.get("technicians").size()+1);
        assertThat(result.get("audit").size()).isEqualTo(original.get("audit").size()+2);
        assertThat(result.get("customers").toString()).contains("\"Atlas\"","\"Wilson\"");
        assertThat(result.get("technicians").toString()).contains("\"Finch\"");
        assertThat(result.get("audit").get(0).get("action").asString()).isEqualTo("TECHNICIAN");
        assertThat(result.get("audit").get(1).get("action").asString()).isEqualTo("CUSTOMER");
        p.expect(200,"workspace","{\"workspace\":\"SOUTH\"}");
        assertThat(p.read().toString()).doesNotContain("Atlas","Wilson","Finch");
    }

    @Test void rejectFractionalSlotsAndUnexpectedFields() {
        var p=new Person();
        var board=p.read();
        String body=job(board,uuid());
        p.expect(400,"jobs",body.replace(":12,",":12.5,"));
        p.expect(400,"jobs",body.replace("2030-","2101-"));
        p.expect(400,"jobs",body.replace("2030-","1999-"));
        p.expect(400,"jobs",body.replace(":12,",":18,"));
        p.expect(400,"jobs",body.replace(":12,",":7,"));
        p.expect(400,"jobs",body.replace("99.99","12.345"));
        p.expect(400,"role","{\"role\":\"MANAGER\",\"visitor\":\"root\"}");
        p.expect(400,"role","{\"role\":1}");
        assertThat(p.read().get("jobs").size()).isEqualTo(board.get("jobs").size());
    }
}
