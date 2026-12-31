/**
 * Piezas técnicas comunes a todos los contextos. No contiene conceptos del banco: no es un núcleo compartido.
 * El paquete raíz es Java puro, para que el dominio pueda usarlo.
 */
@ApplicationModule(type = ApplicationModule.Type.OPEN, allowedDependencies = {})
package com.example.bank.shared;

import org.springframework.modulith.ApplicationModule;
