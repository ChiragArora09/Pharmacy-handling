package com.chirag.prescriptionservice.service;

import com.chirag.prescriptionservice.dto.request.CreatePrescriberRequest;
import com.chirag.prescriptionservice.dto.response.PrescriberResponse;
import com.chirag.prescriptionservice.entity.Prescriber;
import com.chirag.prescriptionservice.exception.ConflictException;
import com.chirag.prescriptionservice.exception.ResourceNotFoundException;
import com.chirag.prescriptionservice.mapper.PrescriptionMapper;
import com.chirag.prescriptionservice.repository.PrescriberRepository;
import lombok.RequiredArgsConstructor;
import org.springframework.data.domain.Sort;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.List;

@Service
@RequiredArgsConstructor
@Transactional(readOnly = true)
public class PrescriberService {

    private final PrescriberRepository prescriberRepository;

    @Transactional
    public PrescriberResponse create(CreatePrescriberRequest request) {
        String registrationNumber = request.registrationNumber().trim();
        if (prescriberRepository.existsByRegistrationNumber(registrationNumber)) {
            throw new ConflictException("A doctor with registration number " + registrationNumber + " already exists");
        }

        Prescriber prescriber = Prescriber.builder()
                .registrationNumber(registrationNumber)
                .firstName(request.firstName().trim())
                .lastName(request.lastName().trim())
                .phone(request.phone() == null || request.phone().isBlank() ? null : request.phone().trim())
                .build();
        return PrescriptionMapper.toResponse(prescriberRepository.save(prescriber));
    }

    public PrescriberResponse getById(Long id) {
        return PrescriptionMapper.toResponse(findEntityById(id));
    }

    public List<PrescriberResponse> getAll() {
        return prescriberRepository.findAll(Sort.by("prescriberId")).stream()
                .map(PrescriptionMapper::toResponse)
                .toList();
    }

    public Prescriber findEntityById(Long id) {
        return prescriberRepository.findById(id)
                .orElseThrow(() -> new ResourceNotFoundException("Prescriber not found: " + id));
    }
}
