/**
 * Contexto Clientes: quién es la persona, cómo se la contacta y si puede operar con el banco.
 * Este paquete raíz es su lenguaje publicado: lo único que pueden usar los demás contextos.
 */
@ApplicationModule(allowedDependencies = "shared")
package com.example.bank.customers;

import org.springframework.modulith.ApplicationModule;
