# 7. Límites comprobados con Spring Modulith

## Contexto

Un límite que solo está en un dibujo se rompe el primer día con prisa. Java no ayuda: una clase `public` se puede usar desde cualquier paquete.

## Alternativas

- **Un módulo Maven por contexto.** El compilador impide las dependencias indebidas. Para tres contextos pequeños es mucha configuración.
- **Solo paquetes y disciplina.** No cuesta nada, y nadie impide cruzarlos.
- **Paquetes y un test que los vigile.**

## Decisión

Un paquete por contexto y Spring Modulith. Cada `package-info.java` declara de quién puede depender, y
[`ArchitectureTest#contextsRespectTheContextMap`](../../src/test/java/com/example/bank/ArchitectureTest.java) lo comprueba. Solo es público el paquete raíz de cada contexto. ArchUnit, que viene con él, vigila las
capas y que solo la capa anticorrupción use lo que publica otro contexto.

De Modulith se usan solo las anotaciones y el test, no su sistema de eventos: [decisión 5](005-eventos-sincronos.md).

## Consecuencias

- Una dependencia indebida hace fallar los tests, no la compilación. Se nota un poco más tarde.
- Añadir una relación al mapa obliga a cambiar el `package-info.java`: queda a la vista en la revisión.
- `shared` está abierto a todos. Hay que vigilar que siga siendo solo técnico.

## Qué la haría cambiar

Varios equipos, o contextos que se publiquen por separado. Entonces convendrían módulos Maven o servicios distintos.
