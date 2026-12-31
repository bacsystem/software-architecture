const post = (path, body) => new Promise((resolve, reject) => {
    pm.sendRequest({
        url: `${pm.variables.get('baseUrl')}/api/v1${path}`,
        method: 'POST',
        header: { 'Content-Type': 'application/json' },
        body: { mode: 'raw', raw: JSON.stringify(body ?? {}) }
    }, (error, response) => (error ? reject(error) : resolve(response)));
});
const expectRule = (response, code) => {
    pm.expect(response.code).to.eql(422);
    pm.expect(response.json().code).to.eql(code);
};
pm.test('El cliente queda suspendido', () => {
    pm.expect(pm.response.json().status).to.eql('SUSPENDED');
});
(async () => {
    const customerId = pm.variables.get('customerId');
    const account = await post('/accounts', { customerId, currency: 'PEN' });
    // Las demás peticiones necesitan el cliente activo.
    await post(`/customers/${customerId}/reactivate`);
    pm.test('Un cliente suspendido no abre cuentas', () => expectRule(account, 'CUSTOMER_SUSPENDED'));
})().catch((error) => pm.test('Comprueba el cliente suspendido', () => { throw error; }));
