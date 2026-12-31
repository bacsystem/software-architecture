pm.test('Enmascara el documento', () => {
    const documentNumber = pm.variables.get('documentNumber');
    pm.expect(pm.response.json().maskedDocumentNumber).to.eql('*****' + documentNumber.slice(-3));
});
