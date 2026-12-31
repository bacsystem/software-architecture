pm.test('La cuenta queda activa', () => {
    pm.expect(pm.response.json().status).to.eql('ACTIVE');
});
