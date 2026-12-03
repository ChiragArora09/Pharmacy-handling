package com.chirag.prescriptionservice.service;

import com.chirag.prescriptionservice.dto.request.CreateMedicationRequest;
import com.chirag.prescriptionservice.dto.response.MedicationResponse;
import com.chirag.prescriptionservice.dto.response.PageResponse;
import com.chirag.prescriptionservice.entity.Medication;
import com.chirag.prescriptionservice.exception.ConflictException;
import com.chirag.prescriptionservice.exception.ResourceNotFoundException;
import com.chirag.prescriptionservice.mapper.PrescriptionMapper;
import com.chirag.prescriptionservice.repository.MedicationRepository;
import jakarta.persistence.EntityManager;
import lombok.RequiredArgsConstructor;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Pageable;
import org.springframework.data.domain.Sort;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

@Service
@RequiredArgsConstructor
@Transactional(readOnly = true)
public class MedicationService {

    private final MedicationRepository medicationRepository;
    private final EntityManager entityManager;

    @Transactional
    public MedicationResponse create(CreateMedicationRequest request) {
        String productCode = request.productCode().trim();
        if (medicationRepository.existsByProductCode(productCode)) {
            throw new ConflictException("A medication with product code " + productCode + " already exists");
        }

        Medication medication = Medication.builder()
                .productCode(productCode)
                .name(request.name().trim())
                .genericName(request.genericName().trim())
                .strength(request.strength().trim())
                .form(request.form().trim())
                .controlled(Boolean.TRUE.equals(request.controlled()))
                .build();

        Medication saved = medicationRepository.saveAndFlush(medication);
        // The database builds the drug key from generic name, strength and form (one definition for
        // every service). Read the row again so the response carries it.
        entityManager.refresh(saved);
        return PrescriptionMapper.toResponse(saved);
    }

    public MedicationResponse getById(Long id) {
        return PrescriptionMapper.toResponse(findEntityById(id));
    }

    // Search word by word: every word typed must match the start of a word in the medicine's name, generic
    // name, strength or form. "a" finds Alprax, Amlong, atorvastatin...; "alprazolam 0.5 mg" and "Alprax 0.5"
    // both find Alprax 0.5. Empty text lists everything. Pages count from 0. The size is kept between 1 and 100.
    public PageResponse<MedicationResponse> search(String query, int page, int size) {
        Pageable pageable = PageRequest.of(Paging.page(page), Paging.size(size),
                Sort.by("name", "strength", "medicationId"));
        List<String> words = words(query);

        Page<Medication> found = words.isEmpty()
                ? medicationRepository.findAll(pageable)
                : medicationRepository.searchByWords(word(words, 0), word(words, 1), word(words, 2), word(words, 3), pageable);
        return PageResponse.of(found.map(PrescriptionMapper::toResponse));
    }

    private static String word(List<String> words, int index) {
        return index < words.size() ? words.get(index) : "";
    }

    // Lower case, only letters, digits and . / - are kept (so no LIKE wildcard can get in), split on spaces and
    // commas. A number stuck to a unit ("500mg", "0.5mg") is split in two ("500", "mg"). At most 4 words are used.
    static List<String> words(String query) {
        if (query == null) {
            return List.of();
        }
        String cleaned = query.toLowerCase(Locale.ROOT)
                .replaceAll("[^\\p{L}\\p{N}./-]+", " ")
                .replaceAll("(?<=\\d)(?=\\p{L})", " ")
                .trim();
        if (cleaned.isEmpty()) {
            return List.of();
        }
        List<String> words = new ArrayList<>();
        for (String part : cleaned.split("\\s+")) {
            String word = part.replaceAll("^[./-]+", "");
            if (!word.isEmpty()) {
                words.add(word);
            }
            if (words.size() == 4) {
                break;
            }
        }
        return words;
    }

    // pharmacy-service checks a drug key here before it saves a stock status for it.
    public MedicationResponse getByDrugKey(String drugKey) {
        String key = drugKey == null ? "" : drugKey.trim();
        return medicationRepository.findFirstByDrugKey(key)
                .map(PrescriptionMapper::toResponse)
                .orElseThrow(() -> new ResourceNotFoundException("No medication with the drug key: " + key));
    }

    // For other services in this application (for example when a prescription is created).
    public Medication findEntityById(Long id) {
        return medicationRepository.findById(id)
                .orElseThrow(() -> new ResourceNotFoundException("Medication not found: " + id));
    }
}
