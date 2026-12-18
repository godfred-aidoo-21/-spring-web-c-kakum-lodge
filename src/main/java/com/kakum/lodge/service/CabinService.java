package com.kakum.lodge.service;

import com.kakum.lodge.dto.CabinRequest;
import com.kakum.lodge.dto.CabinResponse;
import com.kakum.lodge.exception.NotFoundException;
import com.kakum.lodge.model.Cabin;
import com.kakum.lodge.repository.CabinRepository;
import org.springframework.stereotype.Service;

import java.util.List;

@Service
public class CabinService {

    private final CabinRepository cabins;

    public CabinService(CabinRepository cabins) {
        this.cabins = cabins;
    }

    public List<CabinResponse> list() {
        return cabins.findAll().stream()
                .map(CabinService::toResponse)
                .toList();
    }

    public CabinResponse get(Long id) {
        return toResponse(find(id));
    }

    public CabinResponse create(CabinRequest request) {
        Cabin cabin = new Cabin(null, request.name(), request.sleeps(), request.nightlyRate());
        return toResponse(cabins.save(cabin));
    }

    public CabinResponse update(Long id, CabinRequest request) {
        find(id);
        Cabin cabin = new Cabin(id, request.name(), request.sleeps(), request.nightlyRate());
        return toResponse(cabins.save(cabin));
    }

    public void delete(Long id) {
        find(id);
        cabins.deleteById(id);
    }

    private Cabin find(Long id) {
        return cabins.findById(id)
                .orElseThrow(() -> new NotFoundException("Cabin " + id + " not found"));
    }

    static CabinResponse toResponse(Cabin cabin) {
        return new CabinResponse(cabin.getId(), cabin.getName(), cabin.getSleeps(), cabin.getNightlyRate());
    }
}
