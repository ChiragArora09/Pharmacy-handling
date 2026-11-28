package com.chirag.prescriptionservice.service;

import com.chirag.prescriptionservice.dto.request.CreatePrescriberRequest;
import com.chirag.prescriptionservice.dto.response.PrescriberResponse;
import com.chirag.prescriptionservice.entity.Prescriber;
import com.chirag.prescriptionservice.exception.ConflictException;
import com.chirag.prescriptionservice.repository.PrescriberRepository;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.data.domain.Sort;

import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

class PrescriberServiceTest {

    private PrescriberRepository prescriberRepository;
    private PrescriberService service;

    @BeforeEach
    void setUp() {
        prescriberRepository = mock(PrescriberRepository.class);
        service = new PrescriberService(prescriberRepository);
        when(prescriberRepository.save(any(Prescriber.class))).thenAnswer(call -> {
            Prescriber prescriber = call.getArgument(0);
            prescriber.setPrescriberId(7L);
            return prescriber;
        });
    }

    @Test
    void create_trimsTheValuesAndKeepsTheRegistrationNumber() {
        PrescriberResponse response = service.create(
                new CreatePrescriberRequest(" GMC/2018/60606 ", " Neha ", " Joshi ", "  "));

        assertThat(response.prescriberId()).isEqualTo(7L);
        assertThat(response.registrationNumber()).isEqualTo("GMC/2018/60606");
        assertThat(response.firstName()).isEqualTo("Neha");
        assertThat(response.lastName()).isEqualTo("Joshi");
        assertThat(response.phone()).isNull();
    }

    @Test
    void create_withATakenRegistrationNumber_isAConflict() {
        when(prescriberRepository.existsByRegistrationNumber("MMC/2009/10101")).thenReturn(true);

        assertThatThrownBy(() -> service.create(
                new CreatePrescriberRequest("MMC/2009/10101", "Anil", "Deshpande", null)))
                .isInstanceOf(ConflictException.class)
                .hasMessageContaining("MMC/2009/10101");
        verify(prescriberRepository, never()).save(any(Prescriber.class));
    }

    @Test
    void getAll_listsEveryDoctor() {
        when(prescriberRepository.findAll(any(Sort.class))).thenReturn(List.of(
                Prescriber.builder().prescriberId(1L).registrationNumber("MMC/2009/10101").firstName("Anil").lastName("Deshpande").build(),
                Prescriber.builder().prescriberId(2L).registrationNumber("DMC/2011/20202").firstName("Kavita").lastName("Malhotra").build()));

        assertThat(service.getAll()).hasSize(2);
        assertThat(service.getAll().get(1).lastName()).isEqualTo("Malhotra");
    }
}
