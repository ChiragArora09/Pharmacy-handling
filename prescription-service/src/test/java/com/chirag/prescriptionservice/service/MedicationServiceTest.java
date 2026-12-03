package com.chirag.prescriptionservice.service;

import com.chirag.prescriptionservice.dto.request.CreateMedicationRequest;
import com.chirag.prescriptionservice.dto.response.MedicationResponse;
import com.chirag.prescriptionservice.dto.response.PageResponse;
import com.chirag.prescriptionservice.entity.Medication;
import com.chirag.prescriptionservice.exception.ConflictException;
import com.chirag.prescriptionservice.exception.ResourceNotFoundException;
import com.chirag.prescriptionservice.repository.MedicationRepository;
import jakarta.persistence.EntityManager;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.mockito.InOrder;
import org.springframework.data.domain.PageImpl;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Pageable;

import java.util.List;
import java.util.Optional;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.doAnswer;
import static org.mockito.Mockito.inOrder;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

class MedicationServiceTest {

    private MedicationRepository medicationRepository;
    private EntityManager entityManager;
    private MedicationService service;

    @BeforeEach
    void setUp() {
        medicationRepository = mock(MedicationRepository.class);
        entityManager = mock(EntityManager.class);
        service = new MedicationService(medicationRepository, entityManager);

        // Like the real repository: saving gives the row an id.
        when(medicationRepository.saveAndFlush(any(Medication.class))).thenAnswer(call -> {
            Medication medication = call.getArgument(0);
            medication.setMedicationId(101L);
            return medication;
        });
        // Like the real database: the drug key appears when the row is read again.
        doAnswer(call -> {
            Medication medication = call.getArgument(0);
            medication.setDrugKey(medication.getGenericName().toLowerCase().replace(" ", "-")
                    + ":" + medication.getStrength().toLowerCase().replace(" ", "")
                    + ":" + medication.getForm().toLowerCase().replace(" ", "-"));
            return null;
        }).when(entityManager).refresh(any(Medication.class));
    }

    private static CreateMedicationRequest request(String code, String name, String generic, String strength, String form,
                                                   Boolean controlled) {
        return new CreateMedicationRequest(code, name, generic, strength, form, controlled);
    }

    private static Medication medication(long id, String name) {
        return Medication.builder().medicationId(id).productCode("IN-MED-" + id).name(name).genericName("paracetamol")
                .strength("650 mg").form("tablet").controlled(false).drugKey("paracetamol:650mg:tablet").build();
    }

    // ------------------------------------------------------------------ create

    @Test
    void create_savesTheMedicationAndReturnsTheDrugKeyFromTheDatabase() {
        MedicationResponse response = service.create(
                request("IN-MED-0101", "Crocin 500", "paracetamol", "500 mg", "tablet", null));

        assertThat(response.medicationId()).isEqualTo(101L);
        assertThat(response.productCode()).isEqualTo("IN-MED-0101");
        assertThat(response.name()).isEqualTo("Crocin 500");
        assertThat(response.genericName()).isEqualTo("paracetamol");
        assertThat(response.strength()).isEqualTo("500 mg");
        assertThat(response.form()).isEqualTo("tablet");
        assertThat(response.drugKey()).isEqualTo("paracetamol:500mg:tablet");
        assertThat(response.controlled()).isFalse();

        // The row is saved first and read again afterwards, because the database builds the key.
        ArgumentCaptor<Medication> saved = ArgumentCaptor.forClass(Medication.class);
        InOrder order = inOrder(medicationRepository, entityManager);
        order.verify(medicationRepository).saveAndFlush(saved.capture());
        order.verify(entityManager).refresh(saved.getValue());
    }

    @Test
    void create_trimsEveryValue() {
        MedicationResponse response = service.create(
                request("  IN-MED-0101 ", " Crocin 500 ", " paracetamol ", " 500 mg ", " tablet ", false));

        assertThat(response.productCode()).isEqualTo("IN-MED-0101");
        assertThat(response.name()).isEqualTo("Crocin 500");
        assertThat(response.genericName()).isEqualTo("paracetamol");
        assertThat(response.strength()).isEqualTo("500 mg");
        assertThat(response.form()).isEqualTo("tablet");
        verify(medicationRepository).existsByProductCode("IN-MED-0101");
    }

    @Test
    void create_aControlledDrug() {
        MedicationResponse response = service.create(
                request("IN-MED-0102", "Alprax 0.25", "alprazolam", "0.25 mg", "tablet", true));

        assertThat(response.controlled()).isTrue();
    }

    @Test
    void create_withATakenProductCode_isAConflictAndSavesNothing() {
        when(medicationRepository.existsByProductCode("IN-MED-0014")).thenReturn(true);

        assertThatThrownBy(() -> service.create(
                request("IN-MED-0014", "Dolo 650", "paracetamol", "650 mg", "tablet", false)))
                .isInstanceOf(ConflictException.class)
                .hasMessageContaining("IN-MED-0014");
        verify(medicationRepository, never()).saveAndFlush(any(Medication.class));
    }

    // ------------------------------------------------------------------ search

