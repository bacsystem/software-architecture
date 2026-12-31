// Cancela la tarjeta vigente de la cuenta, si la hay: cada cuenta admite una sola.
const send = (request) => new Promise((resolve, reject) => {
    pm.sendRequest(request, (error, response) => (error ? reject(error) : resolve(response)));
});
(async () => {
    const api = pm.variables.get('baseUrl') + '/api/v1';
    const cards = await send(`${api}/accounts/${pm.variables.get('accountId')}/cards`);
    for (const card of cards.json().items.filter(({ status }) => status !== 'CANCELLED')) {
        await send({ url: `${api}/cards/${card.id}/cancel`, method: 'POST' });
    }
})().catch((error) => pm.test('Prepara los datos', () => { throw error; }));
