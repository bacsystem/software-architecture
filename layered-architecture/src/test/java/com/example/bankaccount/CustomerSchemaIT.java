package com.example.bankaccount;

import static org.assertj.core.api.Assertions.assertThatExceptionOfType;

import com.example.bankaccount.support.IntegrationTest;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.jdbc.core.JdbcTemplate;

@IntegrationTest
class CustomerSchemaIT {

    @Autowired
    JdbcTemplate jdbc;

    @ParameterizedTest
    @CsvSource({
        "RUC,      12345678,      +51987654321",
        "DNI,      1234567,       +51987654321",
        "DNI,      1234567A,      +51987654321",
        "CE,       12345678,      +51987654321",
        "CE,       ab3456789,     +51987654321",
        "PASSPORT, AB123,         +51987654321",
        "PASSPORT, AB-1234,       +51987654321",
        "DNI,      20000001,      987654321",
        "DNI,      20000001,      +51887654321",
        "DNI,      20000001,      +519876543210"})
    void rejectsInvalidCustomers(String type, String number, String phone) {
        assertThatExceptionOfType(DataIntegrityViolationException.class)
                .isThrownBy(() -> insert(type, number, phone));
    }

    @Test
    void acceptsEachDocumentTypeAndRejectsRepeatedDocuments() {
        insert("DNI", "20000002", "+51987654321");
        insert("CE", "200000020", "+51987654321");
        insert("PASSPORT", "20000002", "+51987654321");

        assertThatExceptionOfType(DataIntegrityViolationException.class)
                .isThrownBy(() -> insert("DNI", "20000002", "+51911111111"));
    }

    private void insert(String type, String number, String phone) {
        jdbc.update("""
                insert into customer (id, document_type, document_number, first_names, last_names,
                                      phone, email, created_at)
                values (gen_random_uuid(), ?, ?, 'Ana', 'Pérez', ?, 'ana@example.com', now())
                """, type, number, phone);
    }
}
