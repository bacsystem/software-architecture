package com.example.bankaccount.web;

import com.example.bankaccount.domain.Account;
import java.util.List;

record AccountListResponse(List<AccountResponse> items) {

    static AccountListResponse from(List<Account> accounts) {
        return new AccountListResponse(accounts.stream().map(AccountResponse::from).toList());
    }
}
