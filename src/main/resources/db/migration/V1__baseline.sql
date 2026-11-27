CREATE TABLE doctor (
    id BIGINT NOT NULL AUTO_INCREMENT,
    name VARCHAR(255),
    specialization VARCHAR(255),
    PRIMARY KEY (id)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci;

CREATE TABLE patient (
    id BIGINT NOT NULL AUTO_INCREMENT,
    name VARCHAR(255),
    age INT,
    phone VARCHAR(255),
    PRIMARY KEY (id)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci;

CREATE TABLE users (
    id BIGINT NOT NULL AUTO_INCREMENT,
    username VARCHAR(255) NOT NULL,
    password VARCHAR(255) NOT NULL,
    role VARCHAR(50) NOT NULL,
    patient_id BIGINT,
    doctor_id BIGINT,
    PRIMARY KEY (id),
    CONSTRAINT uk_users_username UNIQUE (username),
    CONSTRAINT uk_users_patient UNIQUE (patient_id),
    CONSTRAINT uk_users_doctor UNIQUE (doctor_id),
    CONSTRAINT fk_users_patient FOREIGN KEY (patient_id) REFERENCES patient (id),
    CONSTRAINT fk_users_doctor FOREIGN KEY (doctor_id) REFERENCES doctor (id)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci;

CREATE TABLE appointment (
    id BIGINT NOT NULL AUTO_INCREMENT,
    appointment_date DATE NOT NULL,
    start_time TIME NOT NULL,
    reason VARCHAR(500),
    appointment_status VARCHAR(50) NOT NULL,
    active_slot_key VARCHAR(100),
    patient_id BIGINT NOT NULL,
    doctor_id BIGINT NOT NULL,
    PRIMARY KEY (id),
    CONSTRAINT uk_appointment_active_slot UNIQUE (active_slot_key),
    CONSTRAINT fk_appointment_patient FOREIGN KEY (patient_id) REFERENCES patient (id),
    CONSTRAINT fk_appointment_doctor FOREIGN KEY (doctor_id) REFERENCES doctor (id)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci;

CREATE INDEX idx_appointment_doctor_date_time
    ON appointment (doctor_id, appointment_date, start_time);

CREATE INDEX idx_appointment_patient
    ON appointment (patient_id);
