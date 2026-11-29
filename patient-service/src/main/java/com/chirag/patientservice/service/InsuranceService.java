package com.chirag.patientservice.service;

import com.chirag.patientservice.dto.request.AddInsuranceRequest;
import com.chirag.patientservice.dto.response.InsuranceResponse;
import com.chirag.patientservice.entity.InsurancePlan;
import com.chirag.patientservice.entity.Patient;
import com.chirag.patientservice.exception.ResourceNotFoundException;
import com.chirag.patientservice.mapper.PatientMapper;
import com.chirag.patientservice.repository.InsurancePlanRepository;
import com.chirag.patientservice.repository.PatientRepository;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.List;
import java.util.UUID;

// A patient's health insurance policies: the insurer, the policy number and the start date.
@Service
@RequiredArgsConstructor
@Transactional(readOnly = true)
public class InsuranceService {

    private final PatientRepository patientRepository;
    private final InsurancePlanRepository insurancePlanRepository;

    public List<InsuranceResponse> list(UUID patientId) {
        requirePatient(patientId);
        return insurancePlanRepository.findByPatient_PatientIdOrderByEffectiveDateDescIdDesc(patientId).stream()
                .map(PatientMapper::toInsuranceResponse)
                .toList();
    }

    @Transactional
    public InsuranceResponse add(UUID patientId, AddInsuranceRequest request) {
        Patient patient = requirePatient(patientId);
        InsurancePlan plan = insurancePlanRepository.save(InsurancePlan.builder()
                .patient(patient)
                .insurerName(request.insurerName().trim())
                .policyNumber(request.policyNumber().trim())
                .effectiveDate(request.effectiveDate())
                .build());
        return PatientMapper.toInsuranceResponse(plan);
    }

    // Replaces the three fields of a policy. A policy of another patient is "not found".
    @Transactional
    public InsuranceResponse update(UUID patientId, Long planId, AddInsuranceRequest request) {
        InsurancePlan plan = insurancePlanRepository.findByIdAndPatient_PatientId(planId, patientId)
                .orElseThrow(() -> new ResourceNotFoundException("Insurance policy not found: " + planId));
        plan.setInsurerName(request.insurerName().trim());
        plan.setPolicyNumber(request.policyNumber().trim());
        plan.setEffectiveDate(request.effectiveDate());
        return PatientMapper.toInsuranceResponse(insurancePlanRepository.save(plan));
    }

    // A policy that belongs to another patient is "not found", the same as one that does not exist.
    @Transactional
    public void delete(UUID patientId, Long planId) {
        InsurancePlan plan = insurancePlanRepository.findByIdAndPatient_PatientId(planId, patientId)
                .orElseThrow(() -> new ResourceNotFoundException("Insurance policy not found: " + planId));
        insurancePlanRepository.delete(plan);
    }

    private Patient requirePatient(UUID patientId) {
        return patientRepository.findById(patientId)
                .orElseThrow(() -> new ResourceNotFoundException("Patient not found: " + patientId));
    }
}
