pm.test('La tarjeta queda cancelada', () => {
    pm.expect(pm.response.json().status).to.eql('CANCELLED');
});
// Cancelar es definitivo: la siguiente petición usará otra tarjeta.
pm.collectionVariables.unset('cardId');
