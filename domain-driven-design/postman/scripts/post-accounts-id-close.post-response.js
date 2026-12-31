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
pm.test('La cuenta queda cerrada', () => {
    pm.expect(pm.response.json().status).to.eql('CLOSED');
});
(async () => {
    const deposit = await post(`/accounts/${pm.variables.get('accountId')}/deposits`, { amount: '1.00' });
    // Cerrar es definitivo: la siguiente petición usará otra cuenta.
    pm.collectionVariables.unset('accountId');
    pm.test('Una cuenta cerrada no admite depósitos', () => expectRule(deposit, 'ACCOUNT_CLOSED'));
})().catch((error) => pm.test('Comprueba la cuenta cerrada', () => { throw error; }));
