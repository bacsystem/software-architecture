package com.example.bankaccount.application;

import com.example.bankaccount.domain.BusinessRuleException;
import com.example.bankaccount.domain.BusinessRuleException.Rule;
import com.example.bankaccount.domain.Customer;
import com.example.bankaccount.domain.CustomerNotFoundException;
import com.example.bankaccount.domain.CustomerRepository;
import java.time.Instant;
import java.time.temporal.ChronoUnit;
import java.util.UUID;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/** Alta, consulta y contacto de los clientes. Recibe los datos ya normalizados. */
@Service
public class CustomerService {

    private final CustomerRepository customers;

    CustomerService(CustomerRepository customers) {
        this.customers = customers;
    }

    @Transactional
    public Customer create(NewCustomer data) {
        // PostgreSQL guarda microsegundos: sin truncar, la respuesta no coincidiría con lo guardado.
        Instant now = Instant.now().truncatedTo(ChronoUnit.MICROS);
        Customer customer = new Customer(data.documentType(), data.documentNumber(), data.firstNames(),
                data.lastNames(), data.phone(), data.email(), now);
        if (customers.insertIfAbsent(customer) == 0) {
            throw new BusinessRuleException(Rule.CUSTOMER_ALREADY_EXISTS);
        }
        return customer;
    }

    @Transactional(readOnly = true)
    public Customer get(UUID customerId) {
        return find(customerId);
    }

    @Transactional
    public Customer changeContact(UUID customerId, String phone, String email) {
        Customer customer = find(customerId);
        customer.changeContact(phone, email);
        return customer;
    }

    private Customer find(UUID customerId) {
        return customers.findById(customerId).orElseThrow(() -> new CustomerNotFoundException(customerId));
    }
}
