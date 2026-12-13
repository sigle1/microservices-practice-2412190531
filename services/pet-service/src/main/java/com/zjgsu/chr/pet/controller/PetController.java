package com.zjgsu.chr.pet.controller;

import com.zjgsu.chr.pet.model.Pet;
import com.zjgsu.chr.pet.service.PetService;
import jakarta.validation.Valid;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import java.net.URI;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/pets")
public class PetController {

    private final PetService petService;
    private final String instanceId;
    private final com.zjgsu.chr.pet.service.PetCache cache;

    public PetController(PetService petService,
                         @Value("${INSTANCE_ID:pet-service}") String instanceId, com.zjgsu.chr.pet.service.PetCache cache) {
        this.petService = petService;
        this.instanceId = instanceId;
        this.cache = cache;
    }

    @GetMapping
    public java.util.List<PetResponse> list() { return petService.findAll().stream().map(this::toResponse).toList(); }

    @PutMapping("/{id}")
    public PetResponse update(@PathVariable Long id, @Valid @RequestBody UpdatePetRequest request) {
        Pet updated = petService.update(id, request.name(), request.species());
        cache.evict(id);
        return toResponse(updated);
    }

    @PostMapping
    public ResponseEntity<PetResponse> create(@Valid @RequestBody CreatePetRequest request) {
        Pet pet = petService.create(request.ownerId(), request.name(), request.species());
        return ResponseEntity.created(URI.create("/api/pets/" + pet.getId())).body(toResponse(pet));
    }

    @GetMapping("/{id}")
    public PetResponse findById(@PathVariable Long id) {
        Pet pet = cache.getOrLoad(id, () -> petService.findById(id));
        return toResponse(pet);
    }

    private PetResponse toResponse(Pet pet) {
        return new PetResponse(pet.getId(), pet.getOwnerId(), pet.getName(), pet.getSpecies(),
                instanceId);
    }

    public record UpdatePetRequest(@NotBlank String name, @NotBlank String species) { }
    public record CreatePetRequest(@NotNull Long ownerId, @NotBlank String name, @NotBlank String species) { }
    public record PetResponse(Long id, Long ownerId, String name, String species, String instanceId) { }
}
