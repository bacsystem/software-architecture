pm.test('El cliente queda activo', () => {
    pm.expect(pm.response.json().status).to.eql('ACTIVE');
});
