package com.example.bank.customers.infrastructure;

import com.example.bank.customers.CustomerDirectory;
import com.example.bank.customers.CustomerSummary;
import com.example.bank.customers.domain.Customer;
import com.example.bank.customers.domain.CustomerStatus;
import java.util.Optional;
import java.util.UUID;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;

@Component
class JpaCustomerDirectory implements CustomerDirectory {

    private final CustomerJpa jpa;

    JpaCustomerDirectory(CustomerJpa jpa) {
        this.jpa = jpa;
    }

    @Override
    @Transactional(readOnly = true)
    public Optional<CustomerSummary> find(UUID customerId) {
        return jpa.findById(customerId).map(JpaCustomerDirectory::summary);
    }

    @Override
    @Transactional(propagation = Propagation.MANDATORY)
    public Optional<CustomerSummary> findLocked(UUID customerId) {
        return jpa.findForShare(customerId).map(JpaCustomerDirectory::summary);
    }

    private static CustomerSummary summary(CustomerEntity entity) {
        Customer customer = entity.toDomain();
        return new CustomerSummary(customer.id().value(), customer.name().value(),
                customer.status() == CustomerStatus.ACTIVE);
    }
}
