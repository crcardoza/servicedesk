package dev.crcardoza.desk;

import jakarta.servlet.http.HttpSession;
import jakarta.validation.Validator;
import tools.jackson.core.JacksonException;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.json.JsonMapper;
import java.util.Map;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;
import static dev.crcardoza.desk.Model.*;

@RestController
@RequestMapping("/api")
class BoardApi {
    private final Dispatch dispatch;
    private final JsonMapper json;
    private final Validator validator;
    private static final Map<String,Class<? extends Command>> commands=Map.of(
        "workspace",OfficeChange.class, "role",PersonaChange.class,
        "customers",AddCustomer.class, "technicians",AddTechnician.class,
        "jobs",Schedule.class, "transition",Transition.class);

    BoardApi(Dispatch dispatch,JsonMapper json,Validator validator) {
        this.dispatch=dispatch;
        this.json=json.rebuild().enable(tools.jackson.databind.cfg.EnumFeature.FAIL_ON_NUMBERS_FOR_ENUMS).build();
        this.validator=validator;
    }

    private String visitor(HttpSession session) {
        synchronized(session) {
            if(session.getAttribute("visitor")==null) session.setAttribute("visitor",java.util.UUID.randomUUID().toString());
            return (String)session.getAttribute("visitor");
        }
    }

    @GetMapping("/board")
    Board board(HttpSession session) {
        return dispatch.execute(visitor(session),null);
    }

    @PostMapping(value="/{operation}", consumes="application/json")
    Board submit(HttpSession session,@PathVariable String operation,@RequestBody JsonNode payload) {
        var type=commands.get(operation);
        if(type==null) throw new Reject(404,"MISSING");
        if(!payload.isObject()) throw new Reject(400,"INVALID");
        Command command=json.treeToValue(payload,type);
        if(!validator.validate(command).isEmpty()) throw new Reject(400,"INVALID");
        return dispatch.execute(visitor(session),command);
    }

    @ExceptionHandler(JacksonException.class)
    ResponseEntity<?> invalid() {
        return ResponseEntity.badRequest().body(Map.of("code","INVALID"));
    }

    @ExceptionHandler(Reject.class)
    ResponseEntity<?> reject(Reject reason) {
        return ResponseEntity.status(reason.status).body(Map.of("code",reason.getMessage()));
    }

    @ExceptionHandler(DataIntegrityViolationException.class)
    ResponseEntity<?> collision() {
        return ResponseEntity.status(409).body(Map.of("code","CONFLICT"));
    }
}

