package com.clinicbook.service;

import com.clinicbook.domain.Professional;
import com.clinicbook.domain.ServiceOffering;
import com.clinicbook.domain.WorkingHour;
import com.clinicbook.repository.ProfessionalRepository;
import com.clinicbook.repository.ServiceRepository;
import com.clinicbook.repository.WorkingHourRepository;
import com.clinicbook.web.dto.CatalogDtos.*;
import com.clinicbook.web.error.ApiException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.Comparator;
import java.util.List;
import java.util.UUID;

/** CRUD de serviços e profissionais (e horários de trabalho) da clínica autenticada. */
@Service
public class CatalogService {

    private final ServiceRepository services;
    private final ProfessionalRepository professionals;
    private final WorkingHourRepository workingHours;

    public CatalogService(ServiceRepository services, ProfessionalRepository professionals,
                          WorkingHourRepository workingHours) {
        this.services = services;
        this.professionals = professionals;
        this.workingHours = workingHours;
    }

    // ---- serviços ----

    @Transactional(readOnly = true)
    public List<ServiceResponse> listServices(UUID clinicId) {
        return services.findByClinicIdAndActiveTrueOrderByName(clinicId).stream().map(ServiceResponse::of).toList();
    }

    @Transactional(readOnly = true)
    public ServiceResponse getService(UUID clinicId, UUID id) {
        return ServiceResponse.of(findService(clinicId, id));
    }

    @Transactional
    public ServiceResponse createService(UUID clinicId, ServiceRequest req) {
        return ServiceResponse.of(services.save(new ServiceOffering(clinicId, req.name().trim(), req.durationMinutes())));
    }

    @Transactional
    public ServiceResponse updateService(UUID clinicId, UUID id, ServiceRequest req) {
        ServiceOffering s = findService(clinicId, id);
        s.setName(req.name().trim());
        s.setDurationMinutes(req.durationMinutes());
        return ServiceResponse.of(s);
    }

    /** Exclusão lógica: preserva o histórico de consultas que referenciam o serviço. */
    @Transactional
    public void deleteService(UUID clinicId, UUID id) {
        findService(clinicId, id).setActive(false);
    }

    // ---- profissionais ----

    @Transactional(readOnly = true)
    public List<ProfessionalResponse> listProfessionals(UUID clinicId) {
        return professionals.findByClinicIdAndActiveTrueOrderByName(clinicId).stream()
                .map(p -> ProfessionalResponse.of(p, hoursOf(p.getId()))).toList();
    }

    @Transactional(readOnly = true)
    public ProfessionalResponse getProfessional(UUID clinicId, UUID id) {
        Professional p = findProfessional(clinicId, id);
        return ProfessionalResponse.of(p, hoursOf(p.getId()));
    }

    @Transactional
    public ProfessionalResponse createProfessional(UUID clinicId, ProfessionalRequest req) {
        Professional p = professionals.save(new Professional(clinicId, req.name().trim()));
        return ProfessionalResponse.of(p, List.of());
    }

    @Transactional
    public ProfessionalResponse updateProfessional(UUID clinicId, UUID id, ProfessionalRequest req) {
        Professional p = findProfessional(clinicId, id);
        p.setName(req.name().trim());
        return ProfessionalResponse.of(p, hoursOf(p.getId()));
    }

    @Transactional
    public void deleteProfessional(UUID clinicId, UUID id) {
        findProfessional(clinicId, id).setActive(false);
    }

    /** Substitui por completo os horários de trabalho do profissional. */
    @Transactional
    public ProfessionalResponse replaceWorkingHours(UUID clinicId, UUID id, WorkingHoursRequest req) {
        Professional p = findProfessional(clinicId, id);
        validateHours(req.hours());
        workingHours.deleteAllByProfessional(p.getId());
        List<WorkingHour> saved = workingHours.saveAll(req.hours().stream()
                .map(h -> new WorkingHour(clinicId, p.getId(), h.dayOfWeek(), h.startTime(), h.endTime()))
                .toList());
        return ProfessionalResponse.of(p, saved.stream()
                .sorted(Comparator.comparingInt(WorkingHour::getDayOfWeek).thenComparing(WorkingHour::getStartTime))
                .toList());
    }

    private static void validateHours(List<WorkingHourDto> hours) {
        for (WorkingHourDto h : hours) {
            if (!h.endTime().isAfter(h.startTime())) {
                throw ApiException.badRequest("O fim deve ser depois do início (dia " + h.dayOfWeek() + ")");
            }
        }
        List<WorkingHourDto> sorted = hours.stream()
                .sorted(Comparator.comparing(WorkingHourDto::dayOfWeek).thenComparing(WorkingHourDto::startTime))
                .toList();
        for (int i = 1; i < sorted.size(); i++) {
            WorkingHourDto prev = sorted.get(i - 1);
            WorkingHourDto cur = sorted.get(i);
            if (prev.dayOfWeek().equals(cur.dayOfWeek()) && cur.startTime().isBefore(prev.endTime())) {
                throw ApiException.badRequest("Janelas sobrepostas no dia " + cur.dayOfWeek());
            }
        }
    }

    private List<WorkingHour> hoursOf(UUID professionalId) {
        return workingHours.findByProfessionalIdOrderByDayOfWeekAscStartTimeAsc(professionalId);
    }

    private ServiceOffering findService(UUID clinicId, UUID id) {
        return services.findByIdAndClinicIdAndActiveTrue(id, clinicId)
                .orElseThrow(() -> ApiException.notFound("Serviço não encontrado"));
    }

    private Professional findProfessional(UUID clinicId, UUID id) {
        return professionals.findByIdAndClinicIdAndActiveTrue(id, clinicId)
                .orElseThrow(() -> ApiException.notFound("Profissional não encontrado"));
    }
}
