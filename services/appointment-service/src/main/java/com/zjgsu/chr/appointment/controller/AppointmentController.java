package com.zjgsu.chr.appointment.controller;

import com.zjgsu.chr.appointment.model.Appointment;
import com.zjgsu.chr.appointment.service.AppointmentService;
import jakarta.validation.Valid;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import java.net.URI;
import java.time.LocalDateTime;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PatchMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/appointments")
public class AppointmentController {

    private final AppointmentService appointmentService;

    private final BookingGuard guard;

    public AppointmentController(AppointmentService appointmentService, BookingGuard guard) {
        this.guard = guard;
        this.appointmentService = appointmentService;
    }

    @GetMapping
    public java.util.List<Appointment> list() { return appointmentService.findAll(); }
    @PatchMapping("/{id}/status")
    public Appointment status(@PathVariable Long id, @Valid @RequestBody StatusRequest request) { return appointmentService.changeStatus(id, request.status()); }
    public record StatusRequest(@NotBlank String status) { }

    @PostMapping
    public ResponseEntity<AppointmentResponse> create(
            @org.springframework.web.bind.annotation.RequestHeader("X-User-Name") String user,
            @org.springframework.web.bind.annotation.RequestHeader(value="Idempotency-Key", required=false) String key,
            @Valid @RequestBody CreateAppointmentRequest request) {
        AppointmentService.AppointmentCreated created = guard.book(user, key, request);
        Appointment appointment = created.appointment();
        return ResponseEntity.created(URI.create("/api/appointments/" + appointment.getId()))
                .body(new AppointmentResponse(appointment.getId(), appointment.getPetId(),
                        appointment.getAppointmentTime(), appointment.getReason(),
                        appointment.getStatus(), created.petInstanceId()));
    }

    public record CreateAppointmentRequest(@NotNull Long petId, @NotNull LocalDateTime appointmentTime,
                                           @NotBlank String reason) { }
    public record AppointmentResponse(Long id, Long petId, LocalDateTime appointmentTime,
                                      String reason, String status, String petInstanceId) { }
}
