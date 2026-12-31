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
// Con otra cuenta, y con el límite por defecto de la API: 5000.00 soles al día.
(async () => {
    const opened = await post('/accounts', { customerId: pm.collectionVariables.get('customerId'), currency: 'PEN' });
    const account = `/accounts/${opened.json().id}`;
    await post(`${account}/deposits`, { amount: '6000.00' });
    const allowed = await post(`${account}/withdrawals`, { amount: '5000.00' });
    const excessive = await post(`${account}/withdrawals`, { amount: '0.01' });
    pm.test('Permite retirar hasta el límite diario', () => pm.expect(allowed.code).to.eql(201));
    pm.test('Rechaza lo que supera el límite diario', () => expectRule(excessive, 'DAILY_LIMIT_EXCEEDED'));
})().catch((error) => pm.test('Comprueba el límite diario', () => { throw error; }));
