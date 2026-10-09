-- Todas as tabelas levam clinic_id. Instantes são timestamptz (armazenados em UTC);
-- horários de trabalho são "hora de parede" no fuso da clínica (clinics.timezone).
-- Dados pessoais guardados: apenas nome, e-mail e telefone do cliente + horário da consulta.

CREATE EXTENSION IF NOT EXISTS btree_gist;

CREATE TABLE clinics (
    id         uuid PRIMARY KEY,
    name       varchar(120) NOT NULL,
    slug       varchar(60)  NOT NULL UNIQUE,
    timezone   varchar(60)  NOT NULL,
    created_at timestamptz  NOT NULL DEFAULT now()
);

CREATE TABLE users (
    id            uuid PRIMARY KEY,
    clinic_id     uuid         NOT NULL REFERENCES clinics (id),
    email         varchar(254) NOT NULL UNIQUE,
    password_hash varchar(100) NOT NULL,
    role          varchar(20)  NOT NULL CHECK (role IN ('OWNER', 'ATTENDANT')),
    created_at    timestamptz  NOT NULL DEFAULT now()
);
CREATE INDEX idx_users_clinic ON users (clinic_id);

CREATE TABLE services (
    id               uuid PRIMARY KEY,
    clinic_id        uuid         NOT NULL REFERENCES clinics (id),
    name             varchar(120) NOT NULL,
    duration_minutes integer      NOT NULL CHECK (duration_minutes BETWEEN 5 AND 480),
    active           boolean      NOT NULL DEFAULT true
);
CREATE INDEX idx_services_clinic ON services (clinic_id);

CREATE TABLE professionals (
    id        uuid PRIMARY KEY,
    clinic_id uuid         NOT NULL REFERENCES clinics (id),
    name      varchar(120) NOT NULL,
    active    boolean      NOT NULL DEFAULT true
);
CREATE INDEX idx_professionals_clinic ON professionals (clinic_id);

CREATE TABLE working_hours (
    id              uuid PRIMARY KEY,
    clinic_id       uuid     NOT NULL REFERENCES clinics (id),
    professional_id uuid     NOT NULL REFERENCES professionals (id) ON DELETE CASCADE,
    day_of_week     integer  NOT NULL CHECK (day_of_week BETWEEN 1 AND 7), -- 1 = segunda ... 7 = domingo (ISO)
    start_time      time     NOT NULL,
    end_time        time     NOT NULL,
    CHECK (end_time > start_time)
);
CREATE INDEX idx_working_hours_prof ON working_hours (professional_id, day_of_week);

CREATE TABLE time_off (
    id              uuid PRIMARY KEY,
    clinic_id       uuid        NOT NULL REFERENCES clinics (id),
    professional_id uuid        NOT NULL REFERENCES professionals (id) ON DELETE CASCADE,
    start_at        timestamptz NOT NULL,
    end_at          timestamptz NOT NULL,
    reason          varchar(200),
    CHECK (end_at > start_at)
);
CREATE INDEX idx_time_off_prof ON time_off (professional_id, start_at);

CREATE TABLE clients (
    id        uuid PRIMARY KEY,
    clinic_id uuid         NOT NULL REFERENCES clinics (id),
    name      varchar(120) NOT NULL,
    email     varchar(254) NOT NULL,
    phone     varchar(30),
    UNIQUE (clinic_id, email)
);

CREATE TABLE appointments (
    id              uuid PRIMARY KEY,
    clinic_id       uuid        NOT NULL REFERENCES clinics (id),
    professional_id uuid        NOT NULL REFERENCES professionals (id),
    service_id      uuid        NOT NULL REFERENCES services (id),
    client_id       uuid        NOT NULL REFERENCES clients (id),
    start_at        timestamptz NOT NULL,
    end_at          timestamptz NOT NULL,
    status          varchar(20) NOT NULL CHECK (status IN ('SCHEDULED', 'CANCELLED', 'COMPLETED', 'NO_SHOW')),
    cancel_token    varchar(64) NOT NULL UNIQUE,
    created_at      timestamptz NOT NULL DEFAULT now(),
    CHECK (end_at > start_at),
    -- garante, mesmo sob concorrência, que um profissional não tem duas consultas agendadas sobrepostas
    CONSTRAINT appointments_no_overlap EXCLUDE USING gist (
        professional_id WITH =,
        tstzrange(start_at, end_at) WITH &&
    ) WHERE (status = 'SCHEDULED')
);
CREATE INDEX idx_appointments_clinic_start ON appointments (clinic_id, start_at);

CREATE TABLE reminders (
    id             uuid PRIMARY KEY,
    clinic_id      uuid        NOT NULL REFERENCES clinics (id),
    appointment_id uuid        NOT NULL REFERENCES appointments (id) ON DELETE CASCADE,
    send_at        timestamptz NOT NULL,
    type           varchar(30) NOT NULL CHECK (type IN ('CONFIRMATION', 'REMINDER_24H')),
    status         varchar(20) NOT NULL CHECK (status IN ('PENDING', 'SENT', 'FAILED', 'CANCELLED')),
    attempts       integer     NOT NULL DEFAULT 0,
    sent_at        timestamptz
);
CREATE INDEX idx_reminders_due ON reminders (send_at) WHERE status = 'PENDING';
CREATE INDEX idx_reminders_appointment ON reminders (appointment_id);
