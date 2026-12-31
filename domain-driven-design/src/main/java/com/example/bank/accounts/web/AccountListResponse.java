package com.example.bank.accounts.web;

import com.example.bank.accounts.domain.Account;
import java.util.List;

record AccountListResponse(List<AccountResponse> items) {

    static AccountListResponse from(List<Account> accounts) {
        return new AccountListResponse(accounts.stream().map(AccountResponse::from).toList());
    }
}
