pm.test('La cuenta queda congelada', () => {
    pm.expect(pm.response.json().status).to.eql('FROZEN');
});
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
(async () => {
    const account = `/accounts/${pm.variables.get('accountId')}`;
    const withdrawal = await post(`${account}/withdrawals`, { amount: '1.00' });
    // Las demás peticiones necesitan la cuenta activa.
    await post(`${account}/unfreeze`);
    pm.test('De una cuenta congelada no sale dinero', () => expectRule(withdrawal, 'ACCOUNT_FROZEN'));
})().catch((error) => pm.test('Comprueba la cuenta congelada', () => { throw error; }));
