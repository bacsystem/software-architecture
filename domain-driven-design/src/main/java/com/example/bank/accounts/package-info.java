/**
 * Contexto Cuentas, el núcleo del banco: guarda el dinero y decide cuándo puede moverse.
 * Este paquete raíz es su lenguaje publicado: lo único que pueden usar los demás contextos.
 */
@ApplicationModule(allowedDependencies = {"customers", "shared"})
package com.example.bank.accounts;

import org.springframework.modulith.ApplicationModule;
