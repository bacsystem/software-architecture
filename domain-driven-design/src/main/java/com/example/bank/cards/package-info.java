/**
 * Contexto Tarjetas: emisión, bloqueo y cancelación de las tarjetas de una cuenta.
 * No publica nada: ningún contexto depende de él.
 */
@ApplicationModule(allowedDependencies = {"accounts", "shared"})
package com.example.bank.cards;

import org.springframework.modulith.ApplicationModule;
