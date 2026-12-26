package dev.crcardoza.desk;

import jakarta.validation.constraints.*;
import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.List;
import java.util.UUID;

final class Model {
    enum Workspace { NORTH, SOUTH }
    enum Role { MANAGER, DISPATCH, AUDITOR }
    enum Stage {
        SCHEDULED, ACTIVE, COMPLETE, INVOICED, PAID, CANCELLED;
        boolean permits(Stage next) {
            return switch(this) {
                case SCHEDULED -> next==ACTIVE || next==CANCELLED;
                case ACTIVE -> next==COMPLETE;
                case COMPLETE -> next==INVOICED;
                case INVOICED -> next==PAID;
                default -> false;
            };
        }
    }

    record Context(String visitor, String tenant, Workspace workspace, Role role) {}
    sealed interface Command {}
    sealed interface DirectoryEntry extends Command { UUID id(); String name(); Workspace workspace(); }
    record OfficeChange(@NotNull Workspace workspace) implements Command {}
    record PersonaChange(@NotNull Role role) implements Command {}
    record AddCustomer(@NotNull Workspace workspace,@NotNull UUID id,
                       @NotBlank @Size(max=60) String name,@NotBlank @Size(max=90) String location) implements DirectoryEntry {}
    record AddTechnician(@NotNull Workspace workspace,@NotNull UUID id,@NotBlank @Size(max=60) String name) implements DirectoryEntry {}
    record Schedule(@NotNull Workspace workspace,@NotNull UUID id,@NotNull UUID customer,
                    @NotNull UUID technician,@NotBlank @Size(max=120) String description,@NotNull LocalDate date,
                    @NotNull @Min(8) @Max(17) Integer hour,
                    @NotNull @Positive @Digits(integer=7,fraction=2) BigDecimal amount) implements Command {}
    record Transition(@NotNull Workspace workspace,@NotNull UUID id,@NotNull Stage next) implements Command {}
    record Customer(String id,String name,String location) {}
    record Technician(String id,String name) {}
    record Job(String id,int ticket,String customer,String technician,String description,boolean demo,
               LocalDate date,int hour,BigDecimal amount,Stage stage) {}
    record Event(String actor,String action,String subject,long occurred) {}
    record Board(Workspace workspace,Role role,List<Customer> customers,List<Technician> technicians,
                 List<Job> jobs,List<Event> audit) {}
    static class Reject extends RuntimeException {
        final int status;
        Reject(int status,String code) {super(code);this.status=status;}
    }
}
