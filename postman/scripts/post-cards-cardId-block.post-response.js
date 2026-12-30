pm.test('La tarjeta queda bloqueada', () => {
    pm.expect(pm.response.json().status).to.eql('BLOCKED');
});
