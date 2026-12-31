// Se ejecuta antes de cada petición: crea los datos que necesita y que aún no existen.
// Así cualquier petición funciona por separado, también con la base de datos recién vaciada.
const api = pm.variables.get('baseUrl') + '/api/v1';
const template = pm.request.url.toString() + (pm.request.body?.raw ?? '');

const send = (request) => new Promise((resolve, reject) => {
    pm.sendRequest(request, (error, response) => (error ? reject(error) : resolve(response)));
});

async function create(path, body) {
    const response = await send({
        url: api + path,
        method: 'POST',
        header: { 'Content-Type': 'application/json' },
        body: { mode: 'raw', raw: JSON.stringify(body ?? {}) }
    });
    if (response.code !== 201) {
        throw new Error(`No se pudo preparar POST ${path}: ${response.code} ${response.text()}`);
    }
    return response.json().id;
}

/** Deja en la variable un id que existe y sirve: conserva el actual o crea otro. */
async function ensure(name, path, createId, isUsable = () => true) {
    const id = pm.collectionVariables.get(name);
    const response = id && await send(`${api}${path}/${id}`);
    if (!id || response.code === 404 || (response.code === 200 && !isUsable(response.json()))) {
        pm.collectionVariables.set(name, await createId());
    }
    return pm.collectionVariables.get(name);
}

const isActive = ({ status }) => status === 'ACTIVE';

const customer = () => ensure('customerId', '/customers', () => create('/customers', {
    documentType: 'DNI',
    documentNumber: '00' + String(Math.floor(Math.random() * 1e6)).padStart(6, '0'),
    firstNames: 'Ana',
    lastNames: 'Pérez',
    phone: '987654321',
    email: 'ana@example.com'
}), isActive);

const openAccount = async (currency = 'PEN') => create('/accounts', { customerId: await customer(), currency });

// Con la misma cuenta, estas peticiones acabarían superando el límite diario. Cerrar es definitivo.
const spendsMoney = ['POST /accounts/{id}/withdrawals', 'POST /transfers'].includes(pm.info.requestName);
const needsNewAccount = spendsMoney || pm.info.requestName === 'POST /accounts/{id}/close';

async function prepareAccount() {
    if (needsNewAccount) {
        pm.collectionVariables.unset('accountId');
    }
    const id = await ensure('accountId', '/accounts', () => openAccount(), isActive);
    if (spendsMoney) {
        await create(`/accounts/${id}/deposits`, { amount: JSON.parse(pm.request.body.raw).amount });
    }
    return id;
}

// Una sola vez por petición, aunque la necesiten varios datos.
let preparedAccount;
const account = () => (preparedAccount ??= prepareAccount());

/** Una cuenta distinta de la de origen y en su misma moneda, como exigen las transferencias. */
async function targetAccount() {
    const sourceId = await account();
    const { currency } = (await send(`${api}/accounts/${sourceId}`)).json();
    return ensure('targetAccountId', '/accounts', () => openAccount(currency),
        (target) => isActive(target) && target.id !== sourceId && target.currency === currency);
}

const prerequisites = {
    customerId: customer,
    accountId: account,
    // Las transferencias salen de la cuenta con la que se está trabajando.
    sourceAccountId: async () => pm.collectionVariables.set('sourceAccountId', await account()),
    targetAccountId: targetAccount,
    // Con cuenta nueva, porque cada cuenta admite una sola tarjeta vigente. No sirve una cancelada, que ya no cambia
    // de estado, ni la de una cuenta congelada, que no se puede desbloquear.
    cardId: () => ensure('cardId', '/cards', async () => create(`/accounts/${await openAccount()}/cards`),
        ({ status, blockReasons }) => status !== 'CANCELLED' && !blockReasons.includes('ACCOUNT_FROZEN'))
};

(async () => {
    for (const [name, prepare] of Object.entries(prerequisites)) {
        if (template.includes(`{{${name}}}`)) {
            await prepare();
        }
    }
})().catch((error) => pm.test('Prepara los datos', () => { throw error; }));
