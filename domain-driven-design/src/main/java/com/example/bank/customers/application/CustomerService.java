package com.example.bank.customers.application;

import com.example.bank.customers.domain.ContactDetails;
import com.example.bank.customers.domain.Customer;
import com.example.bank.customers.domain.CustomerId;
import com.example.bank.customers.domain.CustomerRepository;
import com.example.bank.customers.domain.CustomerRule;
import com.example.bank.customers.domain.FullName;
import com.example.bank.customers.domain.IdentityDocument;
import com.example.bank.shared.BusinessRuleException;
import com.example.bank.shared.NotFoundException;
import com.example.bank.shared.spring.DomainEvents;
import com.example.bank.shared.spring.SystemTime;
import java.util.UUID;
import java.util.function.Consumer;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/** Casos de uso de los clientes. */
@Service
public class CustomerService {

    public static final String CUSTOMER_NOT_FOUND = "CUSTOMER_NOT_FOUND";

    private final CustomerRepository customers;
    private final DomainEvents events;
    private final SystemTime time;

    CustomerService(CustomerRepository customers, DomainEvents events, SystemTime time) {
        this.customers = customers;
        this.events = events;
        this.time = time;
    }

    @Transactional
    public Customer register(IdentityDocument document, FullName name, ContactDetails contact) {
        Customer customer = Customer.register(document, name, contact, time.now());
        if (!customers.add(customer)) {
            throw new BusinessRuleException(CustomerRule.CUSTOMER_ALREADY_EXISTS);
        }
        return customer;
    }

    @Transactional(readOnly = true)
    public Customer get(UUID customerId) {
        return customers.find(new CustomerId(customerId)).orElseThrow(() -> notFound(customerId));
    }

    @Transactional
    public Customer changeContact(UUID customerId, ContactDetails contact) {
        return change(customerId, customer -> customer.changeContact(contact));
    }

    @Transactional
    public Customer suspend(UUID customerId) {
        return change(customerId, customer -> customer.suspend(time.now()));
    }

    @Transactional
    public Customer reactivate(UUID customerId) {
        return change(customerId, customer -> customer.reactivate(time.now()));
    }

    /** Bloquea antes de leer: dos cambios simultáneos del mismo cliente se aplican uno tras otro. */
    private Customer change(UUID customerId, Consumer<Customer> action) {
        Customer customer = customers.lock(new CustomerId(customerId)).orElseThrow(() -> notFound(customerId));
        action.accept(customer);
        customers.save(customer);
        events.publish(customer);
        return customer;
    }

    private static NotFoundException notFound(UUID customerId) {
        return new NotFoundException(CUSTOMER_NOT_FOUND, "No existe el cliente " + customerId);
    }
}
