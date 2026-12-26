package dev.crcardoza.desk;

import jakarta.servlet.http.HttpSession;
import jakarta.validation.Valid;
import java.util.Map;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;
import static dev.crcardoza.desk.Model.*;

@RestController
@RequestMapping("/api")
class BoardApi {
    private final Dispatch dispatch;
    BoardApi(Dispatch dispatch) { this.dispatch=dispatch; }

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

    @PostMapping("/workspace")
    Board workspace(HttpSession session,@RequestBody @Valid OfficeChange change) {
        return dispatch.execute(visitor(session),change);
    }

    @PostMapping("/role")
    Board persona(HttpSession session,@RequestBody @Valid PersonaChange change) {
        return dispatch.execute(visitor(session),change);
    }

    @PostMapping("/customers")
    Board customer(HttpSession session,@RequestBody @Valid AddCustomer data) {
        return dispatch.execute(visitor(session),data);
    }

    @PostMapping("/technicians")
    Board technician(HttpSession session,@RequestBody @Valid AddTechnician data) {
        return dispatch.execute(visitor(session),data);
    }

    @PostMapping("/jobs")
    Board schedule(HttpSession session,@RequestBody @Valid Schedule data) {
        return dispatch.execute(visitor(session),data);
    }

    @PostMapping("/transition")
    Board progress(HttpSession session,@RequestBody @Valid Transition data) {
        return dispatch.execute(visitor(session),data);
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

