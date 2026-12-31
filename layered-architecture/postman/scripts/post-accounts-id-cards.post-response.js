pm.test('Muestra el número completo y no permite guardarlo en caché', () => {
    pm.expect(pm.response.json().cardNumber).to.match(/^[0-9]{16}$/);
    pm.expect(pm.response.headers.get('Cache-Control')).to.include('no-store');
});
