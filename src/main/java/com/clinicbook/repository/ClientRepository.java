package com.clinicbook.repository;

import com.clinicbook.domain.Client;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.util.Optional;
import java.util.UUID;

public interface ClientRepository extends JpaRepository<Client, UUID> {

    Optional<Client> findByClinicIdAndEmail(UUID clinicId, String email);

    /**
     * Cria o cliente se ainda não existir, de forma atômica. Um "buscar e depois salvar" falha com violação de
     * unicidade quando dois agendamentos do mesmo e-mail novo chegam ao mesmo tempo.
     */
    @Modifying
    @Query(value = """
            insert into clients (id, clinic_id, name, email, phone)
            values (gen_random_uuid(), :clinicId, :name, :email, :phone)
            on conflict (clinic_id, email) do nothing
            """, nativeQuery = true)
    void insertIfAbsent(@Param("clinicId") UUID clinicId, @Param("name") String name,
                        @Param("email") String email, @Param("phone") String phone);
}
