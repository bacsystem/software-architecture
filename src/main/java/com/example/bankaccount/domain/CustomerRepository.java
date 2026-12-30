package com.example.bankaccount.domain;

import java.util.UUID;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;

public interface CustomerRepository extends JpaRepository<Customer, UUID> {

    /** Guarda el cliente salvo que su documento ya exista. Devuelve las filas insertadas: 1 o 0. */
    @Modifying
    @Query(value = """
            insert into customer (id, document_type, document_number, first_names, last_names,
                                  phone, email, created_at)
            values (:#{#customer.id}, :#{#customer.documentType.name()}, :#{#customer.documentNumber},
                    :#{#customer.firstNames}, :#{#customer.lastNames}, :#{#customer.phone},
                    :#{#customer.email}, :#{#customer.createdAt})
            on conflict (document_type, document_number) do nothing
            """, nativeQuery = true)
    int insertIfAbsent(Customer customer);
}
