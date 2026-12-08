document.querySelectorAll('form[data-confirm]').forEach(form => {
    form.addEventListener('submit', event => {
        if (!confirm(form.dataset.confirm)) event.preventDefault();
    });
});

const product = document.querySelector('#product-choice');
const operation = document.querySelector('#operation-type');
if (product && operation) {
    const quantity = document.querySelector('#operation-quantity');
    const note = document.querySelector('#operation-note');
    function update() {
        document.querySelector('#current-stock').textContent = product.selectedOptions[0]?.dataset.stock ?? '—';
        const count = operation.value === 'ADJUSTMENT';
        const reason = count || operation.value === 'WRITE_OFF';
        quantity.min = count ? '0' : '1';
        document.querySelector('#quantity-label').textContent = count ? 'Actual units counted' : 'Quantity';
        document.querySelector('#note-optional').textContent = reason ? 'required' : 'optional';
        note.required = reason;
        const hints = {
            RECEIPT: 'Units received from a supplier.',
            SALE: 'Units sold. Stock cannot go below zero.',
            RETURN: 'Units returned by a customer and added back to stock.',
            WRITE_OFF: 'Damaged, expired or missing units removed from stock.',
            ADJUSTMENT: 'Enter the actual total on the shelf. The difference is recorded automatically.'
        };
        document.querySelector('#operation-hint').textContent = hints[operation.value];
    }
    product.addEventListener('change', update);
    operation.addEventListener('change', update);
    update();
}

document.addEventListener('click', event => {
    document.querySelectorAll('.account[open]').forEach(menu => {
        if (!menu.contains(event.target)) menu.open = false;
    });
});
document.addEventListener('keydown', event => {
    if (event.key === 'Escape') document.querySelectorAll('.account[open]').forEach(menu => menu.open = false);
});