    @Test
    void search_withText_matchesEveryTypedWordAgainstTheStartOfAWord() {
        Pageable pageable = PageRequest.of(0, 20);
        when(medicationRepository.searchByWords(eq("dolo"), eq(""), eq(""), eq(""), any(Pageable.class)))
                .thenReturn(new PageImpl<>(List.of(medication(14, "Dolo 650")), pageable, 1));

        PageResponse<MedicationResponse> page = service.search("  DOLO ", 0, 20);

        assertThat(page.content()).hasSize(1);
        assertThat(page.content().get(0).name()).isEqualTo("Dolo 650");
        assertThat(page.content().get(0).drugKey()).isEqualTo("paracetamol:650mg:tablet");
        assertThat(page.page()).isEqualTo(0);
        assertThat(page.size()).isEqualTo(20);
        assertThat(page.totalElements()).isEqualTo(1);
        assertThat(page.totalPages()).isEqualTo(1);
        assertThat(page.last()).isTrue();

        ArgumentCaptor<Pageable> used = ArgumentCaptor.forClass(Pageable.class);
        verify(medicationRepository).searchByWords(eq("dolo"), eq(""), eq(""), eq(""), used.capture());
        assertThat(used.getValue().getSort().toString()).contains("name").contains("strength").contains("medicationId");
    }

    @Test
    void search_formulaWithStrengthAndUnit_sendsEachWordSeparately() {
        when(medicationRepository.searchByWords(any(), any(), any(), any(), any(Pageable.class)))
                .thenReturn(new PageImpl<>(List.of(), PageRequest.of(0, 20), 0));

        service.search("alprazolam 0.5 mg", 0, 20);
        service.search("Alprax 0.5mg", 0, 20);

        verify(medicationRepository).searchByWords(eq("alprazolam"), eq("0.5"), eq("mg"), eq(""), any(Pageable.class));
        verify(medicationRepository).searchByWords(eq("alprax"), eq("0.5"), eq("mg"), eq(""), any(Pageable.class));
    }

    @Test
    void words_lowerCasesDropsWildcardsAndSplitsNumbersFromUnits() {
        assertThat(MedicationService.words("  Alprax   0.5 ")).containsExactly("alprax", "0.5");
        assertThat(MedicationService.words("500MG")).containsExactly("500", "mg");
        assertThat(MedicationService.words("100 mcg/dose")).containsExactly("100", "mcg/dose");
        assertThat(MedicationService.words("50%_off\\")).containsExactly("50", "off");
        assertThat(MedicationService.words("a,b c d e f")).containsExactly("a", "b", "c", "d");
        assertThat(MedicationService.words("  % _ ")).isEmpty();
        assertThat(MedicationService.words(null)).isEmpty();
    }

    @Test
    void search_withoutText_listsEverything() {
        when(medicationRepository.findAll(any(Pageable.class)))
                .thenReturn(new PageImpl<>(List.of(medication(1, "A"), medication(2, "B")), PageRequest.of(0, 20), 2));

        assertThat(service.search(null, 0, 20).content()).hasSize(2);
        assertThat(service.search("   ", 0, 20).content()).hasSize(2);
        verify(medicationRepository, never()).searchByWords(any(), any(), any(), any(), any(Pageable.class));
    }

    @Test
    void search_keepsThePageAndSizeInsideSafeLimits() {
        when(medicationRepository.findAll(any(Pageable.class)))
                .thenReturn(new PageImpl<>(List.of(), PageRequest.of(0, 1), 0));
        ArgumentCaptor<Pageable> used = ArgumentCaptor.forClass(Pageable.class);

        service.search(null, -5, 100000);
        service.search(null, 3, 0);

        verify(medicationRepository, times(2)).findAll(used.capture());
        assertThat(used.getAllValues().get(0).getPageNumber()).isEqualTo(0);
        assertThat(used.getAllValues().get(0).getPageSize()).isEqualTo(100);
        assertThat(used.getAllValues().get(1).getPageNumber()).isEqualTo(3);
        assertThat(used.getAllValues().get(1).getPageSize()).isEqualTo(1);
    }

    // ------------------------------------------------------------------ read

    @Test
    void getById_returnsTheMedication() {
        when(medicationRepository.findById(14L)).thenReturn(Optional.of(medication(14, "Dolo 650")));

        assertThat(service.getById(14L).name()).isEqualTo("Dolo 650");
    }

    @Test
    void getById_unknown_isNotFound() {
        when(medicationRepository.findById(999L)).thenReturn(Optional.empty());

        assertThatThrownBy(() -> service.getById(999L))
                .isInstanceOf(ResourceNotFoundException.class)
                .hasMessageContaining("999");
    }

    @Test
    void getByDrugKey_findsTheMedication() {
        Medication dolo = Medication.builder().medicationId(14L).productCode("IN-MED-0014").name("Dolo 650")
                .genericName("paracetamol").strength("650 mg").form("tablet").drugKey("paracetamol:650mg:tablet").build();
        when(medicationRepository.findFirstByDrugKey("paracetamol:650mg:tablet")).thenReturn(Optional.of(dolo));

        MedicationResponse response = service.getByDrugKey("  paracetamol:650mg:tablet ");

        assertThat(response.name()).isEqualTo("Dolo 650");
        assertThat(response.drugKey()).isEqualTo("paracetamol:650mg:tablet");
    }

    @Test
    void getByDrugKey_forAnUnknownKey_isNotFound() {
        when(medicationRepository.findFirstByDrugKey("nothing:1mg:tablet")).thenReturn(Optional.empty());

        assertThatThrownBy(() -> service.getByDrugKey("nothing:1mg:tablet"))
                .isInstanceOf(ResourceNotFoundException.class)
                .hasMessageContaining("nothing:1mg:tablet");
    }
}
