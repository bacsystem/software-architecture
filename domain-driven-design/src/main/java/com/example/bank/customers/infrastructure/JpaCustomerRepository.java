package com.example.bank.customers.infrastructure;

import com.example.bank.customers.domain.ContactDetails;
import com.example.bank.customers.domain.Customer;
import com.example.bank.customers.domain.CustomerId;
import com.example.bank.customers.domain.CustomerRepository;
import com.example.bank.customers.domain.FullName;
import com.example.bank.customers.domain.IdentityDocument;
import java.util.Optional;
import org.springframework.stereotype.Repository;

@Repository
class JpaCustomerRepository implements CustomerRepository {

    private final CustomerJpa jpa;

    JpaCustomerRepository(CustomerJpa jpa) {
        this.jpa = jpa;
    }

    @Override
    public boolean add(Customer customer) {
        IdentityDocument document = customer.document();
        FullName name = customer.name();
        ContactDetails contact = customer.contact();
        return jpa.insertIfAbsent(customer.id().value(), document.type().name(), document.number(),
                name.firstNames(), name.lastNames(), contact.phone().value(), contact.email().value(),
                customer.status().name(), customer.createdAt()) == 1;
    }

    @Override
    public Optional<Customer> find(CustomerId id) {
        return jpa.findById(id.value()).map(CustomerEntity::toDomain);
    }

    @Override
    public Optional<Customer> lock(CustomerId id) {
        return jpa.findForUpdate(id.value()).map(CustomerEntity::toDomain);
    }

    @Override
    public void save(Customer customer) {
        jpa.save(CustomerEntity.from(customer));
    }
}
