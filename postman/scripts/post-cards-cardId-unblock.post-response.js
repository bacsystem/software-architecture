pm.test('La tarjeta queda activa', () => {
    pm.expect(pm.response.json().status).to.eql('ACTIVE');
});
