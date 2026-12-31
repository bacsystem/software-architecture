// Deposita antes el importe de la transferencia, para que haya saldo suficiente.
const send = (request) => new Promise((resolve, reject) => {
    pm.sendRequest(request, (error, response) => (error ? reject(error) : resolve(response)));
});
(async () => {
    const deposit = await send({
        url: `${pm.variables.get('baseUrl')}/api/v1/accounts/${pm.variables.get('sourceAccountId')}/deposits`,
        method: 'POST',
        header: { 'Content-Type': 'application/json' },
        body: { mode: 'raw', raw: JSON.stringify({ amount: JSON.parse(pm.request.body.raw).amount }) }
    });
    if (deposit.code !== 201) {
        throw new Error(`No se pudo depositar: ${deposit.code} ${deposit.text()}`);
    }
})().catch((error) => pm.test('Prepara los datos', () => { throw error; }));
