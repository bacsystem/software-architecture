// Documento ficticio distinto en cada envío: la API rechaza los repetidos.
pm.variables.set('documentNumber', '00' + String(Math.floor(Math.random() * 1e6)).padStart(6, '0'));
